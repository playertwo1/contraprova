package contraprova.analise

fun podeConcluir(decisao: Decisao): Boolean = problemasDecisao(decisao).isEmpty()

fun podeEnviarResposta(
    escolha: Escolha?,
    argumento: String,
    novaDecisao: Decisao,
): Boolean = escolha != null && argumento.trim().length >= 30 && (escolha != Escolha.REVISO || problemasDecisao(novaDecisao).isEmpty())

fun rotuloDecisao(decisao: Decisao): String =
    when (decisao.opcao) {
        OpcaoDecisao.APROVAR -> "Aprovar"
        OpcaoDecisao.APROVAR_COM_CONDICOES -> "Aprovar com condições"
        OpcaoDecisao.NEGAR -> "Negar"
        OpcaoDecisao.PEDIR_MAIS_INFORMACOES -> "Pedir mais informações"
        null -> "Decisão não informada"
    }

fun temRascunhoContraprova(
    sessao: SessaoAnalise,
    escolha: Escolha?,
    argumento: String,
    naoTinhaPensado: Boolean,
    decisaoRevisada: Decisao,
    rascunhoCondicao: String,
): Boolean {
    val escolhaInicial = sessao.resposta?.escolha
    val argumentoInicial = sessao.resposta?.argumento.orEmpty()
    val naoTinhaPensadoInicial = sessao.resposta?.naoTinhaPensado == true
    val decisaoInicial = sessao.resposta?.novaDecisao ?: sessao.decisao
    return escolha != escolhaInicial ||
        argumento != argumentoInicial ||
        naoTinhaPensado != naoTinhaPensadoInicial ||
        decisaoRevisada != decisaoInicial ||
        rascunhoCondicao.isNotBlank()
}

fun statusSalvamentoContraprova(
    salvando: Boolean,
    erroRecuperacao: String?,
    erro: String?,
    temRascunho: Boolean,
): String =
    when {
        salvando -> "Salvando…"
        erroRecuperacao != null -> "Falha ao recuperar"
        erro != null -> "Falha ao salvar"
        temRascunho -> "Rascunho não enviado"
        else -> "Salvo"
    }

fun statusSalvamentoAnalise(
    etapa: Etapa,
    salvando: Boolean,
    erroRecuperacao: String?,
    erro: String?,
    temPerguntaRascunho: Boolean,
    temNotaRascunho: Boolean,
    temCondicaoRascunho: Boolean,
): String =
    when {
        salvando -> "Salvando…"
        erroRecuperacao != null -> "Falha ao recuperar"
        erro != null -> "Falha ao salvar"
        etapa == Etapa.INVESTIGACAO && temPerguntaRascunho -> "Pergunta ainda não enviada"
        etapa == Etapa.HIPOTESES && temNotaRascunho -> "Anotação ainda não salva"
        temCondicaoRascunho -> "Condição ainda não salva"
        else -> "Salvo"
    }

/** Decide se o movimento de virada 3D da contraprova deve tocar agora. */
fun deveTocarViradaContraprova(
    geradaEm: Long?,
    ultimaViradaExibidaEm: Long?,
    emResposta: Boolean,
    animacoesLigadas: Boolean,
    jaRespondida: Boolean = false,
): Boolean =
    animacoesLigadas &&
        !emResposta &&
        !jaRespondida &&
        geradaEm != null &&
        ultimaViradaExibidaEm != geradaEm
