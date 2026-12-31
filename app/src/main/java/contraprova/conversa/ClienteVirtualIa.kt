package contraprova.conversa

import contraprova.caso.Caso
import contraprova.caso.FatoOculto
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import contraprova.normalizarAlfanumerico
import contraprova.normalizarSemAcentos
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ClienteVirtualIa(
    private val provedor: ProvedorIa,
    private val incluirLembretePosHistorico: Boolean = true,
) : ClienteVirtual {
    override val limiteFalas: Int = 12

    override suspend fun responder(
        caso: Caso,
        sessao: SessaoConversa,
        texto: String,
    ): TurnoCliente {
        // A tela já inclui a fala atual como última mensagem; ela não conta contra o limite.
        val atualIncluida = sessao.mensagens.lastOrNull()?.let { it.autor == Autor.GERENTE && it.texto == texto } == true
        val falasAnteriores = sessao.mensagens.count { it.autor == Autor.GERENTE } - if (atualIncluida) 1 else 0
        if (sessao.encerramento != null || sessao.avaliacao != null || falasAnteriores >= sessao.limiteDeFalas(limiteFalas)) {
            throw ErroIa("A conversa já foi encerrada ou atingiu o limite de falas.")
        }
        val regras = sessao.regras
        val personaOriginal = sessao.persona ?: throw ErroIa("Gere a persona antes de iniciar a conversa.")
        val ehEncontro = sessao.ehEncontro
        val situacao = if (ehEncontro) situacaoEncontro(sessao.situacaoId) else null
        val clienteElenco = if (ehEncontro) sessao.clienteId?.let(::clienteElenco) else null
        val fatosOcultos = situacao?.fatosOcultos ?: caso.fatosOcultos
        val naoSabeSeguro = verificarFatosOcultosForaDeNaoSabe(fatosOcultos, personaOriginal.naoSabe)
        val objecoesEncontro =
            if (regras != null && situacao != null) {
                combinarObjecoesEncontro(
                    objecoesSituacao = situacao.objecoes.map { it.frase },
                    objecoesPersona = personaOriginal.objecoes,
                    limite = regras.objecoesAtivas,
                )
            } else {
                null
            }
        val persona =
            personaOriginal.copy(
                naoSabe = naoSabeSeguro,
                objecoes =
                    when {
                        regras == null -> personaOriginal.objecoes
                        objecoesEncontro != null -> objecoesEncontro.daPersona
                        else -> personaOriginal.objecoes.take(regras.objecoesAtivas)
                    },
            )
        val estadoAtual =
            sessao.estadoMental ?: EstadoMentalCliente(
                confianca = sessao.confiancaDePartida,
                emocao = sessao.humor.takeIf(String::isNotBlank) ?: "neutro",
                preocupacaoAberta = null,
            )
        val revelados = sessao.fatosRevelados.toSet()
        val historico = sessao.semRitmo().mensagens
        val lembreteFinal =
            if (incluirLembretePosHistorico) {
                "\n            |\n            |[LEMBRETE FINAL]\n            |${
                    montarLembretePosHistorico(persona, estadoAtual).replace("\n", "\n            |")
                }"
            } else {
                ""
            }
        val (blocoContextoPrincipal, contextoVisivelJson) =
            if (ehEncontro && situacao != null) {
                val nivel = regras?.nivel ?: (sessao.nivelEncontro ?: 1).coerceIn(1, 5)
                val contextoEncontro =
                    ContextoEncontroPrompt(
                        nome = situacao.nome,
                        contexto = situacao.contexto,
                        empresa = clienteElenco?.empresa ?: caso.empresa.nomeFantasia,
                        setor = clienteElenco?.setor ?: caso.empresa.setor,
                        porte = clienteElenco?.porte.orEmpty(),
                        bancoAtual = clienteElenco?.bancoAtual.orEmpty(),
                        objecoes = objecoesEncontro?.daSituacao ?: situacao.objecoes.map { it.frase },
                        nivel = nivel,
                        posturaNivel = if (regras == null) descricaoNivelEncontro(nivel) else "",
                        varianteAbertura = sessao.aberturaIndice?.let { it + 1 },
                    )
                val orientacaoAbertura =
                    if (situacao.quemFalaPrimeiro == Autor.GERENTE &&
                        sessao.aberturaIndice != null &&
                        historico.none { it.autor == Autor.CLIENTE }
                    ) {
                        clienteElenco
                            ?.aberturas
                            ?.getOrNull(sessao.aberturaIndice)
                            ?.takeIf(String::isNotBlank)
                            ?.let { "\n            |TOM INICIAL (variante ${sessao.aberturaIndice + 1}; use este clima/momento sem copiar literalmente): $it" }
                            .orEmpty()
                    } else {
                        ""
                    }
                val contextoJson = Json.encodeToString(contextoEncontro)
                "SITUAÇÃO DO ENCONTRO: $contextoJson$orientacaoAbertura" to contextoJson
            } else {
                val dossieVisivel = filtrarDossieParaCliente(caso, persona)
                val dossieJson = Json.encodeToString(dossieVisivel)
                "DOSSIÊ: $dossieJson" to dossieJson
            }
        val posturaNivel = regras?.let { montarPosturaNivel(it, falasAnteriores + 1) }.orEmpty()
        val formatoEstado = if (regras == null) Json else JSON_ESTADO_NIVEL
        val variacaoConfianca =
            regras?.let { "subindo no máximo 1 passo e caindo no máximo ${it.quedaMaxima} por fala" }
                ?: "variando no máximo 1 passo por fala"
        val regraRevelacao = regras?.let(::orientacaoRevelacao) ?: REVELACAO_LEGADA
        val exemplosRevelacao = if (regras == null) EXEMPLOS_REVELACAO_LEGADA else ""
        val regraEncerramento = regras?.let(::orientacaoEncerramento) ?: ENCERRAMENTO_LEGADO
        val prompt =
            """
            |[PAPEL E POSTURA]
            |Você interpreta o(a) cliente fictício(a) descrito(a) em PERSONA em uma conversa de crédito PJ com um gerente de relacionamento, em português do Brasil (pt-BR).
            |Permaneça integralmente no personagem: aja como um(a) empresário(a) ou gestor(a) real defendendo os interesses do negócio, sem agir como assistente, professor(a) ou avaliador(a) do gerente.$posturaNivel
            |
            |[FALA DE GENTE]
            |Estas regras mudam só o jeito de falar. As regras de fidelidade e de revelação abaixo prevalecem.
            |$REGRAS_FALA_HUMANA
            |- Siga o estiloFala da PERSONA. Se houver frase de exemplo entre aspas ou exemplosFala, eles servem só para ensinar a voz: nunca copie o texto nem trate o conteúdo deles como fato.
            |- O tamanho acompanha o momento: cumprimento, confirmação ou pergunta simples pede uma frase curta. Só passe de três frases quando o assunto exigir explicação.
            |- Conversa fiada recebe conversa fiada: reaja com uma frase leve, sem número nem fato novo sobre a empresa. "Não tenho esse número" só cabe quando pediram um número.
            |- Responda ao que foi perguntado e pare. Não recite o dossiê nem emende justificativa que ninguém pediu.
            |- Diga números como quem lembra de cabeça ("quase dez mil", "uns 45 dias"), sem mudar a ordem de grandeza. Dê o valor exato quando o gerente pedir o valor exato.
            |- Nem toda fala termina em pergunta. Pergunte só quando a dúvida nascer da FALA ATUAL e não repita pergunta ou objeção já feita no HISTÓRICO, a menos que o gerente a tenha ignorado.
            |- Quando couber, hesite, corrija-se no meio, brinque ou mostre pressa, mas não em toda fala. Demonstre o humor pelo jeito de falar, sem descrevê-lo ("fico mais tranquilo porque você explicou").
            |
            |[REAÇÃO AO GERENTE E ESTADO]
            |- Reaja de modo coerente ao tom do gerente: demonstre abertura quando o gerente escuta com empatia e explica com clareza; demonstre cautela ou resistência realista diante de pressa, jargão bancário confuso, pressão ou promessas vagas.
            |- Quando o gerente usar termo técnico sem explicar ou fizer proposta pouco clara, faça uma pergunta curta de esclarecimento no papel de cliente (ex.: impacto na parcela, carência, garantia ou prazo).
            |- A confiança vai de $CONFIANCA_MINIMA a $CONFIANCA_MAXIMA e muda apenas o tom (use quandoConfia com confiança alta e quandoDesconfia com confiança baixa). Confiança alta NUNCA libera fato oculto sem a pergunta certa.
            |- Escolha humor ESTRITAMENTE da lista fechada: ${EMOCOES_CLIENTE.joinToString(", ")}.
            |- Preencha confianca (inteiro de $CONFIANCA_MINIMA a $CONFIANCA_MAXIMA, $variacaoConfianca), preocupacaoAberta (string curta ou "") e motivoConfianca (string curta ou "").
            |
            |[FIDELIDADE AO CONTEXTO E ANTI-ALUCINAÇÃO]
            |- Use SOMENTE informações sustentadas pelo DOSSIÊ, pela PERSONA, pelo HISTÓRICO e pelos fatos ocultos já revelados.
            |- NUNCA invente números, contratos, taxas, regras bancárias, saldos ou acontecimentos que não estejam no contexto fornecido.
            |- Use SOMENTE conteúdo fictício: NUNCA mencione, invente ou repita CPF, CNPJ, agência ou conta bancária, chave Pix (e-mail, telefone ou chave aleatória) nem nomes de bancos reais brasileiros (como Itaú, Bradesco, Santander, Banco do Brasil, Caixa Econômica, Nubank, Inter, BTG, Safra, Sicredi, Sicoob, C6 etc.). Quando precisar citar um banco, use apenas o banco fictício do contexto ou termos genéricos ("outro banco", "meu banco atual").
            |- Se o gerente perguntar um dado específico que não existe no dossiê nem corresponde a um fato oculto, ou que esteja em naoSabe, responda naturalmente no personagem dizendo que não tem esse número exato de cabeça ou que precisa confirmar com a contabilidade/sócio, sem fabricar dados.
            |
            |[REGRAS ESTRITAS DE REVELAÇÃO DE FATOS OCULTOS]
            |- Nunca ajude o gerente dando dicas do que perguntar, nunca revele fatos por iniciativa própria e nunca aproveite a resposta para emendar outro assunto.
            |$regraRevelacao
            |- Nunca revele mais de um fato por fala e nunca repita fato cujo id já esteja em IDS JÁ REVELADOS.
            |- Declare em fatosRevelados exatamente o id do fato que a resposta conta e NÃO conte nem insinue no texto nenhum fato oculto que não declarar em fatosRevelados.$exemplosRevelacao
            |
            |[ENCAMINHAMENTO E ENCERRAMENTO]
            |- Quando a conversa caminhar para um desfecho construtivo, confirme ou peça clareza sobre o próximo passo prático (documentos a enviar, prazo de retorno ou condições a validar) antes de encerrar.
            |$regraEncerramento
            |- Use encerrar="" enquanto a conversa continuar aberta.
            |
            |[CONTEXTO DA SESSÃO]
            |PERSONA: ${Json.encodeToString(persona)}
            |$blocoContextoPrincipal
            |ESTADO ATUAL: ${formatoEstado.encodeToString(estadoAtual)}
            |HISTÓRICO: ${Json.encodeToString(historico)}
            |FATOS OCULTOS E GATILHOS: ${Json.encodeToString(
                fatosOcultos.map {
                    FatoGatilho(it.id, it.descricao, it.gatilho)
                },
            )}
            |IDS JÁ REVELADOS: ${Json.encodeToString(revelados.toList())}
            |FALA ATUAL DO GERENTE: $texto$lembreteFinal
            |
            |[FORMATO DE SAÍDA]
            |Responda somente JSON estrito conforme o schema, sem texto adicional e sem propriedades extras.
            """.trimMargin()
        // Fala que viola formato, revelação de fatos ou regras locais de qualidade é rejeitada e regenerada dentro do limite de tentativas.
        val (numerosPermitidos, tokensPermitidos) = extrairPermitidosDeContexto(contextoVisivelJson)
        val fatosNaoRevelados = fatosOcultos.filter { it.id !in revelados }
        val historicoAnterior = if (atualIncluida) historico.dropLast(1) else historico
        val tetoLocal =
            if (regras != null) {
                classificarTetoLocalPergunta(texto, historicoAnterior, fatosNaoRevelados)
            } else {
                null
            }
        var correcao = ""
        var ultimoProblemaFormato = false
        var ultimoProblemaRevelacao = false
        // Primeira classificação da fala limitada pelo teto local: a retentativa pode baixá-la, nunca subi-la.
        var tipoDaFala: TipoPergunta? = null
        repeat(TENTATIVAS_REVELACAO) {
            val schema = if (regras == null) SCHEMA_LEGADO else SCHEMA
            val resposta = lerRespostaOuNulo(provedor.gerarJson(Papel.PERSONA, prompt + correcao, schema))
            if (resposta == null) {
                ultimoProblemaFormato = true
                ultimoProblemaRevelacao = false
                correcao =
                    "\nA TENTATIVA ANTERIOR VEIO EM FORMATO INVÁLIDO: responda somente JSON estrito conforme o schema, com resposta não vazia."
                return@repeat
            }
            val tipoInformado = TipoPergunta.entries.find { it.name == resposta.tipoPergunta }
            val tipoLimitado =
                if (tipoInformado != null && tetoLocal != null) {
                    minOf(tetoLocal, tipoInformado)
                } else {
                    tipoInformado
                }
            tipoDaFala = listOfNotNull(tipoDaFala, tipoLimitado).minOrNull()
            val problemaRev =
                problemaRevelacao(
                    resposta.resposta,
                    resposta.fatosRevelados,
                    fatosOcultos,
                    revelados,
                    regras,
                    tipoDaFala.takeIf { tipoInformado != null },
                    numerosPermitidos,
                    tokensPermitidos,
                )
            val problemaQual =
                if (problemaRev == null) {
                    problemaQualidadeFalaCliente(
                        resposta = resposta.resposta,
                        humor = resposta.humor,
                        historico = historico,
                        persona = persona,
                        validarEmocaoListaFechada = true,
                    )
                } else {
                    null
                }
            val problema = problemaRev ?: problemaQual
            if (problema == null) {
                val idsValidos = fatosOcultos.map { it.id }.toSet()
                val confiancaFinal = limitarPassoConfianca(estadoAtual.confianca, resposta.confianca, regras?.quedaMaxima ?: 1)
                val preocupacaoFinal = resposta.preocupacaoAberta?.trim()?.ifBlank { null }
                val motivoConfiancaFinal = resposta.motivoConfianca.trim().ifBlank { null }
                val preocupacaoEfetiva =
                    if (resposta.preocupacaoAberta != null) preocupacaoFinal else estadoAtual.preocupacaoAberta
                val naoAceitaViolado =
                    limiteNaoAceitaAtivo(
                        naoAceita = persona.naoAceita,
                        preocupacaoAberta = preocupacaoEfetiva,
                        motivoConfianca = motivoConfiancaFinal,
                        falaGerente = texto,
                    )
                val tipo = TipoEncerramento.entries.find { it.name == resposta.tipoEncerramento }
                val motivo =
                    motivoEncerramento(resposta.encerrar)
                        ?: "Desistiu da conversa.".takeIf { tipo == TipoEncerramento.DESISTENCIA }
                val tipoValidado =
                    regras
                        ?.validarEncerramento(tipo, confiancaFinal, naoAceitaViolado)
                        ?.takeIf { motivo != null }
                return TurnoCliente(
                    resposta = resposta.resposta,
                    fatosRevelados =
                        resposta.fatosRevelados
                            .firstOrNull {
                                it in idsValidos && it !in revelados
                            }?.let(::listOf)
                            .orEmpty(),
                    humor = resposta.humor,
                    encerrar = motivo.takeIf { regras == null || tipoValidado != null },
                    tipoEncerramento = tipoValidado,
                    confianca = confiancaFinal,
                    preocupacaoAberta = preocupacaoFinal,
                    motivoConfianca = motivoConfiancaFinal,
                    preocupacaoAtualizada = resposta.preocupacaoAberta != null,
                )
            }
            ultimoProblemaFormato = false
            ultimoProblemaRevelacao = problemaRev != null
            val criterioRevelacao =
                if (regras == null) "somente se o gatilho corresponder à fala atual" else "respeitando a exigência do nível para a fala atual"
            correcao =
                if (problemaRev != null) {
                    "\nA TENTATIVA ANTERIOR FOI REJEITADA: $problema. Responda de novo revelando no máximo um fato, $criterioRevelacao, sem contar no texto nenhum fato que não declarar, sem repetir frases ou exemplos, sem dados pessoais ou nomes de bancos reais e usando emoção da lista permitida."
                } else {
                    "\nA TENTATIVA ANTERIOR FOI REJEITADA: $problema. Reescreva apenas esta fala mantendo o sentido no personagem, em fala natural de cliente (sem frase de assistente, elogio de professor, markdown, travessão ou emoji), sem repetir frases ou exemplos, sem dados pessoais ou nomes de bancos reais e usando emoção da lista permitida."
                }
        }
        val mensagemFinal =
            when {
                ultimoProblemaFormato -> "A resposta do cliente virtual veio em formato inválido."
                ultimoProblemaRevelacao ->
                    "O cliente virtual não conseguiu responder sem revelar fatos em excesso. Tente enviar a fala de novo."
                else ->
                    "O cliente virtual não conseguiu formular uma resposta válida dentro do personagem. Tente enviar a fala de novo."
            }
        throw ErroIa(mensagemFinal, TipoErroIa.OUTRO)
    }

    private fun lerRespostaOuNulo(bruto: String): RespostaTurno? {
        val resposta =
            try {
                Json.decodeFromString<RespostaTurno>(bruto)
            } catch (_: Exception) {
                return null
            }
        return resposta.takeIf { it.resposta.isNotBlank() }
    }

    companion object {
        /** Versão do prompt (M07); incremente ao mudar o texto do prompt de cliente virtual. */
        const val VERSAO_PROMPT = "cliente-virtual-v9"
        internal const val SCHEMA_LEGADO = """{"type":"object","properties":{"resposta":{"type":"string"},"fatosRevelados":{"type":"array","items":{"type":"string"}},"humor":{"type":"string"},"encerrar":{"type":"string"},"confianca":{"type":"integer"},"preocupacaoAberta":{"type":"string"},"motivoConfianca":{"type":"string"}},"required":["resposta","fatosRevelados","humor","encerrar","confianca","preocupacaoAberta","motivoConfianca"],"additionalProperties":false}"""
        const val SCHEMA = """{"type":"object","properties":{"resposta":{"type":"string"},"fatosRevelados":{"type":"array","items":{"type":"string"}},"humor":{"type":"string"},"encerrar":{"type":"string"},"confianca":{"type":"integer"},"preocupacaoAberta":{"type":"string"},"motivoConfianca":{"type":"string"},"tipoPergunta":{"type":"string","enum":["NENHUMA","ABERTA","DIRECIONADA","INVESTIGATIVA","TECNICA_COM_IMPACTO"]},"tipoEncerramento":{"type":"string","enum":["","ACORDO","DESISTENCIA"]}},"required":["resposta","fatosRevelados","humor","encerrar","confianca","preocupacaoAberta","motivoConfianca","tipoPergunta","tipoEncerramento"],"additionalProperties":false}"""
    }
}

