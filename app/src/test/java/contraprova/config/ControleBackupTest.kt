package contraprova.config

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ControleBackupTest {
    @Test
    fun bloqueiaExecucaoConcorrenteERehabilitaAoConcluir() =
        runTest {
            val controle = ControleBackupEmAndamento()
            val bloqueio = CompletableDeferred<Unit>()
            var execucoes = 0

            assertFalse(controle.ocupado)
            assertNull(controle.statusEmAndamento)

            val primeira =
                async {
                    controle.executar("Exportando backup…") {
                        execucoes++
                        bloqueio.await()
                    }
                }
            testScheduler.runCurrent()

            assertTrue(controle.ocupado)
            assertEquals("Exportando backup…", controle.statusEmAndamento)
            assertFalse(controle.iniciar("Importando backup…"))
            assertEquals("Exportando backup…", controle.statusEmAndamento)

            val segunda = controle.executar("Lendo backup…") { execucoes++ }
            assertFalse(segunda)
            assertEquals(1, execucoes)

            bloqueio.complete(Unit)
            assertTrue(primeira.await())
            assertFalse(controle.ocupado)
            assertNull(controle.statusEmAndamento)
            assertTrue(controle.iniciar("Importando backup…"))
            controle.finalizar()
            assertFalse(controle.ocupado)
        }

    @Test
    fun limpaEstadoOcupadoEmCasoDeFalha() =
        runTest {
            val controle = ControleBackupEmAndamento()

            val falha =
                runCatching {
                    controle.executar("Importando backup…") {
                        assertTrue(controle.ocupado)
                        throw IllegalStateException("Falha simulada")
                    }
                }.exceptionOrNull()

            assertTrue(falha is IllegalStateException)
            assertFalse(controle.ocupado)
            assertNull(controle.statusEmAndamento)
        }

    @Test
    fun propagaCancellationExceptionELimpaEstadoOcupado() =
        runTest {
            val controle = ControleBackupEmAndamento()

            var cancelada = false
            try {
                controle.executar("Abrindo backup…") {
                    assertTrue(controle.ocupado)
                    throw CancellationException("Cancelado")
                }
            } catch (_: CancellationException) {
                cancelada = true
            }

            assertTrue(cancelada)
            assertFalse(controle.ocupado)
            assertNull(controle.statusEmAndamento)
        }
}
