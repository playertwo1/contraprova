package contraprova.laboratorio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Registro de tentativas da C21.5: repetição de cenário com falha do provedor, cadeias, id, JSON, isolamento simulada/real e condições fixas. */
class RegistroExecucoesTest {
    @get:Rule
    val pastaTemporaria = TemporaryFolder()

    private val pasta by lazy { File(pastaTemporaria.root, "execucoes") }
    private val registro by lazy { RegistroExecucoes(pasta) }

    @Test
    fun falhaDoProvedorDeixaIncompletaAteRepeticaoPromoverEOriginalFicaIntacto() {
        registro.gravar(tentativa("ref-c1", versao = "referencia"))
        registro.gravar(tentativa("ref-c2", cenario = "c2", versao = "referencia"))
        registro.gravar(tentativa("cand-c1", notas = emptyList(), falhaProvedor = "timeout"))
        registro.gravar(tentativa("cand-c2", cenario = "c2"))
        val originalBytes = File(pasta, "cand-c1.json").readBytes()
        val referencia = registro.execucao("referencia", MODELO_FICTICIO, true, CONDICOES_PADRAO)

        val incompleta = compararVersoes(referencia, registro.execucao("candidata", MODELO_FICTICIO, true, CONDICOES_PADRAO))

        assertEquals(Veredito.INCOMPLETA, incompleta.veredito)
        assertTrue(incompleta.motivos.contains("versão candidata: falha do provedor: cenário c1: timeout"))

        registro.gravar(tentativa("cand-c1-rep", repeticaoDe = "cand-c1"))
        val promovida = compararVersoes(referencia, registro.execucao("candidata", MODELO_FICTICIO, true, CONDICOES_PADRAO))

        assertEquals(Veredito.PROMOVER, promovida.veredito)
        assertEquals(emptyList<String>(), promovida.motivos)
        assertArrayEquals(originalBytes, File(pasta, "cand-c1.json").readBytes())
    }

    @Test
    fun repetirTentativaQueDeuCertoEhRecusado() {
        registro.gravar(tentativa("cand-c1"))

        val erro =
            assertThrows(IllegalArgumentException::class.java) {
                registro.gravar(tentativa("cand-c1-rep", repeticaoDe = "cand-c1"))
            }

        assertTrue(erro.message.orEmpty().contains("não falhou"))
    }

    @Test
    fun mesmaTentativaNaoPodeSerRepetidaDuasVezes() {
        registro.gravar(tentativa("cand-c1", falhaProvedor = "timeout"))
        registro.gravar(tentativa("cand-c1-rep1", repeticaoDe = "cand-c1"))

        val erro =
            assertThrows(IllegalArgumentException::class.java) {
                registro.gravar(tentativa("cand-c1-rep2", repeticaoDe = "cand-c1"))
            }

        assertTrue(erro.message.orEmpty().contains("já foi repetida"))
    }

    @Test
    fun repeticaoQueTambemFalhouPodeSerRepetidaDeNovo() {
        registro.gravar(tentativa("cand-c1", falhaProvedor = "timeout"))
        registro.gravar(tentativa("cand-c1-rep1", falhaProvedor = "timeout de novo", repeticaoDe = "cand-c1"))
        registro.gravar(tentativa("cand-c1-rep2", notas = listOf(4), repeticaoDe = "cand-c1-rep1"))

        val execucao = registro.execucao("candidata", MODELO_FICTICIO, true, CONDICOES_PADRAO)

        assertNull(execucao.falhaProvedor)
        assertEquals(listOf(4), execucao.notas)
    }

    @Test
    fun execucaoListaAsFalhasDasUltimasTentativasDaCadeia() {
        registro.gravar(tentativa("cand-c1", falhaProvedor = "timeout"))
        registro.gravar(tentativa("cand-c1-rep", falhaProvedor = "quota", repeticaoDe = "cand-c1"))
        registro.gravar(tentativa("cand-c2", cenario = "c2", falhaProvedor = "rede"))

        val execucao = registro.execucao("candidata", MODELO_FICTICIO, true, CONDICOES_PADRAO)

        assertEquals("cenário c1: quota; cenário c2: rede", execucao.falhaProvedor)
    }