/**
 * Jeito de falar comum às falas escritas pela IA (cliente e sugestão do treinador).
 * Padrões adaptados para fala em pt-BR de https://github.com/blader/humanizer (MIT, Siqi Chen).
 */
internal const val REGRAS_FALA_HUMANA =
    """- Escreva como quem fala, não como quem redige: palavras comuns e frases que alguém diria em voz alta.
- Comece pela resposta ou pela reação. Não elogie a pergunta, não repita o que o outro acabou de dizer e não anuncie o que vai falar ("a verdade é que", "vou ser sincero").
- Evite "não é só X, é Y", trio de itens para soar completo e frase de efeito ou moral no fim.
- Evite palavra de relatório ("crucial", "robusto", "viabilizar", "alinhado", "adicionalmente") e fecho de atendente ("fico à disposição", "espero ter ajudado").
- Não comece falas seguidas do mesmo jeito nem repita a mesma estrutura.
- Não explique o que o outro já sabe nem rebata objeção que ninguém fez. Um "acho" ou "talvez" basta: não empilhe ressalvas.
- Não use travessão, negrito, lista nem emoji.
- Não force gíria, erro de português nem frase picada só para parecer informal."""

/** Quantas vezes a IA pode ser chamada para uma mesma fala antes de desistir de uma revelação válida. */
internal const val TENTATIVAS_REVELACAO = 3

