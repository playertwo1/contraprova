package contraprova.dados

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import contraprova.analise.ArquivoSessoesRoom
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasosRoom
import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.conversa.ArquivoConversasRoom
import contraprova.conversa.Autor
import contraprova.conversa.Mensagem
import contraprova.conversa.SessaoConversa
import contraprova.ia.Papel
import contraprova.progresso.ArquivoProgressoRoom
import contraprova.progresso.ChaveRevisao
import contraprova.progresso.EntradaDiario
import contraprova.progresso.ItemRevisao
import contraprova.progresso.MapaPontosCegos
import contraprova.progresso.OrigemRevisao
import contraprova.progresso.RespostaRevisao
import contraprova.progresso.metricasD9
import contraprova.progresso.retencaoDe
import contraprova.treino.RegistroExercicioRapido
import contraprova.treino.RegistroTreinoRoom
import contraprova.treino.TipoExercicioRapido
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class RestauracaoBackupTest {
    private lateinit var banco: BancoContraprova

    @Before fun abrir() {
        banco =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext<Context>(),
                    BancoContraprova::class.java,
                ).build()
    }

    @After fun fechar() {
        banco.close()
    }

    private fun caso(
        id: String,
        criadoEm: Long = 1,
    ) = Caso(
        id,
        Empresa(
            "Padaria Fictícia",
            "Padaria Fictícia LTDA",
            "varejo",
            "São Paulo/SP",
            2000,
            5,
            "História fictícia",
        ),
        Nivel.INICIANTE,
        false,
        Pedido(
            "capital de giro",
            1000,
            12,
            "estoque",
            0,
        ),
        Dre("2025", 10000, 0, 10000, 5000, 2000, 3000, 0, 0, 3000),
        Balanco("2025", 100, 100, 200, 50, 50, 100, 200, 30, 30, 30),
        FluxoCaixa(
            "2025",
            3000,
            500,
            700,
        ),
        emptyList(),
        emptyList(),
        emptyList(),
        emptyList(),
        criadoEm,
    )

    /** Tudo o que o banco guarda, na forma bruta, para comparar antes e depois. */
    private suspend fun fotografia() =
        listOf(
            banco.casoDao().listar(),
            banco.sessaoDao().listar(),
            banco.progressoDao().mapas().sortedBy {
                it.sessaoId
            },
            banco.progressoDao().revisoes().sortedBy {
                it.id
            },
            banco.progressoDao().diario().sortedBy { it.id },
            banco.progressoDao().ciclos(),
            banco.progressoDao().trechos(),
            banco.exercicioRapidoDao().listar(),
            listOfNotNull(banco.documentoDao().buscar(CHAVE_CONFIG)),
        )

    private suspend fun lerTudo() =
        DadosBackup(
            casos = ArquivoCasosRoom(RepositorioCasos(banco.casoDao())).listar(),
            analises = ArquivoSessoesRoom(RepositorioSessoes(banco.sessaoDao())).listar(),
            conversas = ArquivoConversasRoom(RepositorioSessoes(banco.sessaoDao())).listar(),
            mapas = ArquivoProgressoRoom(banco.progressoDao()).mapas(),
            revisoes = ArquivoProgressoRoom(banco.progressoDao()).revisoes(),
            diario = ArquivoProgressoRoom(banco.progressoDao()).diario(),
            ciclos =
                banco.progressoDao().ciclos().map {
                    CicloBackup(it.id, it.inicioMs, it.fimMs, it.iniciadoPeloUsuario)
                },
            trechos =
                banco.progressoDao().trechos().map {
                    TrechoBackup(it.id, it.sessaoId, it.inicioMs, it.fimMs)
                },
            exerciciosRapidos = registro().listar(),
            configuracao = RepositorioConfigRoom(banco.documentoDao()).carregar(),
        )

    private fun registro() =
        RegistroTreinoRoom(
            banco.exercicioRapidoDao(),
            File(
                ApplicationProvider.getApplicationContext<Context>().cacheDir,
                "treino-inexistente-no-teste.json",
            ),
        )

    private val referencias = setOf("ref-01", "ref-02")

    private val backup =
        DadosBackup(
            casos = listOf(caso("c1"), caso("c2", 5)),
            analises = listOf(SessaoAnalise("a1", "c1", criadaEm = 1, atualizadaEm = 3)),
            conversas =
                listOf(
                    SessaoConversa(
                        "v1",
                        "c2",
                        mensagens = listOf(Mensagem("m1", Autor.GERENTE, "olá fictício", 2)),
                        criadaEm = 1,
                        atualizadaEm = 4,
                    ),
                ),
            mapas =
                listOf(
                    MapaPontosCegos("c1", "a1", listOf("ciclo_caixa"), emptyList(), emptyList(), 6, 3),
                ),
            revisoes =
                listOf(
                    ItemRevisao(
                        "r1",
                        OrigemRevisao.CONVERSA,
                        "m1",
                        "revisar",
                        0,
                        50,
                        resposta = RespostaRevisao.ACERTEI,
                        respostas = listOf(RespostaRevisao.NAO_LEMBREI, RespostaRevisao.ACERTEI),
                    ),
                ),
            diario = listOf(EntradaDiario("d1", "anotação fictícia", null, 8)),
            ciclos =
                listOf(
                    CicloBackup(
                        "1700000000000",
                        1_700_000_000_000,
                        1_700_000_000_000 + 28L * 24 * 60 * 60 * 1000,
                        true,
                    ),
                ),
            exerciciosRapidos =
                listOf(
                    RegistroExercicioRapido("e1", TipoExercicioRapido.REESCRITA, "ref-01", 9),
                ),
            trechos =
                listOf(
                    TrechoBackup("a1@10", "a1", 10, 70_000),
                    TrechoBackup("v1@80", "v1", 80, 140_000),
                ),
            configuracao =
                ConfigApp(
                    modelos = MODELOS_PADRAO + (Papel.AVALIADOR to "gpt-6-luna"),
                    modoTema = ModoTema.ESCURO,
                ),
        )

    @Test fun restauraTodosOsTiposELeEmPeloAdaptadoresReais() =
        runTest {
            val plano = planejarImportacao(backup, lerTudo(), referencias)
            ImportadorBackup(banco.restauracaoDao()).aplicar(plano)
            val lido = lerTudo()
            assertEquals(
                backup.copy(),
                lido.let {
                    it.copy(casos = it.casos.sortedBy { c -> c.id })
                },
            )
            val arquivo = ArquivoProgressoRoom(banco.progressoDao())
            assertEquals(retencaoDe(lido.revisoes), arquivo.retencaoRevisoes())
            assertEquals(
                setOf(ChaveRevisao(OrigemRevisao.CONVERSA, "m1")),
                arquivo.chavesExistentes(OrigemRevisao.CONVERSA, listOf("m1")),
            )
        }

    @Test fun instalacaoVaziaRestauraOExercicio() =
        runTest {
            ImportadorBackup(
                banco.restauracaoDao(),
            ).aplicar(planejarImportacao(backup, lerTudo(), referencias))
            assertEquals(backup.exerciciosRapidos, registro().listar())
            assertTrue(
                banco
                    .progressoDao()
                    .ciclos()
                    .single()
                    .iniciadoPeloUsuario,
            )
        }

    @Test fun exerciciosNaoMudamAD9NemAAgenda() =
        runTest {
            val importador = ImportadorBackup(banco.restauracaoDao())
            importador.aplicar(planejarImportacao(backup, lerTudo(), referencias))

            suspend fun d9ComAgenda() =
                lerTudo().let { d ->
                    metricasD9(
                        d.mapas,
                        d.analises,
                        d.conversas,
                        d.diario,
                        1_700_000_100_000,
                        ZoneId.of("America/Sao_Paulo"),
                    ) to
                        d.revisoes
                }
            val antes = d9ComAgenda()
            val mais =
                backup.copy(
                    exerciciosRapidos =
                        listOf(
                            RegistroExercicioRapido("e2", TipoExercicioRapido.PROXIMA_PERGUNTA, "ref-02", 11),
                        ),
                )
            importador.aplicar(planejarImportacao(mais, lerTudo(), referencias))
            assertEquals(antes, d9ComAgenda())
            assertEquals(setOf("e1", "e2"), registro().listar().map { it.id }.toSet())
        }

    @Test fun restauracaoRepetidaEhIdempotente() =
        runTest {
            val importador = ImportadorBackup(banco.restauracaoDao())
            importador.aplicar(planejarImportacao(backup, lerTudo(), referencias))
            val antes = fotografia()
            val plano2 = planejarImportacao(backup, lerTudo(), referencias)
            assertTrue(!plano2.temMudancas && plano2.conflitos.isEmpty())
            importador.aplicar(plano2)
            assertEquals(antes, fotografia())
        }

    @Test fun conflitoPreservaOSessaoMaisRecenteJaNoBanco() =
        runTest {
            val importador = ImportadorBackup(banco.restauracaoDao())
            importador.aplicar(
                planejarImportacao(
                    backup.copy(
                        analises = listOf(SessaoAnalise("a1", "c1", criadaEm = 1, atualizadaEm = 100)),
                    ),
                    lerTudo(),
                    referencias,
                ),
            )
            importador.aplicar(planejarImportacao(backup, lerTudo(), referencias))
            assertEquals(100L, lerTudo().analises.single().atualizadaEm)
        }

    @Test fun falhaNoMeioDaImportacaoMantemOBancoIgual() =
        runTest {
            val importador = ImportadorBackup(banco.restauracaoDao())
            // Estado inicial já com dados e configuração própria.
            val inicial =
                DadosBackup(
                    casos = listOf(caso("c0")),
                    analises = listOf(SessaoAnalise("a0", "c0", criadaEm = 1, atualizadaEm = 1)),
                    diario = listOf(EntradaDiario("d0", "anotação anterior", null, 1)),
                    configuracao = ConfigApp(modoTema = ModoTema.CLARO),
                )
            importador.aplicar(planejarImportacao(inicial, lerTudo(), referencias))
            val antes = fotografia()
            val plano = planejarImportacao(backup, lerTudo(), referencias)

            // Falha em cada etapa possível: casos, sessões e mapas já gravados na transação devem ser desfeitos.
            listOf("casos", "sessoes", "mapas", "revisoes", "diario", "ciclos", "trechos", "exercicios", "configuracao").forEach { etapa ->
                try {
                    importador.aplicar(plano) {
                        if (it ==
                            etapa
                        ) {
                            throw IllegalStateException("falha injetada em $etapa")
                        }
                    }
                    fail("a falha injetada em $etapa deveria interromper a importação")
                } catch (e: IllegalStateException) {
                    assertEquals("falha injetada em $etapa", e.message)
                }
                assertEquals("banco mudou após falha em $etapa", antes, fotografia())
            }
            assertEquals(
                ModoTema.CLARO,
                RepositorioConfigRoom(banco.documentoDao()).carregar().modoTema,
            )

            // Sem falha, a mesma importação conclui normalmente.
            importador.aplicar(plano)
            assertEquals(
                ModoTema.ESCURO,
                RepositorioConfigRoom(banco.documentoDao()).carregar().modoTema,
            )
            assertEquals(setOf("c0", "c1", "c2"), lerTudo().casos.map { it.id }.toSet())
        }
}
