package contraprova.progresso

val CATALOGO_PONTOS: List<PontoChave> =
    listOf(
        PontoChave(
            "concentracao_clientes",
            TipoPonto.RISCO,
            "Concentração da receita em poucos clientes",
        ),
        PontoChave(
            "destino_recurso",
            TipoPonto.PERGUNTA,
            "Destino e geração de retorno do recurso solicitado",
        ),
        PontoChave(
            "endividamento_bancario",
            TipoPonto.RISCO,
            "Endividamento bancário e obrigações fora do balanço",
        ),
        PontoChave(
            "ciclo_caixa",
            TipoPonto.PERGUNTA,
            "Compatibilidade entre ciclo de caixa e prazo do crédito",
        ),
        PontoChave(
            "garantias_liquidez",
            TipoPonto.RISCO,
            "Liquidez, suficiência e execução das garantias",
        ),
        PontoChave("sazonalidade", TipoPonto.RISCO, "Sazonalidade da receita e necessidade de caixa"),
        PontoChave("dependencia_socio", TipoPonto.RISCO, "Dependência da empresa em relação ao sócio"),
        PontoChave(
            "informalidade_receita",
            TipoPonto.RISCO,
            "Receita informal ou sem evidência documental",
        ),
        PontoChave(
            "capacidade_com_pedido",
            TipoPonto.PERGUNTA,
            "Capacidade de pagamento após incluir o pedido",
        ),
        PontoChave("historico_pagamento", TipoPonto.PERGUNTA, "Histórico de pagamento e renegociações"),
        PontoChave(
            "riscos_setor",
            TipoPonto.RISCO,
            "Riscos específicos do setor e mudanças regulatórias",
        ),
        PontoChave(
            "documentos_faltantes",
            TipoPonto.PERGUNTA,
            "Documentos ausentes e impacto da lacuna",
        ),
        PontoChave("partes_relacionadas", TipoPonto.RISCO, "Transações com partes relacionadas"),
        PontoChave(
            "tributos_trabalhistas",
            TipoPonto.RISCO,
            "Passivos tributários ou trabalhistas relevantes",
        ),
    )

/** Rótulos curtos em português para prompts de revisão sem entregar a explicação completa. */
val ROTULOS_PONTOS: Map<String, String> =
    mapOf(
        "concentracao_clientes" to "concentração de clientes",
        "destino_recurso" to "destino do recurso",
        "endividamento_bancario" to "endividamento bancário",
        "ciclo_caixa" to "ciclo de caixa",
        "garantias_liquidez" to "liquidez das garantias",
        "sazonalidade" to "sazonalidade da receita",
        "dependencia_socio" to "dependência de sócio",
        "informalidade_receita" to "informalidade da receita",
        "capacidade_com_pedido" to "capacidade de pagamento com o pedido",
        "historico_pagamento" to "histórico de pagamento",
        "riscos_setor" to "riscos do setor",
        "documentos_faltantes" to "documentos faltantes",
        "partes_relacionadas" to "partes relacionadas",
        "tributos_trabalhistas" to "passivos tributários e trabalhistas",
    )

fun rotuloCurtoPonto(id: String): String? = ROTULOS_PONTOS[id]

fun pontoDoCatalogo(id: String): PontoChave? = CATALOGO_PONTOS.find { it.id == id }
