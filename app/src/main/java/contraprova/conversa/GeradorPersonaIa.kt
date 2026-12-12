package contraprova.conversa

import contraprova.caso.Caso
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class GeradorPersonaIa(private val provedor: ProvedorIa) : GeradorPersona {
    override suspend fun gerar(caso: Caso): PersonaCliente {
        val prompt = """Crie uma persona de sócio ou gestor para conversar com um gerente de crédito PJ.
            |Use somente o caso fictício abaixo. Faça temperamento, prioridades e objeções plausíveis diante do pedido
            |e da situação da empresa. Os fatos ocultos precisam permanecer coerentes com o dossiê.
            |Responda somente JSON estrito, sem propriedades adicionais.
            |Caso: ${Json.encodeToString(Caso.serializer(), caso)}""".trimMargin()
        // Falhas do provedor (rede, autenticação, cota) e cancelamento passam direto: só o parse vira erro de formato.
        val bruto = provedor.gerarJson(Papel.PERSONA, prompt, SCHEMA)
        val dados = try {
            Json.decodeFromString<PersonaCliente>(bruto)
        } catch (erro: ErroIa) {
            throw erro
        } catch (cancelamento: CancellationException) {
            throw cancelamento
        } catch (_: SerializationException) {
            throw ErroIa("Não foi possível gerar uma persona válida para este caso.")
        } catch (_: IllegalArgumentException) {
            throw ErroIa("Não foi possível gerar uma persona válida para este caso.")
        }
        if (dados.nome.isBlank() || dados.cargo.isBlank() || dados.temperamento.isBlank() || dados.estiloFala.isBlank() ||
            dados.naoAceita.isBlank() || dados.prioridades.any(String::isBlank) || dados.irritaCom.any(String::isBlank) ||
            dados.objecoes.isEmpty() || dados.objecoes.any(String::isBlank) || dados.idade !in 18..90) {
            throw ErroIa("Não foi possível gerar uma persona válida para este caso.")
        }
        return dados
    }

    companion object {
        const val SCHEMA = """{"type":"object","properties":{"nome":{"type":"string"},"idade":{"type":"integer"},"cargo":{"type":"string"},"temperamento":{"type":"string"},"estiloFala":{"type":"string"},"prioridades":{"type":"array","items":{"type":"string"}},"irritaCom":{"type":"array","items":{"type":"string"}},"objecoes":{"type":"array","items":{"type":"string"}},"naoAceita":{"type":"string"}},"required":["nome","idade","cargo","temperamento","estiloFala","prioridades","irritaCom","objecoes","naoAceita"],"additionalProperties":false}"""
    }
}
