package contraprova.config

import contraprova.dados.ConfigApp
import contraprova.dados.DadosBackup
import contraprova.dados.ModoTema
import contraprova.dados.PlanoImportacao
import contraprova.dados.SenhaBackupInvalida
import contraprova.ui.EstadoTela
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConfiguracoesViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun configurar() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun limpar() {
        Dispatchers.resetMain()
    }

    private fun planoFicticio(tema: ModoTema = ModoTema.ESCURO): PlanoImportacao =
        PlanoImportacao(
            pacote =
                DadosBackup(
                    casos = emptyList(),
                    analises = emptyList(),
                    conversas = emptyList(),
                    mapas = emptyList(),
                    revisoes = emptyList(),
                    diario = emptyList(),
                    ciclos = emptyList(),
                    trechos = emptyList(),
                    configuracao = ConfigApp(modoTema = tema),
                ),
            resumos = emptyList(),
            conflitos = emptyList(),
        )

    @Test
    fun retemTextoCifradoErroSenhaEPreviaAteSeremLimpos() {
        val vm = ConfiguracoesViewModel()
        val plano = planoFicticio()

        vm.definirTextoCifrado("payload-cifrado-extenso")
        vm.definirErroSenhaImportacao("Senha incorreta ou arquivo alterado.")
        vm.definirPrevia(plano)

        assertEquals("payload-cifrado-extenso", vm.textoCifrado)
        assertEquals("Senha incorreta ou arquivo alterado.", vm.erroSenhaImportacao)
        assertEquals(plano, vm.previa)

        vm.limparTextoCifrado()
        assertNull(vm.textoCifrado)
        assertNull(vm.erroSenhaImportacao)
        assertEquals(plano, vm.previa)

        vm.cancelarPrevia()
        assertNull(vm.previa)
        assertTrue(vm.feedbackBackup is FeedbackBackup.Sucesso)
        assertEquals("Importação cancelada. Nada foi alterado.", vm.feedbackBackup?.mensagem)
    }

    @Test
    fun iniciarExportacaoRegistraSucessoOuErroTipadoEMantemControleOcupado() =
        runTest(dispatcher) {
            val vm = ConfiguracoesViewModel()
            val bloqueio = CompletableDeferred<Unit>()

            vm.iniciarExportacao(comSenha = true) {
                bloqueio.await()
            }

            assertTrue(vm.controleBackup.ocupado)
            assertEquals("Exportando backup…", vm.controleBackup.statusEmAndamento)

            bloqueio.complete(Unit)
            advanceUntilIdle()

            assertFalse(vm.controleBackup.ocupado)
            val feedback = vm.feedbackBackup as FeedbackBackup.Sucesso
            assertEquals("Backup exportado com senha.", feedback.mensagem)

            vm.iniciarExportacao(comSenha = false) {
                throw IllegalStateException("falha de escrita")
            }
            advanceUntilIdle()

            assertFalse(vm.controleBackup.ocupado)
            val erro = vm.feedbackBackup as FeedbackBackup.Erro
            assertEquals("Não foi possível exportar o backup.", erro.mensagem)

            vm.limparFeedbackBackup()
            assertNull(vm.feedbackBackup)
        }

    @Test
    fun iniciarDecifragemMantemDialogoComErroQuandoSenhaInvalidaEAbrePreviaQuandoValida() =
        runTest(dispatcher) {
            val vm = ConfiguracoesViewModel()
            val plano = planoFicticio()
            vm.definirTextoCifrado("cifrado")

            vm.iniciarDecifragemImportacao(
                decifrar = { throw SenhaBackupInvalida() },
                prepararPrevia = { plano },
            )
            advanceUntilIdle()

            assertEquals("cifrado", vm.textoCifrado)
            assertEquals("Senha incorreta ou arquivo alterado.", vm.erroSenhaImportacao)
            assertNull(vm.previa)

            vm.iniciarDecifragemImportacao(
                decifrar = { "{}" },
                prepararPrevia = { plano },
            )
            advanceUntilIdle()

            assertNull(vm.textoCifrado)
            assertNull(vm.erroSenhaImportacao)
            assertEquals(plano, vm.previa)
        }

    @Test
    fun iniciarAplicacaoImportacaoAtualizaConfigERegistraConfirmacao() =
        runTest(dispatcher) {
            val vm = ConfiguracoesViewModel()
            val plano = planoFicticio(ModoTema.ESCURO)
            vm.definirPrevia(plano)

            vm.iniciarAplicacaoImportacao(plano) {
                ConfigApp(modoTema = ModoTema.ESCURO)
            }
            advanceUntilIdle()

            assertNull(vm.previa)
            assertEquals(EstadoTela.Sucesso(ConfigApp(modoTema = ModoTema.ESCURO)), vm.estadoConfig)
            assertEquals(1, vm.versaoConfigImportada)
            assertEquals(ConfigApp(modoTema = ModoTema.ESCURO), vm.consumirConfigImportada())
            assertNull(vm.consumirConfigImportada())
            assertTrue(vm.feedbackBackup is FeedbackBackup.Sucesso)
        }
}
