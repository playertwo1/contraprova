package contraprova.caso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import contraprova.ui.Escala
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.PainelErroLocal
import contraprova.ui.Raios
import contraprova.ui.Tela
import contraprova.ui.TopoTela
import contraprova.ui.archivo
import contraprova.ui.executarEstadoTela

/**
 * Grade dos casos de referência embutidos. Mostra capa, nome, cobertura e nível: situação, tema e
 * respostas da referência ficam fora da tela para não antecipar a análise.
 */
@Composable
fun TelaCasosReferencia(
    onVoltar: () -> Unit,
    carregar: (suspend () -> List<Caso>)? = null,
    onAbrir: (Caso) -> Unit,
) {
    val contexto = LocalContext.current
    val carregador = carregar ?: remember(contexto) { suspend { carregarDossiesReferenciaAssets(contexto.assets) } }
    var estado by remember(carregador) { mutableStateOf<EstadoTela<List<Caso>>>(EstadoTela.Carregando) }
    var recarga by remember { mutableIntStateOf(0) }
    LaunchedEffect(carregador, recarga) {
        estado = EstadoTela.Carregando
        estado = executarEstadoTela("Não foi possível carregar os casos de referência.") { carregador() }
    }
    BackHandler(onBack = onVoltar)

    val tintas = LocalTintas.current
    val titulo =
        when (val atual = estado) {
            is EstadoTela.Sucesso -> "${atual.dados.size} casos prontos"
            else -> "Casos prontos"
        }

    Tela(
        cor = tintas.bandeja,
        corTopo = tintas.bandeja,
        rolagem = null,
        topo = {
            TopoTela(
                titulo = titulo,
                subtitulo = "Funcionam sem internet",
                onVoltar = onVoltar,
            )
        },
    ) {
        when (val atual = estado) {
            EstadoTela.Carregando -> {
                EstadoCarregamento(
                    mensagem = "Carregando casos de referência…",
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            is EstadoTela.Sucesso -> {
                val baseBarra = WindowInsets.navigationBars.only(WindowInsetsSides.Bottom).asPaddingValues()
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val colunas = if (maxWidth >= 360.dp) 3 else 2
                    val ladoCapa = ((maxWidth - 20.dp - 8.dp * (colunas - 1)) / colunas - 16.dp).coerceIn(72.dp, 112.dp)
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(colunas),
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding =
                            PaddingValues(
                                start = 10.dp,
                                end = 10.dp,
                                top = 6.dp,
                                bottom = 16.dp + baseBarra.calculateBottomPadding(),
                            ),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(atual.dados, key = { it.id }) { caso ->
                            val cobertura =
                                if (caso.fluxo.servicoDividaComPedido > 0) {
                                    formatarVezes(coberturaDivida(caso))
                                } else {
                                    "—"
                                }
                            Surface(
                                onClick = { onAbrir(caso) },
                                shape = RoundedCornerShape(Raios.papel),
                                color = tintas.papel,
                                contentColor = tintas.tinta,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 10.dp),
                                ) {
                                    CapaCaso(
                                        caso = caso,
                                        lado = ladoCapa,
                                        decorativa = true,
                                        modifier = Modifier.align(Alignment.CenterHorizontally),
                                    )
                                    Text(
                                        caso.empresa.nomeFantasia,
                                        color = tintas.tinta,
                                        style =
                                            Escala.apoio.copy(
                                                fontFamily = archivo(620, 90f),
                                                fontWeight = FontWeight(620),
                                                lineHeight = 17.sp,
                                            ),
                                        maxLines = 3,
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        cobertura,
                                        color = tintas.tinta2,
                                        style = Escala.numero.copy(fontSize = 13.5.sp),
                                    )
                                    Text(
                                        caso.nivel.rotulo(),
                                        color = tintas.tinta2,
                                        style = Escala.apoio.copy(fontSize = 12.sp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            is EstadoTela.Erro -> {
                Box(Modifier.padding(horizontal = MARGEM_TELA, vertical = 12.dp)) {
                    PainelErroLocal(
                        titulo = atual.titulo,
                        mensagem = "Não foi possível carregar os casos de referência.",
                        onTentarDeNovo = { recarga++ },
                    )
                }
            }
        }
    }
}
