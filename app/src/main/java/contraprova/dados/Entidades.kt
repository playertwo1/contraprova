package contraprova.dados

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Caso guardado. `dados` é o JSON do caso (formato definido na fase C1). */
@Entity(tableName = "caso")
data class CasoEntidade(
    @PrimaryKey val id: String,
    val criadoEm: Long,
    val dados: String,
)

/** Sessão de um caso. `modo` é "ANALISE" ou "CONVERSA"; `dados` é o JSON da sessão. */
@Entity(tableName = "sessao")
data class SessaoEntidade(
    @PrimaryKey val id: String,
    val casoId: String,
    val modo: String,
    val criadaEm: Long,
    val dados: String,
)

/** Documento chave/valor, usado para a configuração do app. */
@Entity(tableName = "documento")
data class DocumentoEntidade(
    @PrimaryKey val chave: String,
    val dados: String,
)

/** Mapa de pontos cegos de uma sessão de análise: um registro por sessão. `dados` é o JSON do mapa. */
@Entity(tableName = "progresso_mapa")
data class MapaEntidade(
    @PrimaryKey val sessaoId: String,
    val casoId: String,
    val geradoEm: Long,
    val dados: String,
)

/** Item de revisão espaçada: um registro por item. `dados` é o JSON do item. */
@Entity(tableName = "progresso_revisao")
data class RevisaoEntidade(
    @PrimaryKey val id: String,
    val proximaEm: Long,
    val concluido: Boolean,
    val dados: String,
)

/** Entrada do diário "levei para o trabalho": um registro por entrada. `dados` é o JSON da entrada. */
@Entity(tableName = "progresso_diario")
data class DiarioEntidade(
    @PrimaryKey val id: String,
    val criadaEm: Long,
    val dados: String,
)
