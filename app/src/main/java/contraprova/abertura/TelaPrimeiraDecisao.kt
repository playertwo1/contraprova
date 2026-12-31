package contraprova.abertura

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import contraprova.caso.CapaCaso
import contraprova.caso.CasoReferencia
import contraprova.caso.PASTA_CASOS_REFERENCIA
import contraprova.caso.PosturaDecisao
import contraprova.caso.ReferenciaCaso
import contraprova.caso.carregarDossiesReferenciaAssets
import contraprova.caso.formatarReais
import contraprova.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlin.math.hypot

private const val CASO_PRIMEIRA_DECISAO = "ref-09"

@Composable
internal fun TelaPrimeiraDecisao(
    onConta: () -> Unit,
    onOffline: () -> Unit,
) {
    val assets = LocalContext.current.assets
    var estado by remember { mutableStateOf<EstadoTela<CasoReferencia>>(EstadoTela.Carregando) }
    var tentativa by remember { mutableStateOf(0) }
    var aprovou by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var disco by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(tentativa) {
        estado =
            executarEstadoTela("Não foi possível abrir o primeiro caso.") {
                val caso = carregarDossiesReferenciaAssets(assets).first { it.id == CASO_PRIMEIRA_DECISAO }
                val referencia =
                    withContext(Dispatchers.IO) {
                        assets
                            .open("$PASTA_CASOS_REFERENCIA/$CASO_PRIMEIRA_DECISAO.referencia.json")
                            .bufferedReader()
                            .use { Json.decodeFromString(ReferenciaCaso.serializer(), it.readText()) }
                    }
                CasoReferencia(caso, referencia)
            }
    }
    val atual = estado
    if (atual !is EstadoTela.Sucesso) {
        Tela(topo = { Row(Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA), Arrangement.End) { BotaoTexto(onConta) { Text("Pular") } } }) {
            when (atual) {
                EstadoTela.Carregando -> EstadoCarregamento("Abrindo o primeiro caso…", Modifier.fillMaxWidth())
                is EstadoTela.Erro -> PainelErroLocal(atual.mensagem, Modifier.padding(horizontal = MARGEM_TELA, vertical = 8.dp), titulo = atual.titulo, onTentarDeNovo = { tentativa++ })
                else -> Unit
            }
        }
        return
    }

    val (caso, referencia) = atual.dados
    val escolha = aprovou
    if (escolha == null) {
        val pedido = caso.pedido.valor
        val valor = if (pedido % 1000L == 0L) "${formatarReais(pedido / 1000L)} mil" else formatarReais(pedido)
        Tela(
            arranjo = Arrangement.SpaceEvenly,
            topo = { Row(Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA), Arrangement.End) { BotaoTexto(onConta) { Text("Pular") } } },
            rodape = {
                ParDeBotoes {
                    Botao({ aprovou = true }, Modifier.weight(1f)) { Text("Eu aprovo") }
                    BotaoContorno({ aprovou = false }, Modifier.weight(1f)) { Text("Eu nego") }
                }
            },
        ) {
            CapaCaso(caso, 232.dp, Modifier.padding(start = MARGEM_TELA).onGloballyPositioned { disco = it.boundsInWindow() }, decorativa = true)
            Column(Modifier.padding(horizontal = MARGEM_TELA, vertical = 12.dp), Arrangement.spacedBy(16.dp)) {
                TituloGrande("${caso.empresa.nomeFantasia} pede $valor para acertar contas com fornecedores.")
                Text("${caso.empresa.setor.replaceFirstChar { it.uppercase() }} em ${caso.empresa.cidadeUf}, ${caso.empresa.funcionarios} funcionários. No desenho, o quadrado é o caixa que a empresa gera no ano. O disco é o que ela pagaria de parcelas.")
            }
        }
    } else {
        val alternativa = referencia.decisoesAlternativas.first { it.postura == PosturaDecisao.APROVAR_COM_CONDICOES }
        val titulo = if (escolha) "E as contas vencidas que não aparecem no balanço?" else "E se pagarmos um valor menor direto aos fornecedores?"
        val explicacao = if (escolha) listOf("f1", "f2").joinToString(" ") { id -> caso.fatosOcultos.first { it.id == id }.descricao } else alternativa.decisao
        // A resposta só anima ao toque. Uma rotação já entra com o texto visível.
        val animar = LocalAnimacoes.current && disco != null
        val avanco = remember { Animatable(if (animar) 0f else 1f) }
        val mola = Molas.discoResposta.ouDireto<Float>()
        val raio =
            remember(caso) {
                0.64f * raioDaCapa(caso.fluxo.geracaoOperacional, caso.fluxo.servicoDividaComPedido)
            }
        var origem by remember { mutableStateOf(Offset.Zero) }
        val tintas = LocalTintas.current
        LaunchedEffect(animar) { avanco.animateTo(1f, mola) }
        Tela(
            modifier =
                Modifier.onGloballyPositioned { origem = it.positionInWindow() }.drawWithContent {
                    val capa = disco
                    val p = avanco.value.coerceIn(0f, 1f)
                    if (capa == null || p >= 1f) {
                        drawContent()
                    } else {
                        val centro = capa.center - origem
                        val inicio = capa.width * raio.coerceAtMost(0.5f)
                        val fim = hypot(maxOf(centro.x, size.width - centro.x), maxOf(centro.y, size.height - centro.y))
                        val abertura = Path().apply { addOval(Rect(centro, inicio + (fim - inicio) * p)) }
                        drawRect(tintas.papel)
                        clipPath(abertura) { this@drawWithContent.drawContent() }
                    }
                },
            cor = tintas.vermelho,
            corTopo = tintas.azul,
            arranjo = Arrangement.Center,
            topo = {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 16.dp),
                    Arrangement.SpaceBetween,
                    Alignment.CenterVertically,
                ) {
                    Text("Você")
                    Text(if (escolha) "Aprovo" else "Nego", style = Escala.titulo2)
                }
            },
            rodape = {
                Botao(onConta, Modifier.fillMaxWidth(), cor = tintas.sobreVermelho) { Text("Conectar uma conta de IA") }
                BotaoTexto(onOffline, Modifier.fillMaxWidth(), cor = tintas.sobreVermelho) { Text("Treinar sem conta") }
            },
        ) {
            Column(Modifier.padding(horizontal = MARGEM_TELA, vertical = 16.dp), Arrangement.spacedBy(20.dp)) {
                TituloGrande(titulo)
                Text(explicacao, style = Escala.corpo.copy(fontSize = 18.sp, lineHeight = 25.sp))
                Text("O treino é este: você decide primeiro e depois escuta o outro lado.", style = Escala.botao)
            }
        }
    }
}
