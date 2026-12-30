package contraprova.caso

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import contraprova.ui.Capa

/** A capa desenhada com os números de [caso]. Ao lado do nome do caso, use [decorativa] para não repetir a leitura. */
@Composable
fun CapaCaso(
    caso: Caso,
    lado: Dp,
    modifier: Modifier = Modifier,
    decorativa: Boolean = false,
    disco: () -> Float = { 1f },
) = Capa(
    gerado = caso.fluxo.geracaoOperacional,
    parcelas = caso.fluxo.servicoDividaComPedido,
    lado = lado,
    descricao = if (decorativa) null else descricaoCapa(caso),
    modifier = modifier,
    disco = disco,
)

internal fun descricaoCapa(caso: Caso): String =
    if (caso.fluxo.servicoDividaComPedido > 0) {
        "O caixa do ano cobre as parcelas ${formatarVezes(coberturaDivida(caso))}"
    } else {
        "Sem parcelas no ano"
    }
