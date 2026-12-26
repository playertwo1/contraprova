package contraprova

import android.content.Intent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import contraprova.caso.*
import contraprova.lembretes.EXTRA_DESTINO_NOTIFICACAO
import kotlinx.coroutines.runBlocking
import org.junit.Assert.fail
import org.junit.Test

/**
 * M02: tema do sistema, fonte e rotação recriam a Activity; o caso aberto precisa continuar na tela.
 * Usa acessibilidade em vez de createAndroidComposeRule, cujo despachante de teste esconde o defeito.
 */
class RecriacaoActivityTest {
    private val instrumentacao = InstrumentationRegistry.getInstrumentation()

    @Test fun recriarActivityMantemODossieAberto() {
        salvarCasoRecriacao()
        ActivityScenario.launch(MainActivity::class.java).use { cenario ->
            clicar("Casos")
            achar("Todos os setores") // o Início também pode mostrar a empresa: espera a lista abrir
            clicar("Padaria Recriação")
            achar("Conversar com o cliente")

            cenario.recreate()
            Thread.sleep(2_000) // deixa a restauração terminar antes de olhar a tela

            achar("Conversar com o cliente")
        }
    }

    @Test fun recriarActivityAposNotificacaoMantemODossieAberto() {
        salvarCasoRecriacao()
        val intentNotificacao =
            Intent(instrumentacao.targetContext, MainActivity::class.java).apply {
                putExtra(EXTRA_DESTINO_NOTIFICACAO, Rota.REVISOES.name)
            }
        ActivityScenario.launch<MainActivity>(intentNotificacao).use { cenario ->
            achar("Revisões pendentes")
            clicar("Voltar")
            clicar("Casos")
            achar("Todos os setores")
            clicar("Padaria Recriação")
            achar("Conversar com o cliente")

            cenario.recreate()
            Thread.sleep(2_000) // deixa a restauração terminar antes de olhar a tela

            achar("Conversar com o cliente")
        }
    }

    private fun salvarCasoRecriacao() {
        Dependencias.inicializar(instrumentacao.targetContext)
        runBlocking {
            Dependencias.arquivoCasos.salvar(
                Caso(
                    id = "caso-recriacao",
                    empresa = Empresa("Padaria Recriação", "Padaria Recriação Ltda.", "Comércio", "SP", 2010, 5, "Caso totalmente fictício"),
                    nivel = Nivel.INICIANTE,
                    incomum = false,
                    pedido = Pedido("Giro", 1000, 12, "Estoque", 0),
                    dre = Dre("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0),
                    balanco = Balanco("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
                    fluxo = FluxoCaixa("2026", 0, 0, 0),
                    dividas = emptyList(),
                    garantias = emptyList(),
                    documentosFaltantes = emptyList(),
                    fatosOcultos = emptyList(),
                    criadoEm = 1,
                ),
            )
        }
    }

    private fun achar(texto: String): AccessibilityNodeInfo {
        repeat(50) {
            procurar(instrumentacao.uiAutomation.rootInActiveWindow, texto)?.let { return it }
            Thread.sleep(200)
        }
        fail("Não apareceu na tela: $texto")
        throw AssertionError()
    }

    // findAccessibilityNodeInfosByText não enxerga os nós virtuais do Compose.
    private fun procurar(
        no: AccessibilityNodeInfo?,
        texto: String,
    ): AccessibilityNodeInfo? {
        if (no == null || no.text?.toString() == texto) return no
        return (0 until no.childCount).firstNotNullOfOrNull { procurar(no.getChild(it), texto) }
    }

    private fun clicar(texto: String) {
        var no: AccessibilityNodeInfo? = achar(texto)
        while (no != null && !no.isClickable) no = no.parent
        no!!.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }
}
