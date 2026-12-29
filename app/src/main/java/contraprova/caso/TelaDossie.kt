package contraprova.caso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import contraprova.dados.RegistroFalhas
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoTexto
import contraprova.ui.BotaoVoltarPadrao
import contraprova.ui.Cartao
import contraprova.ui.ChipEscolha
import contraprova.ui.PainelErroLocal
import contraprova.ui.Secao
import contraprova.ui.Titulo
import contraprova.ui.numero
import contraprova.ui.pagina
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val motivosRapidos = listOf("Números estranhos", "Pouco realista", "Fácil demais", "Repetido")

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
                RegistroFalhas.registrar("marcar caso como fraco", erro)
                erroMarcarFraco = "Não foi possível marcar o caso como fraco. Tente novamente."
                dialogo = false
            } finally {
                salvando = false
            }
        }
    }

    Column(
        Modifier.pagina(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BotaoVoltarPadrao(onClick = onVoltar)
        Titulo("Dossiê")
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
            Botao(
                onClick = { if (!acoesBloqueadas) acao() },
                enabled = !acoesBloqueadas,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(textoAcaoAnalise) }
        }
        onConversar?.let { acao ->
            BotaoContorno(
                onClick = { if (!acoesBloqueadas) acao() },
                enabled = !acoesBloqueadas,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Conversar com o cliente") }
        }
        if (caso.incomum) Text("Setor incomum", color = MaterialTheme.colorScheme.primary)

        SecoesDossie(caso)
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
            Cartao(recuo = 16.dp) {
                Text(
                    "Caso marcado como fraco: ${it.motivo}",
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
            ?: BotaoContorno(onClick = { dialogo = true }, modifier = Modifier.fillMaxWidth()) { Text("Caso fraco") }
    }

    if (dialogo) {
        AlertDialog(
            onDismissRequest = { if (!salvando) dialogo = false },
            title = { Text("O que estava fraco neste caso?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    motivosRapidos.forEach { motivo ->
                        ChipEscolha(motivo, motivoSelecionado == motivo, {
                            motivoSelecionado = if (motivoSelecionado == motivo) null else motivo
                        })
                    }
                    OutlinedTextField(comentario, { comentario = it }, label = {
                        Text("Comentário (opcional)")
                    }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                BotaoTexto(
                    enabled = !salvando && (motivoSelecionado != null || comentario.isNotBlank()),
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
            dismissButton = { BotaoTexto(onClick = { dialogo = false }, enabled = !salvando) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun SecoesDossie(caso: Caso) {
    Secao("Empresa") {
        Linha("Razão social", caso.empresa.razaoSocial)
        Linha("História", caso.empresa.historia, corrido = true)
        Linha("Ano de fundação", caso.empresa.fundadaEm.toString())
        Linha("Funcionários", "${caso.empresa.funcionarios} pessoas")
    }
    Secao("Pedido") {
        Linha("Linha", caso.pedido.linha)
        Linha("Valor solicitado", formatarReais(caso.pedido.valor))
        Linha("Prazo", "${caso.pedido.prazoMeses} meses")
        Linha("Carência", "${caso.pedido.carenciaMeses} meses")
        Linha("Finalidade", caso.pedido.finalidade, corrido = true)
    }
    Secao("DRE · ${caso.dre.periodo}") {
        val periodo = caso.dre.periodo
        Linha("Receita bruta", formatarReais(caso.dre.receitaBruta), periodo)
        Linha("Deduções", formatarReais(caso.dre.deducoes), periodo)
        Linha("Receita líquida", formatarReais(caso.dre.receitaLiquida), periodo)
        Linha("CMV", formatarReais(caso.dre.cmv), periodo)
        Linha("Despesas operacionais", formatarReais(caso.dre.despesasOperacionais), periodo)
        Linha("EBITDA", formatarReais(caso.dre.ebitda), periodo)
        Linha("Margem EBITDA", formatarPercentual(margemEbitda(caso)), periodo)
        Linha("Depreciação", formatarReais(caso.dre.depreciacao), periodo)
        Linha("Resultado financeiro", formatarReais(caso.dre.resultadoFinanceiro), periodo)
        Linha("Lucro líquido", formatarReais(caso.dre.lucroLiquido), periodo)
    }
    Secao("Balanço · ${caso.balanco.dataBase}") {
        val periodo = caso.balanco.dataBase
        Linha("Ativo circulante", formatarReais(caso.balanco.ativoCirculante), periodo)
        Linha("Ativo não circulante", formatarReais(caso.balanco.ativoNaoCirculante), periodo)
        Linha("Ativo total", formatarReais(caso.balanco.ativoTotal), periodo)
        Linha("Passivo circulante", formatarReais(caso.balanco.passivoCirculante), periodo)
        Linha("Passivo não circulante", formatarReais(caso.balanco.passivoNaoCirculante), periodo)
        Linha("Patrimônio líquido", formatarReais(caso.balanco.patrimonioLiquido), periodo)
        Linha("Passivo total + PL", formatarReais(caso.balanco.passivoTotalMaisPl), periodo)
        Linha("Prazo médio de recebimento", "${caso.balanco.prazoMedioRecebimentoDias} dias")
        Linha("Prazo médio de pagamento", "${caso.balanco.prazoMedioPagamentoDias} dias")
        Linha("Prazo médio de estoque", "${caso.balanco.prazoMedioEstoqueDias} dias")
    }
    Secao("Fluxo e cobertura · ${caso.fluxo.periodo}") {
        val periodo = caso.fluxo.periodo
        Linha("Geração operacional", formatarReais(caso.fluxo.geracaoOperacional), periodo)
        Linha("Serviço da dívida atual", formatarReais(caso.fluxo.servicoDividaAtual), periodo)
        Linha("Serviço da dívida com pedido", formatarReais(caso.fluxo.servicoDividaComPedido), periodo)
        Linha("Cobertura da dívida com pedido", formatarVezes(coberturaDivida(caso)), periodo)
    }
    Secao("Dívidas") {
        if (caso.dividas.isEmpty()) Text("Nenhuma dívida informada")
        caso.dividas.forEach { divida ->
            Linha(
                divida.credor,
                "Saldo ${formatarReais(divida.saldo)} em ${caso.balanco.dataBase} · parcela mensal " +
                    "${formatarReais(divida.parcelaMensal)} · vencimento ${divida.vencimentoFinal}",
                corrido = true,
            )
        }
    }
    Secao("Garantias") {
        if (caso.garantias.isEmpty()) Text("Nenhuma garantia informada")
        caso.garantias.forEach {
            Linha(
                it.tipo,
                "${it.descricao} · avaliação ${formatarReais(it.valorAvaliado)} em ${caso.balanco.dataBase}",
                corrido = true,
            )
        }
    }
    Secao("Documentos faltantes") {
        if (caso.documentosFaltantes.isEmpty()) Text("Nenhum documento pendente")
        caso.documentosFaltantes.forEach { Text("• $it") }
    }
}

@Composable
private fun Secao(
    titulo: String,
    conteudo: @Composable ColumnScope.() -> Unit,
) {
    Cartao(espaco = 10.dp) {
        Secao(titulo)
        conteudo()
    }
}

@Composable
private fun Linha(
    rotulo: String,
    valor: String,
    periodo: String? = null,
    corrido: Boolean = false,
) {
    val apoio =
        MaterialTheme.typography.bodyMedium
            .toSpanStyle()
            .copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    ) {
        Text(
            rotulo,
            modifier = Modifier.weight(1f).alignByBaseline(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            buildAnnotatedString {
                append(valor)
                periodo?.let { withStyle(apoio) { append(" · $it") } }
            },
            modifier = Modifier.weight(1f).alignByBaseline(),
            style = if (!corrido && valor.any(Char::isDigit)) MaterialTheme.typography.numero else MaterialTheme.typography.bodyMedium,
        )
    }
}
