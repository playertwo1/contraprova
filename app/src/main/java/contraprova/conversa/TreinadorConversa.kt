package contraprova.conversa

import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Divida
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FatoOculto
import contraprova.caso.FluxoCaixa
import contraprova.caso.Garantia
import contraprova.caso.Pedido
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import contraprova.normalizarAlfanumerico
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Orientação tática instantânea gerada localmente, sem rede e sem expor fatos ocultos. */
data class DicaLocalConversa(
    val foco: String,
    val sugestoes: List<String>,
)

/** Sugestão contextual opcional gerada sob demanda pela IA. */
data class DicaIaConversa(
    val justificativa: String,
    val sugestaoFala: String,
)

interface TreinadorConversa {
    suspend fun sugerir(
        caso: Caso,
        sessao: SessaoConversa,
    ): DicaIaConversa
}

/**
 * Gera foco tático e 2 a 3 perguntas iniciais determinísticas a partir somente dos dados visíveis
 * do [Caso], da [PersonaCliente] (sem [PersonaCliente.naoAceita]), dos [SessaoConversa.fatosRevelados],
 * do [SessaoConversa.humor] e da contagem de [falasDoGerente].
 */
class TreinadorConversaLocal {
    fun gerar(
        caso: Caso,
        sessao: SessaoConversa,
    ): DicaLocalConversa {
        val turnos = falasDoGerente(sessao)
        val revelados = resolverFatosRevelados(caso, sessao.fatosRevelados)
        val humorNorm = normalizarTextoDica(sessao.humor)
        // Em conversas curtas (C25) o fechamento chega antes: a dica conta as falas na proporção da paciência do nível.
        val turnosNaEscala = (turnos * FALAS_REFERENCIA + sessao.limiteDeFalas(FALAS_REFERENCIA) - 1) / sessao.limiteDeFalas(FALAS_REFERENCIA)
        val foco = escolherFoco(caso, sessao.persona, revelados, humorNorm, turnosNaEscala)
        val candidatas = montarCandidatas(caso, sessao.persona, revelados, turnosNaEscala)
        val feitas =
            sessao.mensagens
                .filter { it.autor == Autor.GERENTE }
                .map { normalizarTextoDica(it.texto) }
                .toSet()
        val filtradas =
            candidatas
                .distinctBy { normalizarTextoDica(it) }
                .filterNot { normalizarTextoDica(it) in feitas }
                .take(3)
        val sugestoes =
            if (filtradas.size >= 2) {
                filtradas
            } else {
                val extras =
                    listOf(
                        "O que mais te preocupa nessa proposta hoje?",
                        "Quais documentos ou números você já consegue me confirmar?",
                        "Se der para ajustar prazo ou carência ao seu caixa, o que ajudaria mais?",
                    ).filterNot { normalizarTextoDica(it) in feitas }
                (filtradas + extras).distinctBy { normalizarTextoDica(it) }.take(3)
            }
        return DicaLocalConversa(foco = foco, sugestoes = sugestoes)
    }

    private fun escolherFoco(
        caso: Caso,
        persona: PersonaCliente?,
        revelados: List<FatoOculto>,
        humorNorm: String,
        turnos: Int,
    ): String {
        val humorSensivel =
            listOf(
                "irritad",
                "desconfiad",
                "cautel",
                "impacient",
                "defensiv",
                "tens",
            ).any { it in humorNorm }
        return when {
            humorSensivel ->
                "O cliente está na defensiva. Reconheça a preocupação dele e pergunte o que está pegando antes de falar de taxa ou prazo."
            turnos == 0 ->
                "Comece pelo motivo do pedido (${emMeioDeFrase(caso.pedido.linha)}) e por onde esse dinheiro entra no dia a dia da ${caso.empresa.nomeFantasia}."
            caso.documentosFaltantes.isNotEmpty() && turnos >= 2 ->
                "Antes de fechar condições, pergunte quando o dinheiro das vendas entra e como está o que falta entregar (${emMeioDeFrase(caso.documentosFaltantes.first())})."
            caso.fluxo.servicoDividaComPedido > caso.fluxo.geracaoOperacional && caso.fluxo.geracaoOperacional > 0 ->
                "Com o novo crédito, as parcelas passam do que a operação gera. Veja a folga do mês, o prazo e a carência antes de falar de taxa."
            revelados.isNotEmpty() && turnos < 6 ->
                "O cliente já abriu um ponto importante. Pergunte quanto isso pesa no caixa e em que meses."
            turnos >= 7 ->
                "Hora de combinar o próximo passo: quais documentos, até quando e quem dá o retorno. Não prometa aprovação."
            persona?.objecoes?.isNotEmpty() == true ->
                "Descubra de onde vem a principal objeção do cliente antes de responder com prazo, carência ou garantia."
            else ->
                "Antes de discutir preço, entenda quando o dinheiro entra e sai, as dívidas atuais e as garantias."
        }
    }

