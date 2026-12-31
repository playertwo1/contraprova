package contraprova.dados

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import contraprova.progresso.EntradaDiario
import contraprova.progresso.ItemRevisao
import contraprova.progresso.MapaPontosCegos
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Chaves dos documentos únicos que a versão 1 do banco usava para o progresso. */
internal const val CHAVE_LEGADA_MAPAS = "progresso.mapas"
internal const val CHAVE_LEGADA_REVISOES = "progresso.revisoes"
internal const val CHAVE_LEGADA_DIARIO = "progresso.diario"

private val jsonMigracao = Json { ignoreUnknownKeys = true }

/**
 * Versão 1 → 2: cria uma tabela por tipo de registro do progresso e copia os itens dos documentos antigos.
 * Os documentos antigos continuam na tabela `documento`: um documento ilegível não é copiado, não é apagado
 * e não vira coleção vazia, então fica disponível para recuperação.
 */
val MIGRACAO_1_2: Migration =
    object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `progresso_mapa` (`sessaoId` TEXT NOT NULL, `casoId` TEXT NOT NULL, `geradoEm` INTEGER NOT NULL, `dados` TEXT NOT NULL, PRIMARY KEY(`sessaoId`))",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `progresso_revisao` (`id` TEXT NOT NULL, `proximaEm` INTEGER NOT NULL, `concluido` INTEGER NOT NULL, `dados` TEXT NOT NULL, PRIMARY KEY(`id`))",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `progresso_diario` (`id` TEXT NOT NULL, `criadaEm` INTEGER NOT NULL, `dados` TEXT NOT NULL, PRIMARY KEY(`id`))",
            )

            copiar(db, CHAVE_LEGADA_MAPAS, ListSerializer(MapaPontosCegos.serializer())) { itens ->
                itens.forEach {
                    db.execSQL(
                        "INSERT OR REPLACE INTO progresso_mapa (sessaoId, casoId, geradoEm, dados) VALUES (?, ?, ?, ?)",
                        arrayOf<Any?>(
                            it.sessaoId,
                            it.casoId,
                            it.geradoEm,
                            jsonMigracao.encodeToString(MapaPontosCegos.serializer(), it),
                        ),
                    )
                }
            }
            copiar(db, CHAVE_LEGADA_REVISOES, ListSerializer(ItemRevisao.serializer())) { itens ->
                itens.forEach {
                    db.execSQL(
                        "INSERT OR REPLACE INTO progresso_revisao (id, proximaEm, concluido, dados) VALUES (?, ?, ?, ?)",
                        arrayOf<Any?>(
                            it.id,
                            it.proximaEm,
                            if (it.concluido) 1 else 0,
                            jsonMigracao.encodeToString(ItemRevisao.serializer(), it),
                        ),
                    )
                }
            }
            copiar(db, CHAVE_LEGADA_DIARIO, ListSerializer(EntradaDiario.serializer())) { itens ->
                itens.forEach {
                    db.execSQL(
                        "INSERT OR REPLACE INTO progresso_diario (id, criadaEm, dados) VALUES (?, ?, ?)",
                        arrayOf<Any?>(
                            it.id,
                            it.criadaEm,
                            jsonMigracao.encodeToString(EntradaDiario.serializer(), it),
                        ),
                    )
                }
            }
        }

        private fun <T> copiar(
            db: SupportSQLiteDatabase,
            chave: String,
            serializador: kotlinx.serialization.KSerializer<List<T>>,
            gravar: (List<T>) -> Unit,
        ) {
            val texto =
                db.query("SELECT dados FROM documento WHERE chave = ?", arrayOf<Any?>(chave)).use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                } ?: return
            val itens =
                try {
                    jsonMigracao.decodeFromString(serializador, texto)
                } catch (e: Exception) {
                    RegistroFalhas.registrar("migrar $chave", e)
                    return
                }
            gravar(itens)
        }
    }

/**
 * Versão 2 → 3 (C6A.6): cria as tabelas do ciclo e dos trechos de tempo ativo e os índices de consulta.
 * Não altera nem apaga nenhuma linha existente. Os nomes dos índices seguem o padrão do Room
 * (`index_<tabela>_<colunas>`), que o Room confere ao abrir o banco.
 */
val MIGRACAO_2_3: Migration =
    object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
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
        }
    }

/**
 * Versão 3 → 4 (C6B): marca o ciclo iniciado pelo usuário e cria a tabela dos exercícios rápidos.
 * Ciclos já gravados ficam como automáticos (0). Não altera nem apaga nenhuma linha existente.
 */
