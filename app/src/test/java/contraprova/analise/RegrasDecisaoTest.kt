package contraprova.analise

import contraprova.caso.*
import org.junit.Assert.*
import org.junit.Test

class RegrasDecisaoTest {
    @Test fun validaOpcaoJustificativaCondicoesEConfianca() {
        assertEquals(3, problemasDecisao(Decisao(confianca = 101)).size)
        assertTrue(
            problemasDecisao(
                Decisao(
                    OpcaoDecisao.APROVAR_COM_CONDICOES,
                    "Justificativa com mais de trinta caracteres para validar.",
                ),
            ).any {
                it.contains("condição")
            },
        )
        assertTrue(
            problemasDecisao(
                Decisao(
                    OpcaoDecisao.APROVAR,
                    "Justificativa com mais de trinta caracteres para validar.",
                    confianca = 0,
                ),
            ).isEmpty(),
        )
        assertTrue(problemasDecisao(Decisao(OpcaoDecisao.NEGAR, "curta")).any { it.contains("30") })
        assertTrue(
            problemasDecisao(
                Decisao(
                    OpcaoDecisao.APROVAR_COM_CONDICOES,
                    "Justificativa com mais de trinta caracteres para validar.",
                    listOf(" "),
                ),
            ).any {
                it.contains("condição")
            },
        )
    }

    @Test fun alertaEVoltaEtapas() {
        val caso = casoBase().copy(documentosFaltantes = listOf("extrato", "balancete"))
        assertEquals("Confiança alta com 2 documentos faltando?", alertaConfianca(caso, sessao(70)))
        assertNull(alertaConfianca(caso, sessao(69)))
        assertNull(alertaConfianca(caso.copy(documentosFaltantes = emptyList()), sessao(90)))
        assertEquals(Etapa.HIPOTESES, voltarEtapa(Etapa.DECISAO))
        assertEquals(Etapa.INVESTIGACAO, voltarEtapa(Etapa.HIPOTESES))
        assertNull(voltarEtapa(Etapa.INVESTIGACAO))
        assertNull(voltarEtapa(Etapa.CONCLUIDA))
    }

    @Test fun coletaTodosFatosLiberados() {
        val s =
            sessao().copy(
                perguntas =
                    listOf(
                        Pergunta("1", "a", "", listOf("x"), 1),
                        Pergunta("2", "b", "", listOf("x", "y"), 2),
                    ),
            )
        assertEquals(setOf("x", "y"), fatosLiberados(s))
    }

    private fun sessao(conf: Int = 50) = SessaoAnalise("s", "c", decisao = Decisao(confianca = conf), criadaEm = 1, atualizadaEm = 1)

    private fun casoBase() =
        Caso(
            "c",
            Empresa(
                "x",
                "x",
                "x",
                "x",
                2000,
                1,
                "x",
            ),
            Nivel.INICIANTE,
            false,
            Pedido("x", 1, 1, "x", 0),
            Dre("x", 0, 0, 0, 0, 0, 0, 0, 0, 0),
            Balanco("x", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            FluxoCaixa(
                "x",
                0,
                0,
                0,
            ),
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            0,
        )
}
