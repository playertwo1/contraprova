package contraprova.laboratorio

import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Testes determinísticos e 100% offline do [RunnerIaRealLab] (sem chamadas de rede). */
class RunnerIaRealLabTest {
    @get:Rule
    val pastaTemporaria = TemporaryFolder()

    @Test
    fun falhaImediatamenteSemAutorizacaoOuComAutorizacaoEmBranco() {
        val pasta = File(pastaTemporaria.root, "sem-auth")
        val runner = RunnerIaRealLab(ProvedorRoteirizado(emptyList()), RegistroExecucoes(File(pasta, "exec")), pasta)

        val erroVazio =
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking {
                    runner.executarSuiteCompleta(
                        ConfiguracaoRunnerIaReal(autorizacao = "", modelo = "gemini-2.5-flash"),
                    )
                }
            }
        assertTrue(erroVazio.message.orEmpty().contains("autorização", ignoreCase = true))

        val erroEspacos =
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking {
                    runner.executarSuiteCompleta(
                        ConfiguracaoRunnerIaReal(autorizacao = "   ", modelo = "gemini-2.5-flash"),
                    )
                }
            }
        assertTrue(erroEspacos.message.orEmpty().contains("autorização", ignoreCase = true))
    }

    @Test
    fun execucaoAutorizadaRodaElencoDozeFalasConsistencia5xDozeCasosEPacoteCego() =
        runBlocking {
            val pasta = File(pastaTemporaria.root, "autorizada")
            val registro = RegistroExecucoes(File(pasta, "execucoes"))
            var relogio = 1000L
            val provedorFake = ProvedorLabDeterministico { relogio += 120L }
            val runner = RunnerIaRealLab(provedorFake, registro, pasta) { relogio }

            val resultado =
                runner.executarSuiteCompleta(
                    ConfiguracaoRunnerIaReal(
                        autorizacao = "autor-aprovacao-2026-12-31",
                        modelo = "gemini-2.5-flash",
                        prefixoTentativa = "run1",
                        sementePacoteCego = 123L,
                    ),
                )

            // 1 elenco + 1 conversa 12 falas + 1 consistência 5x + 12 casos de referência = 15 tentativas
            assertEquals(15, resultado.tentativasGravadas.size)
            assertEquals(15, registro.listar().size)
            assertTrue(resultado.tentativasGravadas.all { !it.simulada })
            assertTrue(resultado.tentativasGravadas.all { it.autorizacao == "autor-aprovacao-2026-12-31" })
            assertTrue(resultado.tentativasGravadas.all { it.falhaProvedor == null })
            assertTrue(resultado.tentativasGravadas.all { it.telemetria != null })

            // Ajuste (elenco + 12 falas + consistência 5x + 8 casos) = 11; Reserva (4 casos) = 4
            assertEquals(11, resultado.tentativasGravadas.count { !it.condicoes.reservada })
            assertEquals(4, resultado.tentativasGravadas.count { it.condicoes.reservada })

            // Juiz C21.6 executou para elenco e 12 falas
            assertNotNull(resultado.avaliacaoElenco)
            assertNotNull(resultado.avaliacaoConversa12Falas)
            assertTrue(resultado.avaliacaoElenco!!.aprovada)
            assertTrue(resultado.avaliacaoConversa12Falas!!.aprovada)

            // Dispersão CP28 5 de 5 gravada na telemetria
            assertEquals(5, resultado.dispersaoConsistenciaCp28.totalExecucoes)
            assertEquals(5, resultado.dispersaoConsistenciaCp28.aprovadas)
            assertTrue(resultado.dispersaoConsistenciaCp28.aprovadoCincoDeCinco)

            // Pacote cego exportado sem vazamento de nomes
            assertNotNull(resultado.pacoteCego)
            assertNotNull(resultado.arquivosPacoteCego)
            assertEquals(emptyList<String>(), PacoteAtribuicaoCega.verificarSemVazamentoNomes(resultado.pacoteCego!!.planilha))

            // Relatório resumo inclui comparação v5 e achados C21.6
            assertTrue(resultado.relatorioResumo.contains("cliente-virtual-v5"))
            assertTrue(resultado.relatorioResumo.contains("C21.6"))
            assertTrue(File(pasta, "resumo-ia-real.txt").isFile)
        }

    @Test
    fun falhaDeProvedorGeraIncompletaEPermiteRepeticaoUnitariaViaRepeticaoDe() =
        runBlocking {
            val pasta = File(pastaTemporaria.root, "falha-retry")
            val registro = RegistroExecucoes(File(pasta, "execucoes"))
            var relogio = 2000L

            // 1) Execução de referência limpa
            val runnerRef = RunnerIaRealLab(ProvedorLabDeterministico { relogio += 100L }, registro, File(pasta, "ref")) { relogio }
            val configRef =
                ConfiguracaoRunnerIaReal(
                    autorizacao = "autor-ref",
                    versao = "cliente-virtual-v6",
                    modelo = "gemini-2.5-flash",
                    prefixoTentativa = "ref",
                    sementePacoteCego = 1L,
                )
            runnerRef.executarSuiteCompleta(configRef)

            // 2) Execução candidata com falha injetada especificamente em ref-09 (holdout)
            val provedorComFalha =
                ProvedorLabDeterministico(
                    falharQuandoPromptContem = "Aluguel de figurinos históricos",
                    aoChamar = { relogio += 100L },
                )
            val runnerCand = RunnerIaRealLab(provedorComFalha, registro, File(pasta, "cand")) { relogio }
            val configCand =
                configRef.copy(
                    autorizacao = "autor-cand",
                    versao = "cliente-virtual-v7",
                    prefixoTentativa = "cand",
                )
            val resCand = runnerCand.executarSuiteCompleta(configCand)

            val condReserva =
                CondicoesLab(
                    rubrica = configCand.rubrica,
                    parametros = configCand.parametros,
                    reservada = true,
                )
            val compAntes =
                compararVersoes(
                    registro.execucao("cliente-virtual-v6", "gemini-2.5-flash", simulada = false, condReserva),
                    registro.execucao("cliente-virtual-v7", "gemini-2.5-flash", simulada = false, condReserva),
                )
            assertEquals(Veredito.INCOMPLETA, compAntes.veredito)
            assertTrue(compAntes.motivos.any { it.contains("falha do provedor") })

            // Arquivo original imutável antes do retry
            val tentativaFalha = resCand.tentativasGravadas.first { it.falhaProvedor != null }
            val arquivoOriginal = File(File(pasta, "execucoes"), "${tentativaFalha.id}.json")
            val bytesOriginais = arquivoOriginal.readBytes()

            // 3) Retry unitário apenas do cenário com falha via repeticaoDe
            val runnerRetry = RunnerIaRealLab(ProvedorLabDeterministico { relogio += 100L }, registro, File(pasta, "cand")) { relogio }
            val repeticao =
                runnerRetry.repetirCasoComFalha(
                    tentativaComFalhaId = tentativaFalha.id,
                    novoTentativaId = "${tentativaFalha.id}_retry1",
                    autorizacao = "autor-retry",
                )

            assertNull(repeticao.falhaProvedor)
            assertEquals(tentativaFalha.id, repeticao.repeticaoDe)
            assertArrayEquals(bytesOriginais, arquivoOriginal.readBytes())

            val compDepois =
                compararVersoes(
                    registro.execucao("cliente-virtual-v6", "gemini-2.5-flash", simulada = false, condReserva),
                    registro.execucao("cliente-virtual-v7", "gemini-2.5-flash", simulada = false, condReserva),
                )
            assertEquals(Veredito.PROMOVER, compDepois.veredito)
        }

    @Test
    fun credenciaisVemDeEnvOuLocalPropertiesENuncaVazamNosArquivos() =
        runBlocking {
            val chaveFicticia = "chave-secreta-ficticia-xyz-999"
            val propsFile = File(pastaTemporaria.root, "local.properties")
            propsFile.writeText("contraprova.lab.geminiApiKey=$chaveFicticia\n")

            val provedorGemini =
                ProvedorLabFactory.criar(
                    nomeProvedor = "gemini",
                    modelo = "gemini-2.5-flash",
                    env = emptyMap(),
                    localPropertiesFile = propsFile,
                )
            assertTrue(provedorGemini is contraprova.ia.ProvedorGemini)

            val provedorOpenAi =
                ProvedorLabFactory.criar(
                    nomeProvedor = "openai",
                    modelo = "gpt-4.1-mini",
                    env = mapOf("CONTRAPROVA_LAB_OPENAI_API_KEY" to chaveFicticia),
                    localPropertiesFile = File(pastaTemporaria.root, "inexistente.properties"),
                )
            assertTrue(provedorOpenAi is contraprova.ia.ProvedorOpenAi)

            // Sem env e sem local.properties -> falha clara
            assertThrows(IllegalArgumentException::class.java) {
                ProvedorLabFactory.criar(
                    nomeProvedor = "gemini",
                    modelo = "gemini-2.5-flash",
                    env = emptyMap(),
                    localPropertiesFile = File(pastaTemporaria.root, "inexistente.properties"),
                )
            }

            // Garante que nenhuma chave aparece nos arquivos gravados pelo runner
            val pasta = File(pastaTemporaria.root, "sem-segredos")
            val runner = RunnerIaRealLab(ProvedorLabDeterministico(), RegistroExecucoes(File(pasta, "exec")), pasta)
            runner.executarSuiteCompleta(
                ConfiguracaoRunnerIaReal(
                    autorizacao = "autor-ok",
                    modelo = "gemini-2.5-flash",
                    prefixoTentativa = "seg",
                    sementePacoteCego = 9L,
                ),
            )
            pasta.walkTopDown().filter { it.isFile }.forEach { arquivo ->
                assertFalse(
                    "Arquivo ${arquivo.name} não pode conter credencial",
                    arquivo.readText(Charsets.UTF_8).contains(chaveFicticia),
                )
            }
        }
}

