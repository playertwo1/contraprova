package contraprova.dados

import contraprova.conversa.Autor
import contraprova.conversa.Mensagem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream

class BackupTest {
    private fun recusa(texto: String): String {
        try {
            lerBackup(texto)
            fail("deveria rejeitar: $texto")
        } catch (
            e: IllegalArgumentException,
        ) {
            return e.message!!
        }
        throw AssertionError()
    }

    @Test fun rejeitaVersaoIncompativel() {
        assertTrue(recusa("""{"versao":9}""").contains("não suportada"))
    }

    @Test fun rejeitaVersaoFuturaMesmoComFormatoECabecalhoCompleto() {
        val futuro =
            montarBackup(
                DadosBackup(),
            ).replace("\"versao\": $VERSAO_BACKUP", "\"versao\": ${VERSAO_BACKUP + 1}")
        assertTrue(recusa(futuro).contains("não suportada"))
    }

    @Test fun rejeitaJsonVazioEJsonEstranho() {
        listOf("{}", """{"qualquer":true}""", "[]", "123", "texto solto", "", """{"versao":"1"}""", """{"versao":1}""", """{"versao":2}""", """{"versao":3}""")
            .forEach { assertTrue(it, recusa(it).contains("não é um backup")) }
    }

    @Test fun rejeitaVersaoDoisSemIdentificadorDeFormato() {
        val semFormato =
            montarBackup(
                DadosBackup(),
            ).replace("\"formato\": \"$FORMATO_BACKUP\"", "\"formato\": \"outro\"")
        assertTrue(recusa(semFormato).contains("não é um backup"))
    }

    @Test fun rejeitaSecaoComTipoErrado() {
        assertTrue(
            recusa(
                montarBackup(DadosBackup()).replace("\"casos\": []", "\"casos\": 5"),
            ).contains("não é um backup"),
        )
    }

    @Test fun aceitaBackupDaV020SemIdentificadorDeFormato() {
        val v020 = """{
            "versao": 1,
            "casos": [], "analises": [], "conversas": [], "mapas": [], "revisoes": [], "diario": [],
            "configuracao": {"modelos": {"GERADOR": "gpt-6.2-astra", "PERSONA": "gpt-6.2-astra", "CONTRAPROVA": "gpt-6.2-astra", "AVALIADOR": "gpt-6-luna"}, "modoTema": "ESCURO"}
        }"""
        val lido = lerBackup(v020)
        assertEquals(ModoTema.ESCURO, lido.configuracao.modoTema)
        assertEquals("gpt-6-luna", lido.configuracao.modelos[contraprova.ia.Papel.AVALIADOR])
        assertTrue(lido.ciclos.isEmpty() && lido.trechos.isEmpty())
    }

    @Test fun aceitaBackupVersaoDoisSemCiclosNemTrechos() {
        val v2 = """{
            "formato": "contraprova-backup",
            "versao": 2,
            "casos": [], "analises": [], "conversas": [], "mapas": [], "revisoes": [], "diario": [],
            "configuracao": {"modelos": {"GERADOR": "gpt-6.2-astra", "PERSONA": "gpt-6.2-astra", "CONTRAPROVA": "gpt-6.2-astra", "AVALIADOR": "gpt-6-luna"}, "modoTema": "ESCURO"}
        }"""
        val lido = lerBackup(v2)
        assertEquals(2, lido.versao)
        assertEquals(ModoTema.ESCURO, lido.configuracao.modoTema)
        assertTrue(lido.ciclos.isEmpty() && lido.trechos.isEmpty())
    }

    @Test fun versaoTresSemSecaoDeCicloOuTrechoEhRecusada() {
        val raiz = Json.parseToJsonElement(montarBackup(DadosBackup())).jsonObject

        fun sem(chave: String) =
            Json.encodeToString(
                JsonObject.serializer(),
                JsonObject(
                    raiz.filterKeys {
                        it !=
                            chave
                    },
                ),
            )
        assertTrue(recusa(sem("ciclos")).contains("não é um backup"))
        assertTrue(recusa(sem("trechos")).contains("não é um backup"))
    }

