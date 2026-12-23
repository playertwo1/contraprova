package contraprova.analise

import contraprova.caso.Caso
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ContraditorIa(
    private val provedor: ProvedorIa,
    private val agora: () -> Long,
) : Contraditor {
    override suspend fun gerar(
        caso: Caso,
        sessao: SessaoAnalise,
    ): Contraprova {
        val decisao = sessao.decisao
        val prompt =
            buildString {
                appendLine("[PAPEL E OBJETIVO]")
                appendLine(
                    "Analise somente este caso fictício de crédito PJ, em português do Brasil (pt-BR). Defenda de forma respeitosa, técnica e didática a posição OPOSTA à decisão do autor, sem afirmar qual decisão é certa.",
                )
                appendLine()
                appendLine("[DIREÇÃO DO CONTRAPONTO]")
                appendLine(
                    "Se aprovou, explique por que negar ou limitar; se negou, por que aprovar ou estruturar com salvaguardas; se pediu mais informações, por que já é possível decidir; se aprovou com condições, por que as condições não bastam ou são excessivas.",
                )
                appendLine()
                appendLine("[RIGOR, CLAREZA E IMPACTO NA ATIVIDADE FINANCEIRA]")
                appendLine(
                    "Use somente os dados do caso e da sessão, sem inventar números ou fatos fora do contexto. Cite números do dossiê com unidade e período.",
                )
                appendLine(
                    "Em cada argumento (2 a 4 argumentos objetivos), traduza o indicador financeiro para o impacto prático na atividade da empresa (como isso afeta o caixa, a margem, o ciclo operacional, a carga tributária/financeira ou a capacidade de honrar parcelas na prática), usando linguagem acessível sem perder precisão.",
                )
                appendLine(
                    "Em fatoNovo, traga um fato ou desfecho plausível ainda não considerado pelo autor, preferindo um fato oculto que o autor não liberou; se não houver, apresente um desfecho operacional/financeiro coerente com o dossiê.",
                )
                appendLine()
                appendLine("[FORMATO DE SAÍDA]")
                appendLine(
                    "Responda somente JSON estrito conforme o schema, sem texto adicional e sem propriedades extras.",
                )
                appendLine()
                appendLine("[CONTEXTO]")
                appendLine("Dossiê completo: ${Json.encodeToString(caso)}")
                appendLine("Perguntas e respostas: ${Json.encodeToString(sessao.perguntas)}")
                appendLine("Notas: ${Json.encodeToString(sessao.notas)}")
                appendLine("Decisão do autor: ${Json.encodeToString(decisao)} (${decisao.opcao})")
                appendLine(
                    "Fatos ocultos ainda não liberados: ${Json.encodeToString(
                        caso.fatosOcultos.filter {
                            it.id !in fatosLiberados(sessao)
                        },
                    )}",
                )
            }
        val json = provedor.gerarJson(Papel.CONTRAPROVA, prompt, SCHEMA)
        val dados =
            try {
                Json.decodeFromString<DadosContraprova>(json)
            } catch (
                _: Exception,
            ) {
                throw ErroIa("A contraprova veio em formato inválido")
            }
        if (dados.teseOposta.isBlank() ||
            dados.fatoNovo.isBlank() ||
            dados.argumentos.size !in 2..4 ||
            dados.argumentos.any { it.isBlank() }
        ) {
            throw ErroIa("A contraprova veio inconsistente e não foi aceita.")
        }
        return Contraprova(dados.teseOposta, dados.argumentos, dados.fatoNovo, agora())
    }

    companion object {
        /** Versão do prompt (M07); incremente ao mudar o texto do prompt de contraditor. */
        const val VERSAO_PROMPT = "contraditor-v2"
        const val SCHEMA = """{"type":"object","properties":{"teseOposta":{"type":"string"},"argumentos":{"type":"array","minItems":2,"maxItems":4,"items":{"type":"string"}},"fatoNovo":{"type":"string"}},"required":["teseOposta","argumentos","fatoNovo"],"additionalProperties":false}"""
    }
}

@Serializable private data class DadosContraprova(
    val teseOposta: String,
    val argumentos: List<String>,
    val fatoNovo: String,
)
