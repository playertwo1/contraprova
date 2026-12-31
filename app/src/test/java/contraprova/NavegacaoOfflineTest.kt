package contraprova

import androidx.lifecycle.SavedStateHandle
import contraprova.analise.ArquivoSessoes
import contraprova.analise.Etapa
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasos
import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.SessaoConversa
import contraprova.dados.ConfigApp
import contraprova.progresso.MetricasD9
import contraprova.progresso.ResumoInicio
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NavegacaoOfflineTest {
    @Test
    fun primeiraDecisaoSoNoInicioSemNotificacaoContaCasoOuFlagAnterior() {
        assertTrue(deveMostrarPrimeiraDecisao(Rota.INICIO, null, false, false, false))
        assertFalse(deveMostrarPrimeiraDecisao(Rota.CLIENTES, null, false, false, false))
        assertFalse(deveMostrarPrimeiraDecisao(Rota.PRIMEIRA_DECISAO, null, false, false, false))
        assertFalse(deveMostrarPrimeiraDecisao(Rota.ANALISE, null, false, false, false))
        assertFalse(deveMostrarPrimeiraDecisao(Rota.INICIO, Rota.INICIO, false, false, false))
        assertFalse(deveMostrarPrimeiraDecisao(Rota.INICIO, null, true, false, false))
        assertFalse(deveMostrarPrimeiraDecisao(Rota.INICIO, null, false, true, false))
        assertFalse(deveMostrarPrimeiraDecisao(Rota.INICIO, null, false, false, true))
    }

    @Test
    fun configuracaoAntigaLePrimeiraDecisaoComoNaoVista() {
        val antiga = Json.decodeFromString(ConfigApp.serializer(), """{"lembreteHora":17}""")
        assertEquals(17, antiga.lembreteHora)
        assertFalse(antiga.primeiraDecisaoVista)
        val salva = Json.encodeToString(ConfigApp.serializer(), antiga.copy(primeiraDecisaoVista = true))
        assertTrue(Json.decodeFromString(ConfigApp.serializer(), salva).primeiraDecisaoVista)
    }

    @Test
    fun rotasOfflineContinuamAcessiveisQuandoDesconectada() {
        val rotasOffline =
            listOf(
                Rota.INICIO,
                Rota.CASOS_REFERENCIA,
                Rota.EXERCICIOS_RAPIDOS,
                Rota.DOSSIÊ,
                Rota.CASOS,
                Rota.CLIENTES,
                Rota.PRIMEIRA_DECISAO,
                Rota.PROGRESSO,
                Rota.DIARIO,
                Rota.REVISOES,
                Rota.AJUSTES,
                Rota.LABORATORIO,
                Rota.TREINO,
                Rota.CONTA,
            )

        rotasOffline.forEach { rota ->
            assertEquals(
                rota,
                resolverRotaParaEstadoConta(rota, conectada = false, laboratorioDisponivel = true),
            )
            assertEquals(
                rota,
                resolverRotaParaEstadoConta(rota, conectada = true, laboratorioDisponivel = true),
            )
        }
    }

    @Test
    fun laboratorioRedirecionaParaAjustesQuandoBuildRelease() {
        assertEquals(
            Rota.AJUSTES,
            resolverRotaParaEstadoConta(Rota.LABORATORIO, conectada = true, laboratorioDisponivel = false),
        )
        assertEquals(
            Rota.AJUSTES,
            resolverRotaParaEstadoConta(Rota.LABORATORIO, conectada = false, laboratorioDisponivel = false),
        )
        assertEquals(
            Rota.LABORATORIO,
            resolverRotaParaEstadoConta(Rota.LABORATORIO, conectada = true, laboratorioDisponivel = true),
        )
        assertEquals(
            Rota.LABORATORIO,
            resolverRotaParaEstadoConta(Rota.LABORATORIO, conectada = false, laboratorioDisponivel = true),
        )
    }

    @Test
    fun restaurarRotaLaboratorioEmReleaseCaiParaAjustes() =
        runTest {
            val vm =
                NavegacaoViewModel(
                    SavedStateHandle(
                        mapOf("navegacao.rota" to Rota.LABORATORIO.name),
                    ),
                )
            var rotaEfetiva: Rota? = null

            vm.restaurar(this, CasosFalsos(), SessoesFalsas(), ConversasFalsas()) { rota, _, _, _ ->
                rotaEfetiva =
                    resolverRotaParaEstadoConta(
                        rota,
                        conectada = true,
                        laboratorioDisponivel = false,
                    )
            }
            advanceUntilIdle()

            assertEquals(Rota.AJUSTES, rotaEfetiva)
            assertFalse(vm.estado.value.carregando)
        }

    @Test
    fun resultadoSalvoAbreSemContaMasAcaoDeIaNao() {
        listOf(Rota.ANALISE, Rota.MAPA, Rota.RESULTADO_CONVERSA, Rota.REPLAY).forEach { rota ->
            assertEquals(rota, resolverRotaParaEstadoConta(rota, conectada = false, resultadoSalvo = true))
        }
        listOf(Rota.NOVO_CASO, Rota.TESTE_IA, Rota.PERSONA, Rota.CONVERSA).forEach { rota ->
            assertEquals(Rota.INICIO, resolverRotaParaEstadoConta(rota, conectada = false, resultadoSalvo = true))
        }
    }

    @Test
    fun rotasQueExigemIaVoltamParaInicioQuandoDesconectada() {
        val rotasIa =
            listOf(
                Rota.NOVO_CASO,
                Rota.TESTE_IA,
                Rota.ANALISE,
                Rota.MAPA,
                Rota.PERSONA,
                Rota.CONVERSA,
                Rota.RESULTADO_CONVERSA,
                Rota.REPLAY,
            )

        rotasIa.forEach { rota ->
            assertEquals(Rota.INICIO, resolverRotaParaEstadoConta(rota, conectada = false))
            assertEquals(rota, resolverRotaParaEstadoConta(rota, conectada = true))
        }
    }

    @Test
    fun restaurarRotaOfflineDesconectadaMantemDossieECaso() =
        runTest {
            val caso = casoFicticio("ref-01")
            val vm =
                NavegacaoViewModel(
                    SavedStateHandle(
                        mapOf(
                            "navegacao.rota" to Rota.DOSSIÊ.name,
                            "navegacao.caso" to caso.id,
                        ),
                    ),
                )
            var rotaEfetiva: Rota? = null
            var casoRestaurado: Caso? = null

            vm.restaurar(this, CasosFalsos(caso), SessoesFalsas(), ConversasFalsas()) { rota, c, _, _ ->
                rotaEfetiva = resolverRotaParaEstadoConta(rota, conectada = false)
                casoRestaurado = if (rotaEfetiva == rota) c else null
            }
            advanceUntilIdle()

            assertEquals(Rota.DOSSIÊ, rotaEfetiva)
            assertEquals(caso, casoRestaurado)
            assertFalse(vm.estado.value.carregando)
        }

    @Test
    fun restaurarRotaDeIaDesconectadaCaiParaInicio() =
        runTest {
            val caso = casoFicticio("caso-ia")
            val sessao =
                SessaoAnalise("analise-1", caso.id, Etapa.INVESTIGACAO, criadaEm = 1, atualizadaEm = 1)
            val vm =
                NavegacaoViewModel(
                    SavedStateHandle(
                        mapOf(
                            "navegacao.rota" to Rota.ANALISE.name,
                            "navegacao.caso" to caso.id,
                            "navegacao.analise" to sessao.id,
                        ),
                    ),
                )
            var rotaEfetiva: Rota? = null
            var casoRestaurado: Caso? = null

            vm.restaurar(this, CasosFalsos(caso), SessoesFalsas(sessao), ConversasFalsas()) {
                rota,
                c,
                _,
                _,
                ->
                rotaEfetiva = resolverRotaParaEstadoConta(rota, conectada = false)
                casoRestaurado = if (rotaEfetiva == rota) c else null
            }
            advanceUntilIdle()

            assertEquals(Rota.INICIO, rotaEfetiva)
            assertEquals(null, casoRestaurado)
            assertFalse(vm.estado.value.carregando)
        }

    @Test
    fun concluirLoginComAcaoPendenteRetomaFluxoDeIa() {
        val caso = casoFicticio("ref-02")
        val acao = AcaoIaPendente.IniciarAnalise(caso)

        val retorno =
            resolverAposConclusaoConta(
                estavaConectada = false,
                agoraConectada = true,
                rotaAnterior = Rota.DOSSIÊ,
                acaoPendente = acao,
            )

        assertEquals(RetornoConta.RetomarAcao(acao), retorno)
    }

    @Test
    fun concluirLoginSemAcaoPendenteVoltaParaRotaAnterior() {
        val retorno =
            resolverAposConclusaoConta(
                estavaConectada = false,
                agoraConectada = true,
                rotaAnterior = Rota.AJUSTES,
                acaoPendente = null,
            )

        assertEquals(RetornoConta.Navegar(Rota.AJUSTES), retorno)
    }

    @Test
    fun sairDaContaRetornaParaInicioEmModoOffline() {
        val retorno =
            resolverAposConclusaoConta(
                estavaConectada = true,
                agoraConectada = false,
                rotaAnterior = Rota.AJUSTES,
                acaoPendente = null,
            )

        assertEquals(RetornoConta.Navegar(Rota.INICIO), retorno)
    }

    @Test
    fun voltarDaContaDesconectadaPreservaRotaOfflineEFallbackParaIa() {
        assertEquals(Rota.DOSSIÊ, resolverAoVoltarDaConta(Rota.DOSSIÊ, conectada = false))
        assertEquals(Rota.TREINO, resolverAoVoltarDaConta(Rota.TREINO, conectada = false))
        assertEquals(Rota.AJUSTES, resolverAoVoltarDaConta(Rota.AJUSTES, conectada = false))
        assertEquals(Rota.INICIO, resolverAoVoltarDaConta(Rota.ANALISE, conectada = false))
        assertEquals(Rota.INICIO, resolverAoVoltarDaConta(Rota.NOVO_CASO, conectada = false))
    }

    @Test
    fun acoesPendentesDeIaFornecemTituloEDescricaoClaros() {
        val caso = casoFicticio("ref-03")
        val acoes =
            listOf(
                AcaoIaPendente.NovoCaso,
                AcaoIaPendente.GerarCasoTreino(Nivel.INTERMEDIARIO),
                AcaoIaPendente.IniciarAnalise(caso),
                AcaoIaPendente.IniciarConversa(caso),
                AcaoIaPendente.TestarIa,
            )

        acoes.forEach { acao ->
            assertTrue(acao.titulo.isNotBlank())
            assertTrue(acao.descricao.isNotBlank())
        }
    }

    @Test
    fun casoDestaqueInicioPrefereCasoDoDiaECaiParaPrimeiroRecenteOuNulo() {
        val caso1 = casoFicticio("c1")
        val caso2 = casoFicticio("c2")

        assertEquals(
            caso2,
            casoDestaqueInicio(
                ResumoInicio(
                    casos = listOf(caso1, caso2),
                    metricas = MetricasD9(0, 3),
                    revisoesPendentes = 0,
                    casoDoDia = caso2,
                ),
            ),
        )
        assertEquals(
            caso1,
            casoDestaqueInicio(
                ResumoInicio(
                    casos = listOf(caso1, caso2),
                    metricas = MetricasD9(0, 3),
                    revisoesPendentes = 0,
                    casoDoDia = null,
                ),
            ),
        )
        assertEquals(
            null,
            casoDestaqueInicio(
                ResumoInicio(
                    casos = emptyList(),
                    metricas = MetricasD9(0, 3),
                    revisoesPendentes = 0,
                    casoDoDia = null,
                ),
            ),
        )
    }

    private class CasosFalsos(
        vararg casos: Caso,
    ) : ArquivoCasos {
        private val dados = casos.associateBy { it.id }

        override suspend fun salvar(caso: Caso) = Unit

        override suspend fun buscar(id: String) = dados[id]

        override suspend fun listar() = dados.values.toList()

        override suspend fun marcarFraco(
            id: String,
            motivo: String,
            agora: Long,
        ) = Unit
    }

    private class SessoesFalsas(
        vararg sessoes: SessaoAnalise,
    ) : ArquivoSessoes {
        private val dados = sessoes.associateBy { it.id }

        override suspend fun salvar(sessao: SessaoAnalise) = Unit

        override suspend fun buscar(id: String) = dados[id]

        override suspend fun listar() = dados.values.toList()

        override suspend fun doCaso(casoId: String) = dados.values.firstOrNull { it.casoId == casoId }
    }

    private class ConversasFalsas(
        vararg sessoes: SessaoConversa,
    ) : ArquivoConversas {
        private val dados = sessoes.associateBy { it.id }

        override suspend fun salvar(sessao: SessaoConversa) = Unit

        override suspend fun buscar(id: String) = dados[id]

        override suspend fun listar() = dados.values.toList()

        override suspend fun doCaso(casoId: String) = dados.values.firstOrNull { it.casoId == casoId }
    }

    private fun casoFicticio(id: String) =
        Caso(
            id = id,
            empresa =
                Empresa(
                    "Oficina Modelo",
                    "Modelo Ltda.",
                    "Serviços",
                    "BH/MG",
                    2012,
                    8,
                    "Empresa fictícia",
                ),
            nivel = Nivel.INICIANTE,
            incomum = false,
            pedido = Pedido("Capital de giro", 50_000, 12, "Reforço de caixa", 0),
            dre = Dre("2025", 100_000, 0, 100_000, 50_000, 20_000, 30_000, 0, 0, 30_000),
            balanco = Balanco("2025", 10, 10, 20, 10, 0, 10, 20, 30, 20, 0),
            fluxo = FluxoCaixa("2025", 30_000, 0, 0),
            dividas = emptyList(),
            garantias = emptyList(),
            documentosFaltantes = emptyList(),
            fatosOcultos = emptyList(),
            criadoEm = 1,
        )
}
