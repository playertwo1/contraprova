package contraprova.registro

import contraprova.analise.SessaoAnalise
import contraprova.calibracao.NotaAutor
import contraprova.calibracao.OpiniaoIa
import contraprova.conversa.Autor
import contraprova.conversa.Mensagem
import contraprova.conversa.ResumoEntrega
import contraprova.conversa.SessaoConversa
import contraprova.dados.ConfigApp
import contraprova.dados.RegistroFalhas
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.Executors

class RegistroUsoTest {
    @get:Rule val pasta = TemporaryFolder()
    private var hora = 0L

    private fun registro(limite: Long = 1_000_000) = RegistroUso(File(pasta.root, "uso"), { it.run() }, { ++hora }, limite)

    @Test
    fun guardaNaOrdemESobreviveAReabrir() {
        registro().registrar(TipoEventoUso.TELA, mapOf("rota" to "INICIO"))
        registro().anotar("  Botão pequeno\ncom quebra  ", "Ajustes")

        val eventos = registro().listar()

        assertEquals(listOf(TipoEventoUso.TELA, TipoEventoUso.ANOTACAO), eventos.map { it.tipo })
        assertEquals("Botão pequeno\ncom quebra", eventos.last().detalhes["texto"])
    }

    @Test
    fun anotacaoDizSeFoiGravada() {
        assertTrue(registro().anotar("ficou boa", "Ajustes"))
        // Um arquivo no lugar da pasta impede qualquer gravação.
        val ocupado = File(pasta.root, "ocupado").apply { writeText("x") }
        assertFalse(RegistroUso(ocupado, { it.run() }).anotar("não cabe", "Ajustes"))
    }

    @Test
    fun anotacaoVaziaNaoEntra() {
        registro().anotar("   ", "Ajustes")
        assertTrue(registro().listar().isEmpty())
    }

    @Test
    fun linhaPartidaPorQuedaNaoPerdeAsOutras() {
        registro().registrar(TipoEventoUso.TELA)
        File(pasta.root, "uso/uso.jsonl").appendText("{\"quando\":1,\"ti\n")
        registro().registrar(TipoEventoUso.FALHA)
        assertEquals(2, registro().listar().size)
    }

    @Test
    fun linhaPartidaSemQuebraNoFimNaoEngoleAnotacaoSeguinte() {
        registro().registrar(TipoEventoUso.TELA)
        File(pasta.root, "uso/uso.jsonl").appendText("{\"quando\":1,\"ti")

        assertTrue(registro().anotar("anotação preservada", "Ajustes"))

        val eventos = registro().listar()
        assertEquals(listOf(TipoEventoUso.TELA, TipoEventoUso.ANOTACAO), eventos.map { it.tipo })
        assertEquals("anotação preservada", eventos.last().detalhes["texto"])
    }

    @Test
    fun arquivoCheioViraAnteriorEOTotalFicaLimitado() {
        val registro = registro(limite = 500)
        repeat(200) { registro.registrar(TipoEventoUso.TELA, mapOf("rota" to "TELA_$it")) }

        assertEquals("TELA_199", registro.listar().last().detalhes["rota"])
        assertTrue(File(pasta.root, "uso").listFiles()!!.sumOf { it.length() } <= 1_000)
        assertTrue(registro.apagar())
        assertTrue(registro.listar().isEmpty())
    }

    @Test
    fun apagarEListarEsperamAsGravacoesPendentes() {
        val fila = Executors.newSingleThreadExecutor()
        try {
            val registro = RegistroUso(File(pasta.root, "uso"), fila)
            fila.execute { Thread.sleep(200) }
            registro.anotar("primeira", "Ajustes")
            assertEquals(1, registro.listar().size)
            fila.execute { Thread.sleep(200) }
            registro.anotar("segunda", "Ajustes")
            assertTrue(registro.apagar())
            assertTrue(registro.listar().isEmpty())
        } finally {
            fila.shutdown()
        }
    }

    @Test
    fun anotacaoNaoGuardaChaveEFicaCurta() {
        registro().anotar("chave AIza" + "a".repeat(35) + " " + "x".repeat(9_000), "Ajustes")
        val texto =
            registro()
                .listar()
                .single()
                .detalhes
                .getValue("texto")
        assertTrue(texto.startsWith("chave [oculto]"))
        assertEquals(4_000, texto.length)
    }

    @Test
    fun segredoDepoisDeQuebraDeLinhaSaiSemEstragarOArquivo() {
        val fala = "Anote:\njosé@exemplo.com\nsk-abcdefghijklmnop1234\n\"fim\""
        val conversa = SessaoConversa("c1", mensagens = listOf(Mensagem("g1", Autor.GERENTE, fala, 1)), criadaEm = 1, atualizadaEm = 1)
        val lida = Json.decodeFromString<PacoteRegistro>(codificarPacote(pacote(listOf(conversa), emptyList())))
        assertEquals(
            "Anote:\n[oculto]\n[oculto]\n\"fim\"",
            lida.conversas
                .single()
                .mensagens
                .single()
                .texto,
        )
    }

