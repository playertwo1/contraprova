package contraprova.analise

import contraprova.caso.Caso
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ContraditorIa(private val provedor: ProvedorIa, private val agora: () -> Long) : Contraditor {
    override suspend fun gerar(caso: Caso, sessao: SessaoAnalise): Contraprova {
        val decisao = sessao.decisao
        val prompt = buildString {
            appendLine("Analise somente este caso fictício. Defenda respeitosamente a posição OPOSTA à decisão do autor, sem afirmar qual decisão é certa.")
            appendLine("Se aprovou, explique por que negar ou limitar; se negou, por que aprovar; se pediu mais informações, por que já é possível decidir; se aprovou com condições, por que não bastam ou são excessivas.")
            appendLine("Use os mesmos dados, cite números do dossiê com unidade e período. Traga também um fato ou desfecho plausível não considerado, preferindo um fato oculto que o autor não liberou; se não houver, use desfecho coerente com o dossiê.")
            appendLine("Responda somente JSON conforme o schema estrito.")
            appendLine("Dossiê completo: ${Json.encodeToString(caso)}")
            appendLine("Perguntas e respostas: ${Json.encodeToString(sessao.perguntas)}")
            appendLine("Notas: ${Json.encodeToString(sessao.notas)}")
            appendLine("Decisão do autor: ${Json.encodeToString(decisao)} (${decisao.opcao})")
            appendLine("Fatos ocultos ainda não liberados: ${Json.encodeToString(caso.fatosOcultos.filter { it.id !in fatosLiberados(sessao) })}")
        }
        val json = provedor.gerarJson(Papel.CONTRAPROVA, prompt, SCHEMA)
        val dados = try { Json.decodeFromString<DadosContraprova>(json) } catch (_: Exception) { throw ErroIa("A contraprova veio em formato inválido") }
        if (dados.teseOposta.isBlank() || dados.fatoNovo.isBlank() || dados.argumentos.size !in 2..4 || dados.argumentos.any { it.isBlank() })
            throw ErroIa("A contraprova veio inconsistente e não foi aceita.")
        return Contraprova(dados.teseOposta, dados.argumentos, dados.fatoNovo, agora())
    }

    companion object {
        /** Versão do prompt (M07); incremente ao mudar o texto do prompt de contraditor. */
        const val VERSAO_PROMPT = "contraditor-v1"
        const val SCHEMA = """{"type":"object","properties":{"teseOposta":{"type":"string"},"argumentos":{"type":"array","minItems":2,"maxItems":4,"items":{"type":"string"}},"fatoNovo":{"type":"string"}},"required":["teseOposta","argumentos","fatoNovo"],"additionalProperties":false}"""
    }
}

@Serializable private data class DadosContraprova(val teseOposta: String, val argumentos: List<String>, val fatoNovo: String)
