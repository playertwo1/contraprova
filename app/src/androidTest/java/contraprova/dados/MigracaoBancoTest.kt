package contraprova.dados

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import contraprova.progresso.ArquivoProgressoRoom
import contraprova.progresso.ChaveRevisao
import contraprova.progresso.CicloProgresso
import contraprova.progresso.EntradaDiario
import contraprova.progresso.ItemRevisao
import contraprova.progresso.MapaPontosCegos
import contraprova.progresso.OrigemRevisao
import contraprova.progresso.RespostaRevisao
import contraprova.progresso.RetencaoRevisao
import contraprova.progresso.TrechoAtivo
import contraprova.progresso.retencaoDe
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Cria um banco no formato da v0.2.0 (versão 1, progresso em documentos únicos) e abre com o Room atual. */
@RunWith(AndroidJUnit4::class)
class MigracaoBancoTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val nome = "migracao-teste.db"
    private var banco: BancoContraprova? = null

    private val mapa =
        MapaPontosCegos("c1", "s1", listOf("ciclo_caixa"), emptyList(), emptyList(), 5, 5)
    private val revisao =
        ItemRevisao("r1", OrigemRevisao.PONTO_CEGO, "ciclo_caixa", "revisar", 1, 99)
    private val entrada = EntradaDiario("d1", "anotação fictícia", null, 7)

    @Before fun limpar() {
        context.deleteDatabase(nome)
    }

    @After fun fechar() {
        banco?.close()
        context.deleteDatabase(nome)
    }

    private fun criarBancoV1(documentos: Map<String, String>) {
        val db = context.openOrCreateDatabase(nome, Context.MODE_PRIVATE, null)
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `caso` (`id` TEXT NOT NULL, `criadoEm` INTEGER NOT NULL, `dados` TEXT NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `sessao` (`id` TEXT NOT NULL, `casoId` TEXT NOT NULL, `modo` TEXT NOT NULL, `criadaEm` INTEGER NOT NULL, `dados` TEXT NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `documento` (`chave` TEXT NOT NULL, `dados` TEXT NOT NULL, PRIMARY KEY(`chave`))",
        )
        documentos.forEach { (chave, dados) ->
            db.execSQL(
                "INSERT INTO documento (chave, dados) VALUES (?, ?)",
                arrayOf<Any?>(chave, dados),
            )
        }
        db.execSQL("PRAGMA user_version = 1")
        db.close()
    }

    /** Versão 2: tabelas do progresso da C5, sem ciclo, trechos nem os índices da C6A.6. */
    private fun criarBancoV2() {
        val db = context.openOrCreateDatabase(nome, Context.MODE_PRIVATE, null)
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `caso` (`id` TEXT NOT NULL, `criadoEm` INTEGER NOT NULL, `dados` TEXT NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `sessao` (`id` TEXT NOT NULL, `casoId` TEXT NOT NULL, `modo` TEXT NOT NULL, `criadaEm` INTEGER NOT NULL, `dados` TEXT NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `documento` (`chave` TEXT NOT NULL, `dados` TEXT NOT NULL, PRIMARY KEY(`chave`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `progresso_mapa` (`sessaoId` TEXT NOT NULL, `casoId` TEXT NOT NULL, `geradoEm` INTEGER NOT NULL, `dados` TEXT NOT NULL, PRIMARY KEY(`sessaoId`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `progresso_revisao` (`id` TEXT NOT NULL, `proximaEm` INTEGER NOT NULL, `concluido` INTEGER NOT NULL, `dados` TEXT NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `progresso_diario` (`id` TEXT NOT NULL, `criadaEm` INTEGER NOT NULL, `dados` TEXT NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "INSERT INTO progresso_mapa (sessaoId, casoId, geradoEm, dados) VALUES (?, ?, ?, ?)",
            arrayOf<Any?>(
                mapa.sessaoId,
                mapa.casoId,
                mapa.geradoEm,
                Json.encodeToString(MapaPontosCegos.serializer(), mapa),
            ),
        )
        db.execSQL(
            "INSERT INTO progresso_revisao (id, proximaEm, concluido, dados) VALUES (?, ?, ?, ?)",
            arrayOf<Any?>(
                revisao.id,
                revisao.proximaEm,
                if (revisao.concluido) 1 else 0,
                Json.encodeToString(ItemRevisao.serializer(), revisao),
            ),
        )
        db.execSQL(
            "INSERT INTO progresso_diario (id, criadaEm, dados) VALUES (?, ?, ?)",
            arrayOf<Any?>(
                entrada.id,
                entrada.criadaEm,
                Json.encodeToString(EntradaDiario.serializer(), entrada),
            ),
        )
        db.execSQL("PRAGMA user_version = 2")
        db.close()
    }

    /** Versão 3: ciclo sem a marca de início explícito e sem a tabela de exercícios rápidos. */
    private fun criarBancoV3() {
        criarBancoV2()
        val db = context.openOrCreateDatabase(nome, Context.MODE_PRIVATE, null)
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `progresso_ciclo` (`id` TEXT NOT NULL, `inicioMs` INTEGER NOT NULL, `fimMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `progresso_trecho` (`id` TEXT NOT NULL, `sessaoId` TEXT NOT NULL, `inicioMs` INTEGER NOT NULL, `fimMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_progresso_trecho_sessaoId` ON `progresso_trecho` (`sessaoId`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_sessao_casoId_modo` ON `sessao` (`casoId`, `modo`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_progresso_mapa_casoId` ON `progresso_mapa` (`casoId`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_progresso_revisao_proximaEm` ON `progresso_revisao` (`proximaEm`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_progresso_diario_criadaEm` ON `progresso_diario` (`criadaEm`)",
        )
        db.execSQL("INSERT INTO caso (id, criadoEm, dados) VALUES ('c1', 1, '{}')")
        db.execSQL(
            "INSERT INTO sessao (id, casoId, modo, criadaEm, dados) VALUES ('s1', 'c1', 'analise', 1, '{}')",
        )
        db.execSQL("INSERT INTO documento (chave, dados) VALUES ('$CHAVE_CONFIG', '{}')")
        db.execSQL("INSERT INTO progresso_ciclo (id, inicioMs, fimMs) VALUES ('1000', 1000, 2000)")
        db.execSQL(
            "INSERT INTO progresso_trecho (id, sessaoId, inicioMs, fimMs) VALUES ('s1@1', 's1', 1, 2)",
        )
        db.execSQL("PRAGMA user_version = 3")
        db.close()
    }

    /** Versão 4: igual à versão 3 com `iniciadoPeloUsuario` e `exercicio_rapido`, antes das colunas de retenção/chaves. */
    private fun criarBancoV4(revisoesExtras: List<Triple<String, Long, Pair<Int, String>>> = emptyList()) {
        criarBancoV3()
        val db = context.openOrCreateDatabase(nome, Context.MODE_PRIVATE, null)
        db.execSQL(
            "ALTER TABLE `progresso_ciclo` ADD COLUMN `iniciadoPeloUsuario` INTEGER NOT NULL DEFAULT 0",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `exercicio_rapido` (`id` TEXT NOT NULL, `tipo` TEXT NOT NULL, `casoReferenciaId` TEXT NOT NULL, `respondidoEm` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        revisoesExtras.forEach { (id, proximaEm, estadoEDados) ->
            db.execSQL(
                "INSERT OR REPLACE INTO progresso_revisao (id, proximaEm, concluido, dados) VALUES (?, ?, ?, ?)",
                arrayOf<Any?>(id, proximaEm, estadoEDados.first, estadoEDados.second),
            )
        }
        db.execSQL("PRAGMA user_version = 4")
        db.close()
    }

    /** Versão 5: com contadores de retenção e chaves `(origem, referencia)`, antes da coluna `suspenso`. */
    private fun criarBancoV5(revisoesExtras: List<Triple<String, Long, Pair<Int, String>>> = emptyList()) {
        criarBancoV4(revisoesExtras)
        val db = context.openOrCreateDatabase(nome, Context.MODE_PRIVATE, null)
        db.execSQL(
            "ALTER TABLE `progresso_revisao` ADD COLUMN `naoLembrei` INTEGER NOT NULL DEFAULT 0",
        )
        db.execSQL(
            "ALTER TABLE `progresso_revisao` ADD COLUMN `parcial` INTEGER NOT NULL DEFAULT 0",
        )
        db.execSQL(
            "ALTER TABLE `progresso_revisao` ADD COLUMN `acertei` INTEGER NOT NULL DEFAULT 0",
        )
        db.execSQL(
            "ALTER TABLE `progresso_revisao` ADD COLUMN `facil` INTEGER NOT NULL DEFAULT 0",
        )
        db.execSQL(
            "ALTER TABLE `progresso_revisao` ADD COLUMN `origem` TEXT NOT NULL DEFAULT ''",
        )
        db.execSQL(
            "ALTER TABLE `progresso_revisao` ADD COLUMN `referencia` TEXT NOT NULL DEFAULT ''",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_progresso_revisao_concluido_proximaEm` ON `progresso_revisao` (`concluido`, `proximaEm`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_progresso_revisao_origem_referencia` ON `progresso_revisao` (`origem`, `referencia`)",
        )
        db.execSQL("PRAGMA user_version = 5")
        db.close()
    }

    /** Versão 6: com coluna `suspenso` e índice composto, antes de permitir encontros sem `Caso` em `sessao`. */
    private fun criarBancoV6() {
        criarBancoV5()
        val db = context.openOrCreateDatabase(nome, Context.MODE_PRIVATE, null)
        db.execSQL(
            "ALTER TABLE `progresso_revisao` ADD COLUMN `suspenso` INTEGER NOT NULL DEFAULT 0",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_progresso_revisao_concluido_suspenso_proximaEm` ON `progresso_revisao` (`concluido`, `suspenso`, `proximaEm`)",
        )
        db.execSQL("PRAGMA user_version = 6")
        db.close()
    }

    private fun abrir() =
        Room
            .databaseBuilder(
                context,
                BancoContraprova::class.java,
                nome,
            ).addMigrations(MIGRACAO_1_2, MIGRACAO_2_3, MIGRACAO_3_4, MIGRACAO_4_5, MIGRACAO_5_6, MIGRACAO_6_7)
            .build()
            .also {
                banco =
                    it
            }

    @Test fun migracaoPreservaMapasRevisoesEDiarioExistentes() =
        runTest {
            criarBancoV1(
                mapOf(
                    CHAVE_LEGADA_MAPAS to
                        Json.encodeToString(ListSerializer(MapaPontosCegos.serializer()), listOf(mapa)),
                    CHAVE_LEGADA_REVISOES to
                        Json.encodeToString(ListSerializer(ItemRevisao.serializer()), listOf(revisao)),
                    CHAVE_LEGADA_DIARIO to
                        Json.encodeToString(
                            ListSerializer(EntradaDiario.serializer()),
                            listOf(entrada),
                        ),
                    CHAVE_CONFIG to """{"modoTema":"ESCURO"}""",
                ),
            )
            val db = abrir()
            val arquivo = ArquivoProgressoRoom(db.progressoDao())
            assertEquals(listOf(mapa), arquivo.mapas())
            assertEquals(listOf(revisao), arquivo.revisoes())
            assertEquals(listOf(entrada), arquivo.diario())
            assertTrue(arquivo.ciclos().isEmpty() && arquivo.trechos().isEmpty())
            assertEquals(ModoTema.ESCURO, RepositorioConfigRoom(db.documentoDao()).carregar().modoTema)
            // Os documentos antigos continuam disponíveis para recuperação.
            assertTrue(db.documentoDao().buscar(CHAVE_LEGADA_MAPAS) != null)
        }

    @Test fun documentoLegadoIlegivelEhPreservadoENaoViraColecaoVazia() =
        runTest {
            criarBancoV1(
                mapOf(
                    CHAVE_LEGADA_MAPAS to "{corrompido",
                    CHAVE_LEGADA_REVISOES to
                        Json.encodeToString(ListSerializer(ItemRevisao.serializer()), listOf(revisao)),
                ),
            )
            val db = abrir()
            assertEquals("{corrompido", db.documentoDao().buscar(CHAVE_LEGADA_MAPAS)?.dados)
            assertTrue(db.progressoDao().mapas().isEmpty())
            // Gravar um mapa novo não toca no documento ilegível.
            ArquivoProgressoRoom(db.progressoDao()).salvarMapa(mapa)
            assertEquals("{corrompido", db.documentoDao().buscar(CHAVE_LEGADA_MAPAS)?.dados)
            assertEquals(listOf(revisao), ArquivoProgressoRoom(db.progressoDao()).revisoes())
        }

    @Test fun bancoSemProgressoAntigoMigraVazio() =
        runTest {
            criarBancoV1(emptyMap())
            val db = abrir()
            assertTrue(
                db.progressoDao().mapas().isEmpty() &&
                    db.progressoDao().revisoes().isEmpty() &&
                    db.progressoDao().diario().isEmpty(),
            )
            assertTrue(db.progressoDao().ciclos().isEmpty() && db.progressoDao().trechos().isEmpty())
        }

    /** Versão 3 → 4: nenhuma linha muda; o ciclo antigo vira automático e a tabela de exercícios começa vazia. */
    @Test fun migracao3para4PreservaLinhasECriaExercicios() =
        runTest {
            criarBancoV3()
            val db = abrir()
            val arquivo = ArquivoProgressoRoom(db.progressoDao())
            assertEquals("{}", db.casoDao().buscar("c1")?.dados)
            assertEquals("{}", db.sessaoDao().buscar("s1")?.dados)
            assertEquals("{}", db.documentoDao().buscar(CHAVE_CONFIG)?.dados)
            assertEquals(listOf(mapa), arquivo.mapas())
            assertEquals(listOf(revisao), arquivo.revisoes())
            assertEquals(listOf(entrada), arquivo.diario())
            assertEquals(listOf(CicloEntidade("1000", 1000, 2000, false)), db.progressoDao().ciclos())
            assertEquals(listOf(TrechoAtivo(1, 2)), arquivo.trechos()["s1"])
            assertTrue(db.exercicioRapidoDao().listar().isEmpty())
            val exercicio = ExercicioRapidoEntidade("e1", "REESCRITA", "ref-01", 5)
            db.exercicioRapidoDao().inserirSeAusente(exercicio)
            assertEquals(listOf(exercicio), db.exercicioRapidoDao().listar())
        }

    @Test fun bancoDaVersaoUmAbreNaVersaoSete() =
        runTest {
            criarBancoV1(emptyMap())
            val db = abrir()
            assertTrue(db.progressoDao().ciclos().isEmpty())
            assertTrue(db.exercicioRapidoDao().listar().isEmpty())
            assertEquals(7, db.openHelper.readableDatabase.version)
        }

    /**
     * Versão 4 → 5: preenche contadores e chaves a partir do JSON, cria os índices compostos
     * e mantém intactas as linhas legadas e corrompidas sem perda de dados.
     */
    @Test fun migracao4para5PreencheColunasEPreservaLinhasLegadasECorrompidas() =
        runTest {
            val respondida =
                ItemRevisao(
                    id = "r-respondida",
                    origem = OrigemRevisao.CONVERSA,
                    referencia = "msg-42",
                    texto = "Explicação fictícia",
                    etapa = 2,
                    proximaEm = 500,
                    concluido = false,
                    resposta = RespostaRevisao.FACIL,
                    respostas =
                        listOf(
                            RespostaRevisao.NAO_LEMBREI,
                            RespostaRevisao.PARCIAL,
                            RespostaRevisao.ACERTEI,
                            RespostaRevisao.ACERTEI,
                            RespostaRevisao.FACIL,
                        ),
                )
            val legadaJson =
                """{"id":"r-legada","origem":"PONTO_CEGO","referencia":"sazonalidade","texto":"Legada sem respostas","etapa":1,"proximaEm":200}"""
            criarBancoV4(
                listOf(
                    Triple(
                        respondida.id,
                        respondida.proximaEm,
                        0 to Json.encodeToString(ItemRevisao.serializer(), respondida),
                    ),
                    Triple("r-legada", 200L, 0 to legadaJson),
                    Triple("r-corrompida", 300L, 0 to "{corrompido"),
                ),
            )
            val db = abrir()
            val arquivo = ArquivoProgressoRoom(db.progressoDao())

            assertEquals(7, db.openHelper.readableDatabase.version)
            // Todas as 4 linhas (r1 do v2 + respondida + legada + corrompida) permanecem no banco.
            val brutas = db.progressoDao().revisoes().associateBy { it.id }
            assertEquals(setOf("r1", "r-respondida", "r-legada", "r-corrompida"), brutas.keys)
            val corrompida = brutas.getValue("r-corrompida")
            assertEquals("{corrompido", corrompida.dados)
            assertEquals(0, corrompida.naoLembrei)
            assertEquals(0, corrompida.parcial)
            assertEquals(0, corrompida.acertei)
            assertEquals(0, corrompida.facil)
            assertEquals("", corrompida.origem)
            assertEquals("", corrompida.referencia)

            // Contadores agregados conferem exatamente com retencaoDe(arquivo.revisoes()).
            val esperado = RetencaoRevisao(total = 5, naoLembrei = 1, parcial = 1, acertei = 2, facil = 1)
            assertEquals(esperado, arquivo.retencaoRevisoes())
            assertEquals(retencaoDe(arquivo.revisoes()), arquivo.retencaoRevisoes())

            // Chaves indexadas encontram tanto referências novas quanto legadas.
            assertEquals(
                setOf(
                    ChaveRevisao(OrigemRevisao.PONTO_CEGO, "ciclo_caixa"),
                    ChaveRevisao(OrigemRevisao.PONTO_CEGO, "sazonalidade"),
                ),
                arquivo.chavesExistentes(
                    OrigemRevisao.PONTO_CEGO,
                    listOf("ciclo_caixa", "sazonalidade", "inexistente"),
                ),
            )
            assertEquals(
                setOf(ChaveRevisao(OrigemRevisao.CONVERSA, "msg-42")),
                arquivo.chavesExistentes(OrigemRevisao.CONVERSA, listOf("msg-42", "outra")),
            )
        }

    /**
     * Versão 5 → 6: adiciona a coluna `suspenso` com padrão falso e o índice composto
     * `(concluido, suspenso, proximaEm)` preservando todas as revisões existentes.
     */
    @Test fun migracao5para6PreservaRevisoesECriaColunaEIndiceSuspenso() =
        runTest {
            val futura =
                ItemRevisao(
                    id = "r-futura",
                    origem = OrigemRevisao.CONVERSA,
                    referencia = "msg-99",
                    texto = "Revisão futura preservada",
                    etapa = 1,
                    proximaEm = 10_000L,
                )
            criarBancoV5(
                listOf(
                    Triple(
                        futura.id,
                        futura.proximaEm,
                        0 to Json.encodeToString(ItemRevisao.serializer(), futura),
                    ),
                ),
            )
            val db = abrir()
            val arquivo = ArquivoProgressoRoom(db.progressoDao())

            assertEquals(7, db.openHelper.readableDatabase.version)
            val pendentes = arquivo.revisoesPendentes(500L)
            val proximas = arquivo.revisoesProximas(500L)
            assertEquals(listOf("r1"), pendentes.map { it.id })
            assertEquals(listOf("r-futura"), proximas.map { it.id })
            assertTrue(arquivo.revisoesSuspensas().isEmpty())

            // Suspender uma linha migrada e consultar filas confirma a coluna e o índice novos.
            arquivo.salvarRevisao(revisao.copy(suspenso = true))
            assertTrue(arquivo.revisoesPendentes(500L).isEmpty())
            assertEquals(listOf("r1"), arquivo.revisoesSuspensas().map { it.id })
            arquivo.excluirRevisao("r-futura")
            assertTrue(arquivo.revisoesProximas(500L).isEmpty())
        }

    /**
     * Versão 6 → 7 (C24.1): recria `sessao` permitindo `casoId` nulo e adicionando `origem`,
     * `clienteId` e `situacaoId`, mantendo sessões antigas com `origem = 'CASO'`.
     */
    @Test fun migracao6para7PermiteEncontroSemCasoEPreservaSessoesAntigas() =
        runTest {
            criarBancoV6()
            val db = abrir()
            assertEquals(7, db.openHelper.readableDatabase.version)

            val antiga = db.sessaoDao().buscar("s1")
            assertEquals("c1", antiga?.casoId)
            assertEquals("analise", antiga?.modo)
            assertEquals("CASO", antiga?.origem)
            assertEquals(null, antiga?.clienteId)
            assertEquals(null, antiga?.situacaoId)
            assertEquals("{}", antiga?.dados)

            val encontro =
                SessaoEntidade(
                    id = "enc-1",
                    casoId = null,
                    modo = MODO_SESSAO_CONVERSA,
                    criadaEm = 9_000L,
                    dados = """{"id":"enc-1","origem":"ENCONTRO","clienteId":"carlos_padaria","situacaoId":"relacionamento_inicial","criadaEm":9000,"atualizadaEm":9100}""",
                    origem = "ENCONTRO",
                    clienteId = "carlos_padaria",
                    situacaoId = "relacionamento_inicial",
                )
            db.sessaoDao().salvar(encontro)
            val lido = db.sessaoDao().buscar("enc-1")
            assertEquals(encontro, lido)
            assertTrue(db.sessaoDao().doCaso("c1", "analise").map { it.id } == listOf("s1"))
        }

    /**
     * Versão 2 → 3. Abrir o banco confere o esquema do Room, inclusive os índices novos.
     * Linhas antigas permanecem; ciclo e trecho começam vazios e aceitam gravação.
     */
    @Test fun migracao2para3PreservaProgressoECriaCicloTrechosEIndices() =
        runTest {
            criarBancoV2()
            val db = abrir()
            val arquivo = ArquivoProgressoRoom(db.progressoDao())
            assertEquals(listOf(mapa), arquivo.mapas())
            assertEquals(listOf(revisao), arquivo.revisoes())
            assertEquals(listOf(entrada), arquivo.diario())
            assertTrue(arquivo.ciclos().isEmpty() && arquivo.trechos().isEmpty())
            val ciclo = CicloProgresso(1_700_000_000_000, 1_700_000_000_000 + 28L * 24 * 60 * 60 * 1000)
            arquivo.salvarCiclos(listOf(ciclo))
            arquivo.salvarTrecho("s1", TrechoAtivo(ciclo.inicioMs, ciclo.inicioMs + 60_000))
            assertEquals(listOf(ciclo), arquivo.ciclos())
            assertEquals(
                listOf(TrechoAtivo(ciclo.inicioMs, ciclo.inicioMs + 60_000)),
                arquivo.trechos()["s1"],
            )
        }
}