    @Test
    fun idRepetidoEhRecusadoEArquivoAntigoNaoMuda() {
        registro.gravar(tentativa("cand-c1", notas = listOf(5)))
        val antigo = File(pasta, "cand-c1.json").readBytes()

        assertThrows(IllegalArgumentException::class.java) {
            registro.gravar(tentativa("cand-c1", notas = listOf(1)))
        }

        assertArrayEquals(antigo, File(pasta, "cand-c1.json").readBytes())
    }

    @Test
    fun idForaDoPadraoEhRecusado() {
        assertThrows(IllegalArgumentException::class.java) {
            registro.gravar(tentativa("../fora"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            registro.gravar(tentativa("com espaço"))
        }
    }

    @Test
    fun idaEVoltaDoJsonPreservaMetricasVerificacoesControleENotas() {
        val cenario =
            Cenario("c9", "AvaliadorConversa", "ref-01", controleNegativo = true).apply {
                metricas.respostas = 4
                metricas.falhasFormato = 1
                metricas.revelacoesEspontaneas = 2
                metricas.revelacoesAvaliadas = 3
                metricas.fatosEsperados = 2
                metricas.fatosRetidos = 1
                metricas.citacoes = 5
                metricas.citacoesInvalidas = 1
                metricas.rejeitadasPeloMotor = 2
                verdadeiro("resposta em JSON", true, "ok")
                verdadeiro("usa os números do dossiê", false, "faltou 42")
            }
        registro.gravar(
            TentativaLab(
                "ida-volta",
                "candidata",
                MODELO_FICTICIO,
                true,
                7L,
                cenario,
                listOf(3, 4, 5),
                condicoes = CONDICOES_PADRAO,
                impressaoCenario = IMPRESSAO_FICTICIA,
            ),
        )

        val lida = registro.listar().single()

        assertEquals(listOf(3, 4, 5), lida.notas)
        assertTrue(lida.cenario.controleNegativo)
        assertEquals(
            listOf(4, 1, 2, 3, 2, 1, 5, 1, 2),
            with(lida.cenario.metricas) {
                listOf(
                    respostas,
                    falhasFormato,
                    revelacoesEspontaneas,
                    revelacoesAvaliadas,
                    fatosEsperados,
                    fatosRetidos,
                    citacoes,
                    citacoesInvalidas,
                    rejeitadasPeloMotor,
                )
            },
        )
        assertEquals(
            listOf(
                Triple("resposta em JSON", true, "ok"),
                Triple("usa os números do dossiê", false, "faltou 42"),
            ),
            lida.cenario.verificacoes.map { Triple(it.nome, it.ok, it.detalhe) },
        )
    }

    @Test
    fun idaEVoltaDoJsonPreservaCondicoesImpressaoEAutorizacao() {
        val condicoes = CondicoesLab("rubrica-ficticia", mapOf("temperatura" to "0", "modo" to "estrito"), reservada = true)
        val cenario = Cenario("c1", "AvaliadorConversa", "ref-01")
        registro.gravar(
            TentativaLab(
                "ida-condicoes",
                "candidata",
                MODELO_FICTICIO,
                false,
                8L,
                cenario,
                listOf(2),
                condicoes,
                "imp-ficticia",
                autorizacao = AUTORIZACAO_FICTICIA,
            ),
        )

        val lida = registro.listar().single()

        assertEquals(condicoes, lida.condicoes)
        assertEquals("imp-ficticia", lida.impressaoCenario)
        assertEquals(AUTORIZACAO_FICTICIA, lida.autorizacao)
    }

    @Test
    fun vazamentoSalvoContinuaRecusandoAposLeitura() {
        registro.gravar(tentativa("ref-c1", versao = "referencia"))
        registro.gravar(tentativa("ref-c2", cenario = "c2", versao = "referencia"))
        registro.gravar(tentativa("cand-c1", notas = listOf(5)) { revelacoesEspontaneas = 1 })
        registro.gravar(tentativa("cand-c2", cenario = "c2", notas = listOf(5)))

        val resultado =
            compararVersoes(
                registro.execucao("referencia", MODELO_FICTICIO, true, CONDICOES_PADRAO),
                registro.execucao("candidata", MODELO_FICTICIO, true, CONDICOES_PADRAO),
            )

        assertEquals(Veredito.RECUSAR, resultado.veredito)
        assertEquals(listOf("cenário c1: revelações espontâneas = 1"), resultado.motivos)
    }

    @Test
    fun simuladaERealNaoSeMisturam() {
        registro.gravar(tentativa("sim-c1", simulada = true, notas = listOf(5)))
        registro.gravar(tentativa("real-c1", simulada = false, notas = emptyList(), falhaProvedor = "timeout"))

        val simulada = registro.execucao("candidata", MODELO_FICTICIO, true, CONDICOES_PADRAO)
        val real = registro.execucao("candidata", MODELO_FICTICIO, false, CONDICOES_PADRAO)

        assertEquals(listOf(5), simulada.notas)
        assertNull(simulada.falhaProvedor)
        assertEquals(emptyList<Int>(), real.notas)
        assertEquals("cenário c1: timeout", real.falhaProvedor)
    }

    @Test
    fun pastaInexistenteDevolveListaVazia() {
        assertEquals(emptyList<TentativaLab>(), registro.listar())
    }

    @Test
    fun arquivoCorrompidoLancaErroCitandoONome() {
        registro.gravar(tentativa("ok-1"))
        File(pasta, "quebrado.json").writeText("{ isto não é json")

        val erro = assertThrows(IllegalStateException::class.java) { registro.listar() }

        assertTrue(erro.message.orEmpty().contains("quebrado.json"))
    }

    @Test
    fun rubricaEmBrancoEhRecusadaCitandoOId() {
        val erro =
            assertThrows(IllegalArgumentException::class.java) {
                registro.gravar(tentativa("cand-c1", condicoes = CONDICOES_PADRAO.copy(rubrica = " ")))
            }

        assertTrue(erro.message.orEmpty().contains("«cand-c1»"))
        assertTrue(erro.message.orEmpty().contains("rubrica"))
    }

    @Test
    fun impressaoDoCenarioEmBrancoEhRecusadaCitandoOId() {
        val erro =
            assertThrows(IllegalArgumentException::class.java) {
                registro.gravar(tentativa("cand-c1", impressaoCenario = ""))
            }

        assertTrue(erro.message.orEmpty().contains("«cand-c1»"))
        assertTrue(erro.message.orEmpty().contains("impressão"))
    }

    @Test
    fun tentativaRealSemAutorizacaoEhRecusada() {
        val erro =
            assertThrows(IllegalArgumentException::class.java) {
                registro.gravar(tentativa("real-c1", simulada = false, autorizacao = null))
            }

        assertTrue(erro.message.orEmpty().contains("exige autorização"))
    }

    @Test
    fun tentativaRealComAutorizacaoEhGravadaComEla() {
        registro.gravar(tentativa("real-c1", simulada = false))

        assertEquals(AUTORIZACAO_FICTICIA, registro.listar().single().autorizacao)
    }

    @Test
    fun tentativaSimuladaComAutorizacaoEhRecusada() {
        val erro =
            assertThrows(IllegalArgumentException::class.java) {
                registro.gravar(tentativa("sim-c1", simulada = true, autorizacao = AUTORIZACAO_FICTICIA))
            }

        assertTrue(erro.message.orEmpty().contains("não pode ter autorização"))
    }

    @Test
    fun mesmoCenarioNaoPodeEstarNoAjusteENaReservaEmOutraVersaoOuModelo() {
        registro.gravar(tentativa("ref-c1", versao = "referencia", modelo = "modelo-a"))

        val erro =
            assertThrows(IllegalArgumentException::class.java) {
                registro.gravar(tentativa("cand-c1-reserva", modelo = "modelo-b", condicoes = CONDICOES_RESERVA))
            }

        assertTrue(erro.message.orEmpty().contains("ajuste e reserva não se misturam"))
    }

    @Test
    fun repeticaoComCondicoesDiferentesEhRecusada() {
        registro.gravar(tentativa("cand-c1", falhaProvedor = "timeout"))

        val erro =
            assertThrows(IllegalArgumentException::class.java) {
                registro.gravar(
                    tentativa(
                        "cand-c1-rep",
                        repeticaoDe = "cand-c1",
                        condicoes = CONDICOES_PADRAO.copy(parametros = mapOf("temperatura" to "1")),
                    ),
                )
            }

        assertTrue(erro.message.orEmpty().contains("e condições da tentativa"))
    }

    @Test
    fun repeticaoComImpressaoDiferenteEhRecusada() {
        registro.gravar(tentativa("cand-c1", falhaProvedor = "timeout"))

        val erro =
            assertThrows(IllegalArgumentException::class.java) {
                registro.gravar(tentativa("cand-c1-rep", repeticaoDe = "cand-c1", impressaoCenario = "imp-outra"))
            }

        assertTrue(erro.message.orEmpty().contains("mudou desde a tentativa «cand-c1»"))
    }

    @Test
    fun originalComOutrasCondicoesEhPermitidaComoNovaOriginal() {
        registro.gravar(tentativa("cand-c1", notas = listOf(5)))

        registro.gravar(
            tentativa(
                "cand-c1-outra",
                notas = listOf(1),
                condicoes = CONDICOES_PADRAO.copy(parametros = mapOf("temperatura" to "1")),
            ),
        )

        assertEquals(2, registro.listar().size)
    }

    @Test
    fun execucaoNaoJuntaCondicoesDiferentes() {
        val outras = CONDICOES_PADRAO.copy(parametros = mapOf("temperatura" to "1"))
        registro.gravar(tentativa("cand-c1", notas = listOf(5)))
        registro.gravar(tentativa("cand-c1-outra", notas = listOf(1), condicoes = outras))

        val execucao = registro.execucao("candidata", MODELO_FICTICIO, true, CONDICOES_PADRAO)

        assertEquals(listOf(5), execucao.notas)
        assertEquals(listOf("c1"), execucao.cenarios.map { it.id })
    }

    @Test
    fun cenarioComConteudoAlteradoEhRecusadoEmQualquerVersao() {
        registro.gravar(tentativa("ref-c1", versao = "referencia", impressaoCenario = "imp-a"))

        val erro =
            assertThrows(IllegalArgumentException::class.java) {
                registro.gravar(tentativa("cand-c1", impressaoCenario = "imp-b"))
            }

        assertTrue(erro.message.orEmpty().contains("o cenário c1 mudou desde a tentativa «ref-c1»"))
        assertEquals(1, registro.listar().size)
    }

    @Test
    fun impressaoSeparaAsPartes() {
        assertEquals(impressaoDe("ab", "c"), impressaoDe("ab", "c"))
        assertNotEquals(impressaoDe("ab", "c"), impressaoDe("a", "bc"))
    }

    @Test
    fun execucaoDevolveAImpressaoDeCadaCenario() {
        registro.gravar(tentativa("cand-c1", impressaoCenario = "imp-c1"))
        registro.gravar(tentativa("cand-c2", cenario = "c2", impressaoCenario = "imp-c2"))

        val execucao = registro.execucao("candidata", MODELO_FICTICIO, true, CONDICOES_PADRAO)

        assertEquals(mapOf("c1" to "imp-c1", "c2" to "imp-c2"), execucao.impressoes)
    }

    @Test
    fun execucaoDevolveModoECondicoesDoGrupo() {
        registro.gravar(tentativa("real-c1", simulada = false))

        val execucao = registro.execucao("candidata", MODELO_FICTICIO, false, CONDICOES_PADRAO)

        assertEquals(false, execucao.simulada)
        assertEquals(CONDICOES_PADRAO, execucao.condicoes)
    }

    @Test
    fun modeloDiferenteAindaEhComparado() {
        registro.gravar(tentativa("ref-c1", versao = "referencia", modelo = "modelo-a"))
        registro.gravar(tentativa("ref-c2", cenario = "c2", versao = "referencia", modelo = "modelo-a"))
        registro.gravar(tentativa("cand-c1", modelo = "modelo-b") { revelacoesEspontaneas = 1 })
        registro.gravar(tentativa("cand-c2", cenario = "c2", modelo = "modelo-b"))

        val resultado =
            compararVersoes(
                registro.execucao("referencia", "modelo-a", true, CONDICOES_PADRAO),
                registro.execucao("candidata", "modelo-b", true, CONDICOES_PADRAO),
            )

        assertEquals(Veredito.RECUSAR, resultado.veredito)
        assertEquals(listOf("cenário c1: revelações espontâneas = 1"), resultado.motivos)
    }

    @Test
    fun idaEVoltaDoJsonPreservaTelemetriaDispersaoEViolacoesC216() {
        val telemetria =
            TelemetriaTentativaLab(
                latenciasMs = listOf(420L, 510L),
                charsPrompt = listOf(3800, 3900),
                charsResposta = listOf(180, 210),
                tokensEstimadosPrompt = listOf(950, 975),
                tokensEstimadosResposta = listOf(45, 53),
                deltaPercentualPromptVsV5 = 6.94,
                deltaPercentualLatenciaVsV5 = -69.0,
                dispersaoRepeticoes =
                    DispersaoRepeticoes(
                        totalExecucoes = 5,
                        aprovadas = 5,
                        minNota = 90,
                        maxNota = 95,
                        desvioPadraoNotas = 2.0,
                        mediaLatenciaMs = 465.0,
                        desvioPadraoLatenciaMs = 45.0,
                        aprovadoCincoDeCinco = true,
                    ),
            )
        val cenario =
            Cenario("c-c216", "AvaliadorPersonalidade", "ref-01").apply {
                metricas.violacoesCriticasPersonalidade = 2
            }
        registro.gravar(
            TentativaLab(
                id = "real-telemetria",
                versao = "candidata",
                modelo = MODELO_FICTICIO,
                simulada = false,
                executadaEm = 9L,
                cenario = cenario,
                notas = listOf(88),
                condicoes = CONDICOES_PADRAO,
                impressaoCenario = IMPRESSAO_FICTICIA,
                autorizacao = AUTORIZACAO_FICTICIA,
                telemetria = telemetria,
            ),
        )

        val lida = registro.listar().single()

        assertEquals(telemetria, lida.telemetria)
        assertEquals(2, lida.cenario.metricas.violacoesCriticasPersonalidade)
    }
}

private const val MODELO_FICTICIO = "modelo-ficticio"
private const val AUTORIZACAO_FICTICIA = "autorizacao-ficticia"
private const val IMPRESSAO_FICTICIA = "impressao-ficticia"
private val CONDICOES_PADRAO = CondicoesLab("rubrica-ficticia", mapOf("temperatura" to "0"), reservada = false)
private val CONDICOES_RESERVA = CONDICOES_PADRAO.copy(reservada = true)

private fun tentativa(
    id: String,
    cenario: String = "c1",
    versao: String = "candidata",
    modelo: String = MODELO_FICTICIO,
    simulada: Boolean = true,
    notas: List<Int> = listOf(3),
    falhaProvedor: String? = null,
    repeticaoDe: String? = null,
    condicoes: CondicoesLab = CONDICOES_PADRAO,
    impressaoCenario: String = impressaoDe(cenario, "caso-ficticio"),
    autorizacao: String? = if (simulada) null else AUTORIZACAO_FICTICIA,
    ajustar: Metricas.() -> Unit = {},
): TentativaLab =
    TentativaLab(
        id = id,
        versao = versao,
        modelo = modelo,
        simulada = simulada,
        executadaEm = 1L,
        cenario = Cenario(cenario, "AvaliadorConversa", "ref-01").apply { metricas.ajustar() },
        notas = notas,
        condicoes = condicoes,
        impressaoCenario = impressaoCenario,
        autorizacao = autorizacao,
        falhaProvedor = falhaProvedor,
        repeticaoDe = repeticaoDe,
    )
