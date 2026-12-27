package contraprova.progresso

import contraprova.analise.ArquivoSessoes
import contraprova.analise.Avaliacao
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.AvaliacaoConversa
import contraprova.conversa.ComentarioReplay
import contraprova.conversa.SessaoConversa
import contraprova.conversa.TipoComentario
import contraprova.dados.ChaveRevisaoEntidade
import contraprova.dados.CicloEntidade
import contraprova.dados.ContagemRetencao
import contraprova.dados.DiarioEntidade
import contraprova.dados.MapaEntidade
import contraprova.dados.ProgressoDao
import contraprova.dados.RevisaoEntidade
import contraprova.dados.TrechoEntidade
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/** B3: o ciclo de quatro semanas só começa e termina de forma explícita. Dados fictícios. */
class InicioCicloTest {
    private val zona = ZoneId.of("America/Sao_Paulo")
    private val agora = Instant.parse("2026-12-10T15:00:00Z").toEpochMilli()
    private val dia = 24L * 60 * 60 * 1000

    private class Casos : ArquivoCasos {
        var leituras = 0

        override suspend fun salvar(caso: Caso) = Unit

        override suspend fun buscar(id: String): Caso? = null

        override suspend fun listar(): List<Caso> {
            leituras++
            return emptyList()
        }

        override suspend fun marcarFraco(
            id: String,
            motivo: String,
            agora: Long,
        ) = Unit
    }

    private class Sessoes : ArquivoSessoes {
        val itens = mutableListOf<SessaoAnalise>()
        var leituras = 0

        override suspend fun salvar(sessao: SessaoAnalise) {
            itens += sessao
        }

        override suspend fun buscar(id: String): SessaoAnalise? = itens.firstOrNull { it.id == id }

        override suspend fun listar(): List<SessaoAnalise> {
            leituras++
            return itens.toList()
        }

        override suspend fun doCaso(casoId: String): SessaoAnalise? = null
    }

    private class Conversas : ArquivoConversas {
        var leituras = 0

        override suspend fun salvar(sessao: SessaoConversa) = Unit

        override suspend fun buscar(id: String): SessaoConversa? = null

        override suspend fun listar(): List<SessaoConversa> {
            leituras++
            return emptyList()
        }

        override suspend fun doCaso(casoId: String): SessaoConversa? = null
    }

    /** Tabelas em memória: o que sobrevive quando o serviço é recriado. [ciclos] cede a vez para expor corridas. */
    private class Tabelas : ProgressoDao {
        val linhasCiclo = LinkedHashMap<String, CicloEntidade>()
        val linhasDiario = LinkedHashMap<String, DiarioEntidade>()
        val linhasTrecho = LinkedHashMap<String, TrechoEntidade>()
        val leituras = mutableMapOf<String, Int>()

        private fun leu(nome: String) {
            leituras[nome] = (leituras[nome] ?: 0) + 1
        }

        override suspend fun salvarMapas(itens: List<MapaEntidade>) = Unit

        override suspend fun mapas(): List<MapaEntidade> {
            leu("mapas")
            return emptyList()
        }

        override suspend fun mapaPorSessao(sessaoId: String): MapaEntidade? = null

        override suspend fun salvarRevisao(item: RevisaoEntidade) = Unit

        override suspend fun salvarRevisoes(itens: List<RevisaoEntidade>) = Unit

        override suspend fun revisoes(): List<RevisaoEntidade> = emptyList()

        override suspend fun revisaoPorId(id: String): RevisaoEntidade? = null

        override suspend fun retencaoRevisoes(): ContagemRetencao = ContagemRetencao(0, 0, 0, 0)

        override suspend fun chavesExistentes(
            origem: String,
            referencias: List<String>,
        ): List<ChaveRevisaoEntidade> = emptyList()

        override suspend fun revisoesPendentes(agora: Long): List<RevisaoEntidade> = emptyList()

        override suspend fun revisoesProximas(
            agora: Long,
            ate: Long?,
        ): List<RevisaoEntidade> = emptyList()

        override suspend fun revisoesSuspensas(): List<RevisaoEntidade> = emptyList()

        override suspend fun excluirRevisao(id: String) = Unit

        override suspend fun contarRevisoesPendentes(agora: Long): Int = 0

        override suspend fun salvarEntradaDiario(item: DiarioEntidade) {
            linhasDiario[item.id] =
                item
        }

        override suspend fun salvarDiario(itens: List<DiarioEntidade>) {
            itens.forEach {
                linhasDiario[it.id] =
                    it
            }
        }

