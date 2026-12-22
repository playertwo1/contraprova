package contraprova.caso

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Biblioteca de casos fictícios de referência embutida no app (assets), que abre sem rede.
 *
 * Cada caso tem dois arquivos separados: o dossiê (modelo [Caso], com fatos ocultos e gatilhos) e a
 * [ReferenciaCaso], com as respostas esperadas. A referência nunca é entregue à interface do exercício:
 * as telas recebem apenas o [Caso].
 */
const val PASTA_CASOS_REFERENCIA = "casos-referencia"

enum class SituacaoReferencia { SAUDAVEL, LIMITROFE, FRAGIL }

enum class TemaReferencia {
    CAPITAL_DE_GIRO,
    CONCENTRACAO_COMERCIAL,
    EXPANSAO,
    FROTA_FINANCIADA,
    GARANTIAS,
    DEPENDENCIA_DO_FUNDADOR,
    SAZONALIDADE,
    RENOVACAO_DE_CONTRATOS,
}

enum class PosturaDecisao { APROVAR, APROVAR_COM_CONDICOES, RECUSAR }

@Serializable
data class PerguntaEssencial(
    val pergunta: String,
    val revelaFatoId: String? = null,
    val porQueImporta: String,
)

@Serializable
data class CriterioRubrica(
    val criterio: String,
    val descricao: String,
    val peso: Int,
)

/** Uma decisão defensável com seus argumentos; um caso reúne ao menos duas, incluindo posturas opostas. */
@Serializable
data class DecisaoAlternativa(
    val postura: PosturaDecisao,
    val decisao: String,
    val sustentacao: List<String>,
)

@Serializable
data class ReferenciaCaso(
    val id: String,
    val situacao: SituacaoReferencia,
    val tema: TemaReferencia,
    val objetivo: String,
    val perguntasEssenciais: List<PerguntaEssencial>,
    val riscosAplicaveis: List<String>,
    val rubrica: List<CriterioRubrica>,
    val decisoesAlternativas: List<DecisaoAlternativa>,
)

data class CasoReferencia(
    val caso: Caso,
    val referencia: ReferenciaCaso,
)

/**
 * Carrega a biblioteca a partir do índice. [ler] devolve o texto de um caminho relativo aos assets
 * (no Android, `assets.open`; nos testes, o arquivo em `src/main/assets`).
 * Arquivo ausente, JSON inválido ou ids que não batem lançam exceção: é erro de build, não de usuário.
 */
fun carregarCasosReferencia(ler: (String) -> String): List<CasoReferencia> {
    val json = Json // estrito: propriedade desconhecida num asset é erro de digitação
    val ids =
        json.decodeFromString(
            ListSerializer(String.serializer()),
            ler("$PASTA_CASOS_REFERENCIA/indice.json"),
        )
    return ids.map { id ->
        val caso =
            json.decodeFromString(
                Caso.serializer(),
                ler("$PASTA_CASOS_REFERENCIA/$id.caso.json"),
            )
        val referencia =
            json.decodeFromString(
                ReferenciaCaso.serializer(),
                ler("$PASTA_CASOS_REFERENCIA/$id.referencia.json"),
            )
        require(caso.id == id && referencia.id == id) {
            "Ids divergentes no caso de referência $id"
        }
        CasoReferencia(caso, referencia)
    }
}

/**
 * Garante que o caso de referência exista no arquivo do aparelho e devolve a cópia guardada.
 * Se já existir (por exemplo, com análise em andamento ou marca de fraco), não é sobrescrito.
 */
suspend fun garantirCasoReferenciaSalvo(
    caso: Caso,
    arquivo: ArquivoCasos,
    agora: () -> Long = System::currentTimeMillis,
): Caso = arquivo.buscar(caso.id) ?: caso.copy(criadoEm = agora()).also { arquivo.salvar(it) }
