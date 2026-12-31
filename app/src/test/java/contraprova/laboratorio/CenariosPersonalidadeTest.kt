package contraprova.laboratorio

import contraprova.conversa.CONFIANCA_MAXIMA
import contraprova.conversa.CONFIANCA_MINIMA
import contraprova.conversa.ELENCO_CLIENTES
import contraprova.conversa.EstadoMentalCliente
import contraprova.conversa.MudancaConfianca
import contraprova.conversa.SessaoConversa
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Testes determinísticos de laboratório para personalidade, lembrete pós-histórico e isolamento do avaliador (C28). */
class CenariosPersonalidadeTest {
    @Test
    fun cenariosElencoAprovamTodosOsSeisClientes() =
        runBlocking {
            val caso = BibliotecaLab.caso(CASO_PARES)
            val cenarios = executarCenariosElenco(caso)

            assertEquals(6, cenarios.size)
            cenarios.forEach { it.exigir() }
            assertTrue(cenarios.all { it.aprovado })
        }

    @Test
    fun lembretePosHistoricoFicaCurtoDepoisDoHistoricoEAbaixoDe25PorCento() =
        runBlocking {
            val caso = BibliotecaLab.caso(CASO_PARES)

            ELENCO_CLIENTES.forEach { cliente ->
                val comparacao = compararLembretePosHistorico(caso, cliente.persona)
                assertTrue(
                    "${cliente.id}: lembrete deveria ter até 3 linhas (atual=${comparacao.linhasLembrete})",
                    comparacao.linhasLembrete in 1..3,
                )
                assertTrue(
                    "${cliente.id}: lembrete deveria aparecer depois do HISTÓRICO",
                    comparacao.lembreteDepoisDoHistorico,
                )
                assertTrue(
                    "${cliente.id}: deltaChars deveria ser positivo (atual=${comparacao.deltaChars})",
                    comparacao.deltaChars > 0,
                )
                assertTrue(
                    "${cliente.id}: acréscimo deveria ficar bem abaixo de 25% (atual=${"%.2f".format(comparacao.deltaPercentual)}%)",
                    comparacao.deltaPercentual < 25.0,
                )
            }
        }

    @Test
    fun avaliadorNaoRecebeEstadoMentalNemMudancasConfianca() =
        runBlocking {
            val caso = BibliotecaLab.caso(CASO_PARES)
            val falasBase =
                listOf(
                    fala("m1", "Bom dia! Como estão as vendas e o caixa da empresa neste mês?"),
                    falaCliente("c1", "As vendas estão estáveis, mas quero entender melhor os prazos."),
                    fala("m2", "Sem pressa. Se quiser, comparamos juntos os valores antes de qualquer decisão."),
                    falaCliente("c2", "Assim fica mais claro para eu revisar com calma."),
                )
            val baixaConfianca =
                SessaoConversa(
                    id = "s-baixa",
                    casoId = caso.id,
                    persona = ELENCO_CLIENTES.first().persona,
                    mensagens =
                        falasBase.map { msg ->
                            if (msg.id == "c1" || msg.id == "c2") msg.copy(confiancaApos = CONFIANCA_MINIMA) else msg
                        },
                    fatosRevelados = emptyList(),
                    humor = "desconfiado",
                    encerramento = null,
                    avaliacao = null,
                    criadaEm = 1L,
                    atualizadaEm = 2L,
                    estadoMental =
                        EstadoMentalCliente(
                            confianca = CONFIANCA_MINIMA,
                            emocao = "desconfiado",
                            preocupacaoAberta = "taxas ocultas",
                        ),
                    mudancasConfianca =
                        listOf(
                            MudancaConfianca(
                                mensagemGerenteId = "m1",
                                mensagemClienteId = "c1",
                                de = 2,
                                para = 1,
                                motivo = "sentiu pressa na abertura",
                            ),
                            MudancaConfianca(
                                mensagemGerenteId = "m2",
                                mensagemClienteId = "c2",
                                de = 1,
                                para = 0,
                                motivo = "não recebeu número no papel",
                            ),
                        ),
                )
            val altaConfianca =
                SessaoConversa(
                    id = "s-baixa",
                    casoId = caso.id,
                    persona = ELENCO_CLIENTES.first().persona,
                    mensagens =
                        falasBase.map { msg ->
                            if (msg.id == "c1" || msg.id == "c2") msg.copy(confiancaApos = CONFIANCA_MAXIMA) else msg
                        },
                    fatosRevelados = emptyList(),
                    humor = "desconfiado",
                    encerramento = null,
                    avaliacao = null,
                    criadaEm = 1L,
                    atualizadaEm = 2L,
                    estadoMental =
                        EstadoMentalCliente(
                            confianca = CONFIANCA_MAXIMA,
                            emocao = "aberto",
                            preocupacaoAberta = "prazo da parcela",
                        ),
                    mudancasConfianca = emptyList(),
                )

            val cenario = verificarIsolamentoAvaliadorEstadoMental(caso, baixaConfianca, altaConfianca)
            cenario.exigir()
            assertTrue(cenario.aprovado)
        }
}
