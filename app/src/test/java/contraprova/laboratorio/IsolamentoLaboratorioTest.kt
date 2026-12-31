package contraprova.laboratorio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Isolamento do laboratório (C21.4 e C21.1). O app conhece o laboratório só pela navegação (App.kt), e nenhum arquivo
 * do laboratório, do app ou dos testes, grava pelas classes de gravação do app.
 */
class IsolamentoLaboratorioTest {
    @Test
    fun observacaoCegaFicaForaDaMontagemEDaAvaliacaoDasSessoes() {
        val pasta = File("src/main/java/contraprova/laboratorio")
        val foraDaTela =
            fontesKt(pasta).filterNot { it.name in setOf("TelaLaboratorio.kt", "ObservacaoCega.kt") }
        assertTrue("ExecutorPares.kt ausente", foraDaTela.any { it.name == "ExecutorPares.kt" })
        val referenciasHumanas = Regex("\\b(EscolhaCega|ComparacaoObservacao|compararObservacao)\\b")

        assertEquals(emptyList<String>(), foraDaTela.filter { referenciasHumanas.containsMatchIn(it.readText()) }.map { it.name })
    }

    @Test
    fun soOAppMencionaOLaboratorioForaDaPasta() {
        val fontes = fontesKt(File("src/main/java"))
        assertTrue("nenhum .kt encontrado em src/main/java", fontes.isNotEmpty())

        val pastaLaboratorio = File("src/main/java/contraprova/laboratorio").toPath()
        val culpados =
            fontes
                .filterNot { it.toPath().startsWith(pastaLaboratorio) }
                .filter { it.readText().contains("contraprova.laboratorio") }
                .map { it.name }

        assertEquals(listOf("App.kt"), culpados)
    }

    @Test
    fun laboratorioNaoUsaAsClassesDeGravacaoDoApp() {
        val pastas =
            listOf(
                File("src/main/java/contraprova/laboratorio"),
                File("src/test/java/contraprova/laboratorio"),
            )
        pastas.forEach { pasta ->
            assertTrue("nenhum .kt encontrado em ${pasta.path}", fontesKt(pasta).isNotEmpty())
        }
        val fontes = pastas.flatMap { fontesKt(it) }.filterNot { it.name == "IsolamentoLaboratorioTest.kt" }

        val main = fontesKt(File("src/main/java"))
        val sumidas = GRAVACAO_DO_APP.filter { nome -> main.none { declaracao(nome).containsMatchIn(it.readText()) } }
        assertEquals("classes de gravação listadas que não existem mais em src/main", emptyList<String>(), sumidas)

        val culpados =
            fontes.flatMap { fonte ->
                GRAVACAO_DO_APP.filter { uso(it).containsMatchIn(fonte.readText()) }.map { "${fonte.name} usa $it" }
            }
        assertEquals(emptyList<String>(), culpados)
    }
}

/** Tipos de gravação do app (sessões, casos, treino; agenda e D9 passam por ArquivoProgresso) que o laboratório não pode usar. */
private val GRAVACAO_DO_APP =
    listOf(
        "ArquivoSessoes",
        "ArquivoCasos",
        "ArquivoConversas",
        "ArquivoProgresso",
        "ArquivoSessoesRoom",
        "ArquivoCasosRoom",
        "ArquivoConversasRoom",
        "ArquivoProgressoRoom",
        "ArquivoSessaoRoomComum",
        "BancoContraprova",
        "RepositorioSessoes",
        "RepositorioCasos",
        "RegistroTreino",
        "RegistroTreinoRoom",
    )

private fun fontesKt(pasta: File): List<File> = pasta.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

private fun declaracao(nome: String) = Regex("(class|interface|object)\\s+$nome\\b")

private fun uso(nome: String) = Regex("\\b$nome\\b")