    @Test fun backupDaV020SemSecaoEhRecusado() {
        assertTrue(
            recusa("""{"versao":1,"casos":[],"configuracao":{}}""").contains("não é um backup"),
        )
    }

    @Test fun formatoNaoDefineCamposDeContaOuChave() {
        val json = montarBackup(DadosBackup(configuracao = ConfigApp()))
        listOf("conta", "apiKey", "api_key", "token", "client_id", "keystore", "senha").forEach {
            assertFalse("campo proibido: $it", json.contains(it, ignoreCase = true))
        }
        assertEquals(DadosBackup(), lerBackup(json))
        assertTrue(json.contains(FORMATO_BACKUP))
    }

    @Test fun configuracoesVaoEVoltamNoBackup() {
        val cfg =
            ConfigApp(
                modelos =
                    MODELOS_PADRAO + (contraprova.ia.Papel.AVALIADOR to "gpt-6.1-terra"),
                modoTema = ModoTema.ESCURO,
            )
        assertEquals(cfg, lerBackup(montarBackup(DadosBackup(configuracao = cfg))).configuracao)
    }

    @Test fun todosOsTiposIdaEVolta() {
        val dados =
            DadosBackup(
                casos = listOf(casoFicticio("c1")),
                analises = listOf(analiseFicticia("a1", "c1")),
                conversas = listOf(conversaFicticia("v1", "c1", mensagens = listOf("m1"))),
                mapas = listOf(mapaFicticio("c1", "a1")),
                revisoes = listOf(revisaoFicticia("r1")),
                diario = listOf(diarioFicticio("d1")),
                ciclos =
                    listOf(
                        cicloFicticio(
                            "1700000000000",
                            1_700_000_000_000,
                            1_700_000_000_000 + 28L * 24 * 60 * 60 * 1000,
                        ),
                    ),
                trechos =
                    listOf(
                        trechoFicticio("a1", 10, 70_000),
                        trechoFicticio("v1", 80_000, 120_000),
                    ),
            )
        val json = montarBackup(dados)
        assertTrue(
            json.contains("\"versao\": $VERSAO_BACKUP") &&
                json.contains("\"ciclos\"") &&
                json.contains("\"trechos\""),
        )
        assertEquals(dados, lerBackup(json))
    }

    @Test fun fatosDaFalaDoClienteVaoEVoltamNoBackup() {
        val conversa =
            conversaFicticia("v1", "c1").copy(
                mensagens = listOf(Mensagem("v1-m1", Autor.CLIENTE, "Tenho um galpão.", 2, listOf("f2"))),
            )
        val volta = lerBackup(montarBackup(DadosBackup(conversas = listOf(conversa))))
        val sessaoVoltou = volta.conversas.single()
        val mensagemVoltou = sessaoVoltou.mensagens.single()
        assertEquals(listOf("f2"), mensagemVoltou.fatosRevelados)
    }

    @Test fun exportacaoLevaOsExerciciosRapidos() {
        val json = montarBackup(DadosBackup())
        assertTrue(
            "o backup não tem a seção de exercícios rápidos",
            json.contains("\"exerciciosRapidos\""),
        )
    }

    private fun semSecao(
        json: String,
        chave: String,
    ): String {
        val raiz = Json.parseToJsonElement(json).jsonObject
        return Json.encodeToString(
            JsonObject.serializer(),
            JsonObject(
                raiz.filterKeys {
                    it != chave
                },
            ),
        )
    }

    @Test fun aceitaVersaoTresSemExerciciosECicloSemMarcaEhAutomatico() {
        val v3 =
            semSecao(
                montarBackup(DadosBackup(ciclos = listOf(cicloFicticio("1", 1, 2)))),
                "exerciciosRapidos",
            ).replace("\"versao\":$VERSAO_BACKUP", "\"versao\":3")
                .replace(",\"iniciadoPeloUsuario\":false", "")
        val lido = lerBackup(v3)
        assertEquals(3, lido.versao)
        assertTrue(lido.exerciciosRapidos.isEmpty())
        assertFalse(lido.ciclos.single().iniciadoPeloUsuario)
    }

