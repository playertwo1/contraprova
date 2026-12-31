package contraprova.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/** Margem lateral das telas; blocos de tinta e linhas vão de borda a borda e aplicam a mesma margem por dentro. */
val MARGEM_TELA = 22.dp

/** Abaixo desta altura (celular deitado) o rodapé rola junto, para sobrar espaço para o conteúdo. */
private const val ALTURA_RODAPE_FIXO_DP = 480

/** A cor de texto que se lê sobre cada tinta. */
@Composable
fun corSobre(cor: Color): Color {
    val tintas = LocalTintas.current
    return when (cor) {
        tintas.azul -> tintas.sobreAzul
        tintas.vermelho -> tintas.sobreVermelho
        tintas.fato -> tintas.sobreFato
        else -> tintas.tinta
    }
}

/** Relógio e bateria legíveis sobre [cor]; ao sair, voltam ao padrão do tema. */
@Composable
fun IconesDoSistemaSobre(cor: Color) {
    val view = LocalView.current
    val iconesEscuros = corSobre(cor).luminance() < 0.5f
    val padrao = LocalTintas.current.papel.luminance() > 0.5f
    DisposableEffect(view, iconesEscuros, padrao) {
        val janela = (view.context as? ComponentActivity)?.window
        val barras = janela?.let { WindowCompat.getInsetsController(it, view) }
        barras?.isAppearanceLightStatusBars = iconesEscuros
        onDispose { barras?.isAppearanceLightStatusBars = padrao }
    }
}

/**
 * Esqueleto das telas: [topo] fixo, conteúdo que rola e [rodape] com as ações, pintados até as bordas do aparelho.
 * O conteúdo não tem margem lateral: use [MARGEM_TELA] no texto e deixe [BlocoTinta] e [LinhaIr] irem de borda a borda.
 * Com [rolagem] nula quem rola é o conteúdo (por exemplo, uma LazyColumn com weight).
 */
@Composable
fun Tela(
    modifier: Modifier = Modifier,
    cor: Color = LocalTintas.current.papel,
    corTopo: Color = cor,
    corRodape: Color = cor,
    arranjo: Arrangement.Vertical = Arrangement.Top,
    rolagem: ScrollState? = rememberScrollState(),
    topo: (@Composable () -> Unit)? = null,
    rodape: (@Composable ColumnScope.() -> Unit)? = null,
    conteudo: @Composable ColumnScope.() -> Unit,
) {
    val rodapeFixo = rodape != null && (rolagem == null || LocalConfiguration.current.screenHeightDp >= ALTURA_RODAPE_FIXO_DP)
    IconesDoSistemaSobre(corTopo)
    Column(
        modifier
            .fillMaxSize()
            .background(cor)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        SobreTinta(corTopo) {
            Box(Modifier.fillMaxWidth().background(corTopo).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))) { topo?.invoke() }
        }
        SobreTinta(cor) {
            val area = if (rodapeFixo) Modifier.weight(1f) else Modifier.weight(1f).imePadding()
            if (rolagem == null) {
                Column(area.fillMaxWidth(), arranjo, content = conteudo)
            } else {
                BoxWithConstraints(area) {
                    val base = if (rodapeFixo) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rolagem)
                            .heightIn(min = maxHeight)
                            .then(base),
                        arranjo,
                    ) {
                        conteudo()
                        if (rodape != null && !rodapeFixo) AcoesRodape(corRodape, Modifier, rodape)
                    }
                }
            }
        }
        if (rodapeFixo && rodape != null) {
            AcoesRodape(corRodape, Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)), rodape)
        }
    }
}

@Composable
private fun AcoesRodape(
    cor: Color,
    recuoSistema: Modifier,
    conteudo: @Composable ColumnScope.() -> Unit,
) = SobreTinta(cor) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(cor)
            .then(recuoSistema)
            .padding(start = MARGEM_TELA, end = MARGEM_TELA, top = 12.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(Espacamento.xs),
        content = conteudo,
    )
}

@Composable
private fun SobreTinta(
    cor: Color,
    conteudo: @Composable () -> Unit,
) = CompositionLocalProvider(LocalContentColor provides corSobre(cor), content = conteudo)

/** Dois botões de mesma altura lado a lado; cada um recebe `Modifier.weight(1f)`. */
@Composable
fun ParDeBotoes(
    modifier: Modifier = Modifier,
    conteudo: @Composable RowScope.() -> Unit,
) = Row(modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically, conteudo)

/** Volta, título curto e ações. Herda a cor do bloco onde está. */
@Composable
fun TopoTela(
    titulo: String?,
    onVoltar: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitulo: String? = null,
    iconeVoltar: ImageVector = IconesContraprova.Voltar,
    descricaoVoltar: String = "Voltar",
    acoes: @Composable RowScope.() -> Unit = {},
) = Row(
    modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = if (onVoltar == null) MARGEM_TELA else 8.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
    Arrangement.spacedBy(Espacamento.xs),
    Alignment.CenterVertically,
) {
    onVoltar?.let { BotaoIcone(iconeVoltar, descricaoVoltar, it) }
    Column(Modifier.weight(1f)) {
        titulo?.let { Titulo(it, estilo = MaterialTheme.typography.titleMedium) }
        subtitulo?.let { Text(it, color = LocalContentColor.current.copy(alpha = 0.78f), style = Escala.apoio) }
    }
    acoes()
}

/** Ícone que se toca, com 48 dp de alvo e nome para o leitor de tela. */
@Composable
fun BotaoIcone(
    icone: ImageVector,
    descricao: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) = IconButton(onClick, modifier.size(48.dp), enabled) { Icon(icone, descricao) }

/** Bloco de tinta de borda a borda: azul é você, vermelho é o outro lado, fato é o que ninguém discute. */
@Composable
fun BlocoTinta(
    cor: Color,
    modifier: Modifier = Modifier,
    recuo: PaddingValues = PaddingValues(horizontal = MARGEM_TELA, vertical = 18.dp),
    arranjo: Arrangement.Vertical = Arrangement.spacedBy(Espacamento.sm),
    conteudo: @Composable ColumnScope.() -> Unit,
) = SobreTinta(cor) {
    Column(modifier.fillMaxWidth().background(cor).padding(recuo), arranjo, content = conteudo)
}

/** Título grande de tela, anunciado como cabeçalho. */
@Composable
fun TituloGrande(
    texto: String,
    modifier: Modifier = Modifier,
) = TituloInteiro(texto, Escala.titulo1, modifier)

/** Cabeçalho que encolhe até a palavra mais longa caber: nome de empresa e texto da IA não são partidos no meio. */
@Composable
fun TituloInteiro(
    texto: String,
    estilo: TextStyle,
    modifier: Modifier = Modifier,
    cor: Color = Color.Unspecified,
) = BoxWithConstraints(modifier) {
    val medidor = rememberTextMeasurer()
    val largura = constraints.maxWidth
    val ajustado =
        remember(medidor, texto, estilo, largura) {
            val palavra = texto.split(' ').maxOf { medidor.measure(it, estilo, softWrap = false).size.width }
            if (palavra <= largura || largura == 0) {
                estilo
            } else {
                val fator = 0.97f * largura / palavra
                estilo.copy(fontSize = estilo.fontSize * fator, lineHeight = estilo.lineHeight * fator)
            }
        }
    Text(texto, Modifier.semantics { heading() }, cor, style = ajustado)
}
