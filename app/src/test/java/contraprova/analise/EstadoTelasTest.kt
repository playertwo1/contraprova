package contraprova.analise

import org.junit.Assert.assertEquals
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

    private val sessaoBase =
        SessaoAnalise(
            id = "sessao-teste",
            casoId = "caso-teste",
            etapa = Etapa.CONTRAPROVA,
            decisao = decisaoValida,
            criadaEm = 1L,
            atualizadaEm = 10L,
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

    @Test fun temRascunhoContraprovaDetectaAlteracoesEmCadaCampo() {
        assertFalse(
            temRascunhoContraprova(
                sessao = sessaoBase,
                escolha = null,
                argumento = "",
                naoTinhaPensado = false,
                decisaoRevisada = decisaoValida,
                rascunhoCondicao = "",
            ),
        )
        assertTrue(
            temRascunhoContraprova(
                sessao = sessaoBase,
                escolha = Escolha.SUSTENTO,
                argumento = "",
                naoTinhaPensado = false,
                decisaoRevisada = decisaoValida,
                rascunhoCondicao = "",
            ),
        )
        assertTrue(
            temRascunhoContraprova(
                sessao = sessaoBase,
                escolha = null,
                argumento = "Rascunho de defesa",
                naoTinhaPensado = false,
                decisaoRevisada = decisaoValida,
                rascunhoCondicao = "",
            ),
        )
        assertTrue(
            temRascunhoContraprova(
                sessao = sessaoBase,
                escolha = null,
                argumento = "",
                naoTinhaPensado = true,
                decisaoRevisada = decisaoValida,
                rascunhoCondicao = "",
            ),
        )
        assertTrue(
            temRascunhoContraprova(
                sessao = sessaoBase,
                escolha = null,
                argumento = "",
                naoTinhaPensado = false,
                decisaoRevisada = decisaoValida.copy(opcao = OpcaoDecisao.NEGAR),
                rascunhoCondicao = "",
            ),
        )
        assertTrue(
            temRascunhoContraprova(
                sessao = sessaoBase,
                escolha = null,
                argumento = "",
                naoTinhaPensado = false,
                decisaoRevisada = decisaoValida.copy(justificativa = "Justificativa revisada"),
                rascunhoCondicao = "",
            ),
        )
        assertTrue(
            temRascunhoContraprova(
                sessao = sessaoBase,
                escolha = null,
                argumento = "",
                naoTinhaPensado = false,
                decisaoRevisada = decisaoValida.copy(condicoes = listOf("Nova garantia")),
                rascunhoCondicao = "",
            ),
        )
        assertTrue(
            temRascunhoContraprova(
                sessao = sessaoBase,
                escolha = null,
                argumento = "",
                naoTinhaPensado = false,
                decisaoRevisada = decisaoValida.copy(confianca = 80),
                rascunhoCondicao = "",
            ),
        )
        assertTrue(
            temRascunhoContraprova(
                sessao = sessaoBase,
                escolha = null,
                argumento = "",
                naoTinhaPensado = false,
                decisaoRevisada = decisaoValida,
                rascunhoCondicao = "Trava de recebíveis",
            ),
        )
        assertFalse(
            temRascunhoContraprova(
                sessao = sessaoBase,
                escolha = null,
                argumento = "",
                naoTinhaPensado = false,
                decisaoRevisada = decisaoValida,
                rascunhoCondicao = "   ",
            ),
        )
    }

    @Test fun temRascunhoContraprovaComparaComRespostaSalvaAnterior() {
        val decisaoRevisada = decisaoValida.copy(opcao = OpcaoDecisao.NEGAR, confianca = 40)
        val sessaoComResposta =
            sessaoBase.copy(
                resposta =
                    RespostaContraprova(
                        escolha = Escolha.REVISO,
                        argumento = "Argumento salvo anteriormente com trinta caracteres.",
                        novaDecisao = decisaoRevisada,
                        naoTinhaPensado = true,
                        respondidaEm = 20L,
                    ),
            )
        assertFalse(
            temRascunhoContraprova(
                sessao = sessaoComResposta,
                escolha = Escolha.REVISO,
                argumento = "Argumento salvo anteriormente com trinta caracteres.",
                naoTinhaPensado = true,
                decisaoRevisada = decisaoRevisada,
                rascunhoCondicao = "",
            ),
        )
        assertTrue(
            temRascunhoContraprova(
                sessao = sessaoComResposta,
                escolha = Escolha.REVISO,
                argumento = "Argumento editado depois de salvo.",
                naoTinhaPensado = true,
                decisaoRevisada = decisaoRevisada,
                rascunhoCondicao = "",
            ),
        )
    }

    @Test fun statusSalvamentoContraprovaPriorizaSalvamentoErrosERascunho() {
        assertEquals(
            "Salvando…",
            statusSalvamentoContraprova(
                salvando = true,
                erroRecuperacao = "falha",
                erro = "falha",
                temRascunho = true,
            ),
        )
        assertEquals(
            "Falha ao recuperar",
            statusSalvamentoContraprova(
                salvando = false,
                erroRecuperacao = "falha",
                erro = "falha",
                temRascunho = true,
            ),
        )
        assertEquals(
            "Falha ao salvar",
            statusSalvamentoContraprova(
                salvando = false,
                erroRecuperacao = null,
                erro = "falha",
                temRascunho = true,
            ),
        )
        assertEquals(
            "Rascunho não enviado",
            statusSalvamentoContraprova(
                salvando = false,
                erroRecuperacao = null,
                erro = null,
                temRascunho = true,
            ),
        )
        assertEquals(
            "Salvo",
            statusSalvamentoContraprova(
                salvando = false,
                erroRecuperacao = null,
                erro = null,
                temRascunho = false,
            ),
        )
    }

    @Test fun statusSalvamentoAnaliseIndicaPerguntaNaoEnviadaNaInvestigacao() {
        assertEquals(
            "Pergunta ainda não enviada",
            statusSalvamentoAnalise(
                etapa = Etapa.INVESTIGACAO,
                salvando = false,
                erroRecuperacao = null,
                erro = null,
                temPerguntaRascunho = true,
                temNotaRascunho = false,
                temCondicaoRascunho = false,
            ),
        )
        assertEquals(
            "Salvo",
            statusSalvamentoAnalise(
                etapa = Etapa.INVESTIGACAO,
                salvando = false,
                erroRecuperacao = null,
                erro = null,
                temPerguntaRascunho = false,
                temNotaRascunho = true,
                temCondicaoRascunho = false,
            ),
        )
        assertEquals(
            "Anotação ainda não salva",
            statusSalvamentoAnalise(
                etapa = Etapa.HIPOTESES,
                salvando = false,
                erroRecuperacao = null,
                erro = null,
                temPerguntaRascunho = true,
                temNotaRascunho = true,
                temCondicaoRascunho = false,
            ),
        )
        assertEquals(
            "Condição ainda não salva",
            statusSalvamentoAnalise(
                etapa = Etapa.DECISAO,
                salvando = false,
                erroRecuperacao = null,
                erro = null,
                temPerguntaRascunho = false,
                temNotaRascunho = false,
                temCondicaoRascunho = true,
            ),
        )
        assertEquals(
            "Salvando…",
            statusSalvamentoAnalise(
                etapa = Etapa.INVESTIGACAO,
                salvando = true,
                erroRecuperacao = null,
                erro = null,
                temPerguntaRascunho = true,
                temNotaRascunho = false,
                temCondicaoRascunho = false,
            ),
        )
    }

    @Test fun viradaContraprovaTocaUmaVezPorContraprovaNovaERespeitaAnimacoesEResponta() {
        assertTrue(
            deveTocarViradaContraprova(
                geradaEm = 100L,
                ultimaViradaExibidaEm = null,
                emResposta = false,
                animacoesLigadas = true,
                jaRespondida = false,
            ),
        )
        // Não repete ao girar o aparelho ou voltar da resposta para a mesma contraprova.
        assertFalse(
            deveTocarViradaContraprova(
                geradaEm = 100L,
                ultimaViradaExibidaEm = 100L,
                emResposta = false,
                animacoesLigadas = true,
                jaRespondida = false,
            ),
        )
        // Toca de novo se uma nova contraprova for gerada com outro timestamp.
        assertTrue(
            deveTocarViradaContraprova(
                geradaEm = 200L,
                ultimaViradaExibidaEm = 100L,
                emResposta = false,
                animacoesLigadas = true,
                jaRespondida = false,
            ),
        )
        // Não toca na tela de resposta, em contraprova já respondida, sem animações ou sem contraprova.
        assertFalse(deveTocarViradaContraprova(100L, null, emResposta = true, animacoesLigadas = true))
        assertFalse(deveTocarViradaContraprova(100L, null, emResposta = false, animacoesLigadas = false))
        assertFalse(deveTocarViradaContraprova(100L, null, emResposta = false, animacoesLigadas = true, jaRespondida = true))
        assertFalse(deveTocarViradaContraprova(null, null, emResposta = false, animacoesLigadas = true))
    }
}