    @Test fun versaoQuatroExigeASecaoDeExerciciosRapidos() {
        assertEquals(4, VERSAO_BACKUP)
        assertTrue(
            recusa(
                semSecao(montarBackup(DadosBackup()), "exerciciosRapidos"),
            ).contains("não é um backup"),
        )
    }

    @Test fun exerciciosEMarcaDoCicloVaoEVoltam() {
        val dados =
            DadosBackup(
                exerciciosRapidos = listOf(exercicioFicticio("e1", 7)),
                ciclos = listOf(cicloFicticio("1", 1, 2).copy(iniciadoPeloUsuario = true)),
            )
        assertEquals(dados, lerBackup(montarBackup(dados)))
    }

    @Test fun revisaoLegadaSemCampoSuspensoImportaComoFalsoEPreservaSuspensa() {
        val suspensa = revisaoFicticia("r-susp").copy(suspenso = true)
        val ativa = revisaoFicticia("r-ativa").copy(suspenso = false)
        val jsonComSuspensa = montarBackup(DadosBackup(revisoes = listOf(suspensa, ativa)))
        val lido = lerBackup(jsonComSuspensa)
        assertEquals(listOf(suspensa, ativa), lido.revisoes)

        // Simula JSON legado gerado antes do campo `suspenso` existir em ItemRevisao.
        val jsonLegado =
            montarBackup(DadosBackup(revisoes = listOf(ativa)))
                .replace(",\n            \"suspenso\": false", "")
                .replace("\"suspenso\": false,", "")
        assertFalse(jsonLegado.contains("\"suspenso\""))
        val lidoLegado = lerBackup(jsonLegado)
        assertEquals(1, lidoLegado.revisoes.size)
        assertFalse(lidoLegado.revisoes.single().suspenso)
    }

    @Test fun tipoDeExercicioDesconhecidoEhRecusadoNaLeitura() {
        val json =
            montarBackup(
                DadosBackup(exerciciosRapidos = listOf(exercicioFicticio("e1"))),
            ).replace("REESCRITA", "TIPO_INVENTADO")
        assertTrue(recusa(json).contains("não é um backup"))
    }

    @Test fun leituraLimitadaAceitaDentroDoLimiteERecusaAcima() {
        assertEquals("abc", lerTextoLimitado(ByteArrayInputStream("abc".toByteArray()), limite = 3))
        try {
            lerTextoLimitado(ByteArrayInputStream("abcd".toByteArray()), limite = 3)
            fail("deveria recusar")
        } catch (
            e: IllegalArgumentException,
        ) {
            assertTrue(e.message!!.contains("grande demais"))
        }
    }

    @Test fun leituraLimitadaParaAntesDeConsumirTudo() {
        var lidos = 0L
        val infinito =
            object : java.io.InputStream() {
                override fun read(): Int {
                    lidos++
                    return 'x'.code
                }

                override fun read(b: ByteArray): Int {
                    lidos +=
                        b.size
                    b.fill('x'.code.toByte())
                    return b.size
                }
            }
        try {
            lerTextoLimitado(infinito, limite = 100_000)
            fail("deveria recusar")
        } catch (
            _: IllegalArgumentException,
        ) {
        }
        assertTrue(lidos < 200_000)
    }

    @Test fun historicoDeProtecaoSemanalVaiEVoltaNoBackupSemQuebrarVersoesLegadas() {
        val cfg = ConfigApp(diasProtegidosSequencia = listOf("2026-12-02", "2026-12-09"))
        val json = montarBackup(DadosBackup(configuracao = cfg))
        val lido = lerBackup(json)
        assertEquals(listOf("2026-12-02", "2026-12-09"), lido.configuracao.diasProtegidosSequencia)

        val v4SemProtecao =
            json
                .replace(",\n        \"diasProtegidosSequencia\": [\n            \"2026-12-02\",\n            \"2026-12-09\"\n        ]", "")
        val lidoLegado = lerBackup(v4SemProtecao)
        assertEquals(emptyList<String>(), lidoLegado.configuracao.diasProtegidosSequencia)
    }
}
