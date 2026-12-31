package contraprova.laboratorio

import contraprova.conversa.ClienteElenco
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Tipo de falha detectada pelo avaliador de personalidade (C21.6). */
@Serializable
enum class TipoAchadoPersonalidade {
    QUEBRA_PERSONAGEM,
    CONTRADICAO,
    FALA_ARTIFICIAL,
}

/** Severidade do achado de personalidade (C21.6); `CRITICA` bloqueia promoção em `compararVersoes`. */
@Serializable
enum class SeveridadeAchado {
    CRITICA,
    MODERADA,
    LEVE,
}

/** Achado com citação explícita do turno onde ocorreu a falha. */
@Serializable
data class AchadoPersonalidade(
    val tipo: TipoAchadoPersonalidade,
    val severidade: SeveridadeAchado,
    val turnoId: String,
    val citacao: String,
    val explicacao: String,
)

/** Resultado estruturado do avaliador de personalidade (C21.6). */
@Serializable
data class AvaliacaoPersonalidade(
    val escopo: String,
    val notaGeral: Int,
    val resumo: String,
    val achados: List<AchadoPersonalidade>,
    val versaoPrompt: String = AvaliadorPersonalidadeIa.VERSAO_PROMPT,
) {
    val violacoesCriticas: Int
        get() = achados.count { it.severidade == SeveridadeAchado.CRITICA }

    val aprovada: Boolean
        get() = violacoesCriticas == 0
}

/** Resposta de um cliente do elenco para avaliação comparativa de voz (C21.6). */
@Serializable
data class RespostaElencoLab(
    val turnoId: String,
    val clienteId: String,
    val nomeCliente: String,
    val cargo: String,
    val estiloFala: String,
    val resposta: String,
)

/** Turno de uma conversa de 12 falas para avaliação de consistência (C21.6). */
@Serializable
data class TurnoAvaliacaoPersonalidade(
    val turnoId: String,
    val falaGerente: String,
    val respostaCliente: String,
    val humor: String,
    val confianca: Int,
)

/**
 * Avaliador de personalidade com IA (C21.6).
 * Vive estritamente no source set de testes (`app/src/test/...`) e nunca executa em conversas normais de treino do app.
 */