        override suspend fun diario(): List<DiarioEntidade> {
            leu("diario")
            return linhasDiario.values.toList()
        }

        override suspend fun diarioOrdenado(): List<DiarioEntidade> = linhasDiario.values.toList()

        override suspend fun salvarCiclos(itens: List<CicloEntidade>) {
            yield()
            itens.forEach {
                linhasCiclo[it.id] =
                    it
            }
        }

        override suspend fun ciclos(): List<CicloEntidade> {
            leu("ciclos")
            val foto = linhasCiclo.values.sortedBy { it.inicioMs }
            yield()
            return foto
        }

        override suspend fun salvarTrechos(itens: List<TrechoEntidade>) {
            itens.forEach {
                linhasTrecho[it.id] =
                    it
            }
        }

        override suspend fun trechos(): List<TrechoEntidade> {
            leu("trechos")
            return linhasTrecho.values.toList()
        }
    }

    private object Mapeador : MapeadorPontosCegos {
        override val catalogo = CATALOGO_PONTOS

        override suspend fun mapear(
            caso: Caso,
            sessao: SessaoAnalise,
        ) = MapaPontosCegos(caso.id, sessao.id, emptyList(), emptyList(), emptyList(), 1)
    }

    private val casos = Casos()
    private val sessoes = Sessoes()
    private val conversas = Conversas()
    private val tabelas = Tabelas()

    private fun servico() =
        ServicoProgressoPadrao(ArquivoProgressoRoom(tabelas), casos, sessoes, conversas, Mapeador, {
            agora
        }, zona)

    private fun linha(
        em: Long,
        peloUsuario: Boolean,
    ) = novoCiclo(em, zona)
        .let {
            CicloEntidade(it.inicioMs.toString(), it.inicioMs, it.fimMs, peloUsuario)
        }.also { tabelas.linhasCiclo[it.id] = it }

    private fun analiseAvaliada(
        id: String,
        em: Long,
    ) = SessaoAnalise(
        id,
        "c-$id",
        criadaEm = 1,
        atualizadaEm = 1,
        avaliacao =
            Avaliacao(
                emptyList(),
                0,
                emptyList(),
                emptyList(),
                emptyList(),
                emptyList(),
                em,
            ),
    )

    private fun metricasDoCiclo(em: Long = agora): MetricasCiclo {
        val ciclo = novoCiclo(em, zona)
        return metricasD9(
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            em,
            zona,
            emptyMap(),
            ciclo,
        ).ciclo!!
    }

    private fun comSemanas(vararg naFaixa: Int): MetricasCiclo {
        val m = metricasDoCiclo()
        val semanas = m.semanas.mapIndexed { i, s -> s.copy(sessoesNaFaixa = naFaixa[i]) }
        return m.copy(
            semanas = semanas,
            semanasComHabito =
                semanas.count {
                    it.sessoesNaFaixa >=
                        META_SESSOES_SEMANA
                },
        )
    }

    private fun meta(
        m: MetricasCiclo,
        nome: String,
        em: Long,
    ) = resultadoDasMetas(m, em).first {
        it.nome ==
            nome
    }

    // --- início ---

    @Test fun treinoLivreNaoCriaCiclo() =
        runBlocking {
            val servico = servico()
            servico.registrarTrecho("s1", TrechoAtivo(agora, agora + 60_000))
            servico.aposConversa(
                SessaoConversa(
                    "v1",
                    "c1",
                    criadaEm = 1,
                    atualizadaEm = 1,
                    avaliacao =
                        AvaliacaoConversa(
                            emptyList(),
                            50,
                            "",
                            listOf(ComentarioReplay("m1", TipoComentario.PONTO_FRACO, "Faltou o prazo")),
                            agora,
                        ),
                ),
            )
            assertTrue(tabelas.linhasCiclo.isEmpty())
            assertEquals(1, tabelas.linhasTrecho.size) // o tempo ativo continua guardado
            assertNull(servico.metricas(agora).ciclo)
        }

    @Test fun inicioExplicitoCria28DiasAPartirDoDiaLocal() =
        runBlocking {
            val servico = servico()
            val ciclo = servico.iniciarCiclo(agora)
            assertEquals(novoCiclo(agora, zona).copy(iniciadoPeloUsuario = true), ciclo)
            assertTrue(
                tabelas.linhasCiclo.values
                    .single()
                    .iniciadoPeloUsuario,
            )
            assertEquals(ciclo, servico.metricas(agora).ciclo!!.ciclo)
            assertEquals(
                ciclo,
                servico
                    .resumoInicio(agora)
                    .metricas.ciclo!!
                    .ciclo,
            )
        }

