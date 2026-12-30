package contraprova.caso

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarcacaoCasoTest {
    private class Memoria(
        var falhar: Boolean = false,
    ) : ArquivoMarcas {
        var guardado = MarcasCaso("caso", listOf("pedido.valor"))

        override suspend fun doCaso(casoId: String) = guardado

        override suspend fun listar() = listOf(guardado)

        override suspend fun alternar(
            casoId: String,
            numero: String,
            agora: Long,
        ): MarcasCaso {
            if (falhar) error("disco cheio")
            val numeros = if (numero in guardado.numeros) guardado.numeros - numero else guardado.numeros + numero
            guardado = guardado.copy(numeros = numeros)
            return guardado
        }
    }

    private val numero = NumeroDossie("fluxo.coberturaDivida", "Cobertura da dívida com pedido", "1,62x")

    @Test fun carregaAlternaEGuarda() =
        runBlocking {
            val arquivo = Memoria()
            val marcacao = MarcacaoCaso("caso", arquivo, CoroutineScope(Dispatchers.Unconfined))
            marcacao.carregar()
            assertTrue(marcacao.marcado("pedido.valor"))

            marcacao.alternar(numero.id)
            marcacao.alternar("pedido.valor")

            assertTrue(marcacao.marcado(numero.id))
            assertFalse(marcacao.marcado("pedido.valor"))
            assertEquals(listOf(numero.id), arquivo.guardado.numeros)
        }

    @Test fun falhaAoGuardarVoltaAoQueEstavaGuardado() =
        runBlocking {
            val arquivo = Memoria(falhar = true)
            val marcacao = MarcacaoCaso("caso", arquivo, CoroutineScope(Dispatchers.Unconfined))
            marcacao.carregar()

            marcacao.alternar(numero.id)

            assertFalse(marcacao.marcado(numero.id))
            assertTrue(marcacao.marcado("pedido.valor"))
        }

    @Test fun toqueAntesDaPrimeiraLeituraTerminaIgualAoGuardado() =
        runBlocking {
            val arquivo = Memoria()
            val leitura = CompletableDeferred<Unit>()
            val lento =
                object : ArquivoMarcas by arquivo {
                    override suspend fun doCaso(casoId: String): MarcasCaso {
                        val antiga = arquivo.guardado
                        leitura.await()
                        return antiga
                    }
                }
            val marcacao = MarcacaoCaso("caso", lento, CoroutineScope(Dispatchers.Unconfined))
            val carga = launch(Dispatchers.Unconfined) { marcacao.carregar() }

            marcacao.alternar(numero.id)
            leitura.complete(Unit)
            carga.join()

            assertEquals(listOf("pedido.valor", numero.id), arquivo.guardado.numeros)
            assertTrue(marcacao.marcado(numero.id))
            assertTrue(marcacao.marcado("pedido.valor"))
        }

    @Test fun citarPreservaOQueJaFoiEscrito() {
        assertEquals("Cobertura da dívida com pedido: 1,62x ", citarNumero("  ", numero))
        assertEquals("Aguenta a parcela. Cobertura da dívida com pedido: 1,62x ", citarNumero("Aguenta a parcela.\n", numero))
    }
}
