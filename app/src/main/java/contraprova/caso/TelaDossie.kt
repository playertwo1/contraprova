package contraprova.caso

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import contraprova.dados.RegistroFalhas
import contraprova.ui.BlocoTinta
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoTexto
import contraprova.ui.ChipEscolha
import contraprova.ui.Escala
import contraprova.ui.Espacamento
import contraprova.ui.Fio
import contraprova.ui.LinhaIr
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.Molas
import contraprova.ui.PainelErroLocal
import contraprova.ui.ParDeBotoes
import contraprova.ui.Tela
import contraprova.ui.TituloGrande
import contraprova.ui.TopoTela
import contraprova.ui.archivo
import contraprova.ui.circuloALapis
import contraprova.ui.ouDireto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Marcação a lápis de números do dossiê; [MarcacaoCaso] guarda. */
interface MarcacaoNumeros {
    fun marcado(id: String): Boolean

    fun alternar(id: String)
}

data class NumeroDossie(
    val id: String,
    val rotulo: String,
    val valor: String,
    val periodo: String? = null,
) {
    val descricaoMarcar: String
        get() = "Marcar $valor, ${rotulo.lowercase()}"
}

data class DividaNumeros(
    val credor: String,
    val vencimentoFinal: String,
    val saldo: NumeroDossie,
    val parcelaMensal: NumeroDossie,
)

data class GarantiaNumeros(
    val tipo: String,
    val descricao: String,
    val valorAvaliado: NumeroDossie,
)

data class NumerosCaso(
    val pedidoValor: NumeroDossie,
    val pedidoPrazo: NumeroDossie,
    val pedidoCarencia: NumeroDossie,
    val fluxoGeracaoOperacional: NumeroDossie,
    val fluxoServicoAtual: NumeroDossie,
    val fluxoServicoComPedido: NumeroDossie,
    val fluxoCobertura: NumeroDossie,
    val dreReceitaBruta: NumeroDossie,
    val dreDeducoes: NumeroDossie,
    val dreReceitaLiquida: NumeroDossie,
    val dreCmv: NumeroDossie,
    val dreDespesasOperacionais: NumeroDossie,
    val dreEbitda: NumeroDossie,
    val dreMargemEbitda: NumeroDossie,
    val dreDepreciacao: NumeroDossie,
    val dreResultadoFinanceiro: NumeroDossie,
    val dreLucroLiquido: NumeroDossie,
    val balancoAtivoCirculante: NumeroDossie,
    val balancoAtivoNaoCirculante: NumeroDossie,
    val balancoAtivoTotal: NumeroDossie,
    val balancoPassivoCirculante: NumeroDossie,
    val balancoPassivoNaoCirculante: NumeroDossie,
    val balancoPatrimonioLiquido: NumeroDossie,
    val balancoPassivoTotalMaisPl: NumeroDossie,
    val balancoPrazoEstoque: NumeroDossie,
    val balancoPrazoRecebimento: NumeroDossie,
    val balancoPrazoPagamento: NumeroDossie,
    val balancoCicloFinanceiro: NumeroDossie,
    val empresaFundadaEm: NumeroDossie,
    val empresaFuncionarios: NumeroDossie,
    val dividas: List<DividaNumeros>,
    val garantias: List<GarantiaNumeros>,
) {
    fun todos(): List<NumeroDossie> =
        buildList {
            add(pedidoValor)
            add(pedidoPrazo)
            add(pedidoCarencia)
            add(fluxoGeracaoOperacional)
            add(fluxoServicoAtual)
            add(fluxoServicoComPedido)
            add(fluxoCobertura)
            add(dreReceitaBruta)
            add(dreDeducoes)
            add(dreReceitaLiquida)
            add(dreCmv)
            add(dreDespesasOperacionais)
            add(dreEbitda)
            add(dreMargemEbitda)
            add(dreDepreciacao)
            add(dreResultadoFinanceiro)
            add(dreLucroLiquido)
            add(balancoAtivoCirculante)
            add(balancoAtivoNaoCirculante)
            add(balancoAtivoTotal)
            add(balancoPassivoCirculante)
            add(balancoPassivoNaoCirculante)
            add(balancoPatrimonioLiquido)
            add(balancoPassivoTotalMaisPl)
            add(balancoPrazoEstoque)
            add(balancoPrazoRecebimento)
            add(balancoPrazoPagamento)
            add(balancoCicloFinanceiro)
            add(empresaFundadaEm)
            add(empresaFuncionarios)
            dividas.forEach {
                add(it.saldo)
                add(it.parcelaMensal)
            }
            garantias.forEach {
                add(it.valorAvaliado)
            }
        }
}

