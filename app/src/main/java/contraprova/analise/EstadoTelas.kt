package contraprova.analise

fun podeConcluir(decisao: Decisao): Boolean = problemasDecisao(decisao).isEmpty()

fun podeEnviarResposta(
    escolha: Escolha?,
    argumento: String,
    novaDecisao: Decisao,
): Boolean =
    escolha != null &&
        argumento.trim().length >= 30 &&
        (escolha != Escolha.REVISO || problemasDecisao(novaDecisao).isEmpty())

fun rotuloDecisao(decisao: Decisao): String =
    when (decisao.opcao) {
        OpcaoDecisao.APROVAR -> "Aprovar"
        OpcaoDecisao.APROVAR_COM_CONDICOES -> "Aprovar com condições"
        OpcaoDecisao.NEGAR -> "Negar"
        OpcaoDecisao.PEDIR_MAIS_INFORMACOES -> "Pedir mais informações"
        null -> "Decisão não informada"
    }
