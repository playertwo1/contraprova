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