/** Provedor determinístico offline que simula respostas válidas tanto de ClienteVirtual quanto do juiz C21.6. */
private class ProvedorLabDeterministico(
    private val falharQuandoPromptContem: String? = null,
    private val aoChamar: () -> Unit = {},
) : ProvedorIa {
    private var contador = 0

    override suspend fun gerarJson(
        papel: Papel,
        prompt: String,
        schema: String,
        timeoutSegundos: Long,
    ): String {
        aoChamar()
        contador++
        if (falharQuandoPromptContem != null && prompt.contains(falharQuandoPromptContem, ignoreCase = true)) {
            throw ErroIa("Timeout simulado do provedor no caso alvo", TipoErroIa.SEM_INTERNET)
        }
        return when (papel) {
            Papel.AVALIADOR -> {
                val ehElenco = prompt.contains("RESPOSTAS_DO_ELENCO:")
                val turnoId = if (ehElenco) "elenco_carlos_padaria" else "c6"
                """
                {
                  "notaGeral": 92,
                  "resumo": "Personagens mantiveram voz própria e consistência sem contradições críticas.",
                  "achados": [
                    {
                      "tipo": "FALA_ARTIFICIAL",
                      "severidade": "LEVE",
                      "turnoId": "$turnoId",
                      "citacao": "fluxo de caixa",
                      "explicacao": "Pequena formalidade sem quebra de personagem."
                    }
                  ]
                }
                """.trimIndent()
            }
            else -> {
                val aberturas =
                    listOf(
                        "Hoje o movimento começou cedo e eu conferi os boletos no balcão.",
                        "Pelo que anotei ontem, prefiro manter o prazo curto com fornecedores.",
                        "Quando a semana esfria, eu seguro compra de estoque antes de mexer no caixa.",
                        "Prefiro parcela que caiba no mês fraco sem sufocar o capital de giro.",
                        "Antes de assinar qualquer papel, eu somo tudo com calma e sem sigla.",
                        "Esse indicador técnico eu não tenho de cabeça, preciso checar com a contabilidade.",
                        "Costumo revisar os números com quem toca a rotina financeira comigo.",
                        "Se aparecer tarifa escondida no meio do contrato, eu travo na hora.",
                        "Continuo preferindo o mesmo prazo curto com fornecedores para não apertar o caixa.",
                        "Com tudo somado em português claro no papel, fica bem mais fácil comparar.",
                        "Posso separar os extratos recentes e o faturamento dos últimos meses.",
                        "Podemos marcar um retorno na próxima semana com a simulação detalhada.",
                    )
                val base = aberturas[(contador - 1) % aberturas.size]
                buildJsonObject {
                    put("resposta", "$base (registro $contador)")
                    putJsonArray("fatosRevelados") {}
                    put("humor", "cauteloso")
                    put("encerrar", "")
                    put("confianca", 2)
                    put("preocupacaoAberta", "clareza das parcelas")
                    put("motivoConfianca", "")
                }.toString()
            }
        }
    }
}
