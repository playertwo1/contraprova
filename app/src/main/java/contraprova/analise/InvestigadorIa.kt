package contraprova.analise

import contraprova.caso.Caso
import contraprova.conversa.TENTATIVAS_REVELACAO
import contraprova.conversa.casoParaPersona
import contraprova.conversa.extrairPermitidosDeContexto
import contraprova.conversa.problemaRevelacao
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.normalizarAlfanumerico
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class InvestigadorIa(
    private val provedor: ProvedorIa,
    private val agora: () -> Long,
    private val novoId: () -> String,
) : Investigador {
    override suspend fun perguntar(
        caso: Caso,
        sessao: SessaoAnalise,
        texto: String,
    ): Pergunta {
        val liberados = fatosLiberados(sessao)
        val prompt =
            buildString {
                appendLine("[PAPEL E OBJETIVO]")
                appendLine(
                    "Você é o sócio ou gestor da empresa fictícia deste caso e responderá à pergunta do gerente de crédito PJ, em português do Brasil (pt-BR).",
                )
                appendLine()
                appendLine("[FIDELIDADE AOS DADOS E ANTI-ALUCINAÇÃO]")
                appendLine(
                    "Use somente o que o dossiê e os fatos ocultos já liberados sustentam. Não invente dados, números, contratos ou regras nem insinue fatos não liberados.",
                )
                appendLine(
                    "Se a pergunta pedir um detalhe específico que não consta no dossiê nem corresponde a um fato oculto, informe de forma direta e transparente que esse detalhe não está documentado ou precisa ser apurado, sem fabricar informações.",
                )
                appendLine()
                appendLine("[CLAREZA DIDÁTICA SOBRE A ATIVIDADE FINANCEIRA]")
                appendLine(
                    "Quando a pergunta envolver a atividade da empresa, o fluxo de caixa, margens, prazos (PMR/PMP/PME), dívidas, garantias ou a finalidade do crédito, responda de modo claro, prático e acessível, sem jargão excessivo e sem perder precisão técnica.",
                )
                appendLine(
                    "Sempre que ajudar a compreensão, organize a explicação mostrando: o que é a atividade ou operação em questão, como ela funciona na prática no dia a dia do negócio e qual é o impacto financeiro, tributário ou operacional concreto no caixa, apoiando-se em números ou exemplos reais do dossiê (ou analogias simples quando útil).",
                )
                appendLine()
                appendLine("[REGRAS ESTRITAS DE LIBERAÇÃO DE FATOS OCULTOS]")
                appendLine(
                    "Libere um fato oculto quando a pergunta trata do MESMO ASSUNTO do gatilho, mesmo com outras palavras, sinônimos ou de forma indireta.",
                )
                appendLine(
                    "Não libere por pergunta genérica (ex.: 'tem algum risco?') nem por assunto vizinho. Se liberar, conte o fato na resposta de forma natural e clara.",
                )
                appendLine(
                    "Libere no máximo UM fato por pergunta. Declare em fatosLiberados exatamente o fato que a resposta conta e não conte na resposta nenhum fato que não declarar.",
                )
                appendLine(
                    "Exemplo que libera: gatilho 'contratos relevantes dos principais clientes'; pergunta 'tem cliente de frota fechado?'. Exemplo que não libera: o mesmo gatilho; pergunta 'tem algum risco?'.",
                )
                appendLine()
                appendLine("[FORMATO DE SAÍDA]")
                appendLine(
                    "Responda somente JSON conforme o schema estrito, sem texto adicional e sem propriedades adicionais.",
                )
                appendLine()
                appendLine("[CONTEXTO DO CASO]")
                appendLine(
                    "Dossiê completo (inclui gatilhos para decidir liberação; não revele fato sem pergunta correspondente):",
                )
                appendLine(Json.encodeToString(caso))
                appendLine("Perguntas anteriores e respostas:")
                appendLine(Json.encodeToString(sessao.perguntas))
                appendLine("Fatos ocultos com id e gatilho:")
                appendLine(
                    Json.encodeToString(
                        caso.fatosOcultos.map {
                            FatoComGatilho(it.id, it.gatilho)
                        },
                    ),
                )
                appendLine("Ids já liberados: ${Json.encodeToString(liberados.toList())}")
                appendLine("Pergunta atual: $texto")
            }
        // Resposta que libera mais de um fato, ou que conta no texto um fato não declarado, é rejeitada e regenerada.
        val (numerosPermitidos, tokensPermitidos) =
            extrairPermitidosDeContexto(Json.encodeToString(casoParaPersona(caso)))
        var correcao = ""
        repeat(TENTATIVAS_REVELACAO) {
            val resposta = provedor.gerarJson(Papel.PERSONA, prompt + correcao, SCHEMA)
            val dados =
                try {
                    Json.decodeFromString<RespostaInvestigador>(resposta)
                } catch (
                    e: Exception,
                ) {
                    throw ErroIa("A resposta da investigação veio em formato inválido")
                }
            val problema =
                problemaRevelacao(
                    dados.resposta,
                    dados.fatosLiberados,
                    caso.fatosOcultos,
                    liberados,
                    numerosPermitidos = numerosPermitidos,
                    tokensPermitidos = tokensPermitidos,
                )
            if (problema == null) {
                val idsValidos = caso.fatosOcultos.map { it.id }.toSet()
                val novosLiberados =
                    dados.fatosLiberados
                        .filter {
                            it in idsValidos && it !in liberados
                        }.distinct()
                return Pergunta(novoId(), texto, dados.resposta, novosLiberados, agora())
            }
            correcao =
                "\nA TENTATIVA ANTERIOR FOI REJEITADA: $problema. Responda de novo liberando no máximo um fato, somente se a pergunta atual tratar do assunto do gatilho, e sem contar na resposta nenhum fato que não declarar."
        }
        throw ErroIa(
            "A investigação não conseguiu responder sem liberar fatos em excesso. Tente perguntar de novo.",
        )
    }

    override fun sugestoes(
        caso: Caso,
        sessao: SessaoAnalise,
    ): List<String> {
        val candidatas =
            listOf(
                "Qual é a participação dos principais clientes na receita e como essa concentração mudou nos últimos períodos?",
                "Como os prazos médios de recebimento e pagamento afetam o caixa da empresa?",
                "Qual será o destino detalhado dos recursos solicitados e que resultado operacional se espera?",
                "Quais são as dívidas bancárias atuais, parcelas, vencimentos e limites ainda disponíveis?",
                "Como a empresa reagiria a uma queda de receita ou atraso de recebimentos?",
                "Que garantias podem ser oferecidas e quais documentos comprovam sua titularidade e valor?",
            )
        val feitas = sessao.perguntas.map { normalizarAlfanumerico(it.texto) }.toSet()
        return candidatas.filterNot { normalizarAlfanumerico(it) in feitas }
    }

    companion object {
        /** Versão do prompt (M07); incremente ao mudar o texto do prompt de investigador. */
        const val VERSAO_PROMPT = "investigador-v3"
        const val SCHEMA = """{"type":"object","properties":{"resposta":{"type":"string"},"fatosLiberados":{"type":"array","items":{"type":"string"}}},"required":["resposta","fatosLiberados"],"additionalProperties":false}"""
    }
}

@Serializable private data class RespostaInvestigador(
    val resposta: String,
    val fatosLiberados: List<String>,
)

@Serializable private data class FatoComGatilho(
    val id: String,
    val gatilho: String,
)
