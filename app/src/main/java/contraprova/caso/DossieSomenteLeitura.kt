package contraprova.caso

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import contraprova.ui.Espacamento
import contraprova.ui.Raios
import contraprova.ui.numero

/** Conteúdo somente leitura do dossiê de um caso, reutilizado nas folhas de contexto da análise e da conversa. */
@Composable
fun ConteudoDossieSomenteLeitura(caso: Caso) {
    val margemTexto =
        if (caso.dre.receitaLiquida >
            0
        ) {
            formatarPercentual(margemEbitda(caso))
        } else {
            "—"
        }
    val coberturaTexto =
        if (caso.fluxo.servicoDividaComPedido >
            0
        ) {
            formatarVezes(coberturaDivida(caso))
        } else {
            "—"
        }

    SecaoContexto("Pedido") {
        LinhaContexto("Linha", caso.pedido.linha)
        LinhaContexto("Valor solicitado", formatarReais(caso.pedido.valor))
        LinhaContexto("Prazo", "${caso.pedido.prazoMeses} meses")
        LinhaContexto("Carência", "${caso.pedido.carenciaMeses} meses")
        LinhaContexto("Finalidade", caso.pedido.finalidade, divisoria = false)
    }

    SecaoContexto("Empresa") {
        LinhaContexto("Nome fantasia", caso.empresa.nomeFantasia)
        LinhaContexto("Razão social", caso.empresa.razaoSocial)
        LinhaContexto("Setor", "${caso.empresa.setor} · ${caso.empresa.cidadeUf}")
        LinhaContexto("Fundação", caso.empresa.fundadaEm.toString())
        LinhaContexto("Funcionários", "${caso.empresa.funcionarios} pessoas")
        LinhaContexto("História", caso.empresa.historia, divisoria = false)
    }

    SecaoContexto("DRE · ${caso.dre.periodo}") {
        LinhaContexto("Receita bruta", formatarReais(caso.dre.receitaBruta))
        LinhaContexto("Deduções", formatarReais(caso.dre.deducoes))
        LinhaContexto("Receita líquida", formatarReais(caso.dre.receitaLiquida))
        LinhaContexto("CMV", formatarReais(caso.dre.cmv))
        LinhaContexto("Despesas operacionais", formatarReais(caso.dre.despesasOperacionais))
        LinhaContexto("EBITDA", formatarReais(caso.dre.ebitda))
        LinhaContexto("Margem EBITDA", margemTexto, destaque = caso.dre.receitaLiquida > 0)
        LinhaContexto("Depreciação", formatarReais(caso.dre.depreciacao))
        LinhaContexto("Resultado financeiro", formatarReais(caso.dre.resultadoFinanceiro))
        LinhaContexto("Lucro líquido", formatarReais(caso.dre.lucroLiquido), divisoria = false)
    }

    SecaoContexto("Balanço · ${caso.balanco.dataBase}") {
        LinhaContexto("Ativo circulante", formatarReais(caso.balanco.ativoCirculante))
        LinhaContexto("Ativo não circulante", formatarReais(caso.balanco.ativoNaoCirculante))
        LinhaContexto("Ativo total", formatarReais(caso.balanco.ativoTotal))
        LinhaContexto("Passivo circulante", formatarReais(caso.balanco.passivoCirculante))
        LinhaContexto("Passivo não circulante", formatarReais(caso.balanco.passivoNaoCirculante))
        LinhaContexto("Patrimônio líquido", formatarReais(caso.balanco.patrimonioLiquido))
        LinhaContexto("Passivo total + PL", formatarReais(caso.balanco.passivoTotalMaisPl))
        LinhaContexto("Prazo de recebimento", "${caso.balanco.prazoMedioRecebimentoDias} dias")
        LinhaContexto("Prazo de pagamento", "${caso.balanco.prazoMedioPagamentoDias} dias")
        LinhaContexto(
            "Prazo de estoque",
            "${caso.balanco.prazoMedioEstoqueDias} dias",
            divisoria = false,
        )
    }

    SecaoContexto("Fluxo e cobertura · ${caso.fluxo.periodo}") {
        LinhaContexto("Geração operacional", formatarReais(caso.fluxo.geracaoOperacional))
        LinhaContexto("Serviço da dívida atual", formatarReais(caso.fluxo.servicoDividaAtual))
        LinhaContexto(
            "Serviço da dívida com pedido",
            formatarReais(caso.fluxo.servicoDividaComPedido),
        )
        LinhaContexto(
            "Cobertura da dívida com pedido",
            coberturaTexto,
            divisoria = false,
            destaque =
                caso.fluxo.servicoDividaComPedido > 0,
        )
    }

    SecaoContexto("Dívidas") {
        if (caso.dividas.isEmpty()) {
            Text(
                text = "Nenhuma dívida informada",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Espacamento.md, vertical = Espacamento.md),
            )
        } else {
            caso.dividas.forEachIndexed { indice, divida ->
                LinhaContexto(
                    rotulo = divida.credor,
                    valor = "Saldo ${formatarReais(
                        divida.saldo,
                    )} · parcela ${formatarReais(
                        divida.parcelaMensal,
                    )} · venc. ${divida.vencimentoFinal}",
                    divisoria = indice < caso.dividas.lastIndex,
                )
            }
        }
    }

    SecaoContexto("Garantias") {
        if (caso.garantias.isEmpty()) {
            Text(
                text = "Nenhuma garantia informada",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Espacamento.md, vertical = Espacamento.md),
            )
        } else {
            caso.garantias.forEachIndexed { indice, garantia ->
                LinhaContexto(
                    rotulo = garantia.tipo,
                    valor = "${garantia.descricao} · avaliação ${formatarReais(
                        garantia.valorAvaliado,
                    )}",
                    divisoria = indice < caso.garantias.lastIndex,
                )
            }
        }
    }

    SecaoContexto("Documentos faltantes") {
        if (caso.documentosFaltantes.isEmpty()) {
            Text(
                text = "Nenhum documento pendente",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Espacamento.md, vertical = Espacamento.md),
            )
        } else {
            Column(
                modifier = Modifier.padding(horizontal = Espacamento.md, vertical = Espacamento.md),
                verticalArrangement = Arrangement.spacedBy(Espacamento.xs),
            ) {
                caso.documentosFaltantes.forEach { documento ->
                    Text("• $documento", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** Folha inferior somente leitura do dossiê usada nas etapas 1 a 4 da análise. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolhaDossieAnalise(
    caso: Caso,
    onDispensar: () -> Unit,
    onAbrirDossieCompleto: (() -> Unit)? = null,
) {
    val estadoFolha = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    ModalBottomSheet(
        onDismissRequest = onDispensar,
        sheetState = estadoFolha,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = Raios.xl, topEnd = Raios.xl),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Espacamento.lg, vertical = Espacamento.sm),
            verticalArrangement = Arrangement.spacedBy(Espacamento.lg),
        ) {
            Text(
                text = "Dossiê do caso",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            ConteudoDossieSomenteLeitura(caso)
            if (onAbrirDossieCompleto != null) {
                OutlinedButton(
                    onClick = onAbrirDossieCompleto,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(Raios.sm),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text("Abrir dossiê completo")
                }
            }
            Spacer(Modifier.height(Espacamento.lg))
        }
    }
}

@Composable
fun SecaoContexto(
    titulo: String,
    conteudo: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Espacamento.sm),
    ) {
        Text(
            text = titulo,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { heading() },
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(Raios.padrao),
            color = MaterialTheme.colorScheme.surface,
            border =
                BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                ),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                conteudo()
            }
        }
    }
}

@Composable
fun LinhaContexto(
    rotulo: String,
    valor: String,
    divisoria: Boolean = true,
    destaque: Boolean = false,
) {
    val ehNumerico = valor.any(Char::isDigit)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .padding(horizontal = Espacamento.md, vertical = Espacamento.sm)
                    .semantics(mergeDescendants = true) { contentDescription = "$rotulo, $valor" },
            horizontalArrangement = Arrangement.spacedBy(Espacamento.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = rotulo,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = valor,
                style = if (ehNumerico) MaterialTheme.typography.numero else MaterialTheme.typography.bodyMedium,
                color = if (destaque) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                textAlign = if (ehNumerico) TextAlign.End else TextAlign.Start,
                modifier = Modifier.weight(1f),
            )
        }
        if (divisoria) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        }
    }
}