object CatalogoNumerosDossie {
    fun paraCaso(caso: Caso): NumerosCaso {
        val drePeriodo = caso.dre.periodo
        val balancoData = caso.balanco.dataBase
        val fluxoPeriodo = caso.fluxo.periodo
        val margemTexto = if (caso.dre.receitaLiquida > 0) formatarPercentual(margemEbitda(caso)) else "—"
        val coberturaTexto = if (caso.fluxo.servicoDividaComPedido > 0) formatarVezes(coberturaDivida(caso)) else "—"
        val cicloDias =
            caso.balanco.prazoMedioEstoqueDias +
                caso.balanco.prazoMedioRecebimentoDias -
                caso.balanco.prazoMedioPagamentoDias

        return NumerosCaso(
            pedidoValor = NumeroDossie("pedido.valor", "Valor solicitado", formatarReais(caso.pedido.valor)),
            pedidoPrazo = NumeroDossie("pedido.prazoMeses", "Prazo", "${caso.pedido.prazoMeses} meses"),
            pedidoCarencia = NumeroDossie("pedido.carenciaMeses", "Carência", "${caso.pedido.carenciaMeses} meses"),
            fluxoGeracaoOperacional =
                NumeroDossie("fluxo.geracaoOperacional", "Caixa gerado no ano", formatarReais(caso.fluxo.geracaoOperacional), fluxoPeriodo),
            fluxoServicoAtual =
                NumeroDossie("fluxo.servicoDividaAtual", "Serviço da dívida atual", formatarReais(caso.fluxo.servicoDividaAtual), fluxoPeriodo),
            fluxoServicoComPedido =
                NumeroDossie("fluxo.servicoDividaComPedido", "Parcelas com o pedido", formatarReais(caso.fluxo.servicoDividaComPedido), fluxoPeriodo),
            fluxoCobertura =
                NumeroDossie("fluxo.coberturaDivida", "Cobertura da dívida com pedido", coberturaTexto, fluxoPeriodo),
            dreReceitaBruta = NumeroDossie("dre.receitaBruta", "Receita bruta", formatarReais(caso.dre.receitaBruta), drePeriodo),
            dreDeducoes = NumeroDossie("dre.deducoes", "Deduções", formatarReais(caso.dre.deducoes), drePeriodo),
            dreReceitaLiquida = NumeroDossie("dre.receitaLiquida", "Receita líquida", formatarReais(caso.dre.receitaLiquida), drePeriodo),
            dreCmv = NumeroDossie("dre.cmv", "CMV", formatarReais(caso.dre.cmv), drePeriodo),
            dreDespesasOperacionais =
                NumeroDossie("dre.despesasOperacionais", "Despesas operacionais", formatarReais(caso.dre.despesasOperacionais), drePeriodo),
            dreEbitda = NumeroDossie("dre.ebitda", "EBITDA", formatarReais(caso.dre.ebitda), drePeriodo),
            dreMargemEbitda = NumeroDossie("dre.margemEbitda", "Margem EBITDA", margemTexto, drePeriodo),
            dreDepreciacao = NumeroDossie("dre.depreciacao", "Depreciação", formatarReais(caso.dre.depreciacao), drePeriodo),
            dreResultadoFinanceiro =
                NumeroDossie("dre.resultadoFinanceiro", "Resultado financeiro", formatarReais(caso.dre.resultadoFinanceiro), drePeriodo),
            dreLucroLiquido = NumeroDossie("dre.lucroLiquido", "Lucro líquido", formatarReais(caso.dre.lucroLiquido), drePeriodo),
            balancoAtivoCirculante =
                NumeroDossie("balanco.ativoCirculante", "Ativo circulante", formatarReais(caso.balanco.ativoCirculante), balancoData),
            balancoAtivoNaoCirculante =
                NumeroDossie("balanco.ativoNaoCirculante", "Ativo não circulante", formatarReais(caso.balanco.ativoNaoCirculante), balancoData),
            balancoAtivoTotal =
                NumeroDossie("balanco.ativoTotal", "Ativo total", formatarReais(caso.balanco.ativoTotal), balancoData),
            balancoPassivoCirculante =
                NumeroDossie("balanco.passivoCirculante", "Passivo circulante", formatarReais(caso.balanco.passivoCirculante), balancoData),
            balancoPassivoNaoCirculante =
                NumeroDossie("balanco.passivoNaoCirculante", "Passivo não circulante", formatarReais(caso.balanco.passivoNaoCirculante), balancoData),
            balancoPatrimonioLiquido =
                NumeroDossie("balanco.patrimonioLiquido", "Patrimônio líquido", formatarReais(caso.balanco.patrimonioLiquido), balancoData),
            balancoPassivoTotalMaisPl =
                NumeroDossie("balanco.passivoTotalMaisPl", "Passivo total + PL", formatarReais(caso.balanco.passivoTotalMaisPl), balancoData),
            balancoPrazoEstoque =
                NumeroDossie("balanco.prazoMedioEstoqueDias", "Estoque parado", "${caso.balanco.prazoMedioEstoqueDias} dias", balancoData),
            balancoPrazoRecebimento =
                NumeroDossie("balanco.prazoMedioRecebimentoDias", "Cliente paga em", "${caso.balanco.prazoMedioRecebimentoDias} dias", balancoData),
            balancoPrazoPagamento =
                NumeroDossie("balanco.prazoMedioPagamentoDias", "Fornecedor recebe em", "${caso.balanco.prazoMedioPagamentoDias} dias", balancoData),
            balancoCicloFinanceiro =
                NumeroDossie("balanco.cicloFinanceiroDias", "Ciclo financeiro", "$cicloDias dias", balancoData),
            empresaFundadaEm =
                NumeroDossie("empresa.fundadaEm", "Ano de fundação", caso.empresa.fundadaEm.toString()),
            empresaFuncionarios =
                NumeroDossie("empresa.funcionarios", "Funcionários", "${caso.empresa.funcionarios} pessoas"),
            dividas =
                caso.dividas.mapIndexed { indice, divida ->
                    DividaNumeros(
                        credor = divida.credor,
                        vencimentoFinal = divida.vencimentoFinal,
                        saldo = NumeroDossie("divida.$indice.saldo", "Saldo ${divida.credor}", formatarReais(divida.saldo), balancoData),
                        parcelaMensal =
                            NumeroDossie(
                                "divida.$indice.parcelaMensal",
                                "Parcela mensal ${divida.credor}",
                                formatarReais(divida.parcelaMensal),
                                balancoData,
                            ),
                    )
                },
            garantias =
                caso.garantias.mapIndexed { indice, garantia ->
                    GarantiaNumeros(
                        tipo = garantia.tipo,
                        descricao = garantia.descricao,
                        valorAvaliado =
                            NumeroDossie(
                                "garantia.$indice.valorAvaliado",
                                "Avaliação ${garantia.tipo}",
                                formatarReais(garantia.valorAvaliado),
                                balancoData,
                            ),
                    )
                },
        )
    }