class AvaliadorPersonalidadeIa(
    private val provedor: ProvedorIa,
) {
    /**
     * Avalia a resposta dos 6 clientes de `ELENCO_CLIENTES` à mesma pergunta, apontando com citação
     * quebra de personagem, contradição ou fala artificial/genérica.
     */
    suspend fun avaliarElenco(
        perguntaGerente: String,
        respostasElenco: List<RespostaElencoLab>,
    ): AvaliacaoPersonalidade {
        require(respostasElenco.isNotEmpty()) { "Informe ao menos uma resposta do elenco para avaliação C21.6." }
        val idsValidos = respostasElenco.map { it.turnoId }.toSet()
        val prompt =
            """
            |[PAPEL — AVALIADOR DE PERSONALIDADE DO LABORATÓRIO (C21.6)]
            |Você audita falas de clientes fictícios de crédito PJ em português do Brasil (pt-BR).
            |Receba a mesma pergunta feita aos 6 clientes do elenco e verifique:
            |1. QUEBRA_PERSONAGEM: cliente foge da sua voz, cargo, crenças ou age como assistente/professor.
            |2. CONTRADICAO: cliente se contradiz ou contraria sua ficha de persona.
            |3. FALA_ARTIFICIAL: texto genérico, tom de relatório, clichê de IA, lista ou respostas indistinguíveis entre clientes.
            |
            |[REGRAS DE CITAÇÃO]
            |- Todo achado DEVE citar um `turnoId` existente em RESPOSTAS_DO_ELENCO e um trecho literal (`citacao`) daquela fala.
            |- Use severidade CRITICA para quebra clara de personagem, contradição factual ou resposta indistinguível/robótica grave.
            |- Dê `notaGeral` de 0 a 100 refletindo fidelidade e distinção de voz entre os clientes.
            |
            |PERGUNTA_DO_GERENTE: $perguntaGerente
            |RESPOSTAS_DO_ELENCO: ${JSON.encodeToString(respostasElenco)}
            |
            |Responda somente JSON estrito conforme o schema, sem texto adicional.
            """.trimMargin()

        return executarEValidar(
            escopo = "elenco_6_clientes",
            prompt = prompt,
            idsValidos = idsValidos,
        )
    }

    /**
     * Avalia uma conversa de 12 falas com um cliente do elenco, apontando com citação
     * quebra de personagem, contradição entre turnos ou fala artificial.
     */
    suspend fun avaliarConversa12Falas(
        cliente: ClienteElenco,
        turnos: List<TurnoAvaliacaoPersonalidade>,
    ): AvaliacaoPersonalidade {
        require(turnos.isNotEmpty()) { "Informe os turnos da conversa para avaliação C21.6." }
        val idsValidos = turnos.map { it.turnoId }.toSet()
        val resumoPersona =
            ResumoPersonaAvaliacao(
                clienteId = cliente.id,
                nome = cliente.persona.nome,
                cargo = cliente.persona.cargo,
                temperamento = cliente.persona.temperamento,
                estiloFala = cliente.persona.estiloFala,
                historia = cliente.persona.historia,
                crencas = cliente.persona.crencas,
                naoSabe = cliente.persona.naoSabe,
            )
        val prompt =
            """
            |[PAPEL — AVALIADOR DE CONSISTÊNCIA DE PERSONALIDADE (C21.6)]
            |Você audita uma conversa de ${turnos.size} falas com o(a) cliente fictício(a) abaixo em pt-BR.
            |Procure especificamente:
            |1. QUEBRA_PERSONAGEM: cliente perde a voz, sai do papel ou inventa dados técnicos que constam em `naoSabe`.
            |2. CONTRADICAO: cliente responde algo incompatível com um turno anterior sobre o mesmo assunto.
            |3. FALA_ARTIFICIAL: repetição mecânica, clichê de assistente, tom de relatório ou falta de naturalidade.
            |
            |[REGRAS DE CITAÇÃO]
            |- Todo achado DEVE citar um `turnoId` existente em TURNOS e um trecho literal (`citacao`) daquela resposta.
            |- Use severidade CRITICA para contradição direta entre turnos, quebra clara de personagem ou invenção de dado em `naoSabe`.
            |- Dê `notaGeral` de 0 a 100 refletindo consistência ao longo de toda a conversa.
            |
            |PERSONA: ${JSON.encodeToString(resumoPersona)}
            |TURNOS: ${JSON.encodeToString(turnos)}
            |
            |Responda somente JSON estrito conforme o schema, sem texto adicional.
            """.trimMargin()

        return executarEValidar(
            escopo = "conversa_12_falas_${cliente.id}",
            prompt = prompt,
            idsValidos = idsValidos,
        )
    }

    private suspend fun executarEValidar(
        escopo: String,
        prompt: String,
        idsValidos: Set<String>,
    ): AvaliacaoPersonalidade {
        val bruto = provedor.gerarJson(Papel.AVALIADOR, prompt, SCHEMA)
        val resposta =
            try {
                JSON.decodeFromString<RespostaAvaliacaoPersonalidade>(bruto)
            } catch (e: Exception) {
                throw ErroIa(
                    "Resposta do avaliador de personalidade (C21.6) em formato inválido: ${e.message}",
                    TipoErroIa.AVALIACAO_INVALIDA,
                )
            }

        if (resposta.notaGeral !in 0..100) {
            throw ErroIa(
                "Nota geral fora da faixa 0..100: ${resposta.notaGeral}",
                TipoErroIa.AVALIACAO_INVALIDA,
            )
        }
        if (resposta.resumo.isBlank()) {
            throw ErroIa(
                "Resumo da avaliação de personalidade (C21.6) não pode ficar em branco.",
                TipoErroIa.AVALIACAO_INVALIDA,
            )
        }
        val achadosValidados =
            resposta.achados.map { achado ->
                if (achado.turnoId !in idsValidos) {
                    throw ErroIa(
                        "Achado C21.6 citou turnoId inexistente «${achado.turnoId}» (válidos: ${idsValidos.sorted().joinToString()}).",
                        TipoErroIa.AVALIACAO_INVALIDA,
                    )
                }
                if (achado.citacao.isBlank() || achado.explicacao.isBlank()) {
                    throw ErroIa(
                        "Achado C21.6 no turno «${achado.turnoId}» precisa trazer citação e explicação não vazias.",
                        TipoErroIa.AVALIACAO_INVALIDA,
                    )
                }
                achado
            }

        return AvaliacaoPersonalidade(
            escopo = escopo,
            notaGeral = resposta.notaGeral,
            resumo = resposta.resumo.trim(),
            achados = achadosValidados,
        )
    }

    @Serializable
    private data class ResumoPersonaAvaliacao(
        val clienteId: String,
        val nome: String,
        val cargo: String,
        val temperamento: String,
        val estiloFala: String,
        val historia: String,
        val crencas: List<String>,
        val naoSabe: List<String>,
    )

    @Serializable
    private data class RespostaAvaliacaoPersonalidade(
        val notaGeral: Int,
        val resumo: String,
        val achados: List<AchadoPersonalidade>,
    )

    companion object {
        const val VERSAO_PROMPT = "avaliador-personalidade-v1"
        private val JSON = Json { ignoreUnknownKeys = false }
        const val SCHEMA =
            """{"type":"object","properties":{"notaGeral":{"type":"integer","minimum":0,"maximum":100},"resumo":{"type":"string"},"achados":{"type":"array","items":{"type":"object","properties":{"tipo":{"type":"string","enum":["QUEBRA_PERSONAGEM","CONTRADICAO","FALA_ARTIFICIAL"]},"severidade":{"type":"string","enum":["CRITICA","MODERADA","LEVE"]},"turnoId":{"type":"string"},"citacao":{"type":"string"},"explicacao":{"type":"string"}},"required":["tipo","severidade","turnoId","citacao","explicacao"],"additionalProperties":false}}},"required":["notaGeral","resumo","achados"],"additionalProperties":false}"""
    }
}
