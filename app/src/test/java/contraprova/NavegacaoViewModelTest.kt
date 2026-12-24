package contraprova

import androidx.lifecycle.SavedStateHandle
import contraprova.analise.ArquivoSessoes
import contraprova.analise.Etapa
import contraprova.analise.SessaoAnalise
import contraprova.caso.*
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.SessaoConversa
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NavegacaoViewModelTest {
    @Test fun recriaEstadoPersistidoEConservaSomenteIdsDaRotaAtiva() {
        val salvo = SavedStateHandle()
        val vm = NavegacaoViewModel(salvo)
        vm.atualizarContexto(Rota.ANALISE.name, "caso-17", "analise-8", "conversa-9")
        val recriado =
            NavegacaoViewModel(
                SavedStateHandle(
                    mapOf(
                        "navegacao.rota" to salvo.get<String>("navegacao.rota"),
                        "navegacao.caso" to salvo.get<String>("navegacao.caso"),
                        "navegacao.analise" to salvo.get<String>("navegacao.analise"),
                        "navegacao.conversa" to salvo.get<String>("navegacao.conversa"),
                    ),
                ),
            )

        assertEquals(Rota.ANALISE.name, recriado.estado.value.rota)
        assertEquals("caso-17", recriado.estado.value.casoId)
        assertEquals("analise-8", recriado.estado.value.sessaoAnaliseId)
        assertNull(recriado.estado.value.sessaoConversaId)
    }

    @Test fun restauraSomenteSessaoDaRotaEEntregaCasoJaCarregado() =
        runTest {
            val caso = caso("caso-a")
            val analise = analise("analise-a", caso.id)
            val conversa = SessaoConversa("conversa-a", caso.id, criadaEm = 1, atualizadaEm = 1)
            val vm = vmSalvo(Rota.CONVERSA, caso.id, analise.id, conversa.id)
            var callback: List<Any?>? = null

            vm.restaurar(this, CasosFalsos(caso), SessoesFalsas(analise), ConversasFalsas(conversa)) {
                rota,
                casoRestaurado,
                analiseRestaurada,
                conversaRestaurada,
                ->
                callback = listOf(rota, casoRestaurado, analiseRestaurada, conversaRestaurada)
            }
            advanceUntilIdle()

            assertEquals(listOf(Rota.CONVERSA, caso, null, conversa), callback)
            assertNull(vm.estado.value.sessaoAnaliseId)
            assertEquals(conversa.id, vm.estado.value.sessaoConversaId)
            assertFalse(vm.estado.value.carregando)
        }

    @Test fun casoTrocadoOuSessaoDeOutroCasoNaoAbreRotaAntiga() =
        runTest {
            val casoA = caso("caso-a")
            val casoB = caso("caso-b")
            val sessao = analise("analise-a", casoA.id)
            val vm = vmSalvo(Rota.ANALISE, casoB.id, sessao.id, null)
            var rotaCallback: Rota? = null

            vm.restaurar(this, CasosFalsos(casoA, casoB), SessoesFalsas(sessao), ConversasFalsas()) {
                rota,
                _,
                _,
                _,
                ->
                rotaCallback =
                    rota
            }
            advanceUntilIdle()

            assertEquals(Rota.INICIO, rotaCallback)
            assertEquals(Rota.INICIO.name, vm.estado.value.rota)
            assertEquals("A sessão salva não pertence ao caso selecionado.", vm.estado.value.erro)
        }

    @Test fun sessaoOuCasoAusenteDizOQueNaoFoiEncontrado() =
        runTest {
            val caso = caso("caso-a")
            val conversa = SessaoConversa("conversa-a", caso.id, criadaEm = 1, atualizadaEm = 1)

            suspend fun erroAoRestaurar(
                vm: NavegacaoViewModel,
                casos: ArquivoCasos,
                conversas: ArquivoConversas,
            ): String? {
                vm.restaurar(this, casos, SessoesFalsas(), conversas) { _, _, _, _ -> }.join()
                return vm.estado.value.erro
            }

            assertEquals(
                "A análise salva não foi encontrada.",
                erroAoRestaurar(vmSalvo(Rota.ANALISE, caso.id, "sumiu", null), CasosFalsos(caso), ConversasFalsas()),
            )
            assertEquals(
                "A conversa salva não foi encontrada.",
                erroAoRestaurar(vmSalvo(Rota.CONVERSA, caso.id, null, "sumiu"), CasosFalsos(caso), ConversasFalsas()),
            )
            assertEquals(
                "O caso salvo não foi encontrado.",
                erroAoRestaurar(vmSalvo(Rota.CONVERSA, caso.id, null, conversa.id), CasosFalsos(), ConversasFalsas(conversa)),
            )
        }

    @Test fun falhaAoRestaurarMostraMensagemPadraoSemTextoDaExcecao() =
        runTest {
            val casoA = caso("caso-a")
            val conversa = SessaoConversa("conversa-a", casoA.id, criadaEm = 1, atualizadaEm = 1)
            val vm = vmSalvo(Rota.CONVERSA, casoA.id, null, conversa.id)
            var rotaCallback: Rota? = null

            vm.restaurar(this, CasosQueFalham(), SessoesFalsas(), ConversasFalsas(conversa)) {
                rota,
                _,
                _,
                _,
                ->
                rotaCallback = rota
            }
            advanceUntilIdle()

            assertEquals(Rota.INICIO, rotaCallback)
            assertEquals(Rota.INICIO.name, vm.estado.value.rota)
            assertEquals("Não foi possível restaurar a sessão.", vm.estado.value.erro)
        }

    @Test fun consultaAtrasadaNaoSobrescreveTrocaDeCasoOuRota() =
        runTest {
            val casoA = caso("caso-a")
            val casoB = caso("caso-b")
            val resposta = CompletableDeferred<SessaoConversa?>()
            val vm = vmSalvo(Rota.CONVERSA, casoA.id, null, "conversa-lenta")
            var callbackChamado = false

            vm.restaurar(
                this,
                CasosFalsos(casoA, casoB),
                SessoesFalsas(),
                ConversasFalsas(buscaLenta = resposta),
            ) {
                _,
                _,
                _,
                _,
                ->
                callbackChamado =
                    true
            }
            advanceUntilIdle()
            vm.atualizarContexto(Rota.DOSSIÊ.name, casoB.id, null, null)
            resposta.complete(
                SessaoConversa("conversa-lenta", casoA.id, criadaEm = 1, atualizadaEm = 1),
            )
            advanceUntilIdle()

            assertFalse(callbackChamado)
            assertEquals(Rota.DOSSIÊ.name, vm.estado.value.rota)
            assertEquals(casoB.id, vm.estado.value.casoId)
            assertNull(vm.estado.value.sessaoConversaId)
        }

    @Test fun cancelamentoAoRestaurarPreservaEstadoEPermiteNovaTentativa() =
        runTest {
            val caso = caso("caso-a")
            val conversa = SessaoConversa("conversa-a", caso.id, criadaEm = 1, atualizadaEm = 1)
            val salvo =
                SavedStateHandle(
                    mapOf(
                        "navegacao.rota" to Rota.CONVERSA.name,
                        "navegacao.caso" to caso.id,
                        "navegacao.conversa" to conversa.id,
                    ),
                )
            val vm = NavegacaoViewModel(salvo)
            val buscaPendente = CompletableDeferred<SessaoConversa?>()
            var callbackChamado = false

            val job =
                vm.restaurar(
                    this,
                    CasosFalsos(caso),
                    SessoesFalsas(),
                    ConversasFalsas(buscaLenta = buscaPendente),
                ) { _, _, _, _ ->
                    callbackChamado = true
                }
            advanceUntilIdle()

            job.cancel()
            job.join()
            advanceUntilIdle()

            assertFalse(callbackChamado)
            assertEquals(Rota.CONVERSA.name, vm.estado.value.rota)
            assertEquals(caso.id, vm.estado.value.casoId)
            assertEquals(conversa.id, vm.estado.value.sessaoConversaId)
            assertNull(vm.estado.value.erro)
            assertEquals(Rota.CONVERSA.name, salvo.get<String>("navegacao.rota"))
            assertEquals(caso.id, salvo.get<String>("navegacao.caso"))
            assertEquals(conversa.id, salvo.get<String>("navegacao.conversa"))

            var callback: List<Any?>? = null
            vm.restaurar(this, CasosFalsos(caso), SessoesFalsas(), ConversasFalsas(conversa)) {
                rota,
                casoRestaurado,
                analiseRestaurada,
                conversaRestaurada,
                ->
                callback = listOf(rota, casoRestaurado, analiseRestaurada, conversaRestaurada)
            }
            advanceUntilIdle()

            assertEquals(listOf(Rota.CONVERSA, caso, null, conversa), callback)
            assertEquals(Rota.CONVERSA.name, vm.estado.value.rota)
            assertEquals(caso.id, vm.estado.value.casoId)
            assertEquals(conversa.id, vm.estado.value.sessaoConversaId)
            assertNull(vm.estado.value.erro)
            assertFalse(vm.estado.value.carregando)
        }

    @Test fun rotasLegadasDeHistoricoEAjustesSaoCanonicalizadas() {
        val historico = NavegacaoViewModel(SavedStateHandle(mapOf("navegacao.rota" to "HISTORICO")))
        val ajustes =
            NavegacaoViewModel(SavedStateHandle(mapOf("navegacao.rota" to "CONFIGURACOES")))
        assertEquals(Rota.CASOS.name, historico.estado.value.rota)
        assertEquals(Rota.AJUSTES.name, ajustes.estado.value.rota)
    }

    private fun vmSalvo(
        rota: Rota,
        casoId: String?,
        analiseId: String?,
        conversaId: String?,
    ) = NavegacaoViewModel(
        SavedStateHandle(
            mapOf(
                "navegacao.rota" to rota.name,
                "navegacao.caso" to casoId,
                "navegacao.analise" to analiseId,
                "navegacao.conversa" to conversaId,
            ),
        ),
    )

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

    private class CasosQueFalham : ArquivoCasos {
        override suspend fun salvar(caso: Caso) = Unit

        override suspend fun buscar(id: String): Caso = throw IllegalStateException("SQLiteException: no such table: casos")

        override suspend fun listar() = emptyList<Caso>()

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
        private val buscaLenta: CompletableDeferred<SessaoConversa?>? = null,
    ) : ArquivoConversas {
        private val dados = sessoes.associateBy { it.id }

        override suspend fun salvar(sessao: SessaoConversa) = Unit

        override suspend fun buscar(id: String) = buscaLenta?.await() ?: dados[id]

        override suspend fun listar() = dados.values.toList()

        override suspend fun doCaso(casoId: String) = dados.values.firstOrNull { it.casoId == casoId }
    }

    private fun analise(
        id: String,
        casoId: String,
    ) = SessaoAnalise(id, casoId, Etapa.INVESTIGACAO, criadaEm = 1, atualizadaEm = 1)

    private fun caso(id: String) =
        Caso(
            id,
            Empresa(
                "Fictícia",
                "Fictícia LTDA",
                "serviços",
                "Cidade/BR",
                2000,
                5,
                "Empresa de teste fictícia",
            ),
            Nivel.INICIANTE,
            false,
            Pedido(
                "capital",
                1000,
                12,
                "caixa",
                0,
            ),
            Dre("2025", 10000, 0, 10000, 5000, 2000, 3000, 0, 0, 3000),
            Balanco("2025", 1, 1, 2, 1, 0, 1, 2, 30, 20, 0),
            FluxoCaixa(
                "2025",
                3000,
                0,
                0,
            ),
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            1,
        )
}
