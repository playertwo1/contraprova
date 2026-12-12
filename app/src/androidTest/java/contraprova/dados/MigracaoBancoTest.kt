package contraprova.dados

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import contraprova.progresso.ArquivoProgressoRoom
import contraprova.progresso.CicloProgresso
import contraprova.progresso.EntradaDiario
import contraprova.progresso.ItemRevisao
import contraprova.progresso.MapaPontosCegos
import contraprova.progresso.OrigemRevisao
import contraprova.progresso.TrechoAtivo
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

    private val mapa = MapaPontosCegos("c1", "s1", listOf("ciclo_caixa"), emptyList(), emptyList(), 5, 5)
    private val revisao = ItemRevisao("r1", OrigemRevisao.PONTO_CEGO, "ciclo_caixa", "revisar", 1, 99)
    private val entrada = EntradaDiario("d1", "anotação fictícia", null, 7)

    @Before fun limpar() { context.deleteDatabase(nome) }
    @After fun fechar() { banco?.close(); context.deleteDatabase(nome) }

    private fun criarBancoV1(documentos: Map<String, String>) {
        val db = context.openOrCreateDatabase(nome, Context.MODE_PRIVATE, null)
        db.execSQL("CREATE TABLE IF NOT EXISTS `caso` (`id` TEXT NOT NULL, `criadoEm` INTEGER NOT NULL, `dados` TEXT NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `sessao` (`id` TEXT NOT NULL, `casoId` TEXT NOT NULL, `modo` TEXT NOT NULL, `criadaEm` INTEGER NOT NULL, `dados` TEXT NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `documento` (`chave` TEXT NOT NULL, `dados` TEXT NOT NULL, PRIMARY KEY(`chave`))")
        documentos.forEach { (chave, dados) -> db.execSQL("INSERT INTO documento (chave, dados) VALUES (?, ?)", arrayOf<Any?>(chave, dados)) }
        db.execSQL("PRAGMA user_version = 1")
        db.close()
    }

    /** Versão 2: tabelas do progresso da C5, sem ciclo, trechos nem os índices da C6A.6. */
    private fun criarBancoV2() {
        val db = context.openOrCreateDatabase(nome, Context.MODE_PRIVATE, null)
        db.execSQL("CREATE TABLE IF NOT EXISTS `caso` (`id` TEXT NOT NULL, `criadoEm` INTEGER NOT NULL, `dados` TEXT NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `sessao` (`id` TEXT NOT NULL, `casoId` TEXT NOT NULL, `modo` TEXT NOT NULL, `criadaEm` INTEGER NOT NULL, `dados` TEXT NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `documento` (`chave` TEXT NOT NULL, `dados` TEXT NOT NULL, PRIMARY KEY(`chave`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `progresso_mapa` (`sessaoId` TEXT NOT NULL, `casoId` TEXT NOT NULL, `geradoEm` INTEGER NOT NULL, `dados` TEXT NOT NULL, PRIMARY KEY(`sessaoId`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `progresso_revisao` (`id` TEXT NOT NULL, `proximaEm` INTEGER NOT NULL, `concluido` INTEGER NOT NULL, `dados` TEXT NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `progresso_diario` (`id` TEXT NOT NULL, `criadaEm` INTEGER NOT NULL, `dados` TEXT NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL(
            "INSERT INTO progresso_mapa (sessaoId, casoId, geradoEm, dados) VALUES (?, ?, ?, ?)",
            arrayOf<Any?>(mapa.sessaoId, mapa.casoId, mapa.geradoEm, Json.encodeToString(MapaPontosCegos.serializer(), mapa)),
        )
        db.execSQL(
            "INSERT INTO progresso_revisao (id, proximaEm, concluido, dados) VALUES (?, ?, ?, ?)",
            arrayOf<Any?>(revisao.id, revisao.proximaEm, if (revisao.concluido) 1 else 0, Json.encodeToString(ItemRevisao.serializer(), revisao)),
        )
        db.execSQL(
            "INSERT INTO progresso_diario (id, criadaEm, dados) VALUES (?, ?, ?)",
            arrayOf<Any?>(entrada.id, entrada.criadaEm, Json.encodeToString(EntradaDiario.serializer(), entrada)),
        )
        db.execSQL("PRAGMA user_version = 2")
        db.close()
    }

    private fun abrir() = Room.databaseBuilder(context, BancoContraprova::class.java, nome).addMigrations(MIGRACAO_1_2, MIGRACAO_2_3).build().also { banco = it }

    @Test fun migracaoPreservaMapasRevisoesEDiarioExistentes() = runTest {
        criarBancoV1(mapOf(
            CHAVE_LEGADA_MAPAS to Json.encodeToString(ListSerializer(MapaPontosCegos.serializer()), listOf(mapa)),
            CHAVE_LEGADA_REVISOES to Json.encodeToString(ListSerializer(ItemRevisao.serializer()), listOf(revisao)),
            CHAVE_LEGADA_DIARIO to Json.encodeToString(ListSerializer(EntradaDiario.serializer()), listOf(entrada)),
            CHAVE_CONFIG to """{"modoTema":"ESCURO"}""",
        ))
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

    @Test fun documentoLegadoIlegivelEhPreservadoENaoViraColecaoVazia() = runTest {
        criarBancoV1(mapOf(
            CHAVE_LEGADA_MAPAS to "{corrompido",
            CHAVE_LEGADA_REVISOES to Json.encodeToString(ListSerializer(ItemRevisao.serializer()), listOf(revisao)),
        ))
        val db = abrir()
        assertEquals("{corrompido", db.documentoDao().buscar(CHAVE_LEGADA_MAPAS)?.dados)
        assertTrue(db.progressoDao().mapas().isEmpty())
        // Gravar um mapa novo não toca no documento ilegível.
        ArquivoProgressoRoom(db.progressoDao()).salvarMapa(mapa)
        assertEquals("{corrompido", db.documentoDao().buscar(CHAVE_LEGADA_MAPAS)?.dados)
        assertEquals(listOf(revisao), ArquivoProgressoRoom(db.progressoDao()).revisoes())
    }

    @Test fun bancoSemProgressoAntigoMigraVazio() = runTest {
        criarBancoV1(emptyMap())
        val db = abrir()
        assertTrue(db.progressoDao().mapas().isEmpty() && db.progressoDao().revisoes().isEmpty() && db.progressoDao().diario().isEmpty())
        assertTrue(db.progressoDao().ciclos().isEmpty() && db.progressoDao().trechos().isEmpty())
    }

    /**
     * Versão 2 → 3. Abrir o banco confere o esquema do Room, inclusive os índices novos.
     * Linhas antigas permanecem; ciclo e trecho começam vazios e aceitam gravação.
     */
    @Test fun migracao2para3PreservaProgressoECriaCicloTrechosEIndices() = runTest {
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
        assertEquals(listOf(TrechoAtivo(ciclo.inicioMs, ciclo.inicioMs + 60_000)), arquivo.trechos()["s1"])
    }
}