    @Test
    fun quedaGuardaTipoEPontosSemAMensagem() {
        registro().registrarQueda(RuntimeException("fora", IllegalStateException("texto secreto do cliente")))
        val queda = registro().listar().single()
        assertEquals("java.lang.IllegalStateException", queda.detalhes["tipo"])
        assertTrue("contraprova.registro.RegistroUsoTest" in queda.detalhes.getValue("pontos"))
        assertFalse("secreto" in queda.toString())
    }

    @Test
    fun falhaDeIaChegaComOTipoESemAMensagem() {
        val ouvidas = mutableListOf<String>()
        val escritor = RegistroFalhas.escritor
        RegistroFalhas.escritor = {}
        RegistroFalhas.ouvinte = { operacao, tipo -> ouvidas += "$operacao|$tipo" }
        try {
            RegistroFalhas.registrar("avaliar", ErroIa("mensagem com dado", TipoErroIa.COTA))
        } finally {
            RegistroFalhas.ouvinte = null
            RegistroFalhas.escritor = escritor
        }
        assertEquals(listOf("avaliar|ErroIa COTA"), ouvidas)
    }

    @Test
    fun chamadaDeIaRegistraDesfechoSemOTexto() =
        runTest {
            suspend fun chamar(resposta: () -> String) = ProvedorIaRegistrado(ProvedorFixo(resposta), registro(), { ConfigApp() }, { 0 }).gerarJson(Papel.AVALIADOR, "prompt secreto", "{}")

            assertEquals("resposta secreta", chamar { "resposta secreta" })
            runCatching { chamar { throw ErroIa("x", TipoErroIa.SEM_INTERNET) } }
            runCatching { chamar { throw CancellationException() } }

            val eventos = registro().listar()
            assertEquals(listOf("OK", "SEM_INTERNET", "CANCELADA"), eventos.map { it.detalhes["desfecho"] })
            assertEquals("14", eventos.first().detalhes["caracteresEnviados"])
            assertFalse("secret" in eventos.toString())
        }

    @Test
    fun erroDaChamadaContinuaChegandoAQuemPediu() {
        val provedor = ProvedorIaRegistrado(ProvedorFixo { throw ErroIa("cota", TipoErroIa.COTA) }, registro(), { ConfigApp() })
        assertThrows(ErroIa::class.java) { runTest { provedor.gerarJson(Papel.PERSONA, "p", "{}") } }
    }

    @Test
    fun pacoteLevaNotasEComentariosMasNaoARitmoNemSegredos() {
        val falas = listOf(Mensagem("g1", Autor.GERENTE, "Minha chave é sk-abcdefghijklmnop1234 e meu e-mail joao@exemplo.com", 1))
        val conversa =
            SessaoConversa(
                "c1",
                mensagens = falas,
                resumoEntrega = ResumoEntrega(1, 1, 50, 50, ritmoMedioPpm = 123),
                calibracao = NotaAutor(mapOf("escuta" to 7), "Faltou ouvir", 1),
                opiniaoIa = OpiniaoIa(mapOf("cliente_real" to 4), "Falou como gente", 1),
                criadaEm = 1,
                atualizadaEm = 1,
            )
        val texto = codificarPacote(pacote(listOf(conversa), emptyList()))

        assertTrue("\"formato\": \"contraprova-registro\"" in texto && "\"versao\": 1" in texto)
        assertTrue("Faltou ouvir" in texto && "Falou como gente" in texto)
        assertFalse("ritmoMedioPpm" in texto)
        assertFalse("sk-abc" in texto || "joao@" in texto)
        assertEquals(
            "c1",
            Json
                .decodeFromString<PacoteRegistro>(texto)
                .conversas
                .single()
                .id,
        )
    }

    @Test
    fun pacoteLevaSoAsSessoesMaisRecentes() {
        val sessoes = (1..30).map { SessaoAnalise("a$it", "c$it", criadaEm = 1, atualizadaEm = it.toLong()) }
        val analises = pacote(emptyList(), sessoes).analises
        assertEquals(SESSOES_NO_PACOTE, analises.size)
        assertEquals("a30", analises.first().id)
    }

    private fun pacote(
        conversas: List<SessaoConversa>,
        analises: List<SessaoAnalise>,
    ) = montarPacoteRegistro(AparelhoRegistro("1", 1, 36, "x"), ConfigApp(), emptyList(), conversas, analises, emptyList(), 1)

    private class ProvedorFixo(
        private val resposta: () -> String,
    ) : ProvedorIa {
        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ) = resposta()
    }
}
