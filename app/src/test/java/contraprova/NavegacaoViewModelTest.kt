package contraprova

import androidx.lifecycle.SavedStateHandle
import contraprova.analise.ArquivoSessoes
import contraprova.analise.Etapa
import contraprova.analise.SessaoAnalise
import contraprova.caso.*
import contraprova.clientes.clientesSalvos
import contraprova.clientes.encurtarFala
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.Autor
import contraprova.conversa.Mensagem
import contraprova.conversa.PersonaCliente
import contraprova.conversa.SessaoConversa
import contraprova.progresso.EstadoDosCasos
import contraprova.progresso.FiltroModo
import contraprova.progresso.OrdenacaoHistorico
import contraprova.progresso.rotuloEstadoCaso
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class NavegacaoViewModelTest {
    @Test fun novasRotasSaoRestauradasSemContextoDeCaso() =
        runTest {
            listOf(Rota.CLIENTES, Rota.PRIMEIRA_DECISAO).forEach { rota ->
                val vm = vmSalvo(rota, null, null, null)
                vm
                    .restaurar(this, CasosFalsos(), SessoesFalsas(), ConversasFalsas()) { atual, caso, analise, conversa ->
                        assertEquals(rota, atual)
                        assertNull(caso)
                        assertNull(analise)
                        assertNull(conversa)
                    }.join()
                assertEquals(rota.name, vm.estado.value.rota)
                assertFalse(vm.estado.value.carregando)
            }
        }

    @Test fun voltaDeAjustesParaConversaMesmoDepoisDeRecriar() =
        runTest {
            val caso = caso("caso-a")
            val conversa = SessaoConversa("conversa-a", caso.id, criadaEm = 1, atualizadaEm = 2)
            val salvo = SavedStateHandle()
            val anterior = NavegacaoViewModel(salvo)
            anterior.empilharRetorno(Rota.CLIENTES)
            anterior.abrirAjustes(Rota.CONVERSA)
            anterior.atualizarContexto(Rota.AJUSTES.name, caso.id, null, conversa.id)

            val recriado = NavegacaoViewModel(salvo)
            recriado
                .restaurar(this, CasosFalsos(caso), SessoesFalsas(), ConversasFalsas(conversa)) { rota, contexto, _, sessao ->
                    assertEquals(Rota.AJUSTES, rota)
                    assertEquals(caso, contexto)
                    assertEquals(conversa, sessao)
                }.join()
            assertEquals(Rota.CONVERSA, recriado.desempilharRetorno())
            assertEquals(Rota.CLIENTES, recriado.desempilharRetorno())
        }

    @Test fun clientesUsamAPrimeiraFalaSalvaDaSessaoExata() {
        val caso = caso("caso-a")
        val persona =
            PersonaCliente(
                "Pessoa Fictícia",
                44,
                "Diretora",
                "",
                "",
                emptyList(),
                emptyList(),
                emptyList(),
                "",
            )
        val antiga =
            SessaoConversa(
                "antiga",
                caso.id,
                persona = persona,
                mensagens =
                    listOf(
                        Mensagem("m1", Autor.GERENTE, "Oi", 1),
                        Mensagem("m2", Autor.CLIENTE, "Qual é a proposta?", 2),
                        Mensagem("m3", Autor.CLIENTE, "E o prazo?", 3),
                    ),
                criadaEm = 1,
                atualizadaEm = 3,
            )
        val nova =
            antiga.copy(
                id = "nova",
                mensagens = listOf(Mensagem("m4", Autor.CLIENTE, "Preciso saber o total.", 4)),
                atualizadaEm = 4,
            )
        val clientes = clientesSalvos(listOf(caso), listOf(antiga, nova, nova.copy(id = "rascunho", mensagens = emptyList())))
        assertEquals(listOf("nova", "antiga"), clientes.map { it.sessaoId })
        assertEquals(listOf("Preciso saber o total.", "Qual é a proposta?"), clientes.map { it.fala })
        assertEquals("Pessoa Fictícia, ${caso.empresa.nomeFantasia}", clientes.first().identificacao)
        assertTrue(clientesSalvos(emptyList(), listOf(antiga)).isEmpty())
    }

    @Test fun falaLongaDoClienteEncurtaEntrePalavras() {
        assertEquals("Qual é a proposta?", encurtarFala(" Qual é a proposta? "))
        assertEquals("Preciso saber…", encurtarFala("Preciso saber, sem rodeio, o total", limite = 17))
    }

    @Test fun dizQuandoASessaoParouPeloDiaDoCalendario() {
        val zona = ZoneId.of("America/Sao_Paulo")

        fun em(texto: String) = ZonedDateTime.of(LocalDateTime.parse(texto), zona).toInstant().toEpochMilli()
        val agora = em("2026-12-29T00:10")
        assertEquals("hoje", quandoParou(em("2026-12-29T00:05"), agora, zona))
        assertEquals("ontem", quandoParou(em("2026-12-28T23:50"), agora, zona))
        assertEquals("há 3 dias", quandoParou(em("2026-12-26T09:00"), agora, zona))
        assertTrue(quandoParou(em("2026-12-01T09:00"), agora, zona).startsWith("em "))
    }

    @Test fun escolheSessaoParadaMaisRecenteComCasoExistente() {
        val caso = caso("caso-a")
        val analise = analise("a", caso.id).copy(etapa = Etapa.DECISAO, atualizadaEm = 30)
        val conversa = SessaoConversa("c", caso.id, criadaEm = 1, atualizadaEm = 20)
        val resumo =
            contraprova.progresso.ResumoInicio(
                casos = listOf(caso),
                sessoes = listOf(analise, analise.copy(id = "completa", etapa = Etapa.CONCLUIDA, atualizadaEm = 99)),
                conversas = listOf(conversa, conversa.copy(id = "orfa", casoId = "ausente", atualizadaEm = 40)),
            )
        assertEquals(SessaoParada.Analise(caso, analise), escolherSessaoParada(resumo))
        assertEquals("Falta decidir", escolherSessaoParada(resumo)?.etapa)
        assertEquals(SessaoParada.Conversa(caso, conversa), escolherSessaoParada(resumo.copy(sessoes = emptyList())))
        assertNull(escolherSessaoParada(resumo.copy(casos = emptyList())))
    }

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

    @Test fun empilhaEDesempilhaRotasSecundariasComFallback() {
        val vm = NavegacaoViewModel(SavedStateHandle())
        vm.empilharRetorno(Rota.CASOS)
        vm.empilharRetorno(Rota.ANALISE)

        assertEquals(listOf(Rota.CASOS.name, Rota.ANALISE.name), vm.estado.value.pilhaRetorno)
        assertEquals(Rota.ANALISE, vm.desempilharRetorno(padrao = Rota.INICIO))
        assertEquals(Rota.CASOS, vm.desempilharRetorno(padrao = Rota.INICIO))
        assertEquals(Rota.INICIO, vm.desempilharRetorno(padrao = Rota.INICIO))
        assertTrue(
            vm.estado.value.pilhaRetorno
                .isEmpty(),
        )
    }

    @Test fun pilhaDeRetornoRespeitaLimiteMaximo() {
        val vm = NavegacaoViewModel(SavedStateHandle())
        repeat(NavegacaoViewModel.MAX_PILHA_RETORNO + 4) { indice ->
            val origem = if (indice % 2 == 0) Rota.CASOS else Rota.CASOS_REFERENCIA
            vm.empilharRetorno(origem)
        }

        assertEquals(NavegacaoViewModel.MAX_PILHA_RETORNO, vm.estado.value.pilhaRetorno.size)
        assertEquals(Rota.CASOS_REFERENCIA, vm.desempilharRetorno())
    }

    @Test fun selecionarAbaPrincipalLimpaPilhaSecundariaEPreservaFiltros() {
        val vm = NavegacaoViewModel(SavedStateHandle())
        vm.definirFiltroModoCasos(FiltroModo.ANALISE)
        vm.definirFiltroSetorCasos("Serviços")
        vm.definirBuscaCasos("Padaria")
        vm.definirOrdenacaoCasos(OrdenacaoHistorico.MENOR_NOTA)
        vm.definirVeioDeAjustesTeste(true)
        vm.empilharRetorno(Rota.CASOS)
        vm.empilharRetorno(Rota.ANALISE)

        vm.selecionarAbaPrincipal(Rota.PROGRESSO)

        assertEquals(Rota.PROGRESSO.name, vm.estado.value.rota)
        assertTrue(
            vm.estado.value.pilhaRetorno
                .isEmpty(),
        )
        assertFalse(vm.estado.value.veioDeAjustesTeste)
        assertEquals(FiltroModo.ANALISE, vm.estado.value.filtroModoCasos)
        assertEquals("Serviços", vm.estado.value.filtroSetorCasos)
        assertEquals("Padaria", vm.estado.value.buscaCasos)
        assertEquals(OrdenacaoHistorico.MENOR_NOTA, vm.estado.value.ordenacaoCasos)
    }

    @Test fun recriacaoPreservaPilhaRetornoContaAcaoIaEFiltrosCasos() {
        val salvo = SavedStateHandle()
        val vm = NavegacaoViewModel(salvo)
        vm.empilharRetorno(Rota.CASOS)
        vm.empilharRetorno(Rota.DOSSIÊ)
        vm.definirRotaAnteriorConta(Rota.DOSSIÊ)
        vm.definirVeioDeAjustesTeste(true)
        vm.definirAcaoIaPendente(
            AcaoIaPendenteSalva(TipoAcaoIaPendente.INICIAR_ANALISE, casoId = "caso-42"),
        )
        vm.definirFiltroModoCasos(FiltroModo.CONVERSA)
        vm.definirFiltroSetorCasos("Varejo")
        vm.definirBuscaCasos("Central")
        vm.definirOrdenacaoCasos(OrdenacaoHistorico.NAO_PRATICADOS)

        val copia =
            SavedStateHandle(
                salvo.keys().associateWith { chave -> salvo.get<Any?>(chave) },
            )
        val recriado = NavegacaoViewModel(copia)

        assertEquals(listOf(Rota.CASOS.name, Rota.DOSSIÊ.name), recriado.estado.value.pilhaRetorno)
        assertEquals(Rota.DOSSIÊ.name, recriado.estado.value.rotaAnteriorConta)
        assertTrue(recriado.estado.value.veioDeAjustesTeste)
        assertEquals(
            AcaoIaPendenteSalva(TipoAcaoIaPendente.INICIAR_ANALISE, casoId = "caso-42"),
            recriado.estado.value.acaoIaPendente,
        )
        assertEquals(FiltroModo.CONVERSA, recriado.estado.value.filtroModoCasos)
        assertEquals("Varejo", recriado.estado.value.filtroSetorCasos)
        assertEquals("Central", recriado.estado.value.buscaCasos)
        assertEquals(OrdenacaoHistorico.NAO_PRATICADOS, recriado.estado.value.ordenacaoCasos)
    }

    @Test fun ordenacaoInvalidaSalvaRetornaParaMaisRecentesELimparFiltrosResetaTudo() {
        val salvo =
            SavedStateHandle(
                mapOf(
                    NavegacaoViewModel.CHAVE_ORDENACAO_CASOS to "ORDENACAO_DESCONHECIDA",
                    NavegacaoViewModel.CHAVE_BUSCA_CASOS to "Logística",
                ),
            )
        val vm = NavegacaoViewModel(salvo)

        assertEquals(OrdenacaoHistorico.MAIS_RECENTES, vm.estado.value.ordenacaoCasos)
        assertEquals("Logística", vm.estado.value.buscaCasos)

        vm.definirFiltroModoCasos(FiltroModo.ANALISE)
        vm.definirFiltroSetorCasos("Transporte")
        vm.definirBuscaCasos("Sul")
        vm.definirOrdenacaoCasos(OrdenacaoHistorico.MENOR_NOTA)

        vm.limparFiltrosCasos()

        assertEquals(FiltroModo.TODOS, vm.estado.value.filtroModoCasos)
        assertNull(vm.estado.value.filtroSetorCasos)
        assertEquals("", vm.estado.value.buscaCasos)
        assertEquals(OrdenacaoHistorico.MAIS_RECENTES, vm.estado.value.ordenacaoCasos)
    }

    @Test fun acaoIaPendenteSalvaResolveParaTodasVariantes() =
        runTest {
            val casoSalvo = caso("caso-ia")
            val arquivo = CasosFalsos(casoSalvo)
            val acoes =
                listOf(
                    AcaoIaPendente.NovoCaso,
                    AcaoIaPendente.TestarIa,
                    AcaoIaPendente.GerarCasoTreino(Nivel.AVANCADO),
                    AcaoIaPendente.IniciarAnalise(casoSalvo),
                    AcaoIaPendente.IniciarConversa(casoSalvo),
                )

            acoes.forEach { original ->
                val resolvida = original.paraSalva().resolver(casoAtual = null, arquivoCasos = arquivo)
                assertEquals(original, resolvida)
            }
        }

    @Test fun restaurarRotaContaPreservaCasoOpcional() =
        runTest {
            val casoSalvo = caso("caso-conta")
            val vmComCaso = vmSalvo(Rota.CONTA, casoSalvo.id, null, null)
            var casoRestaurado: Caso? = null
            vmComCaso.restaurar(this, CasosFalsos(casoSalvo), SessoesFalsas(), ConversasFalsas()) { _, c, _, _ ->
                casoRestaurado = c
            }
            advanceUntilIdle()
            assertEquals(casoSalvo, casoRestaurado)
            assertEquals(Rota.CONTA.name, vmComCaso.estado.value.rota)

            val vmSemCaso = vmSalvo(Rota.CONTA, null, null, null)
            var rotaRestaurada: Rota? = null
            vmSemCaso.restaurar(this, CasosFalsos(), SessoesFalsas(), ConversasFalsas()) { rota, _, _, _ ->
                rotaRestaurada = rota
            }
            advanceUntilIdle()
            assertEquals(Rota.CONTA, rotaRestaurada)
            assertNull(vmSemCaso.estado.value.erro)
        }

    @Test fun rotuloEstadoCasoRefleteAnaliseConversaAmbosOuSemPratica() {
        val estado = EstadoDosCasos(comAnalise = setOf("c1", "c3"), comConversa = setOf("c2", "c3"))
        assertEquals("Análise", rotuloEstadoCaso("c1", estado))
        assertEquals("Conversa", rotuloEstadoCaso("c2", estado))
        assertEquals("Análise e Conversa", rotuloEstadoCaso("c3", estado))
        assertEquals("Sem prática", rotuloEstadoCaso("c4", estado))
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
