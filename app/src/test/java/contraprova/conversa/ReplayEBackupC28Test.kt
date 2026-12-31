package contraprova.conversa

import contraprova.dados.DadosBackup
import contraprova.dados.lerBackup
import contraprova.dados.montarBackup
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayEBackupC28Test {
    private val json = Json { ignoreUnknownKeys = true }

    private fun sessaoComMudanca(
        de: Int = 2,
        para: Int = 3,
        motivo: String = "Ouviu a preocupação",
    ): SessaoConversa =
        SessaoConversa(
            id = "sessao",
            casoId = "caso",
            mensagens =
                listOf(
                    Mensagem("g1", Autor.GERENTE, "Entendo.", 1),
                    Mensagem("c1", Autor.CLIENTE, "Certo.", 2),
                    Mensagem("g2", Autor.GERENTE, "Vamos por partes.", 3),
                    Mensagem("c2", Autor.CLIENTE, "Pode ser.", 4),
                ),
            mudancasConfianca = listOf(MudancaConfianca("g2", "c2", de, para, motivo)),
            criadaEm = 1,
            atualizadaEm = 4,
        )

    @Test
    fun resumoMostraSubidaNaFalaDoGerenteEApontaFalaCausadoraNaCliente() {
        val sessao = sessaoComMudanca()

        val gerente = resumoMudancaConfianca(sessao, "g2")
        val cliente = resumoMudancaConfianca(sessao, "c2")

        assertEquals("Confiança subiu (2→3)", gerente?.titulo)
        assertEquals("Esta fala elevou a confiança do cliente · Ouviu a preocupação", gerente?.detalhe)
        assertEquals("Confiança subiu (2→3)", cliente?.titulo)
        assertEquals("Após sua fala #2 · Ouviu a preocupação", cliente?.detalhe)
        assertEquals("g2", cliente?.mensagemGerenteId)
        assertEquals(2, cliente?.indiceFalaGerente)
    }

    @Test
    fun resumoMostraQuedaEDeixaMotivoOpcional() {
        val sessao = sessaoComMudanca(de = 3, para = 1, motivo = "  ")

        assertEquals("Confiança caiu (3→1)", resumoMudancaConfianca(sessao, "g2")?.titulo)
        assertEquals("Após sua fala #2", resumoMudancaConfianca(sessao, "c2")?.detalhe)
    }

    @Test
    fun resumoRetornaNuloParaSessaoAntigaOuFalaSemMudanca() {
        val sessao = sessaoComMudanca().copy(mudancasConfianca = emptyList())

        assertNull(resumoMudancaConfianca(sessao, "g2"))
        assertNull(resumoMudancaConfianca(sessao, "inexistente"))
    }

    @Test
    fun numeroDaFalaDoGerenteContaSomenteFalasDoGerente() {
        val sessao =
            sessaoComMudanca().copy(
                mudancasConfianca = listOf(MudancaConfianca("g1", "c1", 1, 2)),
            )

        assertEquals("Após sua fala #1", resumoMudancaConfianca(sessao, "c1")?.detalhe)
    }

    @Test
    fun personaLegadaComNoveCamposRecebeDefaultsDaC28() {
        val legado =
            """{"nome":"Lia","idade":38,"cargo":"Sócia","temperamento":"Cautelosa","estiloFala":"Direta","prioridades":["prazo"],"irritaCom":["pressa"],"objecoes":["garantia"],"naoAceita":"promessas"}"""

        val persona = json.decodeFromString<PersonaCliente>(legado)

        assertEquals("Lia", persona.nome)
        assertEquals(emptyList<String>(), persona.crencas)
        assertEquals(emptyList<String>(), persona.sabe)
        assertEquals(emptyList<String>(), persona.naoSabe)
        assertEquals(emptyList<String>(), persona.pessoasEmVolta)
        assertEquals(emptyList<ExemploFalaCliente>(), persona.exemplosFala)
        assertEquals("", persona.historia)
        assertEquals("", persona.quandoConfia)
        assertEquals("", persona.quandoDesconfia)
        assertEquals("", persona.aberturaTipica)
    }

    @Test
    fun sessaoLegadaSemCamposC28RecebeDefaults() {
        val legado = """{"id":"s","casoId":"c","criadaEm":1,"atualizadaEm":2}"""

        val sessao = json.decodeFromString<SessaoConversa>(legado)

        assertNull(sessao.estadoMental)
        assertTrue(sessao.mudancasConfianca.isEmpty())
        assertTrue(sessao.mensagens.isEmpty())
    }

    @Test
    fun backupV4ComSessaoLegadaAbreEUsaDefaultsC28() {
        val sessaoLegada = SessaoConversa("s", "c", criadaEm = 1, atualizadaEm = 2)
        val v4 = montarBackup(DadosBackup(conversas = listOf(sessaoLegada)))
        val raiz = json.parseToJsonElement(v4).jsonObject
        val conversas = raiz.getValue("conversas").jsonArray
        val conversa = conversas.single().jsonObject.toMutableMap()
        conversa.remove("estadoMental")
        conversa.remove("mudancasConfianca")
        val sessaoSemCamposC28 = JsonObject(conversa)
        val raizLegada = JsonObject(raiz + ("conversas" to JsonArray(listOf(sessaoSemCamposC28))))

        val lida = lerBackup(json.encodeToString(raizLegada)).conversas.single()

        assertNull(lida.estadoMental)
        assertTrue(lida.mudancasConfianca.isEmpty())
    }

    @Test
    fun backupV4PreservaPersonaEstadoEMudancasNoRoundTrip() {
        val persona =
            PersonaCliente(
                nome = "Lia",
                idade = 38,
                cargo = "Sócia",
                temperamento = "Cautelosa",
                estiloFala = "Direta",
                prioridades = listOf("prazo"),
                irritaCom = listOf("pressa"),
                objecoes = listOf("garantia"),
                naoAceita = "promessas",
                historia = "Empresa familiar",
                crencas = listOf("clareza"),
                sabe = listOf("fluxo de caixa"),
                naoSabe = listOf("produto X"),
                pessoasEmVolta = listOf("irmão"),
                quandoConfia = "explica os números",
                quandoDesconfia = "responde curto",
                exemplosFala = listOf(ExemploFalaCliente("Como funciona?", "Preciso entender o custo.")),
                aberturaTipica = "Vamos direto ao ponto.",
            )
        val sessao =
            sessaoComMudanca().copy(
                persona = persona,
                estadoMental = EstadoMentalCliente(3, "aberto", "prazo"),
            )

        val volta = lerBackup(montarBackup(DadosBackup(conversas = listOf(sessao)))).conversas.single()

        assertEquals(persona, volta.persona)
        assertEquals(sessao.estadoMental, volta.estadoMental)
        assertEquals(sessao.mudancasConfianca, volta.mudancasConfianca)
    }

    @Test
    fun paraAvaliadorRemoveEstadoConfiancaRitmoEEntrega() {
        val sessao =
            sessaoComMudanca().copy(
                mensagens =
                    listOf(
                        Mensagem("g2", Autor.GERENTE, "Vamos por partes.", 3, ritmo = RitmoFala(5_000, 6, 1), confiancaApos = 3),
                    ),
                estadoMental = EstadoMentalCliente(3, "aberto", "prazo"),
                resumoEntrega = ResumoEntrega(6, 0, 100, 0, maiorTurno = MaiorTurnoFala("g2", 1, 6, alertaMonologo = false)),
            )

        val avaliador = sessao.paraAvaliador()
        val serializada = json.encodeToString(avaliador)

        assertEquals(sessao.id, avaliador.id)
        assertEquals(listOf(MensagemParaAvaliador("g2", Autor.GERENTE, "Vamos por partes.", 3)), avaliador.mensagens)
        assertFalse(serializada.contains("estadoMental"))
        assertFalse(serializada.contains("mudancasConfianca"))
        assertFalse(serializada.contains("confiancaApos"))
        assertFalse(serializada.contains("ritmo"))
        assertFalse(serializada.contains("resumoEntrega"))
    }
}
