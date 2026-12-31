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
        val humorNorm = normalizarTextoDica(sessao.humor)
        // Em conversas curtas (C25) o fechamento chega antes: a dica conta as falas na proporção da paciência do nível.
        val turnosNaEscala = (turnos * FALAS_REFERENCIA + sessao.limiteDeFalas(FALAS_REFERENCIA) - 1) / sessao.limiteDeFalas(FALAS_REFERENCIA)
        val situacao = if (sessao.ehEncontro) situacaoEncontro(sessao.situacaoId) else null
        val rubrica = if (sessao.ehEncontro) sessao.rubrica() else RUBRICA_CONSULTIVA
        val fatosOcultos = situacao?.fatosOcultos ?: caso.fatosOcultos
        val revelados = resolverFatosReveladosDaLista(fatosOcultos, sessao.fatosRevelados)
        val foco =
            if (sessao.ehEncontro) {
                escolherFocoEncontro(rubrica, situacao, revelados, humorNorm, turnosNaEscala)
            } else {
                escolherFoco(caso, sessao.persona, revelados, humorNorm, turnosNaEscala)
            }
        val candidatas =
            if (sessao.ehEncontro) {
                montarCandidatasEncontro(rubrica, revelados, turnosNaEscala)
            } else {
                montarCandidatas(caso, sessao.persona, revelados, turnosNaEscala)
            }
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
                val baseExtras =
                    if (sessao.ehEncontro) {
                        extrasEncontro(rubrica)
                    } else {
                        listOf(
                            "O que mais te preocupa nessa proposta hoje?",
                            "Quais documentos ou números você já consegue me confirmar?",
                            "Se der para ajustar prazo ou carência ao seu caixa, o que ajudaria mais?",
                        )
                    }
                val extras = baseExtras.filterNot { normalizarTextoDica(it) in feitas }
                (filtradas + extras).distinctBy { normalizarTextoDica(it) }.take(3)
            }
        return DicaLocalConversa(foco = foco, sugestoes = sugestoes)
    }

    private fun ehHumorSensivel(humorNorm: String): Boolean =
        listOf(
            "irritad",
            "desconfiad",
            "cautel",
            "impacient",
            "defensiv",
            "tens",
        ).any { it in humorNorm }

    private fun escolherFocoEncontro(
        rubrica: RubricaConversa,
        situacao: SituacaoEncontro?,
        revelados: List<FatoOculto>,
        humorNorm: String,
        turnos: Int,
    ): String {
        val humorSensivel = ehHumorSensivel(humorNorm)
        val missaoSufixo =
            situacao
                ?.missao
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let { " Objetivo: ${emMeioDeFrase(it)}" }
                .orEmpty()
        return when (rubrica.id) {
            RUBRICA_COBRANCA.id ->
                when {
                    humorSensivel ->
                        "O cliente está na defensiva. Acolha a situação com respeito e firmeza, sem pressionar, e entenda o que causou o atraso antes de propor acordo."
                    turnos == 0 ->
                        "Comece acolhendo o momento da empresa e investigando a causa do atraso.$missaoSufixo"
                    revelados.isNotEmpty() && turnos < 6 ->
                        "O cliente já trouxe um ponto importante sobre o atraso. Entenda quanto cabe no caixa por mês e quando entram os próximos recursos para montar um acordo viável."
                    turnos >= 7 ->
                        "Hora de fechar o encaminhamento do acordo: confirme valor viável, data, encargos com clareza e quem formaliza o retorno."
                    else ->
                        "Equilibre acolhimento e firmeza: confirme a capacidade real de pagamento antes de propor condições de regularização."
                }
            RUBRICA_PROSPECCAO.id ->
                when {
                    humorSensivel ->
                        "O cliente está fechado ou com pouco tempo. Respeite a agenda dele, traga um gancho breve de valor e peça permissão antes de aprofundar."
                    turnos == 0 ->
                        "Abra com um gancho breve e relevante para o negócio, sem empurrar produto.$missaoSufixo"
                    revelados.isNotEmpty() && turnos < 6 ->
                        "Você já encontrou um ponto de atenção real. Conecte isso ao momento do negócio e descubra quem mais participa dessa decisão."
                    turnos >= 7 ->
                        "Hora de pedir o compromisso: proponha um próximo contato curto com data, pauta objetiva e quem precisa participar."
                    else ->
                        "Qualifique sem virar interrogatório: entenda o momento da empresa, quem decide e o que justificaria uma conversa dedicada."
                }
            else ->
                when {
                    humorSensivel ->
                        "O cliente está na defensiva ou insatisfeito. Acolha o que ele trouxe com escuta ativa e investigue a causa real antes de defender ou propor qualquer saída."
                    turnos == 0 ->
                        "Comece ouvindo o cenário atual do cliente antes de sugerir qualquer caminho.$missaoSufixo"
                    revelados.isNotEmpty() && turnos < 6 ->
                        "O cliente já trouxe um dado importante. Aprofunde o impacto disso na rotina da empresa antes de propor um encaminhamento."
                    turnos >= 7 ->
                        "Hora de alinhar um próximo passo concreto e consentido: o que será feito, por quem e até qual prazo, sem prometer o que depende de aprovação."
                    else ->
                        "Explore o que realmente pesa na decisão do cliente e valide o entendimento antes de apresentar uma alternativa específica."
                }
        }
    }

    private fun montarCandidatasEncontro(
        rubrica: RubricaConversa,
        revelados: List<FatoOculto>,
        turnos: Int,
    ): List<String> =
        buildList {
            when (rubrica.id) {
                RUBRICA_COBRANCA.id -> {
                    if (turnos == 0) {
                        add(
                            "Quero entender primeiro o seu lado para buscar uma saída viável: o que aconteceu no movimento da empresa que gerou esse atraso?",
                        )
                    }
                    add(
                        "Hoje, sem comprometer a operação do mês, quanto você conseguiria separar para começar a regularizar?",
                    )
                    add(
                        "Como estão os seus recebimentos nas próximas semanas para a gente pensar em uma data realista?",
                    )
                    add(
                        "Além desse compromisso em aberto, tem alguma outra pressão no caixa este mês que eu precise considerar?",
                    )
                    if (revelados.isNotEmpty()) {
                        add(
                            "Com esse cenário que você explicou, qual data e qual formato de regularização ficariam possíveis para cumprir sem novo aperto?",
                        )
                    }
                    if (turnos >= 5) {
                        add(
                            "Para deixar tudo transparente, podemos confirmar o valor viável, a data de início e como vamos formalizar essa proposta?",
                        )
                    }
                }
                RUBRICA_PROSPECCAO.id -> {
                    if (turnos == 0) {
                        add(
                            "Sei que o seu tempo é curto: hoje, no dia a dia financeiro da empresa, o que mais toma energia ou poderia rodar melhor?",
                        )
                    }
                    add(
                        "Para os próximos meses, qual prioridade ou mudança no negócio está no topo da sua lista?",
                    )
                    add(
                        "Quando surge uma decisão financeira importante na empresa, quem costuma avaliar junto com você?",
                    )
                    add(
                        "O que faria valer a pena separar 15 minutos em outro momento para olhar isso com calma?",
                    )
                    if (revelados.isNotEmpty()) {
                        add(
                            "Pelo que você comentou, faz sentido marcarmos uma conversa rápida com uma pauta focada exatamente nesse ponto?",
                        )
                    }
                    if (turnos >= 5) {
                        add(
                            "Podemos deixar combinada uma conversa objetiva na próxima semana, com data e pauta fechadas, envolvendo quem decide?",
                        )
                    }
                }
                else -> {
                    if (turnos == 0) {
                        add(
                            "Antes de eu sugerir qualquer caminho, pode me contar com detalhes o que mais tem pesado para você nessa situação?",
                        )
                    }
                    add(
                        "Na prática do dia a dia da empresa, qual impacto isso tem trazido para você e para a equipe?",
                    )
                    add(
                        "O que precisa ficar resolvido primeiro para você sentir confiança em seguir adiante?",
                    )
                    add(
                        "Além do ponto principal, tem mais alguém envolvido ou algum detalhe que eu precise levar em conta?",
                    )
                    if (revelados.isNotEmpty()) {
                        add(
                            "Diante do que você explicou, qual encaminhamento prático faria mais sentido testarmos primeiro?",
                        )
                    }
                    if (turnos >= 5) {
                        add(
                            "Para não ficar solto, podemos combinar um próximo passo objetivo, com responsável e prazo definido para eu te retornar?",
                        )
                    }
                }
            }
        }

    private fun extrasEncontro(rubrica: RubricaConversa): List<String> =
        when (rubrica.id) {
            RUBRICA_COBRANCA.id ->
                listOf(
                    "O que mais pesa hoje para você conseguir colocar esse pagamento em dia?",
                    "Em qual dia do mês o caixa fica mais folgado para honrar um combinado?",
                    "Se montarmos um passo inicial que caiba no seu fluxo, qual data funcionaria melhor?",
                )
            RUBRICA_PROSPECCAO.id ->
                listOf(
                    "Qual seria o melhor dia e horário para uma conversa curta de 15 minutos sobre isso?",
                    "Hoje, o que você menos gosta no atendimento financeiro que recebe?",
                    "Posso te trazer um ponto objetivo na próxima semana sem tomar mais do que 15 minutos?",
                )
            else ->
                listOf(
                    "O que mais te preocupa nessa situação hoje?",
                    "Se pudéssemos resolver um primeiro ponto ainda esta semana, qual traria mais alívio?",
                    "Qual próximo passo concreto e com prazo faria sentido para você agora?",
                )
        }

    private fun escolherFoco(
        caso: Caso,
        persona: PersonaCliente?,
        revelados: List<FatoOculto>,
        humorNorm: String,
        turnos: Int,
    ): String {
        val humorSensivel = ehHumorSensivel(humorNorm)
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
 * contexto visível (nunca envia fatos ocultos não revelados, gatilhos, [PersonaCliente.naoAceita],
 * [PersonaCliente.irritaCom], objeções internas ou estado mental do cliente).
 * Toda saída passa por [problemaRevelacao] e checagem de gatilhos antes de chegar à UI.
 */
class TreinadorConversaIa(
    private val provedor: ProvedorIa,
) : TreinadorConversa {
    override suspend fun sugerir(
        caso: Caso,
        sessao: SessaoConversa,
    ): DicaIaConversa {
        val ehEncontro = sessao.ehEncontro
        val situacao = if (ehEncontro) situacaoEncontro(sessao.situacaoId) else null
        val clienteElenco = if (ehEncontro) sessao.clienteId?.let(::clienteElenco) else null
        val rubrica = sessao.rubrica()
        val fatosOcultos = situacao?.fatosOcultos ?: caso.fatosOcultos
        val reveladosIds = sessao.fatosRevelados.toSet()
        val revelados = resolverFatosReveladosDaLista(fatosOcultos, sessao.fatosRevelados)
        val sessaoSanitizada = sessao.paraTreinador()
        val contextoJson =
            if (ehEncontro) {
                val contextoEncontro =
                    ContextoVisivelEncontroTreinador(
                        nome = situacao?.nome ?: caso.pedido.linha,
                        contexto = situacao?.contexto.orEmpty(),
                        missao = situacao?.missao ?: caso.pedido.finalidade,
                        sucesso = situacao?.sucesso.orEmpty(),
                        rubricaNome = rubrica.nome,
                        criteriosRubrica = rubrica.criterios,
                        cliente =
                            ClienteVisivelEncontroTreinador(
                                empresa = clienteElenco?.empresa ?: caso.empresa.nomeFantasia,
                                setor = clienteElenco?.setor ?: caso.empresa.setor,
                                porte = clienteElenco?.porte.orEmpty(),
                                bancoAtual = clienteElenco?.bancoAtual.orEmpty(),
                                persona = (sessao.persona ?: clienteElenco?.persona)?.paraVisivelTreinador(),
                            ),
                        fatosJaRevelados = revelados.map { it.descricao },
                        falasDoGerente = falasDoGerente(sessao),
                        mensagens = sessaoSanitizada.mensagens,
                    )
                Json.encodeToString(contextoEncontro)
            } else {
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
                        persona = sessao.persona?.paraVisivelTreinador(),
                        fatosJaRevelados = revelados.map { it.descricao },
                        falasDoGerente = falasDoGerente(sessao),
                        mensagens = sessaoSanitizada.mensagens,
                    )
                Json.encodeToString(contextoVisivel)
            }
        val papel =
            if (ehEncontro) {
                val nomeSituacao = situacao?.nome ?: caso.pedido.linha
                val missaoTexto =
                    (situacao?.missao ?: caso.pedido.finalidade)
                        .trim()
                        .takeIf { it.isNotEmpty() }
                        ?.let { " Missão do gerente: $it" }
                        .orEmpty()
                "Você é um treinador de atendimento comercial PJ orientando um gerente de relacionamento durante o encontro \"$nomeSituacao\" (régua \"${rubrica.nome}\") em português do Brasil (pt-BR).$missaoTexto"
            } else {
                "Você é um treinador de atendimento de crédito PJ orientando um gerente de relacionamento durante uma conversa fictícia em português do Brasil (pt-BR)."
            }
        val regrasEstritas =
            if (ehEncontro) {
                """
            |- Baseie-se APENAS no contexto visível abaixo (situação do encontro, missão, critérios da régua "${rubrica.nome}", perfil visível do cliente, histórico e fatos já revelados).
            |- Nunca invente números, contratos, taxas, condições ou fatos fora do contexto.
            |- Nunca sugira promessa indevida, venda casada, ameaça ou pressão indevida.
            |- Produza uma justificativa tática breve (1 a 2 frases) explicando o objetivo do próximo passo na régua "${rubrica.nome}" e uma sugestão de fala natural, respeitosa e direta (1 a 3 frases) que o gerente possa editar antes de enviar.
                """.trimMargin()
            } else {
                """
            |- Baseie-se APENAS no contexto visível abaixo (dossiê, persona visível, histórico e fatos já revelados).
            |- Nunca invente números, contratos, taxas, garantias ou fatos fora do contexto.
            |- Nunca sugira promessa de aprovação, venda casada ou pressão indevida.
            |- Produza uma justificativa tática breve (1 a 2 frases) explicando o objetivo do próximo passo e uma sugestão de fala natural, respeitosa e direta (1 a 3 frases) que o gerente possa editar antes de enviar.
                """.trimMargin()
            }
        val prompt =
            """
            |[PAPEL]
            |$papel
            |
            |[REGRAS ESTRITAS]
            |$regrasEstritas
            |
            |[JEITO DE FALAR DA SUGESTÃO]
            |$REGRAS_FALA_HUMANA
            |
            |[CONTEXTO VISÍVEL DA SESSÃO]
            |$contextoJson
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
        val vazamentoDescricao = problemaRevelacao(combinado, emptyList(), fatosOcultos, reveladosIds)
        val vazamentoGatilho = contemGatilhoNaoRevelado(combinado, fatosOcultos, reveladosIds)
        if (vazamentoDescricao != null || vazamentoGatilho) {
            throw ErroIa(
                "A sugestão da IA foi descartada por segurança. Continue com as sugestões rápidas offline.",
                TipoErroIa.OUTRO,
            )
        }
        return DicaIaConversa(justificativa = justificativa, sugestaoFala = sugestaoFala)
    }

    companion object {
        const val VERSAO_PROMPT = "treinador-conversa-v4"
        const val SCHEMA = """{"type":"object","properties":{"justificativa":{"type":"string"},"sugestaoFala":{"type":"string"}},"required":["justificativa","sugestaoFala"],"additionalProperties":false}"""
    }
}

private fun resolverFatosReveladosDaLista(
    fatosOcultos: List<FatoOculto>,
    idsRevelados: List<String>,
): List<FatoOculto> {
    if (idsRevelados.isEmpty() || fatosOcultos.isEmpty()) return emptyList()
    val porId = fatosOcultos.associateBy { it.id }
    return idsRevelados.distinct().mapNotNull { porId[it] }
}

private fun PersonaCliente.paraVisivelTreinador(): PersonaVisivelTreinador =
    PersonaVisivelTreinador(
        nome = nome,
        idade = idade,
        cargo = cargo,
        temperamento = temperamento,
        estiloFala = estiloFala,
        prioridades = prioridades,
    )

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
    val falasDoGerente: Int,
    val mensagens: List<Mensagem>,
)

@Serializable
private data class ClienteVisivelEncontroTreinador(
    val empresa: String,
    val setor: String,
    val porte: String,
    val bancoAtual: String,
    val persona: PersonaVisivelTreinador?,
)

@Serializable
private data class ContextoVisivelEncontroTreinador(
    val nome: String,
    val contexto: String,
    val missao: String,
    val sucesso: String,
    val rubricaNome: String,
    val criteriosRubrica: List<CriterioConversa>,
    val cliente: ClienteVisivelEncontroTreinador,
    val fatosJaRevelados: List<String>,
    val falasDoGerente: Int,
    val mensagens: List<Mensagem>,
)

@Serializable
private data class RespostaDicaIa(
    val justificativa: String,
    val sugestaoFala: String,
)
