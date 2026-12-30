package contraprova.dados

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RepositorioConfigRoomTest {
    private class DocumentoDaoFalso(
        private val aoBuscar: (suspend () -> Unit)? = null,
    ) : DocumentoDao {
        private val estado = MutableStateFlow<Map<String, DocumentoEntidade>>(emptyMap())

        override suspend fun salvar(documento: DocumentoEntidade) {
            estado.value = estado.value + (documento.chave to documento)
        }

        override suspend fun buscar(chave: String): DocumentoEntidade? {
            aoBuscar?.invoke()
            return estado.value[chave]
        }

        override suspend fun comPrefixo(prefixo: String) = estado.value.values.filter { it.chave.startsWith(prefixo) }

        override fun observar(chave: String): Flow<DocumentoEntidade?> = estado.map { it[chave] }

        fun valorBruto(chave: String): String? = estado.value[chave]?.dados
    }

    @Test
    fun atualizarVelocidadeAposLembretesPreservaTodasPreferenciasDeLembrete() =
        runTest {
            val repo = RepositorioConfigRoom(DocumentoDaoFalso())

            repo.atualizar {
                it.copy(
                    lembretesAtivos = true,
                    lembreteHora = 21,
                    lembreteMinuto = 30,
                    lembreteMinimoRevisoes = 3,
                    lembreteMetaSemanal = false,
                )
            }
            val finalConfig = repo.atualizar { it.copy(velocidadeLeitura = 1.5f) }

            assertTrue(finalConfig.lembretesAtivos)
            assertEquals(21, finalConfig.lembreteHora)
            assertEquals(30, finalConfig.lembreteMinuto)
            assertEquals(3, finalConfig.lembreteMinimoRevisoes)
            assertEquals(false, finalConfig.lembreteMetaSemanal)
            assertEquals(1.5f, finalConfig.velocidadeLeitura, 0.0001f)
            assertEquals(finalConfig, repo.carregar())
        }

    @Test
    fun atualizarConcorrenteSerializaEmOrdemSemPerderCampos() =
        runTest {
            val primeiraLeituraIniciada = CompletableDeferred<Unit>()
            val liberarPrimeiraLeitura = CompletableDeferred<Unit>()
            var leituras = 0
            val dao =
                DocumentoDaoFalso(
                    aoBuscar = {
                        leituras++
                        if (leituras == 1) {
                            primeiraLeituraIniciada.complete(Unit)
                            liberarPrimeiraLeitura.await()
                        }
                    },
                )
            val repo = RepositorioConfigRoom(dao)

            val primeira =
                async {
                    repo.atualizar {
                        it.copy(
                            lembretesAtivos = true,
                            lembreteHora = 20,
                            lembreteMinuto = 15,
                            lembreteMinimoRevisoes = 5,
                            lembreteMetaSemanal = false,
                        )
                    }
                }
            primeiraLeituraIniciada.await()

            val segunda =
                async {
                    repo.atualizar { it.copy(velocidadeLeitura = 1.25f) }
                }
            val terceira =
                async {
                    repo.atualizar { it.copy(velocidadeLeitura = 1.5f) }
                }
            yield()

            liberarPrimeiraLeitura.complete(Unit)
            primeira.await()
            segunda.await()
            val resultadoFinal = terceira.await()

            assertTrue(resultadoFinal.lembretesAtivos)
            assertEquals(20, resultadoFinal.lembreteHora)
            assertEquals(15, resultadoFinal.lembreteMinuto)
            assertEquals(5, resultadoFinal.lembreteMinimoRevisoes)
            assertEquals(false, resultadoFinal.lembreteMetaSemanal)
            assertEquals(1.5f, resultadoFinal.velocidadeLeitura, 0.0001f)
            assertEquals(resultadoFinal, repo.carregar())
        }

    @Test
    fun observarEmiteAtualizacoesEDecodificaJsonCorrompidoSemSobrescrever() =
        runTest {
            val dao = DocumentoDaoFalso()
            val repo = RepositorioConfigRoom(dao)
            val emissoes = mutableListOf<ConfigApp>()

            val coleta =
                launch {
                    repo.observar().collect { emissoes += it }
                }
            yield()

            repo.atualizar { it.copy(lembretesAtivos = true, lembreteHora = 18) }
            yield()

            val restaurada = ConfigApp(modoTema = ModoTema.ESCURO, velocidadeLeitura = 0.75f)
            dao.salvar(DocumentoEntidade(CHAVE_CONFIG, codificarConfig(restaurada)))
            yield()

            assertEquals(
                listOf(
                    ConfigApp(),
                    ConfigApp(lembretesAtivos = true, lembreteHora = 18),
                    restaurada,
                ),
                emissoes,
            )

            dao.salvar(DocumentoEntidade(CHAVE_CONFIG, "{corrompido"))
            yield()

            assertEquals(ConfigApp(), repo.observar().first())
            assertEquals("{corrompido", dao.valorBruto(CHAVE_CONFIG))

            coleta.cancel()
        }
}
