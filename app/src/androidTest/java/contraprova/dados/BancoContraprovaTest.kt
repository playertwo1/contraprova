package contraprova.dados

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import contraprova.ia.Papel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BancoContraprovaTest {
    private lateinit var banco: BancoContraprova

    @Before
    fun abrir() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        banco = Room.inMemoryDatabaseBuilder(context, BancoContraprova::class.java).build()
    }

    @After
    fun fechar() {
        banco.close()
    }

    @Test
    fun configSemLinhaDevolvePadrao() =
        runTest {
            assertEquals(ConfigApp(), RepositorioConfigRoom(banco.documentoDao()).carregar())
        }

    @Test
    fun configIdaEVolta() =
        runTest {
            val repo = RepositorioConfigRoom(banco.documentoDao())
            val config = ConfigApp(modelos = MODELOS_PADRAO + (Papel.CONTRAPROVA to "gpt-6-luna"))
            repo.salvar(config)
            assertEquals(config, repo.carregar())
        }

    @Test
    fun configCorrompidaDevolvePadraoSemSobrescrever() =
        runTest {
            val dao = banco.documentoDao()
            dao.salvar(DocumentoEntidade(CHAVE_CONFIG, "{corrompido"))
            assertEquals(ConfigApp(), RepositorioConfigRoom(dao).carregar())
            assertEquals("{corrompido", dao.buscar(CHAVE_CONFIG)?.dados)
        }

    @Test
    fun configComPapelAusenteRecebePadrao() =
        runTest {
            val dao = banco.documentoDao()
            dao.salvar(DocumentoEntidade(CHAVE_CONFIG, """{"modelos":{"GERADOR":"x"}}"""))
            val lida = RepositorioConfigRoom(dao).carregar()
            assertEquals("x", lida.modelos[Papel.GERADOR])
            assertEquals(MODELOS_PADRAO[Papel.AVALIADOR], lida.modelos[Papel.AVALIADOR])
        }

    @Test
    fun configObservarEAtualizarPreservamCamposEmRoom() =
        runTest {
            val repo = RepositorioConfigRoom(banco.documentoDao())
            assertEquals(ConfigApp(), repo.observar().first())

            val lembrete =
                async {
                    repo.atualizar {
                        it.copy(
                            lembretesAtivos = true,
                            lembreteHora = 20,
                            lembreteMinuto = 45,
                            lembreteMinimoRevisoes = 3,
                            lembreteMetaSemanal = false,
                        )
                    }
                }
            val velocidade =
                async {
                    repo.atualizar { it.copy(velocidadeLeitura = 1.25f) }
                }
            lembrete.await()
            velocidade.await()

            val observada = repo.observar().first()
            assertTrue(observada.lembretesAtivos)
            assertEquals(20, observada.lembreteHora)
            assertEquals(45, observada.lembreteMinuto)
            assertEquals(3, observada.lembreteMinimoRevisoes)
            assertEquals(false, observada.lembreteMetaSemanal)
            assertEquals(1.25f, observada.velocidadeLeitura, 0.0001f)
        }

    @Test
    fun casosSalvarListarOrdemExcluir() =
        runTest {
            val repo = RepositorioCasos(banco.casoDao())
            repo.salvar(CasoEntidade("a", criadoEm = 1, dados = "{\"n\":1}"))
            repo.salvar(CasoEntidade("b", criadoEm = 3, dados = "{\"n\":3}"))
            repo.salvar(CasoEntidade("c", criadoEm = 2, dados = "{\"n\":2}"))

            assertEquals(listOf("b", "c", "a"), repo.listar().map { it.id })
            assertEquals("{\"n\":2}", repo.buscar("c")?.dados)

            repo.salvar(CasoEntidade("c", criadoEm = 2, dados = "{\"n\":22}"))
            assertEquals("{\"n\":22}", repo.buscar("c")?.dados)
            assertEquals(3, repo.listar().size)

            repo.excluir("b")
            assertNull(repo.buscar("b"))
            assertEquals(listOf("c", "a"), repo.listar().map { it.id })
        }

    @Test
    fun sessoesSalvarListarOrdemExcluir() =
        runTest {
            val repo = RepositorioSessoes(banco.sessaoDao())
            repo.salvar(
                SessaoEntidade("s1", casoId = "a", modo = "ANALISE", criadaEm = 10, dados = "{}"),
            )
            repo.salvar(
                SessaoEntidade("s2", casoId = "a", modo = "CONVERSA", criadaEm = 30, dados = "{}"),
            )
            repo.salvar(
                SessaoEntidade("s3", casoId = "b", modo = "ANALISE", criadaEm = 20, dados = "{}"),
            )

            assertEquals(listOf("s2", "s3", "s1"), repo.listar().map { it.id })
            assertEquals("CONVERSA", repo.buscar("s2")?.modo)

            repo.excluir("s2")
            assertNull(repo.buscar("s2"))
            assertEquals(listOf("s3", "s1"), repo.listar().map { it.id })
        }
}
