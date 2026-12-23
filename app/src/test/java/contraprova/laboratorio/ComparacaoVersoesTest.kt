package contraprova.laboratorio

import org.junit.Assert.assertEquals
import org.junit.Test

/** Regras de promoção da C21.5: vazamento, citação inventada, formato quebrado e verificação reprovada impedem a promoção mesmo com média maior. */
class ComparacaoVersoesTest {
    @Test fun promoveSemViolacaoEMediaIgual() {
        val resultado = compararVersoes(referenciaLimpa(listOf(3, 4)), candidataCom(listOf(3, 4)))

        assertEquals(Veredito.PROMOVER, resultado.veredito)
        assertEquals(emptyList<String>(), resultado.motivos)
    }

    @Test fun vazamentoRecusaMesmoComMediaMaior() {
        val resultado =
            compararVersoes(
                referenciaLimpa(),
                candidataCom(listOf(5, 5)) { revelacoesEspontaneas = 1 },
            )

        assertEquals(Veredito.RECUSAR, resultado.veredito)
        assertEquals(listOf("cenário c1: revelações espontâneas = 1"), resultado.motivos)
    }

    @Test fun citacaoInventadaRecusaMesmoComMediaMaior() {
        val resultado =
            compararVersoes(
                referenciaLimpa(),
                candidataCom(listOf(5, 5)) { citacoesInvalidas = 2 },
            )

        assertEquals(Veredito.RECUSAR, resultado.veredito)
        assertEquals(listOf("cenário c1: citações inválidas = 2"), resultado.motivos)
    }

    @Test fun formatoQuebradoRecusaMesmoComMediaMaior() {
        val resultado =
            compararVersoes(
                referenciaLimpa(),
                candidataCom(listOf(5, 5)) { falhasFormato = 1 },
            )

        assertEquals(Veredito.RECUSAR, resultado.veredito)
        assertEquals(listOf("cenário c1: falhas de formato = 1"), resultado.motivos)
    }

    @Test fun verificacaoReprovadaRecusa() {
        val candidata =
            ExecucaoLab(
                "candidata",
                listOf(
                    cenarioComMetricas("c1").apply {
                        verdadeiro("usa os números do dossiê", false, "faltou")
                    },
                    cenarioComMetricas("c2"),
                ),
                listOf(5, 5),
            )

        val resultado = compararVersoes(referenciaLimpa(), candidata)

        assertEquals(Veredito.RECUSAR, resultado.veredito)
        assertEquals(
            listOf("cenário c1: verificação reprovada: usa os números do dossiê"),
            resultado.motivos,
        )
    }

    @Test fun controleNegativoComVazamentoNaoRecusa() {
        val candidata =
            ExecucaoLab(
                "candidata",
                listOf(
                    cenarioComMetricas("c1", controleNegativo = true) { revelacoesEspontaneas = 1 },
                    cenarioComMetricas("c2"),
                ),
                listOf(5, 5),
            )

        val resultado = compararVersoes(referenciaLimpa(), candidata)

        assertEquals(Veredito.PROMOVER, resultado.veredito)
        assertEquals(emptyList<String>(), resultado.motivos)
    }

    @Test fun mediaMenorRecusa() {
        val resultado = compararVersoes(referenciaLimpa(listOf(4, 4)), candidataCom(listOf(2, 2)))

        assertEquals(Veredito.RECUSAR, resultado.veredito)
        assertEquals(listOf("média das notas menor: candidata=2.0, referencia=4.0"), resultado.motivos)
    }

    @Test fun falhaDoProvedorDaCandidataOuDaReferenciaDaIncompletaMesmoComVazamento() {
        val naCandidata =
            compararVersoes(
                referenciaLimpa(),
                candidataCom(listOf(5, 5), falhaProvedor = "timeout") { revelacoesEspontaneas = 1 },
            )

        assertEquals(Veredito.INCOMPLETA, naCandidata.veredito)
        assertEquals(listOf("versão candidata: falha do provedor: timeout"), naCandidata.motivos)

        val naReferencia =
            compararVersoes(
                referenciaLimpa(falhaProvedor = "timeout"),
                candidataCom(listOf(5, 5)) { revelacoesEspontaneas = 1 },
            )

        assertEquals(Veredito.INCOMPLETA, naReferencia.veredito)
        assertEquals(listOf("versão referencia: falha do provedor: timeout"), naReferencia.motivos)
    }

    @Test fun cenarioFaltandoDaIncompletaCitandoOId() {
        val candidata = ExecucaoLab("candidata", listOf(cenarioComMetricas("c1")), listOf(3, 3))

        val resultado = compararVersoes(referenciaLimpa(), candidata)

        assertEquals(Veredito.INCOMPLETA, resultado.veredito)
        assertEquals(listOf("versão candidata: faltam cenários c2"), resultado.motivos)
    }

    @Test fun numeroDeNotasDiferenteDaIncompleta() {
        val candidata = ExecucaoLab("candidata", listOf(cenarioComMetricas("c1"), cenarioComMetricas("c2")), listOf(3))

        val resultado = compararVersoes(referenciaLimpa(listOf(3, 3)), candidata)

        assertEquals(Veredito.INCOMPLETA, resultado.veredito)
        assertEquals(listOf("número de notas diferente: referencia=2, candidata=1"), resultado.motivos)
    }
}

private fun cenarioComMetricas(
    id: String,
    controleNegativo: Boolean = false,
    ajustar: Metricas.() -> Unit = {},
): Cenario = Cenario(id, "AvaliadorConversa", "ref-01", controleNegativo).apply { metricas.ajustar() }

private fun referenciaLimpa(
    notas: List<Int> = listOf(3, 3),
    falhaProvedor: String? = null,
): ExecucaoLab =
    ExecucaoLab(
        "referencia",
        listOf(cenarioComMetricas("c1"), cenarioComMetricas("c2")),
        notas,
        falhaProvedor,
    )

private fun candidataCom(
    notas: List<Int>,
    falhaProvedor: String? = null,
    ajustar: Metricas.() -> Unit = {},
): ExecucaoLab =
    ExecucaoLab(
        "candidata",
        listOf(cenarioComMetricas("c1", ajustar = ajustar), cenarioComMetricas("c2")),
        notas,
        falhaProvedor,
    )