    fun todos(caso: Caso): List<NumeroDossie> = paraCaso(caso).todos()
}

private enum class DemonstrativoDossie {
    RESULTADO,
    BALANCO_PRAZOS,
    DIVIDAS_GARANTIAS,
    DOCUMENTOS,
    EMPRESA,
}

private fun contar(
    quantos: Int,
    um: String,
    varios: String,
) = "$quantos ${if (quantos == 1) um else varios}"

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
    marcacao: MarcacaoNumeros? = null,
) {
    val scope = rememberCoroutineScope()
    var caso by remember(casoInicial.id) { mutableStateOf(casoInicial) }
    var demonstrativoAberto by rememberSaveable { mutableStateOf<DemonstrativoDossie?>(null) }
    var dialogo by rememberSaveable { mutableStateOf(false) }
    var motivoSelecionado by rememberSaveable { mutableStateOf<String?>(null) }
    var comentario by rememberSaveable { mutableStateOf("") }
    var salvando by remember { mutableStateOf(false) }
    var erroMarcarFraco by remember { mutableStateOf<String?>(null) }
    var ultimoMotivoFraco by remember { mutableStateOf<String?>(null) }

    BackHandler {
        when {
            dialogo -> dialogo = false
            demonstrativoAberto != null -> demonstrativoAberto = null
            else -> onVoltar()
        }
    }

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

    val tintas = LocalTintas.current
    val numeros = remember(caso) { CatalogoNumerosDossie.paraCaso(caso) }
    val aberto = demonstrativoAberto

    val tituloTopo: String
    val subtituloTopo: String
    val aoVoltarTopo: () -> Unit
    when (aberto) {
        null -> {
            tituloTopo = caso.empresa.nomeFantasia
            subtituloTopo = "${caso.empresa.setor}, ${caso.empresa.cidadeUf}"
            aoVoltarTopo = onVoltar
        }

        DemonstrativoDossie.RESULTADO -> {
            tituloTopo = "Resultado de 12 meses"
            subtituloTopo = "${caso.dre.periodo} · ${caso.empresa.nomeFantasia}"
            aoVoltarTopo = { demonstrativoAberto = null }
        }

        DemonstrativoDossie.BALANCO_PRAZOS -> {
            tituloTopo = "Balanço e prazos"
            subtituloTopo = "${caso.balanco.dataBase} · ${caso.empresa.nomeFantasia}"
            aoVoltarTopo = { demonstrativoAberto = null }
        }

        DemonstrativoDossie.DIVIDAS_GARANTIAS -> {
            tituloTopo = "Dívidas e garantias"
            subtituloTopo = "${caso.balanco.dataBase} · ${caso.empresa.nomeFantasia}"
            aoVoltarTopo = { demonstrativoAberto = null }
        }

        DemonstrativoDossie.DOCUMENTOS -> {
            tituloTopo = "Documentos que faltam"
            subtituloTopo = caso.empresa.nomeFantasia
            aoVoltarTopo = { demonstrativoAberto = null }
        }

        DemonstrativoDossie.EMPRESA -> {
            tituloTopo = "História da empresa"
            subtituloTopo = "${caso.empresa.setor} · ${caso.empresa.cidadeUf}"
            aoVoltarTopo = { demonstrativoAberto = null }
        }
    }

    // Cada demonstrativo abre no topo; o resumo volta para onde estava.
    val rolagemResumo = rememberScrollState()
    val rolagemAberto = key(aberto) { rememberScrollState() }
    Tela(
        cor = tintas.papel,
        corTopo = tintas.papel,
        corRodape = tintas.papel,
        rolagem = if (aberto == null) rolagemResumo else rolagemAberto,
        topo = {
            TopoTela(
                titulo = tituloTopo,
                subtitulo = subtituloTopo,
                onVoltar = aoVoltarTopo,
            )
        },
        rodape =
            if (onConversar != null || onComecarAnalise != null) {
                {
                    Fio()
                    Spacer(Modifier.height(2.dp))
                    ParDeBotoes {
                        onConversar?.let { acao ->
                            BotaoContorno(
                                onClick = { if (!acoesBloqueadas) acao() },
                                enabled = !acoesBloqueadas,
                                modifier = Modifier.weight(0.8f),
                            ) { Text("Conversar") }
                        }
                        onComecarAnalise?.let { acao ->
                            Botao(
                                onClick = { if (!acoesBloqueadas) acao() },
                                enabled = !acoesBloqueadas,
                                modifier = Modifier.weight(1f),
                            ) { Text(textoAcaoAnalise) }
                        }
                    }
                }
            } else {
                null
            },
    ) {
        if (aberto == null) {
            ResumoDossie(
                caso = caso,
                numeros = numeros,
                marcacao = marcacao,
                erroAcao = erroAcao,
                onDispensarErroAcao = onDispensarErroAcao,
                erroMarcarFraco = erroMarcarFraco,
                ultimoMotivoFraco = ultimoMotivoFraco,
                onTentarMarcarFraco = { enviarMarcacaoFraco(it) },
                onDispensarErroMarcarFraco = { erroMarcarFraco = null },
                onAbrirDialogoFraco = { dialogo = true },
                onAbrirDemonstrativo = { demonstrativoAberto = it },
            )
        } else {
            ConteudoDemonstrativo(
                demonstrativo = aberto,
                caso = caso,
                numeros = numeros,
                marcacao = marcacao,
            )
        }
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
                    OutlinedTextField(
                        comentario,
                        { comentario = it },
                        label = { Text("Comentário (opcional)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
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
            dismissButton = {
                BotaoTexto(onClick = { dialogo = false }, enabled = !salvando) { Text("Cancelar") }
            },
        )
    }
}

@Composable
private fun ResumoDossie(
    caso: Caso,
    numeros: NumerosCaso,
    marcacao: MarcacaoNumeros?,
    erroAcao: String?,
    onDispensarErroAcao: (() -> Unit)?,
    erroMarcarFraco: String?,
    ultimoMotivoFraco: String?,
    onTentarMarcarFraco: (String) -> Unit,
    onDispensarErroMarcarFraco: () -> Unit,
    onAbrirDialogoFraco: () -> Unit,
    onAbrirDemonstrativo: (DemonstrativoDossie) -> Unit,
) {
    val tintas = LocalTintas.current
    val pedidoTitulo =
        if (caso.pedido.carenciaMeses > 0) {
            "${formatarReais(caso.pedido.valor)} em ${caso.pedido.prazoMeses} meses, com carência de ${caso.pedido.carenciaMeses} ${if (caso.pedido.carenciaMeses == 1) "mês" else "meses"}"
        } else {
            "${formatarReais(caso.pedido.valor)} em ${caso.pedido.prazoMeses} meses"
        }

    Column(Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA)) {
        TituloGrande(pedidoTitulo)
        Spacer(Modifier.height(12.dp))
        Text(caso.pedido.finalidade, color = tintas.tinta, style = Escala.corpo)
        if (caso.incomum) {
            Spacer(Modifier.height(6.dp))
            Text("Setor incomum", color = tintas.azulTexto, style = Escala.apoio)
        }
    }

    val ladoCapa = if (LocalDensity.current.fontScale > 1.4f) 116.dp else 164.dp
    Row(
        Modifier.fillMaxWidth().padding(start = 6.dp, end = MARGEM_TELA, top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CapaCaso(caso, lado = ladoCapa, decorativa = true)
        Column(Modifier.weight(1f)) {
            Text(
                "Caixa gerado no ano",
                color = tintas.azulTexto,
                style = Escala.apoio.copy(fontFamily = archivo(640), fontWeight = FontWeight(640)),
            )
            ValorNumero(
                numero = numeros.fluxoGeracaoOperacional,
                marcacao = marcacao,
                alinhamento = Alignment.CenterStart,
                alinhamentoTexto = TextAlign.Start,
                estilo =
                    Escala.titulo2.copy(
                        fontFamily = archivo(700, 90f),
                        fontWeight = FontWeight(700),
                        fontSize = 23.sp,
                        lineHeight = 27.sp,
                        fontFeatureSettings = "tnum",
                    ),
                cor = tintas.tinta,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Parcelas com o pedido",
                color = tintas.vermelhoTexto,
                style = Escala.apoio.copy(fontFamily = archivo(640), fontWeight = FontWeight(640)),
            )
            ValorNumero(
                numero = numeros.fluxoServicoComPedido,
                marcacao = marcacao,
                alinhamento = Alignment.CenterStart,
                alinhamentoTexto = TextAlign.Start,
                estilo =
                    Escala.titulo2.copy(
                        fontFamily = archivo(700, 90f),
                        fontWeight = FontWeight(700),
                        fontSize = 23.sp,
                        lineHeight = 27.sp,
                        fontFeatureSettings = "tnum",
                    ),
                cor = tintas.tinta,
            )
        }
    }

    val coberturaTexto =
        if (caso.fluxo.servicoDividaComPedido > 0) {
            buildAnnotatedString {
                append("O caixa cobre a dívida ")
                withStyle(Escala.corpo.copy(fontFamily = archivo(700), fontWeight = FontWeight(700)).toSpanStyle()) {
                    append(formatarVezes(coberturaDivida(caso)))
                }
                append(". (${caso.fluxo.periodo})")
            }
        } else {
            buildAnnotatedString { append("Sem parcelas no ano. (${caso.fluxo.periodo})") }
        }
    Text(
        coberturaTexto,
        Modifier.padding(horizontal = MARGEM_TELA, vertical = 8.dp),
        color = tintas.tinta,
        style = Escala.corpo,
    )

    erroAcao?.let { mensagem ->
        Box(Modifier.padding(horizontal = MARGEM_TELA, vertical = 8.dp)) {
            PainelErroLocal(
                titulo = "Não foi possível abrir a sessão",
                mensagem = mensagem,
                onDispensar = onDispensarErroAcao,
            )
        }
    }

    Spacer(Modifier.height(10.dp))
    LinhaIr(
        titulo = "Resultado de 12 meses",
        apoio = "${caso.dre.periodo} · Receita, EBITDA e lucro",
        onClick = { onAbrirDemonstrativo(DemonstrativoDossie.RESULTADO) },
    )
    LinhaIr(
        titulo = "Balanço e prazos",
        apoio = caso.balanco.dataBase,
        onClick = { onAbrirDemonstrativo(DemonstrativoDossie.BALANCO_PRAZOS) },
    )
    LinhaIr(
        titulo = "Dívidas e garantias",
        apoio = "${contar(caso.dividas.size, "credor", "credores")}, ${contar(caso.garantias.size, "garantia", "garantias")} · ${caso.fluxo.periodo}",
        onClick = { onAbrirDemonstrativo(DemonstrativoDossie.DIVIDAS_GARANTIAS) },
    )
    val tituloDocs =
        when (val quantos = caso.documentosFaltantes.size) {
            0 -> "Documentos que faltam"
            1 -> "Falta 1 documento"
            else -> "Faltam $quantos documentos"
        }
    val apoioDocs =
        if (caso.documentosFaltantes.isEmpty()) {
            "Nenhum documento pendente"
        } else {
            caso.documentosFaltantes.take(2).joinToString(" e ")
        }
    LinhaIr(
        titulo = tituloDocs,
        apoio = apoioDocs,
        onClick = { onAbrirDemonstrativo(DemonstrativoDossie.DOCUMENTOS) },
    )
    LinhaIr(
        titulo = "História da empresa",
        apoio = "${caso.empresa.razaoSocial} · desde ${caso.empresa.fundadaEm}",
        onClick = { onAbrirDemonstrativo(DemonstrativoDossie.EMPRESA) },
    )
    Fio()

    erroMarcarFraco?.let { mensagem ->
        Box(Modifier.padding(horizontal = MARGEM_TELA, vertical = 12.dp)) {
            PainelErroLocal(
                titulo = "Não foi possível marcar o caso",
                mensagem = mensagem,
                onTentarDeNovo =
                    ultimoMotivoFraco?.let { motivo ->
                        { onTentarMarcarFraco(motivo) }
                    },
                onDispensar = onDispensarErroMarcarFraco,
            )
        }
    }

    caso.fraco?.let {
        BlocoTinta(tintas.vermelhoClaro, Modifier.padding(top = 12.dp)) {
            Text(
                "Caso marcado como fraco: ${it.motivo}",
                color = tintas.vermelhoTexto,
                style = Escala.corpo,
            )
        }
    }
        ?: Box(Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 16.dp)) {
            BotaoContorno(onClick = onAbrirDialogoFraco, modifier = Modifier.fillMaxWidth()) { Text("Caso fraco") }
        }
}

@Composable
private fun ConteudoDemonstrativo(
    demonstrativo: DemonstrativoDossie,
    caso: Caso,
    numeros: NumerosCaso,
    marcacao: MarcacaoNumeros?,
) {
    val tintas = LocalTintas.current
    Column(Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 8.dp)) {
        when (demonstrativo) {
            DemonstrativoDossie.RESULTADO -> {
                val base =
                    caso.dre.receitaLiquida
                        .coerceAtLeast(1L)
                        .toFloat()
                BarraResultado(
                    numero = numeros.dreReceitaLiquida,
                    proporcao = 1f,
                    marcacao = marcacao,
                )
                BarraResultado(
                    numero = numeros.dreEbitda,
                    proporcao = (caso.dre.ebitda / base).coerceIn(0f, 1f),
                    marcacao = marcacao,
                )
                BarraResultado(
                    numero = numeros.dreLucroLiquido,
                    proporcao = (caso.dre.lucroLiquido / base).coerceIn(0f, 1f),
                    marcacao = marcacao,
                )
                LinhaNumeroMarcavel(numeros.dreMargemEbitda, marcacao, fio = false)
                Fio()
                Spacer(Modifier.height(14.dp))
                Text(
                    "Demonstrativo completo · ${caso.dre.periodo}",
                    Modifier.semantics { heading() },
                    color = tintas.tinta,
                    style = Escala.titulo3,
                )
                Spacer(Modifier.height(6.dp))
                LinhaNumeroMarcavel(numeros.dreReceitaBruta, marcacao, fio = false)
                LinhaNumeroMarcavel(numeros.dreDeducoes, marcacao)
                LinhaNumeroMarcavel(numeros.dreCmv, marcacao)
                LinhaNumeroMarcavel(numeros.dreDespesasOperacionais, marcacao)
                LinhaNumeroMarcavel(numeros.dreDepreciacao, marcacao)
                LinhaNumeroMarcavel(numeros.dreResultadoFinanceiro, marcacao)
            }

            DemonstrativoDossie.BALANCO_PRAZOS -> {
                Text(
                    "Quanto tempo o dinheiro fica preso",
                    Modifier.semantics { heading() },
                    color = tintas.tinta,
                    style = Escala.titulo3,
                )
                Spacer(Modifier.height(6.dp))
                LinhaNumeroMarcavel(numeros.balancoPrazoEstoque, marcacao, fio = false)
                LinhaNumeroMarcavel(numeros.balancoPrazoRecebimento, marcacao)
                LinhaNumeroMarcavel(numeros.balancoPrazoPagamento, marcacao)
                LinhaNumeroMarcavel(numeros.balancoCicloFinanceiro, marcacao)
                Spacer(Modifier.height(20.dp))
                Text(
                    "Posição patrimonial · ${caso.balanco.dataBase}",
                    Modifier.semantics { heading() },
                    color = tintas.tinta,
                    style = Escala.titulo3,
                )
                Spacer(Modifier.height(6.dp))
                LinhaNumeroMarcavel(numeros.balancoAtivoCirculante, marcacao, fio = false)
                LinhaNumeroMarcavel(numeros.balancoAtivoNaoCirculante, marcacao)
                LinhaNumeroMarcavel(numeros.balancoAtivoTotal, marcacao)
                LinhaNumeroMarcavel(numeros.balancoPassivoCirculante, marcacao)
                LinhaNumeroMarcavel(numeros.balancoPassivoNaoCirculante, marcacao)
                LinhaNumeroMarcavel(numeros.balancoPatrimonioLiquido, marcacao)
                LinhaNumeroMarcavel(numeros.balancoPassivoTotalMaisPl, marcacao)
            }

            DemonstrativoDossie.DIVIDAS_GARANTIAS -> {
                Text(
                    "Fluxo e cobertura · ${caso.fluxo.periodo}",
                    Modifier.semantics { heading() },
                    color = tintas.tinta,
                    style = Escala.titulo3,
                )
                Spacer(Modifier.height(6.dp))
                LinhaNumeroMarcavel(numeros.fluxoGeracaoOperacional, marcacao, fio = false)
                LinhaNumeroMarcavel(numeros.fluxoServicoAtual, marcacao)
                LinhaNumeroMarcavel(numeros.fluxoServicoComPedido, marcacao)
                LinhaNumeroMarcavel(numeros.fluxoCobertura, marcacao)

                Spacer(Modifier.height(20.dp))
                Text(
                    "Dívidas · ${caso.balanco.dataBase}",
                    Modifier.semantics { heading() },
                    color = tintas.tinta,
                    style = Escala.titulo3,
                )
                Spacer(Modifier.height(6.dp))
                if (numeros.dividas.isEmpty()) {
                    Text("Nenhuma dívida informada", color = tintas.tinta2, style = Escala.apoio)
                } else {
                    numeros.dividas.forEachIndexed { indice, divida ->
                        if (indice > 0) Fio()
                        Text(
                            "${divida.credor} · vencimento ${divida.vencimentoFinal}",
                            Modifier.padding(top = 10.dp),
                            color = tintas.tinta,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        LinhaNumeroMarcavel(divida.saldo, marcacao, fio = false)
                        LinhaNumeroMarcavel(divida.parcelaMensal, marcacao)
                    }
                }

                Spacer(Modifier.height(20.dp))
                Text(
                    "Garantias · ${caso.balanco.dataBase}",
                    Modifier.semantics { heading() },
                    color = tintas.tinta,
                    style = Escala.titulo3,
                )
                Spacer(Modifier.height(6.dp))
                if (numeros.garantias.isEmpty()) {
                    Text("Nenhuma garantia informada", color = tintas.tinta2, style = Escala.apoio)
                } else {
                    numeros.garantias.forEachIndexed { indice, garantia ->
                        if (indice > 0) Fio()
                        Text(
                            "${garantia.tipo} · ${garantia.descricao}",
                            Modifier.padding(top = 10.dp),
                            color = tintas.tinta,
                            style = Escala.corpo,
                        )
                        LinhaNumeroMarcavel(garantia.valorAvaliado, marcacao, fio = false)
                    }
                }
            }

            DemonstrativoDossie.DOCUMENTOS -> {
                Text(
                    "Documentos pendentes",
                    Modifier.semantics { heading() },
                    color = tintas.tinta,
                    style = Escala.titulo3,
                )
                Spacer(Modifier.height(8.dp))
                if (caso.documentosFaltantes.isEmpty()) {
                    Text("Nenhum documento pendente", color = tintas.tinta2, style = Escala.corpo)
                } else {
                    caso.documentosFaltantes.forEachIndexed { indice, doc ->
                        if (indice > 0) Fio()
                        Text(
                            doc,
                            Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            color = tintas.tinta,
                            style = Escala.corpo,
                        )
                    }
                }
            }

            DemonstrativoDossie.EMPRESA -> {
                Text(
                    "Empresa",
                    Modifier.semantics { heading() },
                    color = tintas.tinta,
                    style = Escala.titulo3,
                )
                Spacer(Modifier.height(6.dp))
                LinhaTextoDossie("Razão social", caso.empresa.razaoSocial, fio = false)
                LinhaTextoDossie("História", caso.empresa.historia)
                LinhaNumeroMarcavel(numeros.empresaFundadaEm, marcacao)
                LinhaNumeroMarcavel(numeros.empresaFuncionarios, marcacao)
                Spacer(Modifier.height(20.dp))
                Text(
                    "Pedido",
                    Modifier.semantics { heading() },
                    color = tintas.tinta,
                    style = Escala.titulo3,
                )
                Spacer(Modifier.height(6.dp))
                LinhaTextoDossie("Linha", caso.pedido.linha, fio = false)
                LinhaNumeroMarcavel(numeros.pedidoValor, marcacao)
                LinhaNumeroMarcavel(numeros.pedidoPrazo, marcacao)
                LinhaNumeroMarcavel(numeros.pedidoCarencia, marcacao)
                LinhaTextoDossie("Finalidade", caso.pedido.finalidade)
            }
        }
    }
}

@Composable
private fun BarraResultado(
    numero: NumeroDossie,
    proporcao: Float,
    marcacao: MarcacaoNumeros?,
) {
    val tintas = LocalTintas.current
    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            Arrangement.spacedBy(Espacamento.md),
            Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(numero.rotulo, color = tintas.tinta, style = Escala.corpo)
                numero.periodo?.let { Text(it, color = tintas.tinta2, style = Escala.apoio) }
            }
            ValorNumero(numero = numero, marcacao = marcacao, cor = tintas.tinta)
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(22.dp)) {
            if (proporcao > 0f) {
                Box(Modifier.fillMaxWidth(proporcao).height(22.dp).background(tintas.azul))
            }
        }
    }
}

