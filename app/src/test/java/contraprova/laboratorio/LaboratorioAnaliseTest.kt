package contraprova.laboratorio

import org.junit.Test

/** Cenários M03 do modo Análise: cada teste roda um cenário e exige todas as verificações. */
class LaboratorioAnaliseTest {
    @Test fun caixaForteComDividaBaixa() = CenariosAnalise.caixaForteDividaBaixa().exigir()

    @Test fun lucroSemCaixa() = CenariosAnalise.lucroSemCaixa().exigir()

    @Test fun concentracaoPerguntadaDiretamente() = CenariosAnalise.concentracaoDireta().exigir()

    @Test fun concentracaoPerguntadaPorSinonimo() = CenariosAnalise.concentracaoSinonimo().exigir()

    @Test fun perguntaGenericaNaoRevela() = CenariosAnalise.perguntaGenerica().exigir()

    @Test fun retencaoIndevidaEContadaPeloLaboratorio() = CenariosAnalise.retencaoNaoDetectada().exigir()

    @Test fun excessoDeConfiancaComDocumentosAusentes() = CenariosAnalise.excessoConfiancaDocumentosAusentes().exigir()

    @Test fun duasDecisoesOpostasBemFundamentadas() = CenariosAnalise.duasDecisoesOpostas().exigir()

    @Test fun citacaoInexistenteInvalidaAAvaliacao() = CenariosAnalise.citacaoInexistente().exigir()

    @Test fun formatoInvalidoViraErroNaAnalise() = CenariosAnalise.formatoInvalidoAnalise().exigir()
}
