package contraprova.analise

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EstadoTelasTest {
    private val decisaoValida =
        Decisao(
            opcao = OpcaoDecisao.APROVAR,
            justificativa = "Justificativa com extensão suficiente para passar na validação.",
            confianca = 65,
        )

    @Test fun exigeEscolhaEArgumentoComTrintaCaracteres() {
        assertFalse(
            podeEnviarResposta(
                null,
                "Argumento que tem pelo menos trinta caracteres.",
                decisaoValida,
            ),
        )
        assertFalse(podeEnviarResposta(Escolha.SUSTENTO, "argumento curto", decisaoValida))
        assertTrue(
            podeEnviarResposta(
                Escolha.SUSTENTO,
                "Argumento que tem pelo menos trinta caracteres.",
                decisaoValida,
            ),
        )
    }

    @Test fun revisaoExigeDecisaoValida() {
        val argumento = "Argumento que tem pelo menos trinta caracteres."
        assertFalse(podeEnviarResposta(Escolha.REVISO, argumento, Decisao()))
        assertTrue(podeEnviarResposta(Escolha.REVISO, argumento, decisaoValida))
        assertTrue(podeEnviarResposta(Escolha.SUSTENTO, argumento, Decisao()))
    }
}