    @Test fun toqueDuploEChamadasSimultaneasDevolvemOMesmoCiclo() =
        runBlocking {
            val servico = servico()
            val simultaneos =
                listOf(
                    async { servico.iniciarCiclo(agora) },
                    async {
                        servico.iniciarCiclo(
                            agora + dia,
                        )
                    },
                ).awaitAll()
            assertEquals(simultaneos[0], simultaneos[1])
            assertEquals(simultaneos[0], servico.iniciarCiclo(agora + 2 * dia))
            assertEquals(1, tabelas.linhasCiclo.size)
        }

    @Test fun cicloAutomaticoAntigoNaoEhOCicloRealNemImpedeIniciar() =
        runBlocking {
            val automatico = linha(agora - 10 * dia, peloUsuario = false)
            val servico = servico()
            assertNull(servico.metricas(agora).ciclo)

            val novo = servico.iniciarCiclo(agora)

            assertEquals(novo, servico.metricas(agora).ciclo!!.ciclo)
            val anterior = servico.ciclosAnteriores(agora).single().ciclo
            assertEquals(automatico.inicioMs, anterior.inicioMs)
            assertEquals(false, anterior.iniciadoPeloUsuario)
        }

    @Test fun automaticoDoMesmoDiaEhPromovido() =
        runBlocking {
            linha(agora, peloUsuario = false)
            val servico = servico()
            servico.iniciarCiclo(agora)
            assertTrue(
                tabelas.linhasCiclo.values
                    .single()
                    .iniciadoPeloUsuario,
            )
            assertTrue(servico.ciclosAnteriores(agora).isEmpty())
        }

    @Test fun reiniciarOProcessoMantemOCiclo() =
        runBlocking {
            val ciclo = servico().iniciarCiclo(agora)
            val depois = servico()
            assertEquals(ciclo, depois.metricas(agora + dia).ciclo!!.ciclo)
            assertEquals(ciclo, depois.iniciarCiclo(agora + dia))
            assertEquals(1, tabelas.linhasCiclo.size)
        }

    @Test fun noDia29OCicloApareceEncerradoEOResumoNaoMudaComAtividadeNova() =
        runBlocking {
            val servico = servico()
            val ciclo = servico.iniciarCiclo(agora)
            sessoes.salvar(analiseAvaliada("dentro", agora + dia))
            servico.registrarDiario("anotação fictícia dentro do ciclo", agora = agora + dia)
            val dia29 = ciclo.fimMs + 60 * 60 * 1000
            val antes = resumoCiclo(servico.metricas(dia29).ciclo!!, dia29, zona)

            sessoes.salvar(analiseAvaliada("depois", dia29))
            servico.registrarTrecho("depois", TrechoAtivo(dia29, dia29 + 15 * 60_000))
            servico.registrarDiario("anotação fictícia depois do ciclo", agora = dia29)
            val depois = servico.metricas(dia29 + dia).ciclo!!

            assertEquals(ciclo, depois.ciclo)
            assertTrue(antes, antes.contains("— encerrado"))
            assertEquals(antes, resumoCiclo(depois, dia29 + dia, zona))
        }

    @Test fun cicloEncerradoPermiteIniciarOutroEPassaParaOsAnteriores() =
        runBlocking {
            val servico = servico()
            val primeiro = servico.iniciarCiclo(agora)
            val segundo = servico.iniciarCiclo(primeiro.fimMs)
            assertEquals(primeiro.fimMs, segundo.inicioMs)
            assertEquals(segundo, servico.metricas(primeiro.fimMs).ciclo!!.ciclo)
            assertEquals(listOf(primeiro), servico.ciclosAnteriores(primeiro.fimMs).map { it.ciclo })
        }

    @Test fun ciclosAnterioresLeCadaFonteUmaVezEOrdenaDoMaisRecente() =
        runBlocking {
            linha(agora - 200 * dia, peloUsuario = false)
            linha(agora - 100 * dia, peloUsuario = true)
            linha(agora - 50 * dia, peloUsuario = false)
            linha(agora - dia, peloUsuario = true)
            val anteriores = servico().ciclosAnteriores(agora)
            assertEquals(
                listOf(agora - 50 * dia, agora - 100 * dia, agora - 200 * dia).map {
                    novoCiclo(it, zona).inicioMs
                },
                anteriores.map { it.ciclo.inicioMs },
            )
            assertEquals(listOf(1, 1, 1), listOf(casos.leituras, sessoes.leituras, conversas.leituras))
            assertEquals(
                mapOf("mapas" to 1, "diario" to 1, "ciclos" to 1, "trechos" to 1),
                tabelas.leituras,
            )
        }

