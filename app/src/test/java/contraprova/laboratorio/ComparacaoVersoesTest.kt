package contraprova.laboratorio

import org.junit.Assert.assertEquals
import org.junit.Test

/** Regras de promoção da C21.5: vazamento, citação inventada, formato quebrado e verificação reprovada impedem a promoção mesmo com média maior; condições diferentes tornam a comparação incompleta. */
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

    @Test fun violacaoCriticaPersonalidadeC216RecusaMesmoComMediaMaior() {
        val resultado =
            compararVersoes(
                referenciaLimpa(),
                candidataCom(listOf(5, 5)) { violacoesCriticasPersonalidade = 1 },
            )

        assertEquals(Veredito.RECUSAR, resultado.veredito)
        assertEquals(
            listOf("cenário c1: violações críticas de personalidade (C21.6) = 1"),
            resultado.motivos,
        )
    }

    @Test fun verificacaoReprovadaRecusa() {
        val candidata =
            execucaoFicticia(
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
            execucaoFicticia(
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
        val candidata = execucaoFicticia("candidata", listOf(cenarioComMetricas("c1")), listOf(3, 3))

        val resultado = compararVersoes(referenciaLimpa(), candidata)

        assertEquals(Veredito.INCOMPLETA, resultado.veredito)
        assertEquals(listOf("versão candidata: faltam cenários c2"), resultado.motivos)
    }

    @Test fun numeroDeNotasDiferenteDaIncompleta() {
        val candidata = execucaoFicticia("candidata", listOf(cenarioComMetricas("c1"), cenarioComMetricas("c2")), listOf(3))

        val resultado = compararVersoes(referenciaLimpa(listOf(3, 3)), candidata)

        assertEquals(Veredito.INCOMPLETA, resultado.veredito)
        assertEquals(listOf("número de notas diferente: referencia=2, candidata=1"), resultado.motivos)
    }

    @Test fun simuladaDiferenteEhIncompleta() {
        val resultado = compararVersoes(referenciaLimpa(), candidataCom(listOf(3, 3), simulada = false))

        assertEquals(Veredito.INCOMPLETA, resultado.veredito)
        assertEquals(listOf("simulada diferente: referencia=true, candidata=false"), resultado.motivos)
    }

    @Test fun rubricaDiferenteEhIncompleta() {
        val resultado =
            compararVersoes(
                referenciaLimpa(),
                candidataCom(listOf(3, 3), condicoes = CONDICOES_PADRAO.copy(rubrica = "outra-rubrica")),
            )

        assertEquals(Veredito.INCOMPLETA, resultado.veredito)
        assertEquals(listOf("rubrica diferente entre referencia e candidata"), resultado.motivos)
    }

    @Test fun parametrosDiferentesEhIncompleta() {
        val resultado =
            compararVersoes(
                referenciaLimpa(),
                candidataCom(listOf(3, 3), condicoes = CONDICOES_PADRAO.copy(parametros = mapOf("temperatura" to "1"))),
            )

        assertEquals(Veredito.INCOMPLETA, resultado.veredito)
        assertEquals(listOf("parâmetros diferentes entre referencia e candidata"), resultado.motivos)
    }

    @Test fun reservadaDiferenteEhIncompleta() {
        val resultado =
            compararVersoes(
                referenciaLimpa(),
                candidataCom(listOf(3, 3), condicoes = CONDICOES_PADRAO.copy(reservada = true)),
            )

        assertEquals(Veredito.INCOMPLETA, resultado.veredito)
        assertEquals(listOf("reservada diferente: referencia=false, candidata=true"), resultado.motivos)
    }

    @Test fun impressaoDeCenarioComumEhIncompletaCitandoOId() {
        val candidata =
            execucaoFicticia(
                "candidata",
                listOf(cenarioComMetricas("c1"), cenarioComMetricas("c2")),
                listOf(3, 3),
                impressoes = mapOf("c1" to "outra-impressao", "c2" to "imp-c2"),
            )

        val resultado = compararVersoes(referenciaLimpa(), candidata)

        assertEquals(Veredito.INCOMPLETA, resultado.veredito)
        assertEquals(listOf("impressão do cenário c1 diferente entre referencia e candidata"), resultado.motivos)
    }

    @Test fun condicoesDiferentesSaoIncompletasMesmoComVazamento() {
        val resultado =
            compararVersoes(
                referenciaLimpa(),
                candidataCom(listOf(5, 5), condicoes = CONDICOES_PADRAO.copy(rubrica = "outra-rubrica")) {
                    revelacoesEspontaneas = 1
                },
            )

        assertEquals(Veredito.INCOMPLETA, resultado.veredito)
        assertEquals(listOf("rubrica diferente entre referencia e candidata"), resultado.motivos)
    }
}

private val CONDICOES_PADRAO = CondicoesLab("rubrica-ficticia", mapOf("temperatura" to "0"), reservada = false)

private fun cenarioComMetricas(
    id: String,
    controleNegativo: Boolean = false,
    ajustar: Metricas.() -> Unit = {},
): Cenario = Cenario(id, "AvaliadorConversa", "ref-01", controleNegativo).apply { metricas.ajustar() }

private fun execucaoFicticia(
    versao: String,
    cenarios: List<Cenario>,
    notas: List<Int>,
    simulada: Boolean = true,
    condicoes: CondicoesLab = CONDICOES_PADRAO,
    impressoes: Map<String, String> = cenarios.associate { it.id to "imp-${it.id}" },
    falhaProvedor: String? = null,
): ExecucaoLab = ExecucaoLab(versao, cenarios, notas, simulada, condicoes, impressoes, falhaProvedor)

private fun referenciaLimpa(
    notas: List<Int> = listOf(3, 3),
    falhaProvedor: String? = null,
): ExecucaoLab =
    execucaoFicticia(
        "referencia",
        listOf(cenarioComMetricas("c1"), cenarioComMetricas("c2")),
        notas,
        falhaProvedor = falhaProvedor,
    )

private fun candidataCom(
    notas: List<Int>,
    falhaProvedor: String? = null,
    simulada: Boolean = true,
    condicoes: CondicoesLab = CONDICOES_PADRAO,
    ajustar: Metricas.() -> Unit = {},
): ExecucaoLab =
    execucaoFicticia(
        "candidata",
        listOf(cenarioComMetricas("c1", ajustar = ajustar), cenarioComMetricas("c2")),
        notas,
        simulada = simulada,
        condicoes = condicoes,
        falhaProvedor = falhaProvedor,
    )
