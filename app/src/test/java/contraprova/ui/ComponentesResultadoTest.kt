package contraprova.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComponentesResultadoTest {
    @Test
    fun `formatarAjusteNota retorna nulo quando nao ha razao de ajuste`() {
        assertNull(
            formatarAjusteNota(
                notaFinal = 8,
                notaOriginal = 18,
                teto = 8,
                razaoAjuste = null,
            ),
        )
    }

    @Test
    fun `formatarAjusteNota inclui original teto razao e sufixo de unidade`() {
        val texto =
            formatarAjusteNota(
                notaFinal = 4,
                notaOriginal = 6,
                teto = 4,
                razaoAjuste = "confiança de 96% com 4 documentos faltando",
                sufixoUnidade = " pontos",
            )
        assertEquals(
            "Ajuste do app: nota reduzida de 6 para 4 pontos (teto 4): confiança de 96% com 4 documentos faltando.",
            texto,
        )
    }

    @Test
    fun `formatarAjusteNota sem sufixo mantem formato da conversa`() {
        val texto =
            formatarAjusteNota(
                notaFinal = 8,
                notaOriginal = 18,
                teto = 8,
                razaoAjuste = "0 de 2 fatos ocultos",
            )
        assertEquals(
            "Ajuste do app: nota reduzida de 18 para 8 (teto 8): 0 de 2 fatos ocultos.",
            texto,
        )
    }

    @Test
    fun `formatarAjusteNota omite original e teto quando nulos`() {
        val texto =
            formatarAjusteNota(
                notaFinal = 5,
                notaOriginal = null,
                teto = null,
                razaoAjuste = "sem evidência suficiente",
                sufixoUnidade = " pontos",
            )
        assertEquals(
            "Ajuste do app: nota reduzida para 5 pontos: sem evidência suficiente.",
            texto,
        )
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Test
    fun `estadoAncoras registra remove com seguranca e atualiza foco`() =
        runTest {
            val focosNotificados = mutableListOf<String?>()
            val estado =
                EstadoAncorasResultado(
                    scope = this,
                    aoMudarFoco = { focosNotificados += it },
                )
            val primeira = BringIntoViewRequester()
            val segunda = BringIntoViewRequester()

            estado.registrar("criterio:clareza", primeira)
            assertEquals(1, estado.quantidadeAncoras)

            // Substituir a âncora e descartar a instância antiga não remove a nova.
            estado.registrar("criterio:clareza", segunda)
            estado.remover("criterio:clareza", primeira)
            assertEquals(1, estado.quantidadeAncoras)

            estado.irPara("criterio:clareza")
            assertEquals("criterio:clareza", estado.foco)
            assertEquals(listOf("criterio:clareza"), focosNotificados)

            estado.remover("criterio:clareza", segunda)
            assertEquals(0, estado.quantidadeAncoras)
        }
}
