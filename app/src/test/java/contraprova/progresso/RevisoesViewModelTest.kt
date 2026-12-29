package contraprova.progresso

import contraprova.analise.ArquivoSessoes
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.SessaoConversa
import contraprova.rotuloEntradaRevisoes
import contraprova.ui.EstadoTela
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class RevisoesViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val diaMs = 24L * 60 * 60 * 1000

    @Before fun configurarMain() {
        Dispatchers.setMain(dispatcher)
    }

    @After fun restaurarMain() {
        Dispatchers.resetMain()
    }

    @Test fun cargaInicialCarregaFilasSemRecarregarEmChamadaRepetida() =
        runTest(dispatcher) {
            val servico =
                ServicoRevisoesTeste(
                    iniciais =
                        listOf(
                            item("p1", proximaEm = 1_000L),
                            item("f1", proximaEm = 10_000L + diaMs),
                            item("s1", proximaEm = 2_000L, suspenso = true),
                        ),
                )
            val modelo = RevisoesViewModel(servico, agora = { servico.agora }, zona = ZoneOffset.UTC)
            advanceUntilIdle()

            val sucesso = modelo.estado.value.estadoTela as EstadoTela.Sucesso
            assertEquals(listOf("p1"), sucesso.dados.pendentes.map { it.id })
            assertEquals(listOf("f1"), sucesso.dados.proximas.map { it.id })
            assertEquals(listOf("s1"), sucesso.dados.suspensas.map { it.id })
            assertEquals(1, servico.chamadasPendentes)

            // Recriar a tela com o mesmo ViewModel não recarrega do serviço.
            modelo.carregarSeNecessario()
            advanceUntilIdle()
            assertEquals(1, servico.chamadasPendentes)

            // Somente após invalidar explícito ocorre nova carga.
            modelo.invalidar()
            modelo.carregarSeNecessario()
            advanceUntilIdle()
            assertEquals(2, servico.chamadasPendentes)
        }

    @Test fun responderAtualizaFilaRetencaoEDesfazerRestauraCartaoERevelacao() =
        runTest(dispatcher) {
            val p1 = item("p1", proximaEm = 1_000L)
            val servico = ServicoRevisoesTeste(listOf(p1))
            val modelo = RevisoesViewModel(servico, agora = { servico.agora }, zona = ZoneOffset.UTC)
            advanceUntilIdle()

            modelo.responder(p1, FilaRevisao.PENDENTES, RespostaRevisao.ACERTEI)
            advanceUntilIdle()

            val estadoAposResposta = modelo.estado.value
            val dadosAposResposta = (estadoAposResposta.estadoTela as EstadoTela.Sucesso).dados
            assertTrue(dadosAposResposta.pendentes.isEmpty())
            assertEquals(listOf("p1"), dadosAposResposta.proximas.map { it.id })
            assertEquals(1, dadosAposResposta.retencao.acertei)
            assertEquals(false, estadoAposResposta.eventoRevelacao?.revelar)
            assertEquals("p1", estadoAposResposta.eventoRevelacao?.itemId)
            val desfazer = estadoAposResposta.desfazerPendente
            assertNotNull(desfazer)
            assertEquals("Resposta registrada · Acertei", desfazer?.mensagemSnackbar)
            assertEquals(1, servico.chamadasPendentes)

            modelo.desfazer(desfazer!!.id)
            advanceUntilIdle()

            val estadoAposDesfazer = modelo.estado.value
            val dadosAposDesfazer = (estadoAposDesfazer.estadoTela as EstadoTela.Sucesso).dados
            assertEquals(listOf("p1"), dadosAposDesfazer.pendentes.map { it.id })
            assertTrue(dadosAposDesfazer.proximas.isEmpty())
            assertEquals(0, dadosAposDesfazer.retencao.total)
            assertNull(estadoAposDesfazer.desfazerPendente)
            assertEquals(true, estadoAposDesfazer.eventoRevelacao?.revelar)
            assertEquals("p1", estadoAposDesfazer.eventoRevelacao?.itemId)
            assertEquals(1, servico.chamadasPendentes)
        }

    @Test fun segundaMutacaoSubstituiDesfazerAnteriorLimpo() =
        runTest(dispatcher) {
            val p1 = item("p1", proximaEm = 1_000L)
            val p2 = item("p2", proximaEm = 2_000L)
            val servico = ServicoRevisoesTeste(listOf(p1, p2))
            val modelo = RevisoesViewModel(servico, agora = { servico.agora }, zona = ZoneOffset.UTC)
            advanceUntilIdle()

            modelo.adiar(p1, FilaRevisao.PENDENTES)
            advanceUntilIdle()
            val primeiroDesfazer = modelo.estado.value.desfazerPendente!!
            assertEquals("p1", primeiroDesfazer.snapshot.id)

            modelo.alternarSuspensao(p2, FilaRevisao.PENDENTES, suspender = true)
            advanceUntilIdle()
            val segundoDesfazer = modelo.estado.value.desfazerPendente!!
            assertEquals("p2", segundoDesfazer.snapshot.id)
            assertEquals("Revisão suspensa", segundoDesfazer.mensagemSnackbar)

            // Dispensar o id antigo não apaga o desfazer mais recente.
            modelo.dispensarDesfazer(primeiroDesfazer.id)
            assertEquals(
                segundoDesfazer.id,
                modelo.estado.value.desfazerPendente
                    ?.id,
            )

            modelo.excluir(p2.copy(suspenso = true), FilaRevisao.SUSPENSAS)
            advanceUntilIdle()
            val terceiroDesfazer = modelo.estado.value.desfazerPendente!!
            assertEquals("Revisão excluída", terceiroDesfazer.mensagemSnackbar)
            val dados = (modelo.estado.value.estadoTela as EstadoTela.Sucesso).dados
            assertTrue(dados.suspensas.isEmpty())
        }

    @Test fun erroEmMutacaoEErroEmDesfazerPersistemAteDispensar() =
        runTest(dispatcher) {
            val p1 = item("p1", proximaEm = 1_000L)
            val servico = ServicoRevisoesTeste(listOf(p1), falharResposta = true)
            val modelo = RevisoesViewModel(servico, agora = { servico.agora }, zona = ZoneOffset.UTC)
            advanceUntilIdle()

            modelo.responder(p1, FilaRevisao.PENDENTES, RespostaRevisao.ACERTEI)
            advanceUntilIdle()

            assertEquals(
                "Não foi possível salvar sua resposta. Tente novamente.",
                modelo.estado.value.erroAcao,
            )
            assertFalse("p1" in modelo.estado.value.gravando)
            assertNull(modelo.estado.value.desfazerPendente)

            modelo.dispensarErroAcao()
            assertNull(modelo.estado.value.erroAcao)

            servico.falharResposta = false
            servico.falharRestaurar = true
            modelo.responder(p1, FilaRevisao.PENDENTES, RespostaRevisao.ACERTEI)
            advanceUntilIdle()
            val desfazerId =
                modelo.estado.value.desfazerPendente!!
                    .id

            modelo.desfazer(desfazerId)
            advanceUntilIdle()
            assertEquals(
                "Não foi possível desfazer a resposta. Tente novamente.",
                modelo.estado.value.erroAcao,
            )
            assertFalse("p1" in modelo.estado.value.gravando)
        }

    @Test fun falhaNaCargaInicialPermiteTentarNovamente() =
        runTest(dispatcher) {
            val p1 = item("p1", proximaEm = 1_000L)
            val servico = ServicoRevisoesTeste(listOf(p1), falharCarga = true)
            val modelo = RevisoesViewModel(servico, agora = { servico.agora }, zona = ZoneOffset.UTC)
            advanceUntilIdle()

            assertTrue(modelo.estado.value.estadoTela is EstadoTela.Erro)

            servico.falharCarga = false
            modelo.tentarNovamente()
            advanceUntilIdle()

            val sucesso = modelo.estado.value.estadoTela as EstadoTela.Sucesso
            assertEquals(listOf("p1"), sucesso.dados.pendentes.map { it.id })
        }

    @Test fun rotulosEntradaRevisoesTitulosECtaEstudarProximas() {
        assertNull(rotuloEntradaRevisoes(ResumoInicio()))
        assertEquals(
            "Revisões pendentes (2)",
            rotuloEntradaRevisoes(
                ResumoInicio(revisoesPendentes = 2, revisoesProximas = 3, revisoesSuspensas = 1),
            ),
        )
        assertEquals(
            "Revisões · 3 próximas",
            rotuloEntradaRevisoes(
                ResumoInicio(revisoesPendentes = 0, revisoesProximas = 3, revisoesSuspensas = 1),
            ),
        )
        assertEquals(
            "Revisões · 1 suspensas",
            rotuloEntradaRevisoes(
                ResumoInicio(revisoesPendentes = 0, revisoesProximas = 0, revisoesSuspensas = 1),
            ),
        )

        assertEquals("Revisões pendentes", tituloFilaRevisao(FilaRevisao.PENDENTES))
        assertEquals("Próximas revisões", tituloFilaRevisao(FilaRevisao.PROXIMAS))
        assertEquals("Revisões suspensas", tituloFilaRevisao(FilaRevisao.SUSPENSAS))

        assertEquals("Estudar próximas (3 dias)", rotuloEstudarProximas(true))
        assertEquals("Estudar próximas", rotuloEstudarProximas(false))
    }

    @Test fun resumoInicioServicoPadraoExpoeContagensDePendentesProximasESuspensas() =
        runTest(dispatcher) {
            val agora = 10_000L
            val arquivo =
                ArquivoProgressoMemoria(
                    revisoes =
                        listOf(
                            item("p1", proximaEm = 5_000L),
                            item("f1", proximaEm = agora + diaMs),
                            item("f2", proximaEm = agora + 5 * diaMs),
                            item("s1", proximaEm = 5_000L, suspenso = true),
                            item("c1", proximaEm = 5_000L, concluido = true),
                        ),
                )
            val servico =
                ServicoProgressoPadrao(
                    arquivo = arquivo,
                    casos = ArquivoCasosVazio,
                    sessoes = ArquivoSessoesVazio,
                    conversas = ArquivoConversasVazio,
                    mapeador =
                        object : MapeadorPontosCegos {
                            override val catalogo: List<PontoChave> = emptyList()

                            override suspend fun mapear(
                                caso: Caso,
                                sessao: SessaoAnalise,
                            ): MapaPontosCegos = error("Não esperado")
                        },
                    agora = { agora },
                    zona = ZoneOffset.UTC,
                )

            val resumo = servico.resumoInicio(agora)
            assertEquals(1, resumo.revisoesPendentes)
            assertEquals(2, resumo.revisoesProximas)
            assertEquals(1, resumo.revisoesSuspensas)
        }

    private fun item(
        id: String,
        proximaEm: Long,
        suspenso: Boolean = false,
        concluido: Boolean = false,
        origem: OrigemRevisao = OrigemRevisao.PONTO_CEGO,
    ) = ItemRevisao(
        id = id,
        origem = origem,
        referencia = "s1:concentracao_clientes",
        texto = "Explicação $id",
        etapa = 0,
        proximaEm = proximaEm,
        suspenso = suspenso,
        concluido = concluido,
    )

    private class ServicoRevisoesTeste(
        iniciais: List<ItemRevisao>,
        var falharCarga: Boolean = false,
        var falharResposta: Boolean = false,
        var falharRestaurar: Boolean = false,
    ) : ServicoProgresso {
        private val itens = iniciais.associateBy { it.id }.toMutableMap()
        var agora: Long = 10_000L
        var chamadasPendentes: Int = 0

        override suspend fun metricas(agora: Long): MetricasD9 = MetricasD9(0, 3)

        override suspend fun revisoesPendentes(agora: Long): List<ItemRevisao> {
            chamadasPendentes++
            if (falharCarga) throw IllegalStateException("falha carga")
            return pendentes(itens.values.toList(), this.agora)
        }

        override suspend fun revisoesProximas(
            agora: Long,
            ate: Long?,
        ): List<ItemRevisao> = proximas(itens.values.toList(), this.agora, ate)

        override suspend fun revisoesSuspensas(): List<ItemRevisao> = suspensas(itens.values.toList())

        override suspend fun concluirRevisao(
            id: String,
            agora: Long,
        ) = Unit

        override suspend fun responderRevisao(
            id: String,
            resposta: RespostaRevisao,
            agora: Long,
            permitirAntecipada: Boolean,
            estadoEsperado: EstadoEsperadoRevisao?,
        ) {
            if (falharResposta) throw IllegalStateException("falha responder")
            itens[id]?.let { itens[id] = responder(it, resposta, this.agora) }
        }

        override suspend fun adiarRevisaoParaAmanha(
            id: String,
            agora: Long,
        ) {
            itens[id]?.let { itens[id] = adiarParaAmanha(it, this.agora, ZoneOffset.UTC) }
        }

        override suspend fun suspenderRevisao(
            id: String,
            suspenso: Boolean,
            agora: Long,
        ) {
            itens[id]?.let { itens[id] = alternarSuspensao(it, suspenso, this.agora) }
        }

        override suspend fun excluirRevisao(id: String) {
            itens.remove(id)
        }

        override suspend fun restaurarRevisao(item: ItemRevisao) {
            if (falharRestaurar) throw IllegalStateException("falha restaurar")
            itens[item.id] = item
        }

        override suspend fun retencaoRevisoes(): RetencaoRevisao = retencaoDe(itens.values.toList())

        override suspend fun registrarDiario(
            texto: String,
            pontoId: String?,
            agora: Long,
        ) = Unit

        override suspend fun diario(): List<EntradaDiario> = emptyList()

        override suspend fun aposAnalise(
            caso: Caso,
            sessao: SessaoAnalise,
        ): MapaPontosCegos = throw UnsupportedOperationException()

        override suspend fun aposConversa(sessao: SessaoConversa) = Unit

        override suspend fun mapaDaSessao(
            sessaoId: String,
            sessaoAtualizadaEm: Long?,
        ): MapaPontosCegos? = null
    }

    private class ArquivoProgressoMemoria(
        private val revisoes: List<ItemRevisao>,
    ) : ArquivoProgresso {
        override suspend fun mapas(): List<MapaPontosCegos> = emptyList()

        override suspend fun salvarMapa(mapa: MapaPontosCegos) = Unit

        override suspend fun revisoes(): List<ItemRevisao> = revisoes

        override suspend fun salvarRevisoes(itens: List<ItemRevisao>) = Unit

        override suspend fun diario(): List<EntradaDiario> = emptyList()

        override suspend fun salvarDiario(entradas: List<EntradaDiario>) = Unit

        override suspend fun ciclos(): List<CicloProgresso> = emptyList()

        override suspend fun salvarCiclos(itens: List<CicloProgresso>) = Unit

        override suspend fun trechos(): Map<String, List<TrechoAtivo>> = emptyMap()

        override suspend fun salvarTrecho(
            sessaoId: String,
            trecho: TrechoAtivo,
        ) = Unit
    }

    private object ArquivoCasosVazio : ArquivoCasos {
        override suspend fun listar(): List<Caso> = emptyList()

        override suspend fun buscar(id: String): Caso? = null

        override suspend fun salvar(caso: Caso) = Unit

        override suspend fun marcarFraco(
            id: String,
            motivo: String,
            agora: Long,
        ) = Unit
    }

    private object ArquivoSessoesVazio : ArquivoSessoes {
        override suspend fun listar(): List<SessaoAnalise> = emptyList()

        override suspend fun doCaso(casoId: String): SessaoAnalise? = null

        override suspend fun buscar(id: String): SessaoAnalise? = null

        override suspend fun salvar(sessao: SessaoAnalise) = Unit
    }

    private object ArquivoConversasVazio : ArquivoConversas {
        override suspend fun listar(): List<SessaoConversa> = emptyList()

        override suspend fun doCaso(casoId: String): SessaoConversa? = null

        override suspend fun buscar(id: String): SessaoConversa? = null

        override suspend fun salvar(sessao: SessaoConversa) = Unit
    }
}
