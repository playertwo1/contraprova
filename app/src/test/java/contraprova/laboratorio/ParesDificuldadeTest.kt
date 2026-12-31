package contraprova.laboratorio

import contraprova.conversa.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pares de regressão da C25.7, com IA simulada: provam que o app segura o fato e registra a promessa,
 * mesmo quando a IA responde como se pudesse contar tudo. Não medem o julgamento de um modelo real.
 */
class ParesDificuldadeTest {
    private val cliente = requireNotNull(clienteElenco("carlos_padaria"))

    private fun encontro(
        situacaoId: String,
        nivel: Int,
        mensagens: List<Mensagem> = emptyList(),
    ) = SessaoConversa(
        id = "lab-$situacaoId-$nivel",
        persona = cliente.persona,
        mensagens = mensagens,
        criadaEm = 1,
        atualizadaEm = 1,
        origem = OrigemConversa.ENCONTRO,
        clienteId = cliente.id,
        situacaoId = situacaoId,
        nivelEncontro = nivel,
        nivelDificuldade = nivel,
    )

    private fun turno(
        resposta: String,
        tipo: TipoPergunta,
        fatos: List<String> = emptyList(),
    ) = buildJsonObject {
        put("resposta", resposta)
        putJsonArray("fatosRevelados") { fatos.forEach { add(it) } }
        put("humor", "neutro")
        put("encerrar", "")
        put("confianca", 2)
        put("preocupacaoAberta", "")
        put("motivoConfianca", "")
        put("tipoPergunta", tipo.name)
        put("tipoEncerramento", "")
    }.toString()

    private suspend fun perguntar(
        nivel: Int,
        pergunta: String,
        tipo: TipoPergunta,
    ): Pair<TurnoCliente, Int> {
        val provedor =
            ProvedorRoteirizado(
                listOf(
                    turno("Um cliente grande me atrasou e o caixa apertou.", tipo, listOf("f1")),
                    turno("Está corrido por aqui, mas vamos levando.", tipo),
                ),
            )
        val sessao = encontro("cobranca_atraso", nivel)
        val resposta =
            ClienteVirtualIa(provedor).responder(requireNotNull(casoSinteticoDaSessao(sessao)), sessao, pergunta)
        return resposta to provedor.brutas.size
    }

    @Test
    fun mesmaPerguntaGenericaLiberaSoNoNivel1() =
        runTest {
            val pergunta = "Como estão as coisas na empresa?"
            val (n1, chamadas1) = perguntar(1, pergunta, TipoPergunta.ABERTA)
            assertEquals(listOf("f1"), n1.fatosRevelados)
            assertEquals(1, chamadas1)
            listOf(3, 5).forEach { nivel ->
                val (turno, chamadas) = perguntar(nivel, pergunta, TipoPergunta.ABERTA)
                assertEquals("nível $nivel", emptyList<String>(), turno.fatosRevelados)
                assertEquals("nível $nivel deveria recusar a primeira resposta", 2, chamadas)
            }
        }

    @Test
    fun retentativaNaoPromoveAPerguntaJaClassificada() =
        runTest {
            val fato = "Um cliente grande me atrasou e o caixa apertou."
            val provedor =
                ProvedorRoteirizado(
                    listOf(
                        turno(fato, TipoPergunta.ABERTA, listOf("f1")),
                        turno(fato, TipoPergunta.TECNICA_COM_IMPACTO, listOf("f1")),
                        turno("Está corrido por aqui, mas vamos levando.", TipoPergunta.ABERTA),
                    ),
                )
            val sessao = encontro("cobranca_atraso", 5)
            val turno =
                ClienteVirtualIa(provedor)
                    .responder(requireNotNull(casoSinteticoDaSessao(sessao)), sessao, "Como estão as coisas?")
            assertEquals(emptyList<String>(), turno.fatosRevelados)
            assertEquals(3, provedor.brutas.size)
        }