val MIGRACAO_3_4: Migration =
    object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `progresso_ciclo` ADD COLUMN `iniciadoPeloUsuario` INTEGER NOT NULL DEFAULT 0",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `exercicio_rapido` (`id` TEXT NOT NULL, `tipo` TEXT NOT NULL, `casoReferenciaId` TEXT NOT NULL, `respondidoEm` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
        }
    }

/**
 * Versão 4 → 5: promove os contadores de retenção e as chaves `(origem, referencia)` de `progresso_revisao`
 * para colunas indexadas e preenche as linhas existentes a partir do JSON `dados`.
 * Linhas ilegíveis permanecem intactas com contadores zerados e chaves vazias (nunca são apagadas).
 */
val MIGRACAO_4_5: Migration =
    object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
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

            val atualizacoes = mutableListOf<RevisaoEntidade>()
            db.query("SELECT id, dados FROM progresso_revisao").use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0)
                    val dados = cursor.getString(1)
                    val item =
                        try {
                            jsonMigracao.decodeFromString(ItemRevisao.serializer(), dados)
                        } catch (e: Exception) {
                            RegistroFalhas.registrar("migrar progresso_revisao", e)
                            null
                        } ?: continue
                    atualizacoes += revisaoParaEntidade(item, dados).copy(id = id)
                }
            }
            for (entidade in atualizacoes) {
                db.execSQL(
                    "UPDATE progresso_revisao SET naoLembrei = ?, parcial = ?, acertei = ?, facil = ?, origem = ?, referencia = ? WHERE id = ?",
                    arrayOf<Any?>(
                        entidade.naoLembrei,
                        entidade.parcial,
                        entidade.acertei,
                        entidade.facil,
                        entidade.origem,
                        entidade.referencia,
                        entidade.id,
                    ),
                )
            }

            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_progresso_revisao_concluido_proximaEm` ON `progresso_revisao` (`concluido`, `proximaEm`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_progresso_revisao_origem_referencia` ON `progresso_revisao` (`origem`, `referencia`)",
            )
        }
    }

/**
 * Versão 5 → 6: adiciona a coluna `suspenso` em `progresso_revisao` e o índice composto
 * `(concluido, suspenso, proximaEm)` para as filas de pendentes, próximas e suspensas.
 * Não altera nem apaga nenhuma linha existente.
 */
val MIGRACAO_5_6: Migration =
    object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `progresso_revisao` ADD COLUMN `suspenso` INTEGER NOT NULL DEFAULT 0",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_progresso_revisao_concluido_suspenso_proximaEm` ON `progresso_revisao` (`concluido`, `suspenso`, `proximaEm`)",
            )
        }
    }

/**
 * Versão 6 → 7 (C24.1): permite encontros sem `Caso` (`casoId` anulável) e adiciona
 * `origem`, `clienteId` e `situacaoId` em `sessao`, preservando todas as sessões antigas com `origem = 'CASO'`.
 * Como o SQLite não suporta `ALTER COLUMN DROP NOT NULL`, a tabela é recriada e os dois índices são restaurados.
 */
val MIGRACAO_6_7: Migration =
    object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `sessao_nova` (" +
                    "`id` TEXT NOT NULL, " +
                    "`casoId` TEXT, " +
                    "`modo` TEXT NOT NULL, " +
                    "`criadaEm` INTEGER NOT NULL, " +
                    "`dados` TEXT NOT NULL, " +
                    "`origem` TEXT NOT NULL DEFAULT 'CASO', " +
                    "`clienteId` TEXT, " +
                    "`situacaoId` TEXT, " +
                    "PRIMARY KEY(`id`))",
            )
            db.execSQL(
                "INSERT INTO `sessao_nova` (`id`, `casoId`, `modo`, `criadaEm`, `dados`, `origem`, `clienteId`, `situacaoId`) " +
                    "SELECT `id`, `casoId`, `modo`, `criadaEm`, `dados`, 'CASO', NULL, NULL FROM `sessao`",
            )
            db.execSQL("DROP TABLE `sessao`")
            db.execSQL("ALTER TABLE `sessao_nova` RENAME TO `sessao`")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_sessao_casoId_modo` ON `sessao` (`casoId`, `modo`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_sessao_clienteId_modo` ON `sessao` (`clienteId`, `modo`)",
            )
        }
    }