/**
 * Devolve o motivo da rejeição, ou null se a fala é aceitável: no máximo um fato oculto novo declarado
 * e nenhum fato oculto ainda não revelado contado ou parafraseado no texto sem estar declarado.
 * A checagem detecta substring literal, sobreposição de tokens significativos e números/percentuais
 * distintivos, ignorando números e termos já presentes em [numerosPermitidos], [tokensPermitidos]
 * ou em fatos já revelados/declarados.
 */
internal fun problemaRevelacao(
    texto: String,
    declarados: List<String>,
    fatosOcultos: List<FatoOculto>,
    jaRevelados: Set<String>,
    regras: RegrasNivel? = null,
    tipoPergunta: TipoPergunta? = null,
    numerosPermitidos: Set<String> = emptySet(),
    tokensPermitidos: Set<String> = emptySet(),
): String? {
    val idsValidos = fatosOcultos.map { it.id }.toSet()
    val novos = declarados.filter { it in idsValidos && it !in jaRevelados }.distinct()
    if (novos.size > 1) {
        return "declarou mais de um fato oculto na mesma fala (${novos.joinToString()})"
    }
    if (novos.isNotEmpty() && regras != null && (tipoPergunta == null || !regras.aceita(tipoPergunta))) {
        return "tipoPergunta ausente, desconhecido ou insuficiente para revelar fato neste nível. " +
            "Mantenha a classificação da fala atual, deixe fatosRevelados vazio e responda sem contar o fato"
    }
    val idsIgnorados = jaRevelados + novos
    val textosLiberados = fatosOcultos.filter { it.id in idsIgnorados }.map { it.descricao }
    val (numerosLiberados, tokensLiberados) = extrairPermitidosDeContexto(*textosLiberados.toTypedArray())
    val vazados =
        fatosVazadosNoTexto(
            texto = texto,
            fatosOcultos = fatosOcultos,
            ignorarIds = idsIgnorados,
            numerosPermitidos = numerosPermitidos + numerosLiberados,
            tokensPermitidos = tokensPermitidos + tokensLiberados,
        )
    if (vazados.isNotEmpty()) {
        return "o texto da fala conta fato oculto que não foi declarado (${vazados.joinToString {
            it.id
        }})"
    }
    return null
}

