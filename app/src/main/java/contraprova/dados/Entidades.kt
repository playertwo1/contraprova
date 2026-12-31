package contraprova.dados

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import contraprova.progresso.ItemRevisao
import contraprova.progresso.RespostaRevisao

/** Caso guardado. `dados` é o JSON do caso (formato definido na fase C1). */
@Entity(tableName = "caso")
data class CasoEntidade(
    @PrimaryKey val id: String,
    val criadoEm: Long,
    val dados: String,
)

/**
 * Sessão de um caso ou encontro sem caso (C24.1). `modo` é "analise" ou "conversa"; `dados` é o JSON da sessão.
 * `origem` é "CASO" ou "ENCONTRO"; em encontros, `casoId` é nulo e `clienteId`/`situacaoId` identificam o encontro.
 */
@Entity(
    tableName = "sessao",
    indices = [
        Index(value = ["casoId", "modo"]),
        Index(value = ["clienteId", "modo"]),
    ],
)
data class SessaoEntidade(
    @PrimaryKey val id: String,
    val casoId: String?,
    val modo: String,
    val criadaEm: Long,
    val dados: String,
    @ColumnInfo(defaultValue = "'CASO'") val origem: String = "CASO",
    val clienteId: String? = null,
    val situacaoId: String? = null,
)

/** Documento chave/valor, usado para a configuração do app. */
@Entity(tableName = "documento")
data class DocumentoEntidade(
    @PrimaryKey val chave: String,
    val dados: String,
)

/** Mapa de pontos cegos de uma sessão de análise: um registro por sessão. `dados` é o JSON do mapa. */
@Entity(tableName = "progresso_mapa", indices = [Index(value = ["casoId"])])
data class MapaEntidade(
    @PrimaryKey val sessaoId: String,
    val casoId: String,
    val geradoEm: Long,
    val dados: String,
)

/** Item de revisão espaçada: um registro por item. `dados` é o JSON do item. */
@Entity(
    tableName = "progresso_revisao",
    indices = [
        Index(value = ["proximaEm"]),
        Index(value = ["concluido", "proximaEm"]),
        Index(value = ["origem", "referencia"]),
        Index(value = ["concluido", "suspenso", "proximaEm"]),
    ],
)
data class RevisaoEntidade(
    @PrimaryKey val id: String,
    val proximaEm: Long,
    val concluido: Boolean,
    val dados: String,
    @ColumnInfo(defaultValue = "0") val naoLembrei: Int = 0,
    @ColumnInfo(defaultValue = "0") val parcial: Int = 0,
    @ColumnInfo(defaultValue = "0") val acertei: Int = 0,
    @ColumnInfo(defaultValue = "0") val facil: Int = 0,
    @ColumnInfo(defaultValue = "") val origem: String = "",
    @ColumnInfo(defaultValue = "") val referencia: String = "",
    @ColumnInfo(defaultValue = "0") val suspenso: Boolean = false,
)

/** Constrói [RevisaoEntidade] preenchendo os contadores de retenção e as chaves indexadas em uma única passagem. */
internal fun revisaoParaEntidade(
    item: ItemRevisao,
    dados: String,
): RevisaoEntidade {
    var naoLembrei = 0
    var parcial = 0
    var acertei = 0
    var facil = 0
    for (resposta in item.respostas) {
        when (resposta) {
            RespostaRevisao.NAO_LEMBREI -> naoLembrei++
            RespostaRevisao.PARCIAL -> parcial++
            RespostaRevisao.ACERTEI -> acertei++
            RespostaRevisao.FACIL -> facil++
        }
    }
    return RevisaoEntidade(
        id = item.id,
        proximaEm = item.proximaEm,
        concluido = item.concluido,
        dados = dados,
        naoLembrei = naoLembrei,
        parcial = parcial,
        acertei = acertei,
        facil = facil,
        origem = item.origem.name,
        referencia = item.referencia,
        suspenso = item.suspenso,
    )
}

/** Entrada do diário "levei para o trabalho": um registro por entrada. `dados` é o JSON da entrada. */
@Entity(tableName = "progresso_diario", indices = [Index(value = ["criadaEm"])])
data class DiarioEntidade(
    @PrimaryKey val id: String,
    val criadaEm: Long,
    val dados: String,
)

/**
 * Ciclo de quatro semanas da D9 (B07): início e fim em epoch ms; as semanas são derivadas.
 * [iniciadoPeloUsuario] separa o ciclo real dos criados sozinhos por versões antigas.
 */
@Entity(tableName = "progresso_ciclo")
data class CicloEntidade(
    @PrimaryKey val id: String,
    val inicioMs: Long,
    val fimMs: Long,
    @ColumnInfo(defaultValue = "0") val iniciadoPeloUsuario: Boolean = false,
)

/** Exercício rápido respondido (M12): só o tipo, o caso de referência e a data. Fica fora das métricas D9. */
@Entity(tableName = "exercicio_rapido")
data class ExercicioRapidoEntidade(
    @PrimaryKey val id: String,
    val tipo: String,
    val casoReferenciaId: String,
    val respondidoEm: Long,
)

/** Trecho em primeiro plano de uma sessão (B07). O id é `sessaoId@inicioMs`, então regravar o mesmo trecho não duplica. */
@Entity(tableName = "progresso_trecho", indices = [Index(value = ["sessaoId"])])
data class TrechoEntidade(
    @PrimaryKey val id: String,
    val sessaoId: String,
    val inicioMs: Long,
    val fimMs: Long,
)
