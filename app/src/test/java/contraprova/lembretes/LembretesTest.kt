package contraprova.lembretes

import androidx.work.ListenableWorker
import contraprova.Rota
import contraprova.analise.SessaoAnalise
import contraprova.caso.Caso
import contraprova.conversa.SessaoConversa
import contraprova.dados.ConfigApp
import contraprova.ia.FakeSharedPreferences
import contraprova.progresso.EntradaDiario
import contraprova.progresso.ItemRevisao
import contraprova.progresso.MapaPontosCegos
import contraprova.progresso.MetricasD9
import contraprova.progresso.ResumoSequencia
import contraprova.progresso.ServicoProgresso
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class LembretesTest {
    private val zona = ZoneId.of("America/Sao_Paulo")

    @Test
    fun atrasoInicialNoMesmoDiaAntesDoHorarioPreferido() {
        val agora = ZonedDateTime.of(2026, 6, 15, 14, 30, 0, 0, zona)
        val atraso = calcularAtrasoInicialMs(agora, horaPreferida = 19, minutoPreferido = 0)
        assertEquals(Duration.ofHours(4).plusMinutes(30).toMillis(), atraso)
    }

    @Test
    fun atrasoInicialNoHorarioExatoAgendaParaODiaSeguinte() {
        val agora = ZonedDateTime.of(2026, 6, 15, 19, 0, 0, 0, zona)
        val atraso = calcularAtrasoInicialMs(agora, horaPreferida = 19, minutoPreferido = 0)
        assertEquals(Duration.ofHours(24).toMillis(), atraso)
    }

    @Test
    fun atrasoInicialAposHorarioPreferidoAgendaParaAmanha() {
        val agora = ZonedDateTime.of(2026, 6, 15, 20, 15, 0, 0, zona)
        val atraso = calcularAtrasoInicialMs(agora, horaPreferida = 19, minutoPreferido = 0)
        assertEquals(Duration.ofHours(22).plusMinutes(45).toMillis(), atraso)
    }

    @Test
    fun atrasoInicialCruzaMeiaNoiteCorretamente() {
        val agora = ZonedDateTime.of(2026, 6, 15, 23, 50, 0, 0, zona)
        val atraso = calcularAtrasoInicialMs(agora, horaPreferida = 0, minutoPreferido = 15)
        assertEquals(Duration.ofMinutes(25).toMillis(), atraso)
    }

    @Test
    fun atrasoInicialLimitaHoraEMinutoForaDaFaixa() {
        val agora = ZonedDateTime.of(2026, 6, 15, 23, 0, 0, 0, zona)
        val atraso = calcularAtrasoInicialMs(agora, horaPreferida = 99, minutoPreferido = 99)
        assertEquals(Duration.ofMinutes(59).toMillis(), atraso)
    }

    @Test
    fun lembretesDesligadosNaoGeramNotificacao() {
        val config = ConfigApp(lembretesAtivos = false)
        assertNull(decidirLembrete(config, revisoesPendentes = 5, sessoesNaSemana = 0))
    }

    @Test
    fun revisoesPendentesNoLimiteGeramNotificacaoParaRevisoesSingular() {
        val config =
            ConfigApp(
                lembretesAtivos = true,
                lembreteMinimoRevisoes = 1,
                lembreteMetaSemanal = true,
            )
        val conteudo = decidirLembrete(config, revisoesPendentes = 1, sessoesNaSemana = 0)
        assertNotNull(conteudo)
        assertEquals(DestinoLembrete.REVISOES, conteudo!!.destino)
        assertEquals(Rota.REVISOES, conteudo.destino.rota)
        assertTrue(conteudo.mensagem.contains("1 revisão pendente"))
    }

    @Test
    fun revisoesPendentesAcimaDoLimiteGeramNotificacaoPluralComPrioridadeSobreMeta() {
        val config =
            ConfigApp(
                lembretesAtivos = true,
                lembreteMinimoRevisoes = 3,
                lembreteMetaSemanal = true,
            )
        val conteudo = decidirLembrete(config, revisoesPendentes = 4, sessoesNaSemana = 1)
        assertNotNull(conteudo)
        assertEquals(DestinoLembrete.REVISOES, conteudo!!.destino)
        assertTrue(conteudo.mensagem.contains("4 revisões pendentes"))
    }

    @Test
    fun semRevisoesSuficientesEnviaLembreteDeMetaSemanalPlural() {
        val config =
            ConfigApp(
                lembretesAtivos = true,
                lembreteMinimoRevisoes = 3,
                lembreteMetaSemanal = true,
            )
        val conteudo = decidirLembrete(config, revisoesPendentes = 2, sessoesNaSemana = 1, metaSemanal = 3)
        assertNotNull(conteudo)
        assertEquals(DestinoLembrete.INICIO, conteudo!!.destino)
        assertEquals(Rota.INICIO, conteudo.destino.rota)
        assertTrue(conteudo.mensagem.contains("Faltam 2 sessões"))
    }

    @Test
    fun semRevisoesComUmaSessaoRestanteEnviaLembreteSingular() {
        val config =
            ConfigApp(
                lembretesAtivos = true,
                lembreteMinimoRevisoes = 1,
                lembreteMetaSemanal = true,
            )
        val conteudo = decidirLembrete(config, revisoesPendentes = 0, sessoesNaSemana = 2, metaSemanal = 3)
        assertNotNull(conteudo)
        assertEquals(DestinoLembrete.INICIO, conteudo!!.destino)
        assertTrue(conteudo.mensagem.contains("Falta 1 sessão"))
    }

    @Test
    fun semRevisoesEMetaCumpridaPermaneceSilencioso() {
        val config =
            ConfigApp(
                lembretesAtivos = true,
                lembreteMinimoRevisoes = 1,
                lembreteMetaSemanal = true,
            )
        assertNull(decidirLembrete(config, revisoesPendentes = 0, sessoesNaSemana = 3, metaSemanal = 3))
    }

    @Test
    fun semRevisoesEMetaSemanalDesligadaPermaneceSilencioso() {
        val config =
            ConfigApp(
                lembretesAtivos = true,
                lembreteMinimoRevisoes = 1,
                lembreteMetaSemanal = false,
            )
        assertNull(decidirLembrete(config, revisoesPendentes = 0, sessoesNaSemana = 0, metaSemanal = 3))
    }

    @Test
    fun resolverDestinoNotificacaoAceitaApenasRotasPermitidas() {
        assertEquals(Rota.REVISOES, resolverDestinoNotificacao(Rota.REVISOES.name))
        assertEquals(Rota.INICIO, resolverDestinoNotificacao(Rota.INICIO.name))
        assertNull(resolverDestinoNotificacao(Rota.AJUSTES.name))
        assertNull(resolverDestinoNotificacao("INVALIDA"))
        assertNull(resolverDestinoNotificacao(""))
        assertNull(resolverDestinoNotificacao(null))
    }

    @Test
    fun formatarHorarioLembreteUsaDoisDigitos() {
        assertEquals("07:05", formatarHorarioLembrete(7, 5))
        assertEquals("19:00", formatarHorarioLembrete(19, 0))
        assertEquals("23:59", formatarHorarioLembrete(28, 75))
    }

    @Test
    fun controleDeNotificacaoDiariaEvitaDuplicidadeNoMesmoDia() {
        val prefs = FakeSharedPreferences()
        val hoje = LocalDate.of(2026, 6, 15)
        val amanha = LocalDate.of(2026, 6, 16)
        assertFalse(jaNotificouNoDia(prefs, hoje))
        registrarNotificacaoNoDia(prefs, hoje)
        assertTrue(jaNotificouNoDia(prefs, hoje))
        assertFalse(jaNotificouNoDia(prefs, amanha))
    }

    private class ServicoProgressoEspiao(
        private val pendentes: Int,
        private val naSemana: Int,
        private val sequencia: ResumoSequencia = ResumoSequencia(),
    ) : ServicoProgresso {
        var chamadasContarPendentes = 0
        var chamadasSessoesNaSemana = 0
        var chamadasResumoSequencia = 0
        var chamadasRevisoesPendentes = 0
        var chamadasMetricas = 0

        override suspend fun contarRevisoesPendentes(agora: Long): Int {
            chamadasContarPendentes++
            return pendentes
        }

        override suspend fun sessoesNaSemana(agora: Long): Int {
            chamadasSessoesNaSemana++
            return naSemana
        }

        override suspend fun resumoSequencia(agora: Long): ResumoSequencia {
            chamadasResumoSequencia++
            return sequencia
        }

        override suspend fun revisoesPendentes(agora: Long): List<ItemRevisao> {
            chamadasRevisoesPendentes++
            error("não deve materializar revisões pendentes")
        }

        override suspend fun metricas(agora: Long): MetricasD9 {
            chamadasMetricas++
            error("não deve carregar métricas completas")
        }

        override suspend fun concluirRevisao(
            id: String,
            agora: Long,
        ) = error("não usado")

        override suspend fun registrarDiario(
            texto: String,
            pontoId: String?,
            agora: Long,
        ) = error("não usado")

        override suspend fun diario(): List<EntradaDiario> = error("não usado")

        override suspend fun aposAnalise(
            caso: Caso,
            sessao: SessaoAnalise,
        ): MapaPontosCegos = error("não usado")

        override suspend fun aposConversa(sessao: SessaoConversa) = error("não usado")

        override suspend fun mapaDaSessao(
            sessaoId: String,
            sessaoAtualizadaEm: Long?,
        ): MapaPontosCegos? = error("não usado")
    }

    @Test
    fun decidirLembreteDoDiaPulaConsultaSemanalQuandoRevisoesAtingemLimite() =
        runBlocking {
            val progresso = ServicoProgressoEspiao(pendentes = 3, naSemana = 0)
            val config =
                ConfigApp(
                    lembretesAtivos = true,
                    lembreteMinimoRevisoes = 3,
                    lembreteMetaSemanal = true,
                )

            val conteudo = decidirLembreteDoDia(config, progresso, agoraMs = 1_700_000_000_000L)

            assertNotNull(conteudo)
            assertEquals(DestinoLembrete.REVISOES, conteudo!!.destino)
            assertEquals(1, progresso.chamadasContarPendentes)
            assertEquals(0, progresso.chamadasSessoesNaSemana)
            assertEquals(0, progresso.chamadasRevisoesPendentes)
            assertEquals(0, progresso.chamadasMetricas)
        }

    @Test
    fun decidirLembreteDoDiaPulaConsultaSemanalQuandoMetaSemanalDesligada() =
        runBlocking {
            val progresso = ServicoProgressoEspiao(pendentes = 1, naSemana = 0)
            val config =
                ConfigApp(
                    lembretesAtivos = true,
                    lembreteMinimoRevisoes = 3,
                    lembreteMetaSemanal = false,
                )

            val conteudo = decidirLembreteDoDia(config, progresso, agoraMs = 1_700_000_000_000L)

            assertNull(conteudo)
            assertEquals(1, progresso.chamadasContarPendentes)
            assertEquals(0, progresso.chamadasSessoesNaSemana)
            assertEquals(0, progresso.chamadasRevisoesPendentes)
            assertEquals(0, progresso.chamadasMetricas)
        }

    @Test
    fun decidirLembreteDoDiaRespeitaMinimoDeUmaRevisaoQuandoConfigInvalida() =
        runBlocking {
            val config =
                ConfigApp(
                    lembretesAtivos = true,
                    lembreteMinimoRevisoes = 0,
                    lembreteMetaSemanal = true,
                )

            val semPendentes = ServicoProgressoEspiao(pendentes = 0, naSemana = 1)
            val lembreteSemanal = decidirLembreteDoDia(config, semPendentes, agoraMs = 1_700_000_000_000L)
            assertNotNull(lembreteSemanal)
            assertEquals(DestinoLembrete.INICIO, lembreteSemanal!!.destino)
            assertEquals(1, semPendentes.chamadasContarPendentes)
            assertEquals(1, semPendentes.chamadasSessoesNaSemana)

            val comUmaPendente = ServicoProgressoEspiao(pendentes = 1, naSemana = 0)
            val lembreteRevisao = decidirLembreteDoDia(config, comUmaPendente, agoraMs = 1_700_000_000_000L)
            assertNotNull(lembreteRevisao)
            assertEquals(DestinoLembrete.REVISOES, lembreteRevisao!!.destino)
            assertEquals(1, comUmaPendente.chamadasContarPendentes)
            assertEquals(0, comUmaPendente.chamadasSessoesNaSemana)
        }

    @Test
    fun decidirLembreteDoDiaConsultaApenasSessoesNaSemanaQuandoNecessario() =
        runBlocking {
            val config =
                ConfigApp(
                    lembretesAtivos = true,
                    lembreteMinimoRevisoes = 3,
                    lembreteMetaSemanal = true,
                )

            val pendenteMeta = ServicoProgressoEspiao(pendentes = 1, naSemana = 1)
            val conteudo = decidirLembreteDoDia(config, pendenteMeta, agoraMs = 1_700_000_000_000L)
            assertNotNull(conteudo)
            assertEquals(DestinoLembrete.INICIO, conteudo!!.destino)
            assertTrue(conteudo.mensagem.contains("Faltam 2 sessões"))
            assertEquals(1, pendenteMeta.chamadasContarPendentes)
            assertEquals(1, pendenteMeta.chamadasSessoesNaSemana)
            assertEquals(0, pendenteMeta.chamadasRevisoesPendentes)
            assertEquals(0, pendenteMeta.chamadasMetricas)

            val metaCumprida = ServicoProgressoEspiao(pendentes = 1, naSemana = 3)
            assertNull(decidirLembreteDoDia(config, metaCumprida, agoraMs = 1_700_000_000_000L))
            assertEquals(1, metaCumprida.chamadasContarPendentes)
            assertEquals(1, metaCumprida.chamadasSessoesNaSemana)
            assertEquals(0, metaCumprida.chamadasRevisoesPendentes)
            assertEquals(0, metaCumprida.chamadasMetricas)
        }

    @Test
    fun decidirLembreteDoDiaNaoConsultaBancoQuandoLembretesDesligados() =
        runBlocking {
            val progresso = ServicoProgressoEspiao(pendentes = 5, naSemana = 0)
            val config = ConfigApp(lembretesAtivos = false)

            assertNull(decidirLembreteDoDia(config, progresso, agoraMs = 1_700_000_000_000L))
            assertEquals(0, progresso.chamadasContarPendentes)
            assertEquals(0, progresso.chamadasSessoesNaSemana)
            assertEquals(0, progresso.chamadasRevisoesPendentes)
            assertEquals(0, progresso.chamadasMetricas)
        }

    @Test
    fun avaliarStatusNotificacaoDistingueQuatroEstadosEntreApi26E35() {
        assertEquals(
            StatusNotificacaoSistema.AUTORIZADA,
            avaliarStatusNotificacao(
                sdkInt = 35,
                permissaoRuntimeConcedida = true,
                podePedirPermissaoRuntime = false,
                notificacoesAppAtivas = true,
                canalSilenciado = false,
            ),
        )
        assertEquals(
            StatusNotificacaoSistema.SOLICITAR_PERMISSAO,
            avaliarStatusNotificacao(
                sdkInt = 33,
                permissaoRuntimeConcedida = false,
                podePedirPermissaoRuntime = true,
                notificacoesAppAtivas = false,
                canalSilenciado = false,
            ),
        )
        assertEquals(
            StatusNotificacaoSistema.BLOQUEADA_APP,
            avaliarStatusNotificacao(
                sdkInt = 34,
                permissaoRuntimeConcedida = false,
                podePedirPermissaoRuntime = false,
                notificacoesAppAtivas = false,
                canalSilenciado = false,
            ),
        )
        assertEquals(
            StatusNotificacaoSistema.BLOQUEADA_APP,
            avaliarStatusNotificacao(
                sdkInt = 26,
                permissaoRuntimeConcedida = true,
                podePedirPermissaoRuntime = false,
                notificacoesAppAtivas = false,
                canalSilenciado = false,
            ),
        )
        assertEquals(
            StatusNotificacaoSistema.BLOQUEADA_APP,
            avaliarStatusNotificacao(
                sdkInt = 32,
                permissaoRuntimeConcedida = true,
                podePedirPermissaoRuntime = false,
                notificacoesAppAtivas = false,
                canalSilenciado = true,
            ),
        )
        assertEquals(
            StatusNotificacaoSistema.CANAL_SILENCIADO,
            avaliarStatusNotificacao(
                sdkInt = 31,
                permissaoRuntimeConcedida = true,
                podePedirPermissaoRuntime = false,
                notificacoesAppAtivas = true,
                canalSilenciado = true,
            ),
        )
        assertEquals(
            StatusNotificacaoSistema.CANAL_SILENCIADO,
            avaliarStatusNotificacao(
                sdkInt = 35,
                permissaoRuntimeConcedida = true,
                podePedirPermissaoRuntime = false,
                notificacoesAppAtivas = true,
                canalSilenciado = true,
            ),
        )
    }

    @Test
    fun ordemDestinosConfiguracoesPriorizaCanalQuandoSilenciadoECaiParaDetalhes() {
        assertEquals(
            listOf(
                AcaoConfiguracoesNotificacao.CANAL,
                AcaoConfiguracoesNotificacao.APP,
                AcaoConfiguracoesNotificacao.DETALHES_APP,
            ),
            ordemDestinosConfiguracoesNotificacao(StatusNotificacaoSistema.CANAL_SILENCIADO),
        )
        assertEquals(
            listOf(
                AcaoConfiguracoesNotificacao.APP,
                AcaoConfiguracoesNotificacao.DETALHES_APP,
            ),
            ordemDestinosConfiguracoesNotificacao(StatusNotificacaoSistema.BLOQUEADA_APP),
        )
    }

    @Test
    fun formatarResumoAgendamentoLembretePreservaCamposSalvos() {
        assertEquals(
            "Agendamento salvo: 20:00 · 3 revisões · Meta semanal",
            formatarResumoAgendamentoLembrete(
                ConfigApp(
                    lembretesAtivos = false,
                    lembreteHora = 20,
                    lembreteMinuto = 0,
                    lembreteMinimoRevisoes = 3,
                    lembreteMetaSemanal = true,
                ),
            ),
        )
        assertEquals(
            "Agendamento salvo: 08:05 · 1 revisão",
            formatarResumoAgendamentoLembrete(
                ConfigApp(
                    lembretesAtivos = false,
                    lembreteHora = 8,
                    lembreteMinuto = 5,
                    lembreteMinimoRevisoes = 1,
                    lembreteMetaSemanal = false,
                ),
            ),
        )
    }

    @Test
    fun registroDeSolicitacaoDePermissaoPersisteEmPreferencias() {
        val prefs = FakeSharedPreferences()
        assertFalse(permissaoNotificacaoJaSolicitada(prefs))
        registrarPermissaoNotificacaoSolicitada(prefs)
        assertTrue(permissaoNotificacaoJaSolicitada(prefs))
    }

    @Test
    fun workerCancelaTrabalhoSemNotificarQuandoBloqueadoNoSistema() =
        runTest {
            var cancelou = false
            var notificou = false
            var registrouDia = false
            val resultado =
                executarLembreteDiario(
                    podeNotificar = { false },
                    cancelarTrabalho = { cancelou = true },
                    carregarConfig = { ConfigApp(lembretesAtivos = true) },
                    jaNotificouHoje = { false },
                    decidirConteudo = {
                        ConteudoLembrete("Hora de revisar", "1 revisão pendente", DestinoLembrete.REVISOES)
                    },
                    prepararCanal = {},
                    exibirNotificacao = { notificou = true },
                    registrarNotificacaoHoje = { registrouDia = true },
                    registrarFalha = {},
                )

            assertEquals(ListenableWorker.Result.success(), resultado)
            assertTrue(cancelou)
            assertFalse(notificou)
            assertFalse(registrouDia)
        }

    @Test
    fun workerCancelaTrabalhoSemMarcarDiaQuandoBloqueiaAntesDeNotificar() =
        runTest {
            var chamadasPermissao = 0
            var cancelou = false
            var notificou = false
            var registrouDia = false
            val resultado =
                executarLembreteDiario(
                    podeNotificar = {
                        chamadasPermissao++
                        chamadasPermissao == 1
                    },
                    cancelarTrabalho = { cancelou = true },
                    carregarConfig = { ConfigApp(lembretesAtivos = true) },
                    jaNotificouHoje = { false },
                    decidirConteudo = {
                        ConteudoLembrete("Hora de revisar", "3 revisões pendentes", DestinoLembrete.REVISOES)
                    },
                    prepararCanal = {},
                    exibirNotificacao = { notificou = true },
                    registrarNotificacaoHoje = { registrouDia = true },
                    registrarFalha = {},
                )

            assertEquals(ListenableWorker.Result.success(), resultado)
            assertTrue(cancelou)
            assertFalse(notificou)
            assertFalse(registrouDia)
        }

    @Test
    fun workerCancelaTrabalhoSemMarcarDiaQuandoSecurityExceptionOcorre() =
        runTest {
            var cancelou = false
            var registrouDia = false
            val resultado =
                executarLembreteDiario(
                    podeNotificar = { true },
                    cancelarTrabalho = { cancelou = true },
                    carregarConfig = { ConfigApp(lembretesAtivos = true) },
                    jaNotificouHoje = { false },
                    decidirConteudo = {
                        ConteudoLembrete("Hora de revisar", "3 revisões pendentes", DestinoLembrete.REVISOES)
                    },
                    prepararCanal = {},
                    exibirNotificacao = { throw SecurityException("bloqueado") },
                    registrarNotificacaoHoje = { registrouDia = true },
                    registrarFalha = {},
                )

            assertEquals(ListenableWorker.Result.success(), resultado)
            assertTrue(cancelou)
            assertFalse(registrouDia)
        }

    @Test
    fun workerEnviaNotificacaoERegistraDiaQuandoAutorizado() =
        runTest {
            var cancelou = false
            var notificou = false
            var registrouDia = false
            val resultado =
                executarLembreteDiario(
                    podeNotificar = { true },
                    cancelarTrabalho = { cancelou = true },
                    carregarConfig = { ConfigApp(lembretesAtivos = true) },
                    jaNotificouHoje = { false },
                    decidirConteudo = {
                        ConteudoLembrete("Hora de revisar", "3 revisões pendentes", DestinoLembrete.REVISOES)
                    },
                    prepararCanal = {},
                    exibirNotificacao = { notificou = true },
                    registrarNotificacaoHoje = { registrouDia = true },
                    registrarFalha = {},
                )

            assertEquals(ListenableWorker.Result.success(), resultado)
            assertFalse(cancelou)
            assertTrue(notificou)
            assertTrue(registrouDia)
        }

    @Test
    fun decidirLembretePriorizaRevisoesDepoisSequenciaEmRiscoDepoisMetaSemanal() {
        val config =
            ConfigApp(
                lembretesAtivos = true,
                lembreteMinimoRevisoes = 2,
                lembreteMetaSemanal = true,
            )

        // 1. Revisões pendentes vencem sequência em risco e meta semanal
        val revisao =
            decidirLembrete(
                config = config,
                revisoesPendentes = 2,
                sessoesNaSemana = 0,
                diasConsecutivos = 5,
                praticouHoje = false,
            )
        assertNotNull(revisao)
        assertEquals(DestinoLembrete.REVISOES, revisao!!.destino)

        // 2. Sem revisões suficientes, sequência ativa sem prática hoje vence meta semanal
        val sequenciaEmRisco =
            decidirLembrete(
                config = config,
                revisoesPendentes = 1,
                sessoesNaSemana = 0,
                diasConsecutivos = 5,
                praticouHoje = false,
            )
        assertNotNull(sequenciaEmRisco)
        assertEquals(DestinoLembrete.INICIO, sequenciaEmRisco!!.destino)
        assertEquals("Sua sequência está em risco", sequenciaEmRisco.titulo)
        assertTrue(sequenciaEmRisco.mensagem.contains("5 dias seguidos"))

        // 3. Se já praticou hoje, cai para lembrete de meta semanal
        val metaSemanal =
            decidirLembrete(
                config = config,
                revisoesPendentes = 0,
                sessoesNaSemana = 1,
                diasConsecutivos = 5,
                praticouHoje = true,
            )
        assertNotNull(metaSemanal)
        assertEquals(DestinoLembrete.INICIO, metaSemanal!!.destino)
        assertEquals("Continue sua prática semanal", metaSemanal.titulo)
    }

    @Test
    fun decidirLembreteDoDiaEnviaAlertaDeSequenciaSemConsultarSessoesNaSemana() =
        runBlocking {
            val progresso =
                ServicoProgressoEspiao(
                    pendentes = 0,
                    naSemana = 0,
                    sequencia = ResumoSequencia(diasConsecutivos = 3, praticouHoje = false),
                )
            val config =
                ConfigApp(
                    lembretesAtivos = true,
                    lembreteMinimoRevisoes = 1,
                    lembreteMetaSemanal = true,
                )

            val conteudo = decidirLembreteDoDia(config, progresso, agoraMs = 1_700_000_000_000L)

            assertNotNull(conteudo)
            assertEquals("Sua sequência está em risco", conteudo!!.titulo)
            assertEquals(DestinoLembrete.INICIO, conteudo.destino)
            assertEquals(1, progresso.chamadasContarPendentes)
            assertEquals(1, progresso.chamadasResumoSequencia)
            assertEquals(0, progresso.chamadasSessoesNaSemana)
            assertEquals(0, progresso.chamadasMetricas)
        }

    @Test
    fun decidirLembreteEDecidirLembreteDoDiaMencionamProtecaoSemanalQuandoPendente() =
        runBlocking {
            val config =
                ConfigApp(
                    lembretesAtivos = true,
                    lembreteMinimoRevisoes = 1,
                    lembreteMetaSemanal = true,
                )

            val direto =
                decidirLembrete(
                    config = config,
                    revisoesPendentes = 0,
                    sessoesNaSemana = 0,
                    diasConsecutivos = 4,
                    praticouHoje = false,
                    protecaoPendenteHoje = true,
                )
            assertNotNull(direto)
            assertEquals("Proteja sua sequência hoje", direto!!.titulo)
            assertTrue(direto.mensagem.contains("proteção semanal"))
            assertTrue(direto.mensagem.contains("4 dias seguidos"))
            assertEquals(DestinoLembrete.INICIO, direto.destino)

            val progresso =
                ServicoProgressoEspiao(
                    pendentes = 0,
                    naSemana = 0,
                    sequencia =
                        ResumoSequencia(
                            diasConsecutivos = 1,
                            praticouHoje = false,
                            protecaoPendenteHoje = true,
                        ),
                )
            val doDia = decidirLembreteDoDia(config, progresso, agoraMs = 1_700_000_000_000L)
            assertNotNull(doDia)
            assertEquals("Proteja sua sequência hoje", doDia!!.titulo)
            assertTrue(doDia.mensagem.contains("proteção semanal"))
            assertTrue(doDia.mensagem.contains("1 dia seguido"))
            assertEquals(0, progresso.chamadasSessoesNaSemana)
        }
}
