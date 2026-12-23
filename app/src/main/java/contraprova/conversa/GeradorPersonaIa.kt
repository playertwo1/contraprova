package contraprova.conversa

import contraprova.caso.Caso
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class GeradorPersonaIa(
    private val provedor: ProvedorIa,
) : GeradorPersona {
    override suspend fun gerar(caso: Caso): PersonaCliente = gerar(caso, ParametrosPersona())

    override suspend fun gerar(
        caso: Caso,
        parametros: ParametrosPersona,
    ): PersonaCliente {
        val temperamento = parametros.temperamento?.trim()?.takeIf(String::isNotEmpty)
        val objecao = parametros.objecaoPersonalizada?.trim()?.takeIf(String::isNotEmpty)
        val blocoPersonalizacao =
            buildString {
                if (temperamento != null || objecao != null) {
                    append("\n\n[AJUSTES SOLICITADOS PELO USUÁRIO]")
                    if (temperamento != null) {
                        append("\n- Temperamento obrigatório: construa a persona com temperamento '$temperamento' coerente com o dossiê.")
                    }
                    if (objecao != null) {
                        append("\n- Objeção obrigatória: inclua entre as objecoes uma preocupação realista ligada a '$objecao', sem revelar fatos ocultos.")
                    }
                }
            }
        val prompt =
            """
            |[PAPEL E OBJETIVO]
            |Crie uma persona fictícia e realista de sócio(a) ou gestor(a) financeiro(a) desta empresa para uma conversa de crédito PJ com um gerente de relacionamento, em português do Brasil (pt-BR).
            |
            |[REGRAS DE FIDELIDADE E REALISMO]
            |- Baseie-se exclusivamente no caso fictício abaixo; não invente fatos empresariais ou números incompatíveis com o dossiê.
            |- Defina idade plausível (entre 18 e 90 anos) e cargo coerente com o porte e o tempo de fundação da empresa.
            |- Construa temperamento e estiloFala naturais de um empreendedor ou gestor brasileiro do interior, evitando caricaturas ou linguagem robótica.
            |- Em estiloFala, descreva ritmo, vocabulário e uma mania de fala, e termine com uma frase curta de exemplo entre aspas, dita por essa pessoa sobre a rotina, sem número, pedido de crédito nem pista de fato oculto.
            |- Ancore prioridades, irritaCom, objecoes e naoAceita na realidade concreta do pedido (prazo, carência, valor, garantias, fluxo de caixa, documentação faltante ou urgência operacional).
            |- Mantenha coerência com os fatos ocultos do caso, mas NUNCA revele nem antecipe o conteúdo dos fatos ocultos em nenhum campo da persona.
            |- Preencha todos os campos com texto específico e não vazio, incluindo ao menos 2 objeções realistas em objecoes.$blocoPersonalizacao
            |
            |[FORMATO DE SAÍDA]
            |Responda somente JSON estrito conforme o schema, sem texto adicional e sem propriedades extras.
            |
            |Caso: ${Json.encodeToString(Caso.serializer(), caso)}
            """.trimMargin()
        // Falhas do provedor (rede, autenticação, cota) e cancelamento passam direto: só o parse vira erro de formato.
        val bruto = provedor.gerarJson(Papel.PERSONA, prompt, SCHEMA)
        val dados =
            try {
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
        if (dados.nome.isBlank() ||
            dados.cargo.isBlank() ||
            dados.temperamento.isBlank() ||
            dados.estiloFala.isBlank() ||
            dados.naoAceita.isBlank() ||
            dados.prioridades.any(String::isBlank) ||
            dados.irritaCom.any(String::isBlank) ||
            dados.objecoes.isEmpty() ||
            dados.objecoes.any(String::isBlank) ||
            dados.idade !in 18..90
        ) {
            throw ErroIa("Não foi possível gerar uma persona válida para este caso.")
        }
        return dados
    }

    companion object {
        const val SCHEMA = """{"type":"object","properties":{"nome":{"type":"string"},"idade":{"type":"integer"},"cargo":{"type":"string"},"temperamento":{"type":"string"},"estiloFala":{"type":"string"},"prioridades":{"type":"array","items":{"type":"string"}},"irritaCom":{"type":"array","items":{"type":"string"}},"objecoes":{"type":"array","items":{"type":"string"}},"naoAceita":{"type":"string"}},"required":["nome","idade","cargo","temperamento","estiloFala","prioridades","irritaCom","objecoes","naoAceita"],"additionalProperties":false}"""
    }
}