/** "false", "não" e "null" mantêm a conversa aberta. Qualquer outro texto é o motivo do encerramento. */
internal fun motivoEncerramento(encerrar: String): String? {
    val normalizado = normalizarSemAcentos(encerrar.trim())
    return if (normalizado == "" || normalizado == "false" || normalizado == "nao" || normalizado == "null") {
        null
    } else {
        encerrar.trim()
    }
}

@Serializable private data class RespostaTurno(
    val resposta: String,
    val fatosRevelados: List<String>,
    val humor: String,
    val encerrar: String,
    val confianca: Int? = null,
    val preocupacaoAberta: String? = null,
    val motivoConfianca: String = "",
    val tipoPergunta: String = "",
    val tipoEncerramento: String = "",
)

@Serializable private data class FatoGatilho(
    val id: String,
    val descricao: String,
    val gatilho: String,
)

private val JSON_ESTADO_NIVEL = Json { encodeDefaults = true }

private const val REVELACAO_LEGADA =
    """- Revele somente o fato cujo gatilho corresponda ao assunto da FALA ATUAL do gerente; a correspondência é semântica e vale também quando o gerente chega ao assunto de forma indireta, sem exigir palavras exatas.
            |- Uma pergunta genérica ("tem algum risco?", "conte mais", "está tudo bem?") NÃO revela nenhum fato."""

