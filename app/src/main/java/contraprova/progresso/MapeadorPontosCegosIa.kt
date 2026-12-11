package contraprova.progresso

import contraprova.analise.SessaoAnalise
import contraprova.analise.textosDoAutor
import contraprova.caso.Caso
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class MapeadorPontosCegosIa(
    private val provedor: ProvedorIa,
    override val catalogo: List<PontoChave> = CATALOGO_PONTOS,
    private val agora: () -> Long = System::currentTimeMillis,
) : MapeadorPontosCegos {
    override suspend fun mapear(caso: Caso, sessao: SessaoAnalise): MapaPontosCegos {
        require(sessao.casoId == caso.id) { "A sessão não pertence ao caso." }
        val textos = textosDoAutor(sessao)
        val prompt = buildString {
            appendLine("Identifique quais pontos do catálogo foram cobertos explicitamente nos textos do autor.")
            appendLine("Liste de 1 a 3 riscos específicos deste caso que o autor não citou; sem inventar fatos.")
            appendLine("Considere somente os textos do autor abaixo. Não use respostas ou conteúdo da IA.")
            appendLine("Retorne apenas o schema estrito.")
            appendLine("Catálogo: ${Json.encodeToString(ListSerializerPonto, catalogo)}")
            appendLine("Textos do autor: ${Json.encodeToString(textos)}")
        }
        val dados = try {
            JSON_ESTRITO.decodeFromString<DadosMapa>(provedor.gerarJson(Papel.AVALIADOR, prompt, SCHEMA))
        } catch (_: Exception) {
            throw ErroIa("O mapa de pontos cegos veio em formato inválido")
        }
        if (dados.riscosDoCaso.size !in 1..3 || dados.riscosDoCaso.any { it.isBlank() }) throw ErroIa("O mapa de pontos cegos veio inconsistente")
        val idsValidos = catalogo.map { it.id }.toSet()
        val cobertos = dados.cobertos.filter { it in idsValidos }.distinct()
        return MapaPontosCegos(caso.id, sessao.id, (idsValidos - cobertos.toSet()).toList(), cobertos, dados.riscosDoCaso.map(String::trim).filter(String::isNotEmpty).take(3), agora())
    }

    companion object {
        const val SCHEMA = """{"type":"object","properties":{"cobertos":{"type":"array","items":{"type":"string"}},"riscosDoCaso":{"type":"array","items":{"type":"string"}}},"required":["cobertos","riscosDoCaso"],"additionalProperties":false}"""
        private val ListSerializerPonto = kotlinx.serialization.builtins.ListSerializer(PontoChave.serializer())
        private val JSON_ESTRITO = Json { ignoreUnknownKeys = false }
    }
}

@Serializable private data class DadosMapa(val cobertos: List<String>, val riscosDoCaso: List<String>)
