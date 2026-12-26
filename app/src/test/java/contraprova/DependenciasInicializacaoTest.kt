package contraprova

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class DependenciasInicializacaoTest {
    @Test
    fun chamadasConcorrentesExecutamInicializacaoUmaUnicaVez() {
        val guarda = GuardaInicializacao()
        val execucoes = AtomicInteger(0)
        val totalThreads = 8
        val prontas = CountDownLatch(totalThreads)
        val liberar = CountDownLatch(1)
        val concluidas = CountDownLatch(totalThreads)
        val erro = AtomicReference<Throwable?>(null)
        val executor = Executors.newFixedThreadPool(totalThreads)

        try {
            repeat(totalThreads) {
                executor.submit {
                    try {
                        prontas.countDown()
                        assertTrue(liberar.await(5, TimeUnit.SECONDS))
                        guarda.garantir {
                            execucoes.incrementAndGet()
                        }
                    } catch (t: Throwable) {
                        erro.compareAndSet(null, t)
                    } finally {
                        concluidas.countDown()
                    }
                }
            }

            assertTrue(prontas.await(5, TimeUnit.SECONDS))
            liberar.countDown()
            assertTrue(concluidas.await(5, TimeUnit.SECONDS))
            erro.get()?.let { throw it }
            assertEquals(1, execucoes.get())

            // Chamada subsequente usa o caminho rápido sem executar novamente.
            guarda.garantir {
                execucoes.incrementAndGet()
            }
            assertEquals(1, execucoes.get())
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun chamadaConcorrenteAguardaConclusaoCompletaAntesDeRetornar() {
        val guarda = GuardaInicializacao()
        val iniciouPrimeiroPasso = CountDownLatch(1)
        val liberarConclusao = CountDownLatch(1)
        val segundaThreadIniciou = CountDownLatch(1)
        val segundaThreadRetornou = CountDownLatch(1)
        val erro = AtomicReference<Throwable?>(null)
        var primeiroCampoInicializado = false
        var ultimoCampoInicializado = false
        var segundaThreadObservouUltimoCampo = false
        val executor = Executors.newFixedThreadPool(2)

        try {
            val primeira =
                executor.submit {
                    try {
                        guarda.garantir {
                            primeiroCampoInicializado = true
                            iniciouPrimeiroPasso.countDown()
                            assertTrue(liberarConclusao.await(5, TimeUnit.SECONDS))
                            ultimoCampoInicializado = true
                        }
                    } catch (t: Throwable) {
                        erro.compareAndSet(null, t)
                    }
                }

            assertTrue(iniciouPrimeiroPasso.await(5, TimeUnit.SECONDS))
            assertTrue(primeiroCampoInicializado)
            assertFalse(ultimoCampoInicializado)

            val segunda =
                executor.submit {
                    try {
                        segundaThreadIniciou.countDown()
                        guarda.garantir {
                            fail("A segunda thread nao deveria executar a inicializacao")
                        }
                        segundaThreadObservouUltimoCampo = ultimoCampoInicializado
                    } catch (t: Throwable) {
                        erro.compareAndSet(null, t)
                    } finally {
                        segundaThreadRetornou.countDown()
                    }
                }

            assertTrue(segundaThreadIniciou.await(5, TimeUnit.SECONDS))
            // Enquanto a primeira thread não concluir, a segunda permanece bloqueada.
            assertFalse(segundaThreadRetornou.await(150, TimeUnit.MILLISECONDS))

            liberarConclusao.countDown()
            primeira.get(5, TimeUnit.SECONDS)
            segunda.get(5, TimeUnit.SECONDS)
            erro.get()?.let { throw it }

            assertTrue(segundaThreadObservouUltimoCampo)
        } finally {
            liberarConclusao.countDown()
            executor.shutdownNow()
        }
    }

    @Test
    fun falhaNaInicializacaoPermiteNovaTentativa() {
        val guarda = GuardaInicializacao()
        val tentativas = AtomicInteger(0)
        var concluido = false

        try {
            guarda.garantir {
                tentativas.incrementAndGet()
                throw IllegalStateException("falha simulada na primeira tentativa")
            }
            fail("Deveria propagar a excecao da primeira tentativa")
        } catch (esperado: IllegalStateException) {
            assertEquals("falha simulada na primeira tentativa", esperado.message)
        }

        assertEquals(1, tentativas.get())
        assertFalse(concluido)

        guarda.garantir {
            tentativas.incrementAndGet()
            concluido = true
        }

        assertEquals(2, tentativas.get())
        assertTrue(concluido)

        // Depois de concluída com sucesso, novas chamadas não reexecutam.
        guarda.garantir {
            tentativas.incrementAndGet()
        }
        assertEquals(2, tentativas.get())
    }
}
