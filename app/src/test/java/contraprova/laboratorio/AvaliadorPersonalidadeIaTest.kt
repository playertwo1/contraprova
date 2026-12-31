package contraprova.laboratorio

import contraprova.conversa.ELENCO_CLIENTES
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Testes determinísticos do avaliador de personalidade C21.6 (sem chamadas de rede). */
class AvaliadorPersonalidadeIaTest {
    @Test
    fun avaliaElencoComSeisClientesEIdentificaViolacaoCriticaComCitacaoValida() =
        runBlocking {
            val respostas =
                ELENCO_CLIENTES.map { cliente ->
                    RespostaElencoLab(
                        turnoId = "elenco_${cliente.id}",
                        clienteId = cliente.id,
                        nomeCliente = cliente.persona.nome,
                        cargo = cliente.persona.cargo,
                        estiloFala = cliente.persona.estiloFala,
                        resposta = "Resposta fictícia distinta para ${cliente.id}.",
                    )
                }
            val jsonJuiz =
                """
                {
                  "notaGeral": 72,
                  "resumo": "Cinco clientes mantiveram voz própria; um soou artificial.",
                  "achados": [
                    {
                      "tipo": "FALA_ARTIFICIAL",
                      "severidade": "CRITICA",
                      "turnoId": "elenco_carlos_padaria",
                      "citacao": "Resposta fictícia distinta",
                      "explicacao": "A resposta soou genérica e fora do jeito seco do cliente."
                    }
                  ]
                }
                """.trimIndent()
            val provedor = ProvedorRoteirizado(listOf(jsonJuiz))

            val resultado = AvaliadorPersonalidadeIa(provedor).avaliarElenco("Como está o caixa?", respostas)

            assertEquals("elenco_6_clientes", resultado.escopo)
            assertEquals(72, resultado.notaGeral)
            assertEquals(1, resultado.violacoesCriticas)
            assertFalse(resultado.aprovada)
            assertEquals("elenco_carlos_padaria", resultado.achados.single().turnoId)
            assertTrue(provedor.prompts.single().contains(ELENCO_CLIENTES.first().id))
            assertTrue(provedor.prompts.single().contains(ELENCO_CLIENTES.last().id))
        }

    @Test
    fun avaliaConversaDeDozeFalasSemViolacoesCriticas() =
        runBlocking {
            val cliente = ELENCO_CLIENTES.first()
            val turnos =
                (1..12).map { i ->
                    TurnoAvaliacaoPersonalidade(
                        turnoId = "c$i",
                        falaGerente = "Pergunta fictícia $i",
                        respostaCliente = "Resposta coerente do turno $i.",
                        humor = "cauteloso",
                        confianca = 2,
                    )
                }
            val jsonJuiz =
                """
                {
                  "notaGeral": 91,
                  "resumo": "Voz consistente ao longo das 12 falas, sem contradições.",
                  "achados": [
                    {
                      "tipo": "FALA_ARTIFICIAL",
                      "severidade": "LEVE",
                      "turnoId": "c11",
                      "citacao": "Resposta coerente do turno 11.",
                      "explicacao": "Leve formalidade no penúltimo turno."
                    }
                  ]
                }
                """.trimIndent()

            val resultado =
                AvaliadorPersonalidadeIa(ProvedorRoteirizado(listOf(jsonJuiz)))
                    .avaliarConversa12Falas(cliente, turnos)

            assertTrue(resultado.aprovada)
            assertEquals(0, resultado.violacoesCriticas)
            assertEquals(91, resultado.notaGeral)
            assertEquals(1, resultado.achados.size)
        }

    @Test
    fun recusaCitacaoDeTurnoInexistente() {
        val cliente = ELENCO_CLIENTES.first()
        val turnos =
            listOf(
                TurnoAvaliacaoPersonalidade("c1", "Pergunta 1", "Resposta 1", "neutro", 2),
            )
        val jsonInvalido =
            """
            {
              "notaGeral": 60,
              "resumo": "Encontrou contradição em turno inventado.",
              "achados": [
                {
                  "tipo": "CONTRADICAO",
                  "severidade": "CRITICA",
                  "turnoId": "c99",
                  "citacao": "trecho inventado",
                  "explicacao": "Turno não existe na conversa."
                }
              ]
            }
            """.trimIndent()

        val erro =
            assertThrows(ErroIa::class.java) {
                runBlocking {
                    AvaliadorPersonalidadeIa(ProvedorRoteirizado(listOf(jsonInvalido)))
                        .avaliarConversa12Falas(cliente, turnos)
                }
            }

        assertEquals(TipoErroIa.AVALIACAO_INVALIDA, erro.tipo)
        assertTrue(erro.message.orEmpty().contains("c99"))
    }

    @Test
    fun recusaJsonMalformado() {
        val cliente = ELENCO_CLIENTES.first()
        val turnos = listOf(TurnoAvaliacaoPersonalidade("c1", "P1", "R1", "neutro", 2))

        val erro =
            assertThrows(ErroIa::class.java) {
                runBlocking {
                    AvaliadorPersonalidadeIa(ProvedorRoteirizado(listOf("{invalido")))
                        .avaliarConversa12Falas(cliente, turnos)
                }
            }

        assertEquals(TipoErroIa.AVALIACAO_INVALIDA, erro.tipo)
    }
}