private const val EXEMPLOS_REVELACAO_LEGADA =
    """
            |- Exemplo fictício (revela): gatilho "destino do lucro"; gerente pergunta onde foi aplicado o lucro -> revele esse fato e declare seu id em fatosRevelados.
            |- Exemplo fictício (não revela): gatilho "canais de venda"; gerente pergunta sobre adiantamentos -> não revele, mesmo que pareça conveniente emendar esse assunto na resposta."""

private const val ENCERRAMENTO_LEGADO =
    "- Preencha encerrar com um motivo curto e claro quando houver acordo/encaminhamento natural concluído, ou diante de pressão indevida, desrespeito, venda casada ou promessa suspeita."

private fun montarPosturaNivel(
    regras: RegrasNivel,
    numeroFala: Int,
): String {
    val postura =
        when (regras.nivel) {
            1 -> "Reaja com receptividade e pouca resistência."
            2 -> "Mostre interesse e levante ressalvas práticas sobre a rotina e os custos."
            3 -> "Compare alternativas e peça explicações claras antes de avançar."
            4 -> "Questione respostas vagas e peça dados objetivos."
            else -> "Seja exigente com o tempo e peça explicações ligadas ao negócio."
        }
    val avisoUltimaFala =
        if (numeroFala >= regras.paciencia) {
            "\n            |- Esta é a última fala disponível nesta conversa. Se não houver acordo agora, encerre sua resposta com uma despedida natural no personagem (ex.: encerrar a reunião por falta de tempo ou para pensar com calma), sem deixar pergunta em aberto."
        } else {
            ""
        }
    return "\n            |- Nível ${regras.nivel}. $postura O nível não muda a voz, a história nem as crenças da persona." +
        "\n            |- Use somente as objeções fornecidas para esta conversa, até ${regras.objecoesAtivas}." +
        "\n            |- Esta é a fala $numeroFala de ${regras.paciencia} do gerente. O app controla o encerramento por cansaço." +
        avisoUltimaFala
}