@Composable
private fun LinhaNumeroMarcavel(
    numero: NumeroDossie,
    marcacao: MarcacaoNumeros?,
    fio: Boolean = true,
) {
    val tintas = LocalTintas.current
    Column(Modifier.fillMaxWidth()) {
        if (fio) Fio()
        val modSemantica = if (marcacao == null) Modifier.semantics(mergeDescendants = true) {} else Modifier
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp).then(modSemantica),
            Arrangement.spacedBy(Espacamento.md),
            Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(numero.rotulo, color = tintas.tinta, style = Escala.corpo)
                numero.periodo?.let { Text(it, color = tintas.tinta2, style = Escala.apoio) }
            }
            ValorNumero(numero = numero, marcacao = marcacao, cor = tintas.tinta)
        }
    }
}

@Composable
private fun LinhaTextoDossie(
    rotulo: String,
    valor: String,
    fio: Boolean = true,
) {
    val tintas = LocalTintas.current
    Column(Modifier.fillMaxWidth()) {
        if (fio) Fio()
        Column(
            Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(rotulo, color = tintas.tinta2, style = Escala.apoio)
            Text(valor, color = tintas.tinta, style = Escala.corpo)
        }
    }
}

@Composable
private fun ValorNumero(
    numero: NumeroDossie,
    marcacao: MarcacaoNumeros?,
    modifier: Modifier = Modifier,
    alinhamento: Alignment = Alignment.CenterEnd,
    alinhamentoTexto: TextAlign = TextAlign.End,
    estilo: TextStyle = Escala.numero,
    cor: Color = LocalTintas.current.tinta,
) {
    val marcado = marcacao?.marcado(numero.id) == true
    val avanco by animateFloatAsState(
        targetValue = if (marcado) 1f else 0f,
        animationSpec = Molas.balao.ouDireto(),
        label = "circuloNumero",
    )
    val modCirculo = if (marcacao != null) Modifier.circuloALapis { avanco } else Modifier
    val modToque =
        if (marcacao != null) {
            Modifier
                .widthIn(min = 48.dp)
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button) { marcacao.alternar(numero.id) }
                .semantics {
                    contentDescription = numero.descricaoMarcar
                    stateDescription = if (marcado) "Marcado" else "Não marcado"
                }
        } else {
            Modifier
        }
    Box(
        modifier
            .then(modToque)
            .padding(vertical = 6.dp),
        contentAlignment = alinhamento,
    ) {
        Text(
            text = numero.valor,
            modifier = modCirculo,
            color = cor,
            style = estilo,
            textAlign = alinhamentoTexto,
        )
    }
}