    private fun montarCandidatas(
        caso: Caso,
        persona: PersonaCliente?,
        revelados: List<FatoOculto>,
        turnos: Int,
    ): List<String> =
        buildList {
            if (turnos == 0) {
                add(
                    "Sobre o pedido de ${emMeioDeFrase(caso.pedido.linha)}: no que você vai usar primeiro, e o que espera que mude no caixa?",
                )
            }
            if (caso.balanco.prazoMedioRecebimentoDias > caso.balanco.prazoMedioPagamentoDias) {
                add(
                    "Vocês recebem em ${caso.balanco.prazoMedioRecebimentoDias} dias e pagam em ${caso.balanco.prazoMedioPagamentoDias}. Como seguram o caixa nesse intervalo?",
                )
            } else {
                add(
                    "Nos meses de venda mais fraca, como ficam os recebimentos e os pagamentos?",
                )
            }
            if (caso.documentosFaltantes.isNotEmpty()) {
                add(
                    "Ainda falta entregar: ${emMeioDeFrase(caso.documentosFaltantes.first())}. Como está isso, e o que você já tem pronto?",
                )
            }
            if (caso.garantias.isNotEmpty()) {
                add(
                    "Das garantias que você tem, como ${emMeioDeFrase(caso.garantias.first().tipo)}, quais já estão com a documentação em dia?",
                )
            } else {
                add(
                    "Que garantia ou avalista a empresa conseguiria oferecer?",
                )
            }
            if (caso.dividas.isNotEmpty()) {
                add(
                    "Nos meses mais apertados, dá para pagar as parcelas que você já tem e mais esta?",
                )
            }
            if (revelados.isNotEmpty()) {
                add(
                    "Pelo que você me contou, que prazo ou carência deixaria a parcela confortável?",
                )
            }
            if (persona?.prioridades?.isNotEmpty() == true) {
                add(
                    "Sua prioridade é ${emMeioDeFrase(persona.prioridades.first())}, certo? O que falta ficar claro para a gente seguir?",
                )
            }
            if (turnos >= 5) {
                add(
                    "Vamos combinar o próximo passo: quais documentos você me manda e quando a gente se fala de novo?",
                )
            }
        }
}

/** Conversa para a qual os momentos das dicas foram pensados. */
private const val FALAS_REFERENCIA = 12

/** Encaixa um rótulo do caso no meio da frase, preservando siglas ("DRE", "BNDES"). */
internal fun emMeioDeFrase(rotulo: String): String = if (rotulo.getOrNull(1)?.isLowerCase() == true) rotulo.replaceFirstChar { it.lowercase() } else rotulo

/**
 * Solicita uma justificativa curta e uma sugestão de fala editável à IA usando exclusivamente
 * contexto visível (nunca envia fatos ocultos não revelados, gatilhos ou [PersonaCliente.naoAceita]).
 * Toda saída passa por [problemaRevelacao] e checagem de gatilhos antes de chegar à UI.
 */