    // --- estados das metas ---

    @Test fun habitoSoViraNaoAtingidoQuandoInalcancavel() {
        val zerado = comSemanas(0, 0, 0, 0)
        val fimSemana1 = zerado.semanas[0].fimMs
        assertEquals(StatusMeta.EM_ANDAMENTO, meta(zerado, "Hábito", fimSemana1 - 1).status)
        assertEquals(StatusMeta.NAO_ATINGIDA, meta(zerado, "Hábito", fimSemana1).status)
        // Semana 1 cumprida e semana 2 ainda aberta: continua possível.
        val primeira = comSemanas(3, 0, 0, 0)
        assertEquals(StatusMeta.EM_ANDAMENTO, meta(primeira, "Hábito", fimSemana1).status)
        assertEquals(
            StatusMeta.NAO_ATINGIDA,
            meta(primeira, "Hábito", primeira.semanas[1].fimMs).status,
        )
        // Quatro semanas cumpridas valem antes do fim do ciclo.
        val completo = comSemanas(3, 3, 3, 3)
        assertEquals(StatusMeta.ATINGIDA, meta(completo, "Hábito", completo.ciclo.fimMs - 1).status)
    }

    @Test fun pontosCegosMostramQuantosFaltamAntesDoFim() {
        val base = metricasDoCiclo()

        fun com(
            semana1: Int,
            semana4: Int,
        ) = base.copy(
            recorrencia =
                base.recorrencia.copy(
                    casosNovosAteSemana1 = semana1,
                    casosNovosAteSemana4 = semana4,
                ),
        )
        val fim = base.ciclo.fimMs
        val fimSemana1 = base.semanas[0].fimMs

        val faltamTres = meta(com(7, 7), "Pontos cegos", fim - 1)
        assertEquals(StatusMeta.EM_ANDAMENTO, faltamTres.status)
        assertEquals("Faltam 3 casos novos com mapa", faltamTres.detalhe)
        assertEquals("Falta 1 caso novo com mapa", meta(com(9, 9), "Pontos cegos", fim - 1).detalhe)
        assertEquals(StatusMeta.EM_ANDAMENTO, meta(com(10, 12), "Pontos cegos", fim - 1).status)
        // Semana 1 aberta sem caso: ainda dá tempo. Fechada sem caso: não há com o que comparar.
        assertEquals(
            StatusMeta.EM_ANDAMENTO,
            meta(com(0, 0), "Pontos cegos", fimSemana1 - 1).status,
        )
        assertEquals(
            StatusMeta.AMOSTRA_INSUFICIENTE,
            meta(com(0, 0), "Pontos cegos", fimSemana1).status,
        )
        assertEquals(StatusMeta.AMOSTRA_INSUFICIENTE, meta(com(7, 7), "Pontos cegos", fim).status)
    }

    @Test fun contraprovaEDiarioFicamEmAndamentoAteOFim() {
        val m = metricasDoCiclo()
        val fim = m.ciclo.fimMs
        val parcial = m.copy(contraprova = ContraprovaCiclo(3, 3, 2))
        val contraprova = meta(parcial, "Contraprova", fim - 1)
        assertEquals(StatusMeta.EM_ANDAMENTO, contraprova.status)
        assertTrue(contraprova.detalhe, contraprova.detalhe.contains("2 de 3 casos"))
        assertEquals(StatusMeta.AMOSTRA_INSUFICIENTE, meta(parcial, "Contraprova", fim).status)

        assertEquals(StatusMeta.EM_ANDAMENTO, meta(m, "Diário", fim - 1).status)
        assertEquals(StatusMeta.NAO_ATINGIDA, meta(m, "Diário", fim).status)
        assertEquals(
            StatusMeta.ATINGIDA,
            meta(m.copy(entradasDiario = 1), "Diário", fim - 1).status,
        )
    }

    @Test fun semanaFuturaEResumoEmAndamento() {
        val m = metricasDoCiclo()
        assertEquals(
            "Semana 2: Ainda não começou",
            textoSemana(m.semanas[1], m.semanas[0].fimMs - 1),
        )
        assertTrue(textoSemana(m.semanas[1], m.semanas[1].inicioMs).contains("na faixa"))
        val resumo = resumoCiclo(m, agora, zona)
        assertTrue(resumo, resumo.contains("— em andamento"))
        assertTrue(resumo, resumo.contains("Hábito: em andamento"))
        assertTrue(resumo, resumo.contains("Semana 4: Ainda não começou"))
    }
}
