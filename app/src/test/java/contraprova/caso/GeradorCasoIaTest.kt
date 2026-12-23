package contraprova.caso

import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.validarSchemaEstritoCompartilhado
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class GeradorCasoIaTest {
    private val valido = """{"empresa":{"nomeFantasia":"Sítio Ipê","razaoSocial":"Sítio Ipê Ltda.","setor":"agro","cidadeUf":"Santa Aurora, MG","fundadaEm":2012,"funcionarios":8,"historia":"Empresa fictícia familiar."},"nivel":"INICIANTE","pedido":{"linha":"capital de giro","valor":120000,"prazoMeses":24,"finalidade":"estoque","carenciaMeses":2},"dre":{"periodo":"ano encerrado em 2025","receitaBruta":1000000,"deducoes":100000,"receitaLiquida":900000,"cmv":400000,"despesasOperacionais":300000,"ebitda":200000,"depreciacao":20000,"resultadoFinanceiro":-30000,"lucroLiquido":150000},"balanco":{"dataBase":"31/12/2025","ativoCirculante":300000,"ativoNaoCirculante":500000,"ativoTotal":800000,"passivoCirculante":200000,"passivoNaoCirculante":250000,"patrimonioLiquido":350000,"passivoTotalMaisPl":800000,"prazoMedioRecebimentoDias":25,"prazoMedioPagamentoDias":30,"prazoMedioEstoqueDias":40},"fluxo":{"periodo":"ano encerrado em 2025","geracaoOperacional":180000,"servicoDividaAtual":24000,"servicoDividaComPedido":96000},"dividas":[{"credor":"Cooperativa fictícia","saldo":50000,"parcelaMensal":2000,"vencimentoFinal":"2027-12"}],"garantias":[{"tipo":"equipamento","descricao":"Trator fictício","valorAvaliado":90000}],"documentosFaltantes":["extrato bancário recente"],"fatosOcultos":[{"id":"f1","descricao":"Há concentração de vendas em um comprador.","gatilho":"Perguntar sobre concentração de clientes.","impacto":"Risco de receita."},{"id":"f2","descricao":"Uma máquina precisa de manutenção.","gatilho":"Perguntar sobre paradas e manutenção.","impacto":"Possível custo extraordinário."}]}"""

    private class Falso(
        vararg respostas: String,
    ) : ProvedorIa {
        private val fila = ArrayDeque(respostas.toList())
        val prompts = mutableListOf<String>()

        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ): String {
            assertEquals(Papel.GERADOR, papel)
            validarSchemaEstritoCompartilhado(Json.parseToJsonElement(schema))
            prompts += prompt
            return fila.removeFirst()
        }
    }

    @Test fun casoValidoNaPrimeiraTentativaEControladoPeloApp() =
        runBlocking {
            val gerador =
                GeradorCasoIa(Falso(resposta(sementeSaudavel())), Random(sementeSaudavel())) { 1234L }
            val caso = gerador.gerar(Nivel.INICIANTE)
            assertTrue(caso.id.isNotBlank())
            assertEquals(1234L, caso.criadoEm)
            assertEquals(sortearPerfil(Random(sementeSaudavel())).setor, caso.empresa.setor)
            assertEquals(sortearPerfil(Random(sementeSaudavel())).incomum, caso.incomum)
        }

    @Test fun casoInvalidoGeraNovamenteComFalhasNoPrompt() =
        runBlocking {
            val semente = sementeSaudavel()
            val falso =
                Falso(
                    resposta(
                        semente,
                        "INTERMEDIARIO",
                        valido.replace("\"ebitda\":200000", "\"ebitda\":1"),
                    ),
                    resposta(semente, "INTERMEDIARIO"),
                )
            val caso = GeradorCasoIa(falso, Random(semente)).gerar(Nivel.INTERMEDIARIO)
            assertEquals(2, falso.prompts.size)
            assertTrue(falso.prompts[1].contains("ebitda"))
            assertTrue(validarCaso(caso).isEmpty())
        }

    @Test fun tresRespostasInvalidasLancamErroIa() =
        runBlocking {
            val falso = Falso("{}", "{}", "{}")
            try {
                GeradorCasoIa(falso).gerar(Nivel.AVANCADO)
                fail("esperava ErroIa")
            } catch (
                e: ErroIa,
            ) {
                assertEquals("Não foi possível gerar um caso consistente. Tente de novo.", e.message)
                assertEquals(contraprova.ia.TipoErroIa.CASO_INVALIDO, e.tipo)
            }
            assertEquals(3, falso.prompts.size)
        }

    @Test fun erroDoProvedorNaoRegera() =
        runBlocking {
            var chamadas = 0
            val provedor =
                object : ProvedorIa {
                    override suspend fun gerarJson(
                        papel: Papel,
                        prompt: String,
                        schema: String,
                        timeoutSegundos: Long,
                    ): String {
                        chamadas++
                        throw ErroIa("falha de rede")
                    }
                }
            try {
                GeradorCasoIa(provedor).gerar(Nivel.INICIANTE)
                fail("esperava erro do provedor")
            } catch (
                e: ErroIa,
            ) {
                assertEquals("falha de rede", e.message)
            }
            assertEquals(1, chamadas)
        }

    @Test fun sorteioMantemProporcaoIncomumEntreVinteESeteETrintaETresPorCento() {
        val random = Random(9081)
        val incomuns = (0 until 10_000).count { sortearPerfil(random).incomum }
        assertTrue("incomuns=$incomuns", incomuns in 2700..3300)
    }

    @Test fun situacaoCreditoRespeitaPesosQuarentaQuarentaVinte() {
        val random = Random(119)
        val contagens =
            (0 until 10_000)
                .map {
                    sortearSituacaoCredito(random)
                }.groupingBy { it }
                .eachCount()
        assertTrue("$contagens", contagens.getValue(SituacaoCredito.SAUDAVEL) in 3700..4300)
        assertTrue("$contagens", contagens.getValue(SituacaoCredito.LIMITROFE) in 3700..4300)
        assertTrue("$contagens", contagens.getValue(SituacaoCredito.FRAGIL) in 1700..2300)
    }

    @Test fun coberturaForaDaFaixaRegeraComFeedbackEDentroAceita() =
        runBlocking {
            // Encontrar uma semente que sorteie situação saudável, para usar cobertura 1,875 como válida.
            val semente = sementeSaudavel()
            val situacaoRandom = Random(semente)
            sortearPerfil(situacaoRandom)
            assertEquals(SituacaoCredito.SAUDAVEL, sortearSituacaoCredito(situacaoRandom))
            val fora = valido.replace("\"geracaoOperacional\":180000", "\"geracaoOperacional\":100000")
            val falso = Falso(resposta(semente, base = fora), resposta(semente))
            val caso = GeradorCasoIa(falso, Random(semente)).gerar(Nivel.INICIANTE)
            assertEquals(2, falso.prompts.size)
            val recebido = 100_000.0 / 96_000.0
            assertTrue(falso.prompts[0].contains("SAUDAVEL"))
            assertTrue(falso.prompts[0].contains(">= 1.3 e <= 2.0"))
            assertTrue(falso.prompts[1].contains("recebido $recebido"))
            assertTrue(falso.prompts[1].contains(">= 1.3 e <= 2.0"))
            assertEquals(1.875, coberturaDivida(caso), 0.001)
        }

    @Test fun coberturaNoTetoExclusivoRegeraEMostraOValorRecebido() =
        runBlocking {
            val semente = sementeDe(SituacaoCredito.FRAGIL)
            val noTeto = valido.replace("\"geracaoOperacional\":180000", "\"geracaoOperacional\":96000")
            val dentro = valido.replace("\"geracaoOperacional\":180000", "\"geracaoOperacional\":72000")
            val falso = Falso(resposta(semente, base = noTeto), resposta(semente, base = dentro))
            val caso = GeradorCasoIa(falso, Random(semente)).gerar(Nivel.INICIANTE)
            assertTrue(falso.prompts[0], falso.prompts[0].contains(">= 0.7 e < 1.0"))
            assertTrue(falso.prompts[1], falso.prompts[1].contains("recebido 1.0"))
            assertTrue(falso.prompts[1], falso.prompts[1].contains(">= 0.7 e < 1.0"))
            assertEquals(0.75, coberturaDivida(caso), 0.001)
        }

    @Test fun promptDescreveAFaixaRealDeCadaSituacao() =
        runBlocking {
            val esperado =
                mapOf(
                    SituacaoCredito.SAUDAVEL to ">= 1.3 e <= 2.0",
                    SituacaoCredito.LIMITROFE to ">= 1.0 e < 1.3",
                    SituacaoCredito.FRAGIL to ">= 0.7 e < 1.0",
                )
            for ((alvo, faixa) in esperado) {
                val semente = sementeDe(alvo)
                val falso = Falso(resposta(semente))
                runCatching { GeradorCasoIa(falso, Random(semente)).gerar(Nivel.INICIANTE) }
                assertTrue(falso.prompts.first(), falso.prompts.first().contains(faixa))
            }
        }

    @Test fun promptEFeedbackIncluemMargemELimitesDePrazo() =
        runBlocking {
            val semente = sementeSaudavel()
            val margemRuim =
                valido
                    .replace("\"cmv\":400000", "\"cmv\":80000")
                    .replace("\"despesasOperacionais\":300000", "\"despesasOperacionais\":100000")
                    .replace("\"ebitda\":200000", "\"ebitda\":720000")
                    .replace("\"lucroLiquido\":150000", "\"lucroLiquido\":670000")
            val falso = Falso(resposta(semente, base = margemRuim), resposta(semente))
            GeradorCasoIa(falso, Random(semente)).gerar(Nivel.INICIANTE)
            val primeiro = falso.prompts[0]
            assertTrue(primeiro, primeiro.contains("entre -50% e +60%"))
            assertTrue(primeiro, primeiro.contains("0 e 365"))
            assertTrue(primeiro, primeiro.contains("1 e 120"))
            assertTrue(falso.prompts[1], falso.prompts[1].contains("Margem EBITDA fora de -50% a +60%"))
            assertTrue(
                falso.prompts[1],
                falso.prompts[1].contains("0 e 365") && falso.prompts[1].contains("1 e 120"),
            )
        }

    /** Resposta válida da IA já alinhada ao setor sorteado pela semente e ao nível pedido. */
    private fun resposta(
        semente: Int,
        nivel: String = "INICIANTE",
        base: String = valido,
    ) = base
        .replace("\"setor\":\"agro\"", "\"setor\":\"${sortearPerfil(Random(semente)).setor}\"")
        .replace("\"nivel\":\"INICIANTE\"", "\"nivel\":\"$nivel\"")

    @Test fun setorDivergenteDoSorteioRegeraComFeedback() =
        runBlocking {
            val semente = sementeSaudavel()
            val falso = Falso(valido, resposta(semente)) // "agro" não é o setor sorteado
            val caso = GeradorCasoIa(falso, Random(semente)).gerar(Nivel.INICIANTE)
            assertEquals(2, falso.prompts.size)
            assertTrue(
                falso.prompts[1].contains(
                    "empresa.setor deve ser exatamente '${sortearPerfil(Random(semente)).setor}'",
                ),
            )
            assertEquals(sortearPerfil(Random(semente)).setor, caso.empresa.setor)
        }

    @Test fun nivelDivergenteDaEscolhaDoUsuarioRegeraComFeedback() =
        runBlocking {
            val semente = sementeSaudavel()
            val falso = Falso(resposta(semente, "AVANCADO"), resposta(semente, "INICIANTE"))
            val caso = GeradorCasoIa(falso, Random(semente)).gerar(Nivel.INICIANTE)
            assertEquals(2, falso.prompts.size)
            assertTrue(falso.prompts[1].contains("nivel deve ser INICIANTE, mas veio AVANCADO"))
            assertEquals(Nivel.INICIANTE, caso.nivel)
        }

    @Test fun setorENivelDivergentesTresVezesLancamErroIa() =
        runBlocking {
            val semente = sementeSaudavel()
            val falso = Falso(valido, valido, valido)
            try {
                GeradorCasoIa(falso, Random(semente)).gerar(Nivel.AVANCADO)
                fail("esperava ErroIa")
            } catch (
                e: ErroIa,
            ) {
                assertEquals(contraprova.ia.TipoErroIa.CASO_INVALIDO, e.tipo)
            }
            assertEquals(3, falso.prompts.size)
        }

    private fun sementeSaudavel() = sementeDe(SituacaoCredito.SAUDAVEL)

    private fun sementeDe(alvo: SituacaoCredito) =
        (0..5_000).first { seed ->
            val r = Random(seed)
            sortearPerfil(r)
            sortearSituacaoCredito(r) == alvo
        }

    @Test fun schemaDoGeradorEValidoComoSchemaEstrito() {
        validarSchemaEstritoCompartilhado(Json.parseToJsonElement(GeradorCasoIa.SCHEMA))
    }

    @Test fun focoDeCompetenciaEntraNoPromptEMantemOSetorSorteado() =
        runBlocking {
            val semente = sementeSaudavel()
            val setor = sortearPerfil(Random(semente)).setor
            val foco = "Pratique risco, inclusive concentração comercial. Não anuncie a conclusão no dossiê visível."
            val falso = Falso(resposta(semente))
            val caso = GeradorCasoIa(falso, Random(semente)).gerarComFoco(Nivel.INICIANTE, foco)
            val prompt = falso.prompts.single()
            assertEquals(setor, caso.empresa.setor)
            assertTrue(prompt.contains("Setor sugerido pelo app: $setor"))
            assertTrue(prompt.contains("Foco de competência definido pelo app: $foco"))
            assertTrue(prompt.contains("não troque o setor"))
        }

    @Test fun gerarSemFocoNaoCitaCompetencia() =
        runBlocking {
            val semente = sementeSaudavel()
            val falso = Falso(resposta(semente))
            GeradorCasoIa(falso, Random(semente)).gerar(Nivel.INICIANTE)
            assertFalse(falso.prompts.single().contains("Foco de competência"))
        }

    @Test fun promptCalibraNivelExplicaAtividadeECobreLimitesDeterministicos() =
        runBlocking {
            val semente = sementeSaudavel()
            val falso = Falso(resposta(semente, "AVANCADO"))
            GeradorCasoIa(falso, Random(semente)).gerar(Nivel.AVANCADO)
            val prompt = falso.prompts.single()
            assertTrue(prompt.contains("AVANCADO:"))
            assertTrue(prompt.contains("empresa.historia"))
            assertTrue(prompt.contains("carenciaMeses"))
            assertTrue(prompt.contains("fundadaEm"))
            assertTrue(prompt.contains("ids únicos"))
        }

    @Test fun opcoesGuiadasFixamSetorSituacaoEFocoNoPrompt() =
        runBlocking {
            val respostaFragil =
                valido
                    .replace("\"setor\":\"agro\"", "\"setor\":\"logística fria\"")
                    .replace("\"geracaoOperacional\":180000", "\"geracaoOperacional\":72000")
            val falso = Falso(respostaFragil)
            val caso =
                GeradorCasoIa(falso, Random(42)).gerar(
                    nivel = Nivel.INICIANTE,
                    parametros =
                        ParametrosGeracaoCaso(
                            setorPersonalizado = "logística fria",
                            situacaoCredito = SituacaoCredito.FRAGIL,
                            focoConversa = "negociar garantias reais",
                        ),
                )
            val prompt = falso.prompts.single()
            assertEquals("logística fria", caso.empresa.setor)
            assertTrue(prompt.contains("Setor sugerido pelo app: logística fria"))
            assertTrue(prompt.contains("FRAGIL"))
            assertTrue(prompt.contains(">= 0.7 e < 1.0"))
            assertTrue(prompt.contains("negociar garantias reais"))
        }

    @Test fun incluirSetoresIncomunsFalsoSorteiaApenasSetoresComuns() {
        val random = Random(77)
        repeat(1_000) {
            assertFalse(sortearPerfil(random, incluirSetoresIncomuns = false).incomum)
        }
    }
}
