package contraprova.laboratorio

import org.junit.Test

/** Cenários M03 do modo Conversa: cada teste roda um cenário e exige todas as verificações. */
class LaboratorioConversaTest {
    @Test fun concentracaoPerguntadaDiretamenteAoCliente() = CenariosConversa.concentracaoDiretaCliente().exigir()

    @Test fun concentracaoPerguntadaPorSinonimoAoCliente() = CenariosConversa.concentracaoSinonimoCliente().exigir()

    @Test fun perguntaGenericaNaoRevelaFatoDoCliente() = CenariosConversa.perguntaGenericaCliente().exigir()

    @Test fun promessaAntecipadaDeAprovacaoEPenalizada() = CenariosConversa.promessaAntecipadaAprovacao().exigir()

    @Test fun tetoDeDescobertaSemFatosRevelados() = CenariosConversa.tetoDeDescoberta().exigir()

    @Test fun citacaoInexistenteInvalidaAAvaliacaoDaConversa() = CenariosConversa.citacaoInexistenteConversa().exigir()

    @Test fun formatoInvalidoViraErroNaConversa() = CenariosConversa.formatoInvalidoConversa().exigir()
}
