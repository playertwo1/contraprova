package contraprova.dados

import contraprova.analise.SessaoAnalise
import contraprova.caso.Caso
import contraprova.caso.MarcasCaso
import contraprova.conversa.SessaoConversa
import contraprova.progresso.EntradaDiario
import contraprova.progresso.ItemRevisao
import contraprova.progresso.MapaPontosCegos
import contraprova.treino.RegistroExercicioRapido
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Identificador gravado no cabeçalho dos backups novos (versão 2 em diante). */
const val FORMATO_BACKUP = "contraprova-backup"

/**
 * Versão 4 acrescenta a seção [DadosBackup.exerciciosRapidos] e a marca [CicloBackup.iniciadoPeloUsuario].
 * A versão 3 não tem os exercícios: a importação segue sem eles e os do aparelho ficam.
 * Versão 3 acrescenta as seções [DadosBackup.ciclos] e [DadosBackup.trechos].
 * A versão 2 tem [FORMATO_BACKUP] e as seções anteriores; sem ciclos nem trechos, a importação segue sem eles.
 * A versão 1, gerada pela v0.2.0, não tinha identificador: continua aceita, mas só com as seções daquela época.
 */
const val VERSAO_BACKUP = 4
private const val VERSAO_SEM_EXERCICIOS = 3
private const val VERSAO_SEM_CICLO = 2
private const val VERSAO_LEGADA = 1

/** Maior arquivo de backup lido; a checagem acontece antes de carregar o conteúdo inteiro. */
const val LIMITE_BACKUP_BYTES = 32 * 1024 * 1024

private val SECOES_BASE = listOf("casos", "analises", "conversas", "mapas", "revisoes", "diario", "configuracao")
private val SECOES_CICLO = listOf("ciclos", "trechos")
private const val SECAO_EXERCICIOS = "exerciciosRapidos"
private const val MENSAGEM_NAO_E_BACKUP = "O arquivo não é um backup Contraprova válido."

/** Ciclo de quatro semanas, com o mesmo id gravado em `progresso_ciclo`. */
@Serializable data class CicloBackup(
    val id: String,
    val inicioMs: Long,
    val fimMs: Long,
    val iniciadoPeloUsuario: Boolean = false,
)

/** Trecho de tempo ativo de uma sessão, com o mesmo id gravado em `progresso_trecho`. */
@Serializable data class TrechoBackup(
    val id: String,
    val sessaoId: String,
    val inicioMs: Long,
    val fimMs: Long,
)

@Serializable data class DadosBackup(
    val formato: String = FORMATO_BACKUP,
    val versao: Int = VERSAO_BACKUP,
    val casos: List<Caso> = emptyList(),
    val analises: List<SessaoAnalise> = emptyList(),
    val conversas: List<SessaoConversa> = emptyList(),
    val mapas: List<MapaPontosCegos> = emptyList(),
    val revisoes: List<ItemRevisao> = emptyList(),
    val diario: List<EntradaDiario> = emptyList(),
    val ciclos: List<CicloBackup> = emptyList(),
    val trechos: List<TrechoBackup> = emptyList(),
    val exerciciosRapidos: List<RegistroExercicioRapido> = emptyList(),
    val configuracao: ConfigApp = ConfigApp(),
    /** Opcional: um backup da versão 4 sem esta seção continua válido, e um app antigo a ignora. */
    val marcas: List<MarcasCaso> = emptyList(),
)

private val jsonBackup =
    Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

fun montarBackup(dados: DadosBackup): String =
    jsonBackup.encodeToString(
        DadosBackup.serializer(),
        dados.copy(formato = FORMATO_BACKUP, versao = VERSAO_BACKUP),
    )

/**
 * Lê e valida o cabeçalho e a estrutura mínima antes de qualquer gravação.
 * Recusa JSON estranho (`{}`, `{"qualquer":true}`), versões que este app não conhece e arquivos sem as seções esperadas.
 * As mensagens nunca repetem trechos do conteúdo do arquivo.
 */
fun lerBackup(texto: String): DadosBackup {
    val raiz =
        try {
            Json.parseToJsonElement(texto) as? JsonObject
        } catch (e: Exception) {
            null
        }
            ?: throw IllegalArgumentException(MENSAGEM_NAO_E_BACKUP)
    val versao =
        (raiz["versao"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
            ?: throw IllegalArgumentException(MENSAGEM_NAO_E_BACKUP)
    val formato = (raiz["formato"] as? JsonPrimitive)?.takeIf { it.isString }?.content
    val base = SECOES_BASE.all { raiz.containsKey(it) }
    val comCiclos = SECOES_CICLO.all { raiz.containsKey(it) }
    when (versao) {
        VERSAO_LEGADA -> require(formato == null && base) { MENSAGEM_NAO_E_BACKUP }
        VERSAO_SEM_CICLO -> require(formato == FORMATO_BACKUP && base) { MENSAGEM_NAO_E_BACKUP }
        VERSAO_SEM_EXERCICIOS ->
            require(formato == FORMATO_BACKUP && base && comCiclos) {
                MENSAGEM_NAO_E_BACKUP
            }
        VERSAO_BACKUP ->
            require(
                formato == FORMATO_BACKUP && base && comCiclos && raiz.containsKey(SECAO_EXERCICIOS),
            ) {
                MENSAGEM_NAO_E_BACKUP
            }
        else -> throw IllegalArgumentException("Versão de backup não suportada: $versao.")
    }
    return try {
        jsonBackup.decodeFromJsonElement(DadosBackup.serializer(), raiz)
    } catch (e: Exception) {
        throw IllegalArgumentException(MENSAGEM_NAO_E_BACKUP)
    }
}

/** Lê o fluxo em UTF-8 e para assim que passar de [limite] bytes, sem carregar o arquivo inteiro. */
fun lerTextoLimitado(
    entrada: InputStream,
    limite: Int = LIMITE_BACKUP_BYTES,
): String {
    val saida = ByteArrayOutputStream()
    val bloco = ByteArray(8 * 1024)
    var total = 0L
    while (true) {
        val lidos = entrada.read(bloco)
        if (lidos < 0) break
        total += lidos
        require(total <= limite) {
            "O arquivo é grande demais para ser um backup (limite de ${limite / (1024 * 1024)} MB)."
        }
        saida.write(bloco, 0, lidos)
    }
    return saida.toString(Charsets.UTF_8.name())
}
