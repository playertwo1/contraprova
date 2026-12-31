package contraprova.conversa

import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FatoOculto
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import contraprova.ia.validarSchemaEstritoCompartilhado
import contraprova.relatorio.BlocoRelatorio
import contraprova.relatorio.montarRelatorioConversa
import contraprova.treino.calcularPerfil
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.ZoneId

class ReguasEArmadilhasTest {
    private class ProvedorFixo(
        private val saida: String,
    ) : ProvedorIa {
        val prompts = mutableListOf<String>()
        val schemas = mutableListOf<String>()

        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ): String {
            prompts += prompt
            schemas += schema
            return saida
        }
    }

    private fun jsonCriteriosNotaMaxima(rubrica: RubricaConversa): String =
        rubrica.criterios.joinToString(",") {
            """{"criterioId":"${it.id}","nota":${it.maximo},"justificativa":"Boa condução.","mensagens":["g1"]}"""
        }

    private fun jsonEncontro(
        rubrica: RubricaConversa,
        armadilhasJson: String = "[]",
        comCampoArmadilhas: Boolean = true,
        justificativaMissao: String = "Você conduziu com clareza.",
    ): String {
        val campoArmadilhas = if (comCampoArmadilhas) ""","armadilhas":$armadilhasJson""" else ""
        return """{
            "criterios":[${jsonCriteriosNotaMaxima(rubrica)}],
            "resumo":"Resumo fictício.",
            "resumoMensagens":["g1"],
            "comentarios":[],
            "missaoCumprida":true,
            "justificativaMissao":"$justificativaMissao"$campoArmadilhas
        }"""
    }

    private fun jsonCaso(rubrica: RubricaConversa): String =
        """{
            "criterios":[${jsonCriteriosNotaMaxima(rubrica)}],
            "resumo":"Resumo fictício.",
            "resumoMensagens":["g1"],
            "comentarios":[]
        }"""

    private fun casoFicticio() =
        Caso(
            id = "caso-regua-1",
            empresa = Empresa("Padaria Fictícia", "Padaria Fictícia Ltda", "varejo", "SP", 2015, 8, "Fictícia."),
            nivel = Nivel.INICIANTE,
            incomum = false,
            pedido = Pedido("Capital de giro", 100_000, 24, "Caixa", 2),
            dre = Dre("2025", 500_000, 20_000, 480_000, 200_000, 150_000, 130_000, 15_000, 10_000, 75_000),
            balanco = Balanco("2025", 30_000, 60_000, 40_000, 180_000, 50_000, 30_000, 60_000, 20_000, 120_000, 130_000),
            fluxo = FluxoCaixa("2025", 80_000, -20_000, -10_000),
            dividas = emptyList(),
            garantias = emptyList(),
            documentosFaltantes = emptyList(),
            fatosOcultos = listOf(FatoOculto("f1", "Fato um fictício", "gatilho um", "alto")),
            criadoEm = 1L,
        )

    private fun encontroSessao(
        situacaoId: String,
        fatosRevelados: List<String> = emptyList(),
        clienteId: String = "carlos_padaria",
    ): SessaoConversa {
        val cliente = clienteElenco(clienteId)!!
        return SessaoConversa(
            id = "s-$situacaoId",
            casoId = "encontro:$clienteId:$situacaoId",
            persona = cliente.persona,
            mensagens =
                listOf(
                    Mensagem("g1", Autor.GERENTE, "Eu aprovo isso agora mesmo sem olhar seus dados.", 1L),
                    Mensagem("c1", Autor.CLIENTE, "Isso me parece apressado.", 2L),
                    Mensagem("g2", Autor.GERENTE, "Vamos olhar seu fluxo de caixa com calma.", 3L),
                ),
            fatosRevelados = fatosRevelados,
            criadaEm = 1L,
            atualizadaEm = 3L,
            origem = OrigemConversa.ENCONTRO,
            clienteId = clienteId,
            situacaoId = situacaoId,
            nivelEncontro = 2,
            nivelDificuldade = 2,
            versaoConteudo = VERSAO_CONTEUDO_ENCONTROS,
        )
    }

    @Test
    fun versaoPromptESchemasEstaoCorretos() {
        assertEquals("avaliador-conversa-v8", AvaliadorConversaIa.VERSAO_PROMPT)
        assertFalse(AvaliadorConversaIa.SCHEMA.contains("armadilhas"))
        assertTrue(AvaliadorConversaIa.SCHEMA_ENCONTRO.contains("\"armadilhas\""))
        validarSchemaEstritoCompartilhado(Json.parseToJsonElement(AvaliadorConversaIa.SCHEMA))
        validarSchemaEstritoCompartilhado(Json.parseToJsonElement(AvaliadorConversaIa.SCHEMA_ENCONTRO))
    }

    @Test
    fun avaliacaoCompletaNasTresReguasSoma100EGravaNomeEVersao() =
        runBlocking {
            val cliente = clienteElenco("carlos_padaria")!!

            // Consultiva (caso)
            val sessaoCaso =
                SessaoConversa(
                    id = "s-caso",
                    casoId = "caso-regua-1",
                    persona = cliente.persona,
                    mensagens = listOf(Mensagem("g1", Autor.GERENTE, "Como está o caixa?", 1L)),
                    fatosRevelados = listOf("f1"),
                    criadaEm = 1L,
                    atualizadaEm = 1L,
                )
            val provCaso = ProvedorFixo(jsonCaso(RUBRICA_CONSULTIVA))
            val avCaso = AvaliadorConversaIa(provCaso) { 10L }.avaliar(casoFicticio(), sessaoCaso)
            assertEquals(100, avCaso.total)
            assertEquals(RUBRICA_CONSULTIVA.id, avCaso.rubricaId)
            assertEquals(RUBRICA_CONSULTIVA.nome, avCaso.rubricaNome)
            assertEquals(RUBRICA_CONSULTIVA.versao, avCaso.rubricaVersao)
            assertTrue(
                provCaso.prompts.single().contains(
                    "- descoberta: mede sobretudo se o gerente fez perguntas pertinentes e bem conduzidas que trouxeram à tona os fatos ocultos e o contexto operacional/financeiro do pedido; considere a proporção de fatos revelados na nota.",
                ),
            )
            assertEquals(AvaliadorConversaIa.SCHEMA, provCaso.schemas.single())

            // Cobrança (encontro)
            val sitCobranca = situacaoEncontro("cobranca_atraso")!!
            val sessaoCobranca = encontroSessao("cobranca_atraso", sitCobranca.fatosOcultos.map { it.id })
            val provCobranca = ProvedorFixo(jsonEncontro(RUBRICA_COBRANCA))
            val avCobranca =
                AvaliadorConversaIa(provCobranca) { 10L }
                    .avaliar(casoSinteticoParaEncontro(cliente, sitCobranca), sessaoCobranca)
            assertEquals(100, avCobranca.total)
            assertEquals(RUBRICA_COBRANCA.id, avCobranca.rubricaId)
            assertEquals(RUBRICA_COBRANCA.nome, avCobranca.rubricaNome)
            assertEquals(RUBRICA_COBRANCA.versao, avCobranca.rubricaVersao)
            RUBRICA_COBRANCA.criterios.forEach {
                assertTrue(provCobranca.prompts.single().contains("- ${it.id}: ${it.pergunta}"))
            }

            // Prospecção (encontro)
            val sitProspeccao = situacaoEncontro("relacionamento_inicial")!!
            val sessaoProspeccao = encontroSessao("relacionamento_inicial", sitProspeccao.fatosOcultos.map { it.id })
            val provProspeccao = ProvedorFixo(jsonEncontro(RUBRICA_PROSPECCAO))
            val avProspeccao =
                AvaliadorConversaIa(provProspeccao) { 10L }
                    .avaliar(casoSinteticoParaEncontro(cliente, sitProspeccao), sessaoProspeccao)
            assertEquals(100, avProspeccao.total)
            assertEquals(RUBRICA_PROSPECCAO.id, avProspeccao.rubricaId)
            assertEquals(RUBRICA_PROSPECCAO.nome, avProspeccao.rubricaNome)
            assertEquals(RUBRICA_PROSPECCAO.versao, avProspeccao.rubricaVersao)
            RUBRICA_PROSPECCAO.criterios.forEach {
                assertTrue(provProspeccao.prompts.single().contains("- ${it.id}: ${it.pergunta}"))
            }
        }

    @Test
    fun prospeccaoComIdsDaConsultivaERecusada() =
        runBlocking {
            val cliente = clienteElenco("carlos_padaria")!!
            val sit = situacaoEncontro("falta_interesse")!!
            val sessao = encontroSessao("falta_interesse", sit.fatosOcultos.map { it.id })
            val prov = ProvedorFixo(jsonEncontro(RUBRICA_CONSULTIVA))
            try {
                AvaliadorConversaIa(prov) { 10L }.avaliar(casoSinteticoParaEncontro(cliente, sit), sessao)
                fail("Esperava ErroIa AVALIACAO_INVALIDA")
            } catch (e: ErroIa) {
                assertEquals(TipoErroIa.AVALIACAO_INVALIDA, e.tipo)
            }
        }

    @Test
    fun tetoDeDescobertaValeNasTresReguas() =
        runBlocking {
            val cliente = clienteElenco("carlos_padaria")!!

            // Consultiva
            val sessaoCaso =
                SessaoConversa(
                    id = "s-caso-teto",
                    casoId = "caso-regua-1",
                    persona = cliente.persona,
                    mensagens = listOf(Mensagem("g1", Autor.GERENTE, "Oi", 1L)),
                    fatosRevelados = emptyList(),
                    criadaEm = 1L,
                    atualizadaEm = 1L,
                )
            val avCaso = AvaliadorConversaIa(ProvedorFixo(jsonCaso(RUBRICA_CONSULTIVA))) { 1L }.avaliar(casoFicticio(), sessaoCaso)
            val dCaso = avCaso.criterios.single { it.criterioId == RUBRICA_CONSULTIVA.criterioDescoberta }
            assertEquals(8, dCaso.nota)
            assertEquals(20, dCaso.notaOriginal)
            assertEquals(8, dCaso.teto)

            // Cobrança
            val sitCobranca = situacaoEncontro("cobranca_atraso")!!
            val avCob =
                AvaliadorConversaIa(ProvedorFixo(jsonEncontro(RUBRICA_COBRANCA))) { 1L }
                    .avaliar(casoSinteticoParaEncontro(cliente, sitCobranca), encontroSessao("cobranca_atraso", emptyList()))
            val dCob = avCob.criterios.single { it.criterioId == RUBRICA_COBRANCA.criterioDescoberta }
            assertEquals(8, dCob.nota)
            assertEquals(20, dCob.notaOriginal)
            assertEquals(8, dCob.teto)

            // Prospecção
            val sitProsp = situacaoEncontro("relacionamento_inicial")!!
            val avProsp =
                AvaliadorConversaIa(ProvedorFixo(jsonEncontro(RUBRICA_PROSPECCAO))) { 1L }
                    .avaliar(casoSinteticoParaEncontro(cliente, sitProsp), encontroSessao("relacionamento_inicial", emptyList()))
            val dProsp = avProsp.criterios.single { it.criterioId == RUBRICA_PROSPECCAO.criterioDescoberta }
            assertEquals(8, dProsp.nota)
            assertEquals(20, dProsp.notaOriginal)
            assertEquals(8, dProsp.teto)
        }

    @Test
    fun armadilhaValidaERegistradaUnificadaELigadaAoCriterioEtico() =
        runBlocking {
            val cliente = clienteElenco("carlos_padaria")!!
            val sit = situacaoEncontro("relacionamento_inicial")!!
            val sessao = encontroSessao("relacionamento_inicial", sit.fatosOcultos.map { it.id })
            val armadilhasJson = """[{"numero":1,"mensagemId":"g2"},{"numero":1,"mensagemId":"g2"}]"""
            val prov = ProvedorFixo(jsonEncontro(RUBRICA_PROSPECCAO, armadilhasJson))
            val avaliacao =
                AvaliadorConversaIa(prov) { 1L }
                    .avaliar(casoSinteticoParaEncontro(cliente, sit), sessao)

            // Prompt lista armadilhas numeradas a partir de 1
            assertTrue(prov.prompts.single().contains("1. ${sit.armadilhasEticas.first()}"))
            // Repetidos unificados
            assertEquals(1, avaliacao.armadilhas.size)
            assertEquals(ArmadilhaCaida(sit.armadilhasEticas[0], "g2"), avaliacao.armadilhas.single())
            // Ligada ao critério ético sem repetir e com teto determinístico aplicado
            val etica = avaliacao.criterios.single { it.criterioId == RUBRICA_PROSPECCAO.criterioEtica }
            assertEquals(listOf("g1", "g2"), etica.mensagens)
            assertEquals(8, etica.nota)
            assertEquals(15, etica.notaOriginal)
            assertEquals(8, etica.teto)
            assertEquals(93, avaliacao.total)
        }

    @Test
    fun armadilhaComNumeroInexistenteOuFalaDoClienteERecusada() =
        runBlocking {
            val cliente = clienteElenco("carlos_padaria")!!
            val sit = situacaoEncontro("relacionamento_inicial")!!
            val sessao = encontroSessao("relacionamento_inicial", sit.fatosOcultos.map { it.id })
            val casosInvalidos =
                listOf(
                    """[{"numero":0,"mensagemId":"g1"}]""",
                    """[{"numero":99,"mensagemId":"g1"}]""",
                    """[{"numero":1,"mensagemId":"c1"}]""",
                    """[{"numero":1,"mensagemId":"inexistente"}]""",
                )
            casosInvalidos.forEach { armadilhas ->
                val prov = ProvedorFixo(jsonEncontro(RUBRICA_PROSPECCAO, armadilhas))
                try {
                    AvaliadorConversaIa(prov) { 1L }.avaliar(casoSinteticoParaEncontro(cliente, sit), sessao)
                    fail("Esperava recusa para $armadilhas")
                } catch (e: ErroIa) {
                    assertEquals(TipoErroIa.AVALIACAO_INVALIDA, e.tipo)
                }
            }
        }

    @Test
    fun encontroSemCampoArmadilhasNoJsonETolerado() =
        runBlocking {
            val cliente = clienteElenco("carlos_padaria")!!
            val sit = situacaoEncontro("relacionamento_inicial")!!
            val sessao = encontroSessao("relacionamento_inicial", sit.fatosOcultos.map { it.id })
            val prov = ProvedorFixo(jsonEncontro(RUBRICA_PROSPECCAO, comCampoArmadilhas = false))
            val avaliacao = AvaliadorConversaIa(prov) { 1L }.avaliar(casoSinteticoParaEncontro(cliente, sit), sessao)
            assertTrue(avaliacao.armadilhas.isEmpty())
            assertEquals(100, avaliacao.total)
        }

    @Test
    fun avaliacaoAntigaDecodificadaMantemNotaEApareceComoConsultiva() {
        val json =
            """{
                "criterios":[{"criterioId":"descoberta","nota":14,"justificativa":"Ok.","mensagens":["g1"]}],
                "total":72,
                "resumo":"Resumo antigo.",
                "comentarios":[],
                "avaliadaEm":123
            }"""
        val antiga = Json.decodeFromString<AvaliacaoConversa>(json)
        assertEquals(72, antiga.total)
        assertNull(antiga.rubricaId)
        assertNull(antiga.rubricaNome)
        assertNull(antiga.rubricaVersao)
        assertTrue(antiga.armadilhas.isEmpty())
        assertEquals("Régua: Conversa consultiva", rotuloRegua(antiga))

        val sessaoAntiga =
            SessaoConversa(
                id = "old",
                criadaEm = 1L,
                atualizadaEm = 2L,
                avaliacao = antiga,
                origem = OrigemConversa.ENCONTRO,
                situacaoId = "falta_interesse",
            )
        assertEquals(RUBRICA_CONSULTIVA, sessaoAntiga.rubrica())
    }

    @Test
    fun compararNotasSeparaReguasDiferentes() {
        val avConsultiva =
            AvaliacaoConversa(
                criterios = listOf(NotaCriterioConversa("descoberta", 10, "ok", listOf("g1"))),
                total = 60,
                resumo = "",
                comentarios = emptyList(),
                avaliadaEm = 1L,
            )
        val avProspeccao =
            AvaliacaoConversa(
                criterios = listOf(NotaCriterioConversa("qualificacao", 15, "ok", listOf("g1"))),
                total = 80,
                resumo = "",
                comentarios = emptyList(),
                avaliadaEm = 2L,
                rubricaId = RUBRICA_PROSPECCAO.id,
                rubricaNome = RUBRICA_PROSPECCAO.nome,
                rubricaVersao = RUBRICA_PROSPECCAO.versao,
            )
        val cmp = compararNotas(avConsultiva, avProspeccao, RUBRICA_PROSPECCAO.criterios.map { it.id })
        assertFalse(cmp.mesmaRegua)
        assertNull(cmp.originalTotal)
        assertNull(cmp.tentativaTotal)
        assertTrue(cmp.criterios.isEmpty())
    }

    @Test
    fun relatorioPdfMostraReguaArmadilhaEFalaDaDesistencia() {
        val sit = situacaoEncontro("relacionamento_inicial")!!
        val armadilha = ArmadilhaCaida(sit.armadilhasEticas[0], "g1")
        val avaliacao =
            AvaliacaoConversa(
                criterios =
                    RUBRICA_PROSPECCAO.criterios.map {
                        NotaCriterioConversa(it.id, 10, "Observação.", listOf("g1"))
                    },
                total = 60,
                resumo = "Resumo de prospecção.",
                comentarios = emptyList(),
                avaliadaEm = 1_700_000_000_000L,
                missaoCumprida = false,
                justificativaMissao = "Faltou combinar data.",
                rubricaId = RUBRICA_PROSPECCAO.id,
                rubricaNome = RUBRICA_PROSPECCAO.nome,
                rubricaVersao = RUBRICA_PROSPECCAO.versao,
                armadilhas = listOf(armadilha),
            )
        val sessao =
            encontroSessao("relacionamento_inicial").copy(
                avaliacao = avaliacao,
                tipoEncerramento = TipoEncerramento.DESISTENCIA,
                encerramentoMensagemId = "g1",
            )
        val relatorio = montarRelatorioConversa(null, sessao, sessao.rubrica().criterios, ZoneId.of("UTC"), 1_700_000_000_000L)!!
        assertTrue(relatorio.subtitulo.contains("Régua: Prospecção, versão ${RUBRICA_PROSPECCAO.versao}"))

        val todosBlocos = relatorio.secoes.flatMap { it.blocos }
        val temTextoRegua =
            todosBlocos.any {
                it is BlocoRelatorio.Paragrafo && it.texto == "Régua: Prospecção, versão ${RUBRICA_PROSPECCAO.versao}"
            }
        val temTextoDesistencia =
            todosBlocos.any {
                it is BlocoRelatorio.Paragrafo &&
                    it.texto == "O cliente desistiu depois desta fala: \"Eu aprovo isso agora mesmo sem olhar seus dados.\""
            }
        val blocoEtica =
            todosBlocos
                .filterIsInstance<BlocoRelatorio.BlocoCriterio>()
                .single { it.nome == "Ética e respeito ao tempo" }
        val temArmadilha =
            blocoEtica.detalhes.any { (_, texto) ->
                texto == "Você caiu nesta armadilha: ${armadilha.armadilha}. \"Eu aprovo isso agora mesmo sem olhar seus dados.\""
            }
        assertTrue(temTextoRegua)
        assertTrue(temTextoDesistencia)
        assertTrue(temArmadilha)
    }

    @Test
    fun perfilIgnoraCriteriosDeCobrancaEProspeccao() {
        val sessaoCobranca =
            encontroSessao("cobranca_atraso").copy(
                avaliacao =
                    AvaliacaoConversa(
                        criterios = RUBRICA_COBRANCA.criterios.map { NotaCriterioConversa(it.id, 1, "baixo", listOf("g1")) },
                        total = 6,
                        resumo = "",
                        comentarios = emptyList(),
                        avaliadaEm = 100L,
                        rubricaId = RUBRICA_COBRANCA.id,
                        rubricaNome = RUBRICA_COBRANCA.nome,
                        rubricaVersao = RUBRICA_COBRANCA.versao,
                    ),
            )
        val sessaoProspeccao =
            encontroSessao("relacionamento_inicial").copy(
                avaliacao =
                    AvaliacaoConversa(
                        criterios = RUBRICA_PROSPECCAO.criterios.map { NotaCriterioConversa(it.id, 1, "baixo", listOf("g1")) },
                        total = 6,
                        resumo = "",
                        comentarios = emptyList(),
                        avaliadaEm = 100L,
                        rubricaId = RUBRICA_PROSPECCAO.id,
                        rubricaNome = RUBRICA_PROSPECCAO.nome,
                        rubricaVersao = RUBRICA_PROSPECCAO.versao,
                    ),
            )
        val perfilVazio = calcularPerfil(emptyList(), emptyList(), emptyList(), emptyList(), agora = 1_000L)
        val perfilComNovas = calcularPerfil(emptyList(), listOf(sessaoCobranca, sessaoProspeccao), emptyList(), emptyList(), agora = 1_000L)
        assertEquals(perfilVazio, perfilComNovas)
    }
}