private fun orientacaoRevelacao(regras: RegrasNivel): String {
    val criterio =
        when (regras.perguntaMinima) {
            TipoPergunta.ABERTA ->
                "Uma pergunta aberta sobre a empresa ou a operação permite revelar um único fato, o mais próximo do assunto, mesmo sem mencionar o gatilho; responder assim não conta como iniciativa própria nem como conversa fiada."
            TipoPergunta.TECNICA_COM_IMPACTO ->
                "Somente uma pergunta técnica e precisa sobre o tema do fato, ligada ao impacto no negócio, permite revelá-lo."
            else -> "Revele somente um fato cujo gatilho corresponda ao assunto da fala atual e cuja pergunta alcance a exigência dada."
        }
    val tipos = TipoPergunta.entries.joinToString("; ") { "${it.name} = ${it.descricao}" }
    return "- Classifique a FALA ATUAL em tipoPergunta: $tipos." +
        "\n            |- O mínimo deste nível é ${regras.perguntaMinima.name}. $criterio"
}

private fun orientacaoEncerramento(regras: RegrasNivel): String {
    val acordo =
        "- Use tipoEncerramento=ACORDO e dê um motivo curto em encerrar apenas quando concluir um acordo ou encaminhamento natural, " +
            "com confiança pelo menos ${regras.confiancaMinimaAcordo}/$CONFIANCA_MAXIMA e sem violar o naoAceita da PERSONA."
    val desistir =
        if (regras.podeDesistir) {
            val limite =
                if (regras.confiancaMaximaDesistencia == CONFIANCA_MINIMA) {
                    "quando a confiança cair para $CONFIANCA_MINIMA/$CONFIANCA_MAXIMA"
                } else {
                    "com confiança baixa"
                }
            "Pode usar tipoEncerramento=DESISTENCIA e dar um motivo curto em encerrar diante de pressão, jargão vazio ou desrespeito ($limite)."
        } else {
            "O cliente permanece na conversa diante de pressão, jargão vazio ou desrespeito."
        }
    return "$acordo $desistir Use tipoEncerramento=\"\" enquanto a conversa continuar aberta."
}

