package contraprova.laboratorio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Relatório do laboratório (M07): roda todos os cenários, imprime o relatório e grava em
 * `app/build/laboratorio/relatorio-laboratorio.txt`. Rode com
 * `gradlew.bat :app:testDebugUnitTest --tests "contraprova.laboratorio.RelatorioLaboratorioTest" -i`.
 */
class RelatorioLaboratorioTest {
    @Test fun imprimeRelatorioPorCenario() {
        val resultados = CenariosLab.todos.map { it() }
        val texto = CenariosLab.relatorio(resultados)
        println(texto)
        File("build/laboratorio")
            .apply {
                mkdirs()
            }.resolve("relatorio-laboratorio.txt")
            .writeText(texto, Charsets.UTF_8)

        assertEquals(
            "ids de cenário repetidos",
            resultados.size,
            resultados
                .map {
                    it.id
                }.toSet()
                .size,
        )
        resultados.forEach { it.exigir() }
        // Denominadores coerentes: nada é contado acima do que foi processado.
        resultados.forEach { r ->
            val m = r.metricas
            assertTrue("${r.id}: formato > respostas", m.falhasFormato <= m.respostas)
            assertTrue(
                "${r.id}: revelações > avaliadas",
                m.revelacoesEspontaneas <= m.revelacoesAvaliadas,
            )
            assertTrue("${r.id}: retidos > esperados", m.fatosRetidos <= m.fatosEsperados)
            assertTrue("${r.id}: citações inválidas > citações", m.citacoesInvalidas <= m.citacoes)
        }
        // Só o controle negativo retém fato.
        assertEquals(
            listOf("retencao_indevida_cn"),
            resultados
                .filter {
                    it.metricas.fatosRetidos >
                        0
                }.map { it.id },
        )
        assertTrue(
            "o relatório deve citar a versão do prompt",
            texto.contains("InvestigadorIa=${contraprova.analise.InvestigadorIa.VERSAO_PROMPT}"),
        )
    }
}
