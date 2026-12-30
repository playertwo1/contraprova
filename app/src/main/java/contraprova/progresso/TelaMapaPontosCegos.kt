package contraprova.progresso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import contraprova.analise.SessaoAnalise
import contraprova.caso.Caso
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.ui.Botao
import contraprova.ui.Escala
import contraprova.ui.EstadoCarregamento
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.PainelErroIa
import contraprova.ui.Tela
import contraprova.ui.TopoTela
import contraprova.ui.archivo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable fun TelaMapaPontosCegos(
    sessaoId: String,
    caso: Caso,
    sessao: SessaoAnalise,
    progresso: ServicoProgresso,
    voltar: () -> Unit,
    textoDoPonto: (String) -> String = { it },
    tipoDoPonto: (String) -> TipoPonto? = { null },
    onSecundaria: (() -> Unit)? = null,
) {
    val tintas = LocalTintas.current
    val scope = rememberCoroutineScope()
    var mapa by remember(sessaoId) { mutableStateOf<MapaPontosCegos?>(null) }
    var expandido by rememberSaveable(sessaoId) { mutableStateOf(false) }
    var erro by remember { mutableStateOf<ErroIa?>(null) }
    var carregando by remember { mutableStateOf(true) }
    var job by remember { mutableStateOf<Job?>(null) }
    var carga by remember { mutableStateOf(0) }

    fun carregar() {
        val token = carga + 1
        carga = token
        job?.cancel()
        job =
            scope.launch {
                carregando = true
                erro = null
                try {
                    val resultado =
                        progresso.mapaDaSessao(sessaoId, sessao.atualizadaEm)
                            ?: progresso.aposAnalise(caso, sessao)
                    if (carga == token) mapa = resultado
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ErroIa) {
                    if (carga == token) {
                        erro = e
                    }
                } catch (_: Exception) {
                    if (carga == token) {
                        erro = ErroIa("Não foi possível carregar o mapa.", TipoErroIa.OUTRO)
                    }
                } finally {
                    if (carga == token) carregando = false
                }
            }
    }
    LaunchedEffect(sessaoId) { carregar() }
    BackHandler(onBack = voltar)

    val corFundo = if (mapa != null) tintas.vermelho else tintas.papel
    val corTexto = if (mapa != null) tintas.sobreVermelho else tintas.tinta

    Tela(
        cor = corFundo,
        corTopo = corFundo,
        corRodape = corFundo,
        arranjo = Arrangement.SpaceBetween,
        topo = {
            TopoTela(
                titulo = "Pontos cegos deste caso",
                onVoltar = voltar,
            )
        },
        rodape =
            if (mapa != null) {
                {
                    Botao(
                        onClick = voltar,
                        modifier = Modifier.fillMaxWidth(),
                        cor = tintas.sobreVermelho,
                    ) { Text("Voltar") }
                }
            } else {
                null
            },
    ) {
        if (carregando) {
            EstadoCarregamento(
                "Carregando pontos cegos…",
                Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 32.dp),
            )
        }
        erro?.let {
            Box(Modifier.padding(horizontal = MARGEM_TELA, vertical = 12.dp)) {
                PainelErroIa(it, onTentarDeNovo = ::carregar, onSecundaria = onSecundaria)
            }
        }
        mapa?.let { m ->
            val espessura = with(LocalDensity.current) { 1.8.dp.toPx() }
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MARGEM_TELA, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                if (m.esquecidos.isEmpty()) {
                    Text(
                        "Nenhum ponto esquecido neste caso.",
                        color = corTexto,
                        style = Escala.titulo2,
                    )
                } else {
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        m.esquecidos.forEach { pontoId ->
                            val tipo = tipoDoPonto(pontoId)
                            val rotuloTipo =
                                when (tipo) {
                                    TipoPonto.PERGUNTA -> "Pergunta não feita: "
                                    TipoPonto.RISCO -> "Risco não citado: "
                                    null -> ""
                                }
                            val textoPonto = textoDoPonto(pontoId)
                            Text(
                                text = textoPonto,
                                color = corTexto,
                                maxLines = 4,
                                autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = 42.sp),
                                style =
                                    Escala.titulo1.copy(
                                        fontFamily = archivo(800, 84f),
                                        fontWeight = FontWeight(800),
                                        fontSize = 42.sp,
                                        lineHeight = 42.sp,
                                        letterSpacing = (-0.01).em,
                                        drawStyle = Stroke(width = espessura, join = StrokeJoin.Round),
                                    ),
                                modifier =
                                    Modifier.semantics {
                                        if (rotuloTipo.isNotEmpty()) {
                                            contentDescription = "$rotuloTipo$textoPonto"
                                        }
                                    },
                            )
                        }
                    }
                    Text(
                        "Você não perguntou nem citou estes pontos. Eles entraram na fila de revisão.",
                        color = corTexto,
                        style = Escala.corpo.copy(fontSize = 18.sp, lineHeight = 25.sp),
                    )
                }
                if (m.riscosDoCaso.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Riscos deste caso",
                            Modifier.semantics { heading() },
                            color = corTexto,
                            style = Escala.titulo3,
                        )
                        m.riscosDoCaso.forEach { risco ->
                            Text("• $risco", color = corTexto, style = Escala.corpo)
                        }
                    }
                }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MARGEM_TELA, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HorizontalDivider(color = corTexto, thickness = 2.dp)
                val resumoCobertos =
                    if (m.cobertos.isEmpty()) {
                        "Nenhum ponto coberto registrado."
                    } else {
                        m.cobertos.joinToString(", ") { textoDoPonto(it) }
                    }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { expandido = !expandido }
                        .heightIn(min = 48.dp)
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Você cobriu ${m.cobertos.size}",
                            color = corTexto,
                            style = Escala.corpo.copy(fontFamily = archivo(680), fontWeight = FontWeight(680)),
                        )
                        Text(
                            if (expandido) "Ocultar pontos cobertos" else "Ver pontos cobertos",
                            color = corTexto,
                            style = Escala.apoio.copy(textDecoration = TextDecoration.Underline),
                        )
                    }
                    if (!expandido) {
                        Text(
                            resumoCobertos,
                            color = corTexto,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = Escala.corpo,
                        )
                    } else if (m.cobertos.isEmpty()) {
                        Text("Nenhum ponto coberto registrado.", color = corTexto, style = Escala.corpo)
                    } else {
                        m.cobertos.forEach { Text("• ${textoDoPonto(it)}", color = corTexto, style = Escala.corpo) }
                    }
                }
            }
        }
    }
}
