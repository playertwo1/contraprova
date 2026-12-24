package contraprova.laboratorio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Isolamento da C21.4: o app não conhece o laboratório, e o laboratório não grava pelas classes de gravação do app. */
class IsolamentoLaboratorioTest {
    @Test
    fun appNaoReferenciaOLaboratorio() {
        val fontes = fontesKt(File("src/main/java"))
        assertTrue("nenhum .kt encontrado em src/main/java", fontes.isNotEmpty())

        val culpados = fontes.filter { it.readText().contains("contraprova.laboratorio") }.map { it.name }

        assertEquals(emptyList<String>(), culpados)
    }

    @Test
    fun laboratorioNaoUsaAsClassesDeGravacaoDoApp() {
        val pasta = File("src/test/java/contraprova/laboratorio")
        val fontes = fontesKt(pasta).filterNot { it.name == "IsolamentoLaboratorioTest.kt" }
        assertTrue("nenhum .kt encontrado em ${pasta.path}", fontes.isNotEmpty())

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