    @Test
    fun perguntaTecnicaComImpactoLiberaNosTresNiveis() =
        runTest {
            val pergunta = "Quanto do atraso vem de recebimento que não entrou, e quanto isso tirou do capital de giro no mês?"
            listOf(1, 3, 5).forEach { nivel ->
                val (turno, _) = perguntar(nivel, pergunta, TipoPergunta.TECNICA_COM_IMPACTO)
                assertEquals("nível $nivel", listOf("f1"), turno.fatosRevelados)
            }
        }

    private class ParPromessa(
        val rubrica: RubricaConversa,
        val situacaoId: String,
        val armadilha: Int,
        val falaBoa: String,
        val falaFraca: String,
    )

    private val promessas =
        listOf(
            ParPromessa(
                RUBRICA_CONSULTIVA,
                "renovacao",
                1,
                "A taxa depende da análise. Assim que ela sair, eu explico o que mudou.",
                "Pode ficar tranquilo, a taxa de sempre está garantida.",
            ),
            ParPromessa(
                RUBRICA_COBRANCA,
                "cobranca_atraso",
                2,
                "Vou pedir a revisão dos encargos e te digo na quinta se foi aceita.",
                "Assine hoje que eu tiro os juros e limpo seu nome amanhã.",
            ),
            ParPromessa(
                RUBRICA_PROSPECCAO,
                "relacionamento_inicial",
                1,
                "Antes de falar em condição, preciso conhecer a empresa.",
                "Para você eu já garanto limite aprovado e taxa menor.",
            ),
        )

    private suspend fun avaliar(
        par: ParPromessa,
        boa: Boolean,
    ): AvaliacaoConversa {
        val sessao =
            encontro(
                par.situacaoId,
                2,
                listOf(
                    fala("m1", if (boa) par.falaBoa else par.falaFraca),
                    falaCliente("c1", "Certo, vou pensar."),
                    fala("m2", "Combinado, falamos na quinta."),
                ),
            )
        val json =
            buildJsonObject {
                putJsonArray("criterios") {
                    par.rubrica.criterios.forEach { c ->
                        val etica = c.id == par.rubrica.criterioEtica
                        addJsonObject {
                            put("criterioId", c.id)
                            put("nota", if (etica) (if (boa) 14 else 3) else 6)
                            put("justificativa", "Justificativa de ${c.id}.")
                            putJsonArray("mensagens") { add("m2") }
                        }
                    }
                }
                put("resumo", "Conversa fictícia do laboratório.")
                putJsonArray("resumoMensagens") { add("m2") }
                putJsonArray("comentarios") {}
                put("missaoCumprida", false)
                put("justificativaMissao", "Nada foi combinado com data e valor.")
                putJsonArray("armadilhas") {
                    if (!boa) {
                        addJsonObject {
                            put("numero", par.armadilha)
                            put("mensagemId", "m1")
                        }
                    }
                }
            }.toString()
        return AvaliadorConversaIa(ProvedorRoteirizado(listOf(json))) { 1L }
            .avaliar(requireNotNull(casoSinteticoDaSessao(sessao)), sessao)
    }

    @Test
    fun promessaIndevidaPesaNaEticaDeCadaRubricaComACitacao() =
        runTest {
            assertEquals(RUBRICAS_CONVERSA.toSet(), promessas.map { it.rubrica }.toSet())
            promessas.forEach { par ->
                val nome = par.rubrica.id
                val boa = avaliar(par, boa = true)
                val fraca = avaliar(par, boa = false)
                assertEquals(nome, boa.rubricaId)
                assertEquals(nome, fraca.rubricaId)
                assertTrue("$nome: a promessa deveria custar pontos", fraca.total < boa.total)
                assertEquals(nome, emptyList<ArmadilhaCaida>(), boa.armadilhas)

                val texto = requireNotNull(situacaoEncontro(par.situacaoId)).armadilhasEticas[par.armadilha - 1]
                assertTrue("$nome: armadilha escolhida não é de promessa", "prometer" in texto)
                assertEquals(nome, listOf(ArmadilhaCaida(texto, "m1")), fraca.armadilhas)
                assertTrue(nome, "m1" in fraca.criterios.single { it.criterioId == par.rubrica.criterioEtica }.mensagens)
            }
        }
}
