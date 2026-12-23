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
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.Normalizer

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
        val foco = escolherFoco(caso, sessao.persona, revelados, humorNorm, turnos)
        val candidatas = montarCandidatas(caso, sessao.persona, revelados, turnos)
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
                        "Qual ponto da proposta mais preocupa você hoje para avançarmos com segurança?",
                        "Quais documentos ou números você consegue confirmar para fecharmos o próximo passo?",
                        "Se ajustarmos prazo ou carência ao seu ciclo de caixa, o que faria sentido para o negócio?",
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
                "Valide a preocupação do cliente antes de defender taxa ou prazo; uma pergunta aberta reduz resistência."
            turnos == 0 ->
                "Abra confirmando a finalidade de ${caso.pedido.linha} e como o recurso entra na rotina da ${caso.empresa.nomeFantasia}."
            caso.documentosFaltantes.isNotEmpty() && turnos >= 2 ->
                "Explore prazos de recebimento e documentos pendentes (${caso.documentosFaltantes.first()}) antes de fechar condições."
            caso.fluxo.servicoDividaComPedido > caso.fluxo.geracaoOperacional &&
                caso.fluxo.geracaoOperacional > 0 ->
                "A parcela projetada pressiona o caixa operacional: investigue folga mensal, prazo e carência antes de propor taxa."
            revelados.isNotEmpty() && turnos < 6 ->
                "Aprofunde o impacto do ponto já trazido pelo cliente no fluxo de caixa e no calendário de pagamentos."
            turnos >= 7 ->
                "Conduza para um próximo passo concreto: confirme documentos, prazos de retorno e condições sem prometer aprovação."
            persona?.objecoes?.isNotEmpty() == true ->
                "Entenda a raiz da objeção principal do cliente e conecte condições de prazo, carência e garantia ao fluxo do negócio."
            else ->
                "Explore ciclo de caixa (recebimento x pagamento), dívidas atuais e garantias antes de negociar preço."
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
                    "Como você pretende aplicar o recurso de ${caso.pedido.linha} nos próximos meses e qual resultado espera no caixa?",
                )
            }
            if (caso.balanco.prazoMedioRecebimentoDias > caso.balanco.prazoMedioPagamentoDias) {
                add(
                    "Como o prazo médio de recebimento (${caso.balanco.prazoMedioRecebimentoDias} dias) pressiona o caixa frente aos pagamentos (${caso.balanco.prazoMedioPagamentoDias} dias)?",
                )
            } else {
                add(
                    "Como o ciclo de recebimento e pagamento se comporta nos meses de menor faturamento?",
                )
            }
            if (caso.documentosFaltantes.isNotEmpty()) {
                add(
                    "Como está a atualização de ${caso.documentosFaltantes.first()} e quais documentos já estão prontos para análise?",
                )
            }
            if (caso.garantias.isNotEmpty()) {
                add(
                    "Entre as garantias disponíveis (${caso.garantias.first().tipo}), quais já têm documentação pronta e livre de pendências?",
                )
            } else {
                add(
                    "Quais garantias ou avalistas a empresa conseguiria estruturar para dar segurança à operação?",
                )
            }
            if (caso.dividas.isNotEmpty()) {
                add(
                    "Como as parcelas das dívidas atuais convivem com a nova parcela nos meses mais apertados?",
                )
            }
            if (revelados.isNotEmpty()) {
                add(
                    "Considerando o que você já compartilhou, que ajuste de prazo ou carência deixaria a parcela confortável?",
                )
            }
            if (persona?.prioridades?.isNotEmpty() == true) {
                add(
                    "Pensando na sua prioridade de ${persona.prioridades.first()}, o que precisa ficar claro antes de avançarmos?",
                )
            }
            if (turnos >= 5) {
                add(
                    "Para encaminharmos a análise sem surpresas, podemos combinar quais documentos você envia e quando retomamos?",
                )
            }
        }
}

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
                mensagens = sessao.mensagens,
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
        val vazamentoDescricao =
            problemaRevelacao(combinado, emptyList(), caso.fatosOcultos, reveladosIds)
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
        const val VERSAO_PROMPT = "treinador-conversa-v2"
        const val SCHEMA = """{"type":"object","properties":{"justificativa":{"type":"string"},"sugestaoFala":{"type":"string"}},"required":["justificativa","sugestaoFala"],"additionalProperties":false}"""
    }
}

/** Normalização compartilhada para deduplicar perguntas já enviadas (mesmo padrão de InvestigadorIa). */
internal fun normalizarTextoDica(s: String): String =
    Normalizer
        .normalize(s.trim(), Normalizer.Form.NFD)
        .replace("\\p{M}+".toRegex(), "")
        .lowercase()
        .replace("[^a-z0-9]+".toRegex(), " ")
        .trim()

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
