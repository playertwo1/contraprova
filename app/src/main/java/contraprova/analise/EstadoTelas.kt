package contraprova.analise

fun podeConcluir(decisao: Decisao): Boolean = decisao.opcao != null &&
    decisao.justificativa.trim().length >= 30 &&
    (decisao.opcao != OpcaoDecisao.APROVAR_COM_CONDICOES || decisao.condicoes.any(String::isNotBlank))
