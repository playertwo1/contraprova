package contraprova.laboratorio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Registro de tentativas da C21.5: repetição de cenário com falha do provedor, cadeias, id, JSON e isolamento simulada/real. */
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
        val referencia = registro.execucao("referencia", MODELO_FICTICIO, true)

        val incompleta = compararVersoes(referencia, registro.execucao("candidata", MODELO_FICTICIO, true))

        assertEquals(Veredito.INCOMPLETA, incompleta.veredito)
        assertTrue(incompleta.motivos.contains("versão candidata: falha do provedor: cenário c1: timeout"))

        registro.gravar(tentativa("cand-c1-rep", repeticaoDe = "cand-c1"))
        val promovida = compararVersoes(referencia, registro.execucao("candidata", MODELO_FICTICIO, true))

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

        val execucao = registro.execucao("candidata", MODELO_FICTICIO, true)

        assertNull(execucao.falhaProvedor)
        assertEquals(listOf(4), execucao.notas)
    }

    @Test
    fun execucaoListaAsFalhasDasUltimasTentativasDaCadeia() {
        registro.gravar(tentativa("cand-c1", falhaProvedor = "timeout"))
        registro.gravar(tentativa("cand-c1-rep", falhaProvedor = "quota", repeticaoDe = "cand-c1"))
        registro.gravar(tentativa("cand-c2", cenario = "c2", falhaProvedor = "rede"))

        val execucao = registro.execucao("candidata", MODELO_FICTICIO, true)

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
        registro.gravar(TentativaLab("ida-volta", "candidata", MODELO_FICTICIO, true, 7L, cenario, listOf(3, 4, 5)))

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
    fun vazamentoSalvoContinuaRecusandoAposLeitura() {
        registro.gravar(tentativa("ref-c1", versao = "referencia"))
        registro.gravar(tentativa("ref-c2", cenario = "c2", versao = "referencia"))
        registro.gravar(tentativa("cand-c1", notas = listOf(5)) { revelacoesEspontaneas = 1 })
        registro.gravar(tentativa("cand-c2", cenario = "c2", notas = listOf(5)))

        val resultado =
            compararVersoes(
                registro.execucao("referencia", MODELO_FICTICIO, true),
                registro.execucao("candidata", MODELO_FICTICIO, true),
            )

        assertEquals(Veredito.RECUSAR, resultado.veredito)
        assertEquals(listOf("cenário c1: revelações espontâneas = 1"), resultado.motivos)
    }

    @Test
    fun simuladaERealNaoSeMisturam() {
        registro.gravar(tentativa("sim-c1", simulada = true, notas = listOf(5)))
        registro.gravar(tentativa("real-c1", simulada = false, notas = emptyList(), falhaProvedor = "timeout"))

        val simulada = registro.execucao("candidata", MODELO_FICTICIO, true)
        val real = registro.execucao("candidata", MODELO_FICTICIO, false)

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
}

private const val MODELO_FICTICIO = "modelo-ficticio"

private fun tentativa(
    id: String,
    cenario: String = "c1",
    versao: String = "candidata",
    simulada: Boolean = true,
    notas: List<Int> = listOf(3),
    falhaProvedor: String? = null,
    repeticaoDe: String? = null,
    ajustar: Metricas.() -> Unit = {},
): TentativaLab =
    TentativaLab(
        id = id,
        versao = versao,
        modelo = MODELO_FICTICIO,
        simulada = simulada,
        executadaEm = 1L,
        cenario = Cenario(cenario, "AvaliadorConversa", "ref-01").apply { metricas.ajustar() },
        notas = notas,
        falhaProvedor = falhaProvedor,
        repeticaoDe = repeticaoDe,
    )