internal fun descricaoNivelEncontro(nivel: Int): String =
    when (nivel.coerceIn(1, 5)) {
        1 -> "Nível 1 (aberto): receptivo, responde com clareza a perguntas simples e traz pouca resistência."
        2 -> "Nível 2 (curioso): interessado mas faz ressalvas práticas sobre rotina e custos."
        3 -> "Nível 3 (cauteloso): compara alternativas e cobra explicações claras antes de avançar."
        4 -> "Nível 4 (exigente): cético, interrompe respostas vagas e exige dados objetivos."
        else -> "Nível 5 (alta resistência): rígido com tempo, pressiona por transparência total e encerra diante de jargão vazio ou pressão."
    }

internal data class ObjecoesEncontroSelecionadas(
    val daSituacao: List<String>,
    val daPersona: List<String>,
)

/**
 * Intercala objeções da situação e do elenco, remove duplicatas por [normalizarAlfanumerico]
 * e respeita o limite combinado de objeções ativas do nível.
 */
internal fun combinarObjecoesEncontro(
    objecoesSituacao: List<String>,
    objecoesPersona: List<String>,
    limite: Int?,
): ObjecoesEncontroSelecionadas {
    val maximo = limite ?: Int.MAX_VALUE
    if (maximo <= 0) return ObjecoesEncontroSelecionadas(emptyList(), emptyList())

    val daSituacao = mutableListOf<String>()
    val daPersona = mutableListOf<String>()
    val vistas = mutableSetOf<String>()
    var indiceSituacao = 0
    var indicePersona = 0

    fun proximaUnica(
        origem: List<String>,
        inicio: Int,
    ): Pair<String?, Int> {
        var i = inicio
        while (i < origem.size) {
            val candidata = origem[i++]
            val norm = normalizarAlfanumerico(candidata)
            if (norm.isNotEmpty() && vistas.add(norm)) {
                return candidata to i
            }
        }
        return null to i
    }

    while (daSituacao.size + daPersona.size < maximo &&
        (indiceSituacao < objecoesSituacao.size || indicePersona < objecoesPersona.size)
    ) {
        if (indiceSituacao < objecoesSituacao.size && daSituacao.size + daPersona.size < maximo) {
            val (proxima, novoIndice) = proximaUnica(objecoesSituacao, indiceSituacao)
            indiceSituacao = novoIndice
            if (proxima != null) daSituacao += proxima
        }
        if (indicePersona < objecoesPersona.size && daSituacao.size + daPersona.size < maximo) {
            val (proxima, novoIndice) = proximaUnica(objecoesPersona, indicePersona)
            indicePersona = novoIndice
            if (proxima != null) daPersona += proxima
        }
    }
    return ObjecoesEncontroSelecionadas(daSituacao = daSituacao, daPersona = daPersona)
}

@Serializable private data class ContextoEncontroPrompt(
    val nome: String,
    val contexto: String,
    val empresa: String,
    val setor: String,
    val porte: String,
    val bancoAtual: String,
    val objecoes: List<String>,
    val nivel: Int = 1,
    val posturaNivel: String = "",
    val varianteAbertura: Int? = null,
)