class TreinadorConversaIa(
    private val provedor: ProvedorIa,
) : TreinadorConversa {
    override suspend fun sugerir(
        caso: Caso,
        sessao: SessaoConversa,
    ): DicaIaConversa {
        val reveladosIds = sessao.fatosRevelados.toSet()
        val revelados = resolverFatosRevelados(caso, sessao.fatosRevelados)
        val contextoVisivel =
            ContextoVisivelTreinador(
                empresa = caso.empresa,
                pedido = caso.pedido,
                dre = caso.dre,
                balanco = caso.balanco,
                fluxo = caso.fluxo,
                dividas = caso.dividas,
                garantias = caso.garantias,
                documentosFaltantes = caso.documentosFaltantes,
                persona =
                    sessao.persona?.let {
                        PersonaVisivelTreinador(
                            nome = it.nome,
                            idade = it.idade,
                            cargo = it.cargo,
                            temperamento = it.temperamento,
                            estiloFala = it.estiloFala,
                            prioridades = it.prioridades,
                            irritaCom = it.irritaCom,
                            objecoes = it.objecoes,
                        )
                    },
                fatosJaRevelados = revelados.map { it.descricao },
                humorAtual = sessao.humor,
                falasDoGerente = falasDoGerente(sessao),
                mensagens = sessao.semRitmo().mensagens,
            )
        val prompt =
            """
            |[PAPEL]
            |Você é um treinador de atendimento de crédito PJ orientando um gerente de relacionamento durante uma conversa fictícia em português do Brasil (pt-BR).
            |
            |[REGRAS ESTRITAS]
            |- Baseie-se APENAS no contexto visível abaixo (dossiê, persona visível, histórico e fatos já revelados).
            |- Nunca invente números, contratos, taxas, garantias ou fatos fora do contexto.
            |- Nunca sugira promessa de aprovação, venda casada ou pressão indevida.
            |- Produza uma justificativa tática breve (1 a 2 frases) explicando o objetivo do próximo passo e uma sugestão de fala natural, respeitosa e direta (1 a 3 frases) que o gerente possa editar antes de enviar.
            |
            |[JEITO DE FALAR DA SUGESTÃO]
            |$REGRAS_FALA_HUMANA
            |
            |[CONTEXTO VISÍVEL DA SESSÃO]
            |${Json.encodeToString(contextoVisivel)}
            |
            |[FORMATO DE SAÍDA]
            |Responda somente JSON estrito conforme o schema, sem texto adicional e sem propriedades extras.
            """.trimMargin()

        val bruto = provedor.gerarJson(Papel.CONTRAPROVA, prompt, SCHEMA)
        val dados =
            try {
                Json.decodeFromString<RespostaDicaIa>(bruto)
            } catch (_: Exception) {
                throw ErroIa(
                    "A sugestão da IA veio em formato inválido. Use as sugestões rápidas offline.",
                    TipoErroIa.OUTRO,
                )
            }
        val justificativa = dados.justificativa.trim()
        val sugestaoFala = dados.sugestaoFala.trim()
        if (justificativa.isBlank() || sugestaoFala.isBlank()) {
            throw ErroIa(
                "A sugestão da IA veio incompleta. Use as sugestões rápidas offline.",
                TipoErroIa.OUTRO,
            )
        }
        val combinado = "$justificativa $sugestaoFala"
        val vazamentoDescricao = problemaRevelacao(combinado, emptyList(), caso.fatosOcultos, reveladosIds)
        val vazamentoGatilho = contemGatilhoNaoRevelado(combinado, caso.fatosOcultos, reveladosIds)
        if (vazamentoDescricao != null || vazamentoGatilho) {
            throw ErroIa(
                "A sugestão da IA foi descartada por segurança. Continue com as sugestões rápidas offline.",
                TipoErroIa.OUTRO,
            )
        }
        return DicaIaConversa(justificativa = justificativa, sugestaoFala = sugestaoFala)
    }

    companion object {
        const val VERSAO_PROMPT = "treinador-conversa-v3"
        const val SCHEMA = """{"type":"object","properties":{"justificativa":{"type":"string"},"sugestaoFala":{"type":"string"}},"required":["justificativa","sugestaoFala"],"additionalProperties":false}"""
    }
}

/** Normalização compartilhada para deduplicar perguntas já enviadas. */
internal fun normalizarTextoDica(s: String): String = normalizarAlfanumerico(s)

private fun contemGatilhoNaoRevelado(
    texto: String,
    fatosOcultos: List<FatoOculto>,
    jaRevelados: Set<String>,
): Boolean {
    val textoNorm = normalizarTextoDica(texto)
    return fatosOcultos.any { fato ->
        if (fato.id in jaRevelados) return@any false
        val gatilhoNorm = normalizarTextoDica(fato.gatilho)
        gatilhoNorm.length >= 8 && gatilhoNorm in textoNorm
    }
}

internal fun formatarContagemDicas(dicasUsadas: Int): String = if (dicasUsadas == 1) "1 dica usada" else "$dicasUsadas dicas usadas"

internal fun textoTentativaAssistida(dicasUsadas: Int): String? = if (dicasUsadas > 0) "Tentativa assistida · ${formatarContagemDicas(dicasUsadas)}" else null

@Serializable
private data class PersonaVisivelTreinador(
    val nome: String,
    val idade: Int,
    val cargo: String,
    val temperamento: String,
    val estiloFala: String,
    val prioridades: List<String>,
    val irritaCom: List<String>,
    val objecoes: List<String>,
)

@Serializable
private data class ContextoVisivelTreinador(
    val empresa: Empresa,
    val pedido: Pedido,
    val dre: Dre,
    val balanco: Balanco,
    val fluxo: FluxoCaixa,
    val dividas: List<Divida>,
    val garantias: List<Garantia>,
    val documentosFaltantes: List<String>,
    val persona: PersonaVisivelTreinador?,
    val fatosJaRevelados: List<String>,
    val humorAtual: String,
    val falasDoGerente: Int,
    val mensagens: List<Mensagem>,
)

@Serializable
private data class RespostaDicaIa(
    val justificativa: String,
    val sugestaoFala: String,
)
