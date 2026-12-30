package contraprova.caso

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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import contraprova.ui.BotaoContorno
import contraprova.ui.Escala
import contraprova.ui.Espacamento
import contraprova.ui.Fio
import contraprova.ui.LocalTintas
import contraprova.ui.Raios
import contraprova.ui.Titulo

/** Conteúdo somente leitura do dossiê de um caso, reutilizado nas folhas de contexto da análise e da conversa. */
@Composable
fun ConteudoDossieSomenteLeitura(caso: Caso) {
    val tintas = LocalTintas.current
    val margemTexto = if (caso.dre.receitaLiquida > 0) formatarPercentual(margemEbitda(caso)) else "—"
    val coberturaTexto = if (caso.fluxo.servicoDividaComPedido > 0) formatarVezes(coberturaDivida(caso)) else "—"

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
        LinhaFinanceira("Receita bruta", caso.dre.receitaBruta)
        LinhaFinanceira("Deduções", caso.dre.deducoes)
        LinhaFinanceira("Receita líquida", caso.dre.receitaLiquida)
        LinhaFinanceira("CMV", caso.dre.cmv)
        LinhaFinanceira("Despesas operacionais", caso.dre.despesasOperacionais)
        LinhaFinanceira("EBITDA", caso.dre.ebitda)
        LinhaContexto("Margem EBITDA", margemTexto, destaque = caso.dre.receitaLiquida > 0)
        LinhaFinanceira("Depreciação", caso.dre.depreciacao)
        LinhaFinanceira("Resultado financeiro", caso.dre.resultadoFinanceiro)
        LinhaFinanceira("Lucro líquido", caso.dre.lucroLiquido, divisoria = false)
    }

    SecaoContexto("Balanço · ${caso.balanco.dataBase}") {
        LinhaFinanceira("Ativo circulante", caso.balanco.ativoCirculante)
        LinhaFinanceira("Ativo não circulante", caso.balanco.ativoNaoCirculante)
        LinhaFinanceira("Ativo total", caso.balanco.ativoTotal)
        LinhaFinanceira("Passivo circulante", caso.balanco.passivoCirculante)
        LinhaFinanceira("Passivo não circulante", caso.balanco.passivoNaoCirculante)
        LinhaFinanceira("Patrimônio líquido", caso.balanco.patrimonioLiquido)
        LinhaFinanceira("Passivo total + PL", caso.balanco.passivoTotalMaisPl)
        LinhaContexto("Prazo de recebimento", "${caso.balanco.prazoMedioRecebimentoDias} dias")
        LinhaContexto("Prazo de pagamento", "${caso.balanco.prazoMedioPagamentoDias} dias")
        LinhaContexto("Prazo de estoque", "${caso.balanco.prazoMedioEstoqueDias} dias", divisoria = false)
    }

    SecaoContexto("Fluxo e cobertura · ${caso.fluxo.periodo}") {
        LinhaFinanceira("Geração operacional", caso.fluxo.geracaoOperacional)
        LinhaFinanceira("Serviço da dívida atual", caso.fluxo.servicoDividaAtual)
        LinhaFinanceira("Serviço da dívida com pedido", caso.fluxo.servicoDividaComPedido)
        LinhaContexto(
            "Cobertura da dívida com pedido",
            coberturaTexto,
            divisoria = false,
            destaque = caso.fluxo.servicoDividaComPedido > 0,
        )
    }

    SecaoContexto("Dívidas") {
        if (caso.dividas.isEmpty()) {
            Text("Nenhuma dívida informada", Modifier.padding(vertical = Espacamento.sm), color = tintas.tinta2, style = Escala.apoio)
        } else {
            caso.dividas.forEachIndexed { indice, divida ->
                LinhaContexto(
                    rotulo = divida.credor,
                    valor =
                        "Saldo ${formatarReais(divida.saldo)} · parcela ${formatarReais(divida.parcelaMensal)} · venc. ${divida.vencimentoFinal}",
                    divisoria = indice < caso.dividas.lastIndex,
                )
            }
        }
    }

    SecaoContexto("Garantias") {
        if (caso.garantias.isEmpty()) {
            Text("Nenhuma garantia informada", Modifier.padding(vertical = Espacamento.sm), color = tintas.tinta2, style = Escala.apoio)
        } else {
            caso.garantias.forEachIndexed { indice, garantia ->
                LinhaContexto(
                    rotulo = garantia.tipo,
                    valor = "${garantia.descricao} · avaliação ${formatarReais(garantia.valorAvaliado)}",
                    divisoria = indice < caso.garantias.lastIndex,
                )
            }
        }
    }

    SecaoContexto("Documentos faltantes") {
        if (caso.documentosFaltantes.isEmpty()) {
            Text("Nenhum documento pendente", Modifier.padding(vertical = Espacamento.sm), color = tintas.tinta2, style = Escala.apoio)
        } else {
            Column(
                modifier = Modifier.padding(vertical = Espacamento.sm),
                verticalArrangement = Arrangement.spacedBy(Espacamento.xs),
            ) {
                caso.documentosFaltantes.forEach { documento ->
                    Text("• $documento", color = tintas.tinta, style = Escala.corpo)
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
    val tintas = LocalTintas.current
    val estadoFolha = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    ModalBottomSheet(
        onDismissRequest = onDispensar,
        sheetState = estadoFolha,
        containerColor = tintas.papel,
        shape = RoundedCornerShape(topStart = Raios.folha, topEnd = Raios.folha),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Espacamento.lg, vertical = Espacamento.sm),
            verticalArrangement = Arrangement.spacedBy(Espacamento.lg),
        ) {
            Titulo("Dossiê do caso", estilo = Escala.titulo2)
            ConteudoDossieSomenteLeitura(caso)
            if (onAbrirDossieCompleto != null) {
                BotaoContorno(onAbrirDossieCompleto, Modifier.fillMaxWidth()) { Text("Abrir dossiê completo") }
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
    val tintas = LocalTintas.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Espacamento.xs),
    ) {
        Text(
            text = titulo,
            style = Escala.titulo3,
            color = tintas.tinta,
            modifier = Modifier.semantics { heading() },
        )
        Fio()
        conteudo()
    }
}

@Composable
fun LinhaContexto(
    rotulo: String,
    valor: String,
    divisoria: Boolean = true,
    destaque: Boolean = false,
) {
    val tintas = LocalTintas.current
    val ehNumerico = valor.any(Char::isDigit)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .padding(vertical = Espacamento.sm)
                    .semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(Espacamento.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(rotulo, Modifier.weight(1f), color = tintas.tinta2, style = Escala.apoio)
            Text(
                text = valor,
                style = if (ehNumerico) Escala.numero else Escala.corpo,
                color = if (destaque) tintas.azulTexto else tintas.tinta,
                textAlign = if (ehNumerico) TextAlign.End else TextAlign.Start,
                modifier = Modifier.weight(1f),
            )
        }
        if (divisoria) Fio()
    }
}

@Composable
private fun LinhaFinanceira(
    rotulo: String,
    valor: Long,
    divisoria: Boolean = true,
) = LinhaContexto(rotulo, formatarReais(valor), divisoria = divisoria)
