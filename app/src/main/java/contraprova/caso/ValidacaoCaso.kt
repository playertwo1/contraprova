package contraprova.caso

/** Resultado de uma regra de consistência que o caso não satisfez. */
data class FalhaValidacao(
    val regra: String,
    val detalhe: String,
)

/**
 * Valida as relações financeiras e estruturais do dossiê. A tolerância monetária é relativa a 1%.
 * Impostos são ignorados nesta versão; o lucro líquido esperado é EBITDA menos depreciação,
 * acrescido do resultado financeiro já com sinal.
 */
fun validarCaso(
    c: Caso,
    anoReferencia: Int = anoAtual(),
): List<FalhaValidacao> =
    buildList {
        fun falha(
            regra: String,
            detalhe: String,
        ) {
            add(FalhaValidacao(regra, detalhe))
        }

        fun confere(
            regra: String,
            nome: String,
            atual: Long,
            esperado: Long,
        ) {
            if (!aproximadamenteIgual(
                    atual,
                    esperado,
                )
            ) {
                falha(regra, "$nome: esperado $esperado, recebido $atual")
            }
        }

        val d = c.dre
        confere("dre", "receitaLiquida", d.receitaLiquida, d.receitaBruta - d.deducoes)
        confere("dre", "ebitda", d.ebitda, d.receitaLiquida - d.cmv - d.despesasOperacionais)
        confere("dre", "lucroLiquido", d.lucroLiquido, d.ebitda - d.depreciacao + d.resultadoFinanceiro)

        if (d.receitaLiquida <= 0) {
            falha("margem_ebitda", "receitaLiquida deve ser maior que zero")
        } else {
            val margem = d.ebitda.toDouble() / d.receitaLiquida
            if (margem < -0.5 ||
                margem > 0.6
            ) {
                falha("margem_ebitda", "Margem EBITDA fora de -50% a +60%: $margem")
            }
        }

        val b = c.balanco
        confere("balanco", "ativoTotal", b.ativoTotal, b.ativoCirculante + b.ativoNaoCirculante)
        confere(
            "balanco",
            "passivoTotalMaisPl",
            b.passivoTotalMaisPl,
            b.passivoCirculante + b.passivoNaoCirculante + b.patrimonioLiquido,
        )
        confere("balanco", "ativoTotal = passivoTotalMaisPl", b.ativoTotal, b.passivoTotalMaisPl)

        val f = c.fluxo
        if (!f.periodo.trim().equals(d.periodo.trim(), ignoreCase = true)) {
            falha(
                "cobertura",
                "Períodos do fluxo e da DRE devem ser iguais: DRE '${d.periodo}', fluxo '${f.periodo}'",
            )
        }
        if (f.geracaoOperacional <= 0) falha("cobertura", "geracaoOperacional deve ser maior que zero")
        if (f.servicoDividaAtual <= 0) falha("cobertura", "servicoDividaAtual deve ser maior que zero")
        if (f.servicoDividaComPedido <=
            0
        ) {
            falha("cobertura", "servicoDividaComPedido deve ser maior que zero")
        }
        if (f.servicoDividaComPedido <
            f.servicoDividaAtual
        ) {
            falha("cobertura", "servicoDividaComPedido deve ser maior ou igual ao serviço atual")
        }
        val servicoAnual = c.dividas.sumOf { it.parcelaMensal } * 12L
        confere("cobertura", "servicoDividaAtual", f.servicoDividaAtual, servicoAnual)

        if (b.prazoMedioRecebimentoDias !in 0..365) falha("prazos", "PMR deve estar entre 0 e 365 dias")
        if (b.prazoMedioPagamentoDias !in 0..365) falha("prazos", "PMP deve estar entre 0 e 365 dias")
        if (b.prazoMedioEstoqueDias !in 0..365) falha("prazos", "PME deve estar entre 0 e 365 dias")
        if (c.pedido.prazoMeses !in 1..120) falha("prazos", "prazoMeses deve estar entre 1 e 120")
        if (c.pedido.carenciaMeses < 0) falha("prazos", "carenciaMeses não pode ser negativa")
        if (c.pedido.carenciaMeses >=
            c.pedido.prazoMeses
        ) {
            falha("prazos", "carenciaMeses deve ser menor que prazoMeses")
        }
        if (c.empresa.fundadaEm >
            anoReferencia
        ) {
            falha("prazos", "fundadaEm não pode ser posterior a $anoReferencia")
        }

        if (c.fatosOcultos.isEmpty()) falha("coerencia", "Deve haver ao menos um fato oculto")
        c.fatosOcultos.forEach {
            if (it.gatilho.isBlank()) {
                falha(
                    "coerencia",
                    "O gatilho do fato '${it.id}' não pode estar vazio",
                )
            }
        }
        if (c.fatosOcultos
                .map { it.id }
                .toSet()
                .size !=
            c.fatosOcultos.size
        ) {
            falha("coerencia", "IDs de fatos ocultos devem ser únicos")
        }
        if (c.pedido.valor <= 0) falha("coerencia", "pedido.valor deve ser maior que zero")
    }

/** Compara valores com tolerância relativa de 1%; somente dois zeros são iguais quando a base é zero. */
private fun aproximadamenteIgual(
    atual: Long,
    esperado: Long,
): Boolean {
    val base = maxOf(kotlin.math.abs(atual.toDouble()), kotlin.math.abs(esperado.toDouble()))
    return if (base ==
        0.0
    ) {
        atual == esperado
    } else {
        kotlin.math.abs(atual.toDouble() - esperado.toDouble()) / base <=
            0.01
    }
}

private fun anoAtual(): Int =
    java.util.Calendar
        .getInstance()
        .get(java.util.Calendar.YEAR)

fun coberturaDivida(c: Caso): Double = c.fluxo.geracaoOperacional.toDouble() / c.fluxo.servicoDividaComPedido

fun margemEbitda(c: Caso): Double = c.dre.ebitda.toDouble() / c.dre.receitaLiquida
