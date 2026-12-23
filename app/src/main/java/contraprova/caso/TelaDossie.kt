package contraprova.caso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.ui.PainelErroLocal
import contraprova.ui.numero
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val motivosRapidos =
    listOf("Números estranhos", "Pouco realista", "Fácil demais", "Repetido")

@Composable
fun TelaDossie(
    casoInicial: Caso,
    arquivo: ArquivoCasos,
    onVoltar: () -> Unit,
    onComecarAnalise: (() -> Unit)? = null,
    textoAcaoAnalise: String = "Começar análise",
    onConversar: (() -> Unit)? = null,
    acoesBloqueadas: Boolean = false,
    erroAcao: String? = null,
    onDispensarErroAcao: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    var caso by remember(casoInicial.id) { mutableStateOf(casoInicial) }
    var dialogo by rememberSaveable { mutableStateOf(false) }
    var motivoSelecionado by rememberSaveable { mutableStateOf<String?>(null) }
    var comentario by rememberSaveable { mutableStateOf("") }
    var salvando by remember { mutableStateOf(false) }
    var erroMarcarFraco by remember { mutableStateOf<String?>(null) }
    var ultimoMotivoFraco by remember { mutableStateOf<String?>(null) }
    BackHandler { if (dialogo) dialogo = false else onVoltar() }

    fun enviarMarcacaoFraco(motivo: String) {
        if (salvando) return
        ultimoMotivoFraco = motivo
        erroMarcarFraco = null
        scope.launch {
            salvando = true
            try {
                arquivo.marcarFraco(caso.id, motivo)
                caso =
                    arquivo.buscar(caso.id)
                        ?: caso.copy(fraco = MotivoFraco(motivo, System.currentTimeMillis()))
                dialogo = false
            } catch (cancelamento: CancellationException) {
                throw cancelamento
            } catch (erro: Exception) {
                erroMarcarFraco = erro.message?.takeIf(String::isNotBlank)
                    ?: "Não foi possível marcar o caso como fraco. Tente novamente."
                dialogo = false
            } finally {
                salvando = false
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(
                rememberScrollState(),
            ).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TextButton(onClick = onVoltar) { Text("←  Voltar") }
        Text(
            "Dossiê",
            style = MaterialTheme.typography.headlineMedium,
            modifier =
                Modifier.semantics {
                    heading()
                },
        )
        Text(caso.empresa.nomeFantasia, style = MaterialTheme.typography.titleLarge)
        Text(
            "${caso.empresa.setor} · ${caso.empresa.cidadeUf} · fundada em ${caso.empresa.fundadaEm} · ${caso.empresa.funcionarios} funcionários",
        )
        erroAcao?.let { mensagem ->
            PainelErroLocal(
                titulo = "Não foi possível abrir a sessão",
                mensagem = mensagem,
                onDispensar = onDispensarErroAcao,
            )
        }
        onComecarAnalise?.let { acao ->
            Button(
                onClick = { if (!acoesBloqueadas) acao() },
                enabled = !acoesBloqueadas,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(textoAcaoAnalise) }
        }
        onConversar?.let { acao ->
            OutlinedButton(
                onClick = { if (!acoesBloqueadas) acao() },
                enabled = !acoesBloqueadas,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Conversar com o cliente") }
        }
        if (caso.incomum) Text("Setor incomum", color = MaterialTheme.colorScheme.primary)

        Secao("Empresa") {
            Linha("Razão social", caso.empresa.razaoSocial)
            Linha("História", caso.empresa.historia)
            Linha("Ano de fundação", caso.empresa.fundadaEm.toString())
            Linha("Funcionários", "${caso.empresa.funcionarios} pessoas")
        }
        Secao("Pedido") {
            Linha("Linha", caso.pedido.linha)
            Linha("Valor solicitado", formatarReais(caso.pedido.valor))
            Linha("Prazo", "${caso.pedido.prazoMeses} meses")
            Linha("Carência", "${caso.pedido.carenciaMeses} meses")
            Linha("Finalidade", caso.pedido.finalidade)
        }
        Secao("DRE · ${caso.dre.periodo}") {
            Linha("Receita bruta", "${formatarReais(caso.dre.receitaBruta)} · ${caso.dre.periodo}")
            Linha("Deduções", "${formatarReais(caso.dre.deducoes)} · ${caso.dre.periodo}")
            Linha(
                "Receita líquida",
                "${formatarReais(caso.dre.receitaLiquida)} · ${caso.dre.periodo}",
            )
            Linha("CMV", "${formatarReais(caso.dre.cmv)} · ${caso.dre.periodo}")
            Linha(
                "Despesas operacionais",
                "${formatarReais(caso.dre.despesasOperacionais)} · ${caso.dre.periodo}",
            )
            Linha("EBITDA", "${formatarReais(caso.dre.ebitda)} · ${caso.dre.periodo}")
            Linha(
                "Margem EBITDA",
                "${formatarPercentual(margemEbitda(caso))} · ${caso.dre.periodo}",
            )
            Linha("Depreciação", "${formatarReais(caso.dre.depreciacao)} · ${caso.dre.periodo}")
            Linha(
                "Resultado financeiro",
                "${formatarReais(caso.dre.resultadoFinanceiro)} · ${caso.dre.periodo}",
            )
            Linha("Lucro líquido", "${formatarReais(caso.dre.lucroLiquido)} · ${caso.dre.periodo}")
        }
        Secao("Balanço · ${caso.balanco.dataBase}") {
            Linha(
                "Ativo circulante",
                "${formatarReais(caso.balanco.ativoCirculante)} · ${caso.balanco.dataBase}",
            )
            Linha(
                "Ativo não circulante",
                "${formatarReais(caso.balanco.ativoNaoCirculante)} · ${caso.balanco.dataBase}",
            )
            Linha(
                "Ativo total",
                "${formatarReais(caso.balanco.ativoTotal)} · ${caso.balanco.dataBase}",
            )
            Linha(
                "Passivo circulante",
                "${formatarReais(caso.balanco.passivoCirculante)} · ${caso.balanco.dataBase}",
            )
            Linha(
                "Passivo não circulante",
                "${formatarReais(caso.balanco.passivoNaoCirculante)} · ${caso.balanco.dataBase}",
            )
            Linha(
                "Patrimônio líquido",
                "${formatarReais(caso.balanco.patrimonioLiquido)} · ${caso.balanco.dataBase}",
            )
            Linha(
                "Passivo total + PL",
                "${formatarReais(caso.balanco.passivoTotalMaisPl)} · ${caso.balanco.dataBase}",
            )
            Linha("Prazo médio de recebimento", "${caso.balanco.prazoMedioRecebimentoDias} dias")
            Linha("Prazo médio de pagamento", "${caso.balanco.prazoMedioPagamentoDias} dias")
            Linha("Prazo médio de estoque", "${caso.balanco.prazoMedioEstoqueDias} dias")
        }
        Secao("Fluxo e cobertura · ${caso.fluxo.periodo}") {
            Linha(
                "Geração operacional",
                "${formatarReais(caso.fluxo.geracaoOperacional)} · ${caso.fluxo.periodo}",
            )
            Linha(
                "Serviço da dívida atual",
                "${formatarReais(caso.fluxo.servicoDividaAtual)} · ${caso.fluxo.periodo}",
            )
            Linha(
                "Serviço da dívida com pedido",
                "${formatarReais(caso.fluxo.servicoDividaComPedido)} · ${caso.fluxo.periodo}",
            )
            Linha(
                "Cobertura da dívida com pedido",
                "${formatarVezes(coberturaDivida(caso))} · ${caso.fluxo.periodo}",
            )
        }
        Secao("Dívidas") {
            if (caso.dividas.isEmpty()) Text("Nenhuma dívida informada")
            caso.dividas.forEach { divida ->
                Linha(
                    divida.credor,
                    "Saldo ${formatarReais(
                        divida.saldo,
                    )} em ${caso.balanco.dataBase} · parcela mensal ${formatarReais(
                        divida.parcelaMensal,
                    )} · vencimento ${divida.vencimentoFinal}",
                )
            }
        }
        Secao("Garantias") {
            if (caso.garantias.isEmpty()) Text("Nenhuma garantia informada")
            caso.garantias.forEach {
                Linha(
                    it.tipo,
                    "${it.descricao} · avaliação ${formatarReais(
                        it.valorAvaliado,
                    )} em ${caso.balanco.dataBase}",
                )
            }
        }
        Secao("Documentos faltantes") {
            if (caso.documentosFaltantes.isEmpty()) Text("Nenhum documento pendente")
            caso.documentosFaltantes.forEach { Text("• $it") }
        }
        erroMarcarFraco?.let { mensagem ->
            PainelErroLocal(
                titulo = "Não foi possível marcar o caso",
                mensagem = mensagem,
                onTentarDeNovo =
                    ultimoMotivoFraco?.let { motivo ->
                        { enviarMarcacaoFraco(motivo) }
                    },
                onDispensar = { erroMarcarFraco = null },
            )
        }
        caso.fraco?.let {
            Card(Modifier.fillMaxWidth()) {
                Text(
                    "Caso marcado como fraco: ${it.motivo}",
                    Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
            ?: OutlinedButton(onClick = {
                dialogo = true
            }, modifier = Modifier.fillMaxWidth()) { Text("Caso fraco") }
    }

    if (dialogo) {
        AlertDialog(
            onDismissRequest = { if (!salvando) dialogo = false },
            title = { Text("O que estava fraco neste caso?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    motivosRapidos.forEach { motivo ->
                        FilterChip(motivoSelecionado == motivo, {
                            motivoSelecionado =
                                if (motivoSelecionado == motivo) null else motivo
                        }, { Text(motivo) })
                    }
                    OutlinedTextField(comentario, {
                        comentario = it
                    }, label = {
                        Text("Comentário (opcional)")
                    }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(
                    enabled =
                        !salvando && (motivoSelecionado != null || comentario.isNotBlank()),
                    onClick = {
                        val motivo =
                            listOfNotNull(
                                motivoSelecionado,
                                comentario.trim().takeIf(String::isNotBlank),
                            ).joinToString(" — ")
                        enviarMarcacaoFraco(motivo)
                    },
                ) { Text("Confirmar") }
            },
            dismissButton = {
                TextButton(onClick = { dialogo = false }, enabled = !salvando) { Text("Cancelar") }
            },
        )
    }
}

@Composable
private fun Secao(
    titulo: String,
    conteudo: @Composable ColumnScope.() -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                titulo,
                style = MaterialTheme.typography.titleMedium,
                modifier =
                    Modifier.semantics {
                        heading()
                    },
            )
            conteudo()
        }
    }
}

@Composable
private fun Linha(
    rotulo: String,
    valor: String,
) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription =
                "$rotulo, $valor"
        },
    ) {
        Text(
            rotulo,
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            valor,
            modifier = Modifier.weight(1f),
            style =
                if (valor.any(
                        Char::isDigit,
                    )
                ) {
                    MaterialTheme.typography.numero
                } else {
                    MaterialTheme.typography.bodyMedium
                },
        )
    }
}
