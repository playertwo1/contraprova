package contraprova.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Ícones vetoriais do app em 24×24, no formato de caminho do SVG, sem depender de material-icons-extended. */
object IconesContraprova {
    val Casos by icone("Casos", "M20 6H12L10 4H4C2.9 4 2 4.9 2 6V18C2 19.1 2.9 20 4 20H20C21.1 20 22 19.1 22 18V8C22 6.9 21.1 6 20 6ZM20 18H4V8H20V18Z")
    val BuscaVazia by icone("BuscaVazia", traco = "M11 4A6.5 6.5 0 1 1 10.99 4ZM15.6 15.1L20 19.5M8.8 8.3L13.2 12.7M13.2 8.3L8.8 12.7")
    val Voltar by icone("Voltar", traco = "M19 12H5M11 5l-7 7 7 7")
    val Documento by icone("Documento", traco = "M6 3h9l4 4v14H6zM9 11h7M9 15h7")
    val Fechar by icone("Fechar", traco = "M6 6l12 12M18 6L6 18")
    val Dica by icone("Dica", traco = "M9 18h6M10 21h4M12 3a6 6 0 0 0-4 10.5c1 1 1 1.5 1 2.5h6c0-1 0-1.5 1-2.5A6 6 0 0 0 12 3z")
    val Microfone by icone("Microfone", traco = "M12 3a3 3 0 0 0-3 3v6a3 3 0 0 0 6 0V6a3 3 0 0 0-3-3zM5 11a7 7 0 0 0 14 0M12 18v3")
    val AltoFalante by icone("AltoFalante", traco = "M4 9v6h4l5 4V5L8 9zM16.5 9a4 4 0 0 1 0 6M19 6.5a8 8 0 0 1 0 11")
    val Parar by icone("Parar", "M6 6H18V18H6Z")
    val Cadeado by icone("Cadeado", "M18 8H17V6C17 3.24 14.76 1 12 1C9.24 1 7 3.24 7 6V8H6C4.9 8 4 8.9 4 10V20C4 21.1 4.9 22 6 22H18C19.1 22 20 21.1 20 20V10C20 8.9 19.1 8 18 8ZM9 6C9 4.34 10.34 3 12 3C13.66 3 15 4.34 15 6V8H9V6ZM18 20H6V10H18V20ZM12 17C13.1 17 14 16.1 14 15C14 13.9 13.1 13 12 13C10.9 13 10 13.9 10 15C10 16.1 10.9 17 12 17Z")
    val Exportar by icone("Exportar", traco = "M12 4v11M6 10l6 6 6-6M5 20h14")
    val SetaDireita by icone("SetaDireita", traco = "M5 12h14M13 5l7 7-7 7")
    val MaisOpcoes by icone("MaisOpcoes", "M12 8C13.1 8 14 7.1 14 6C14 4.9 13.1 4 12 4C10.9 4 10 4.9 10 6C10 7.1 10.9 8 12 8ZM12 10C10.9 10 10 10.9 10 12C10 13.1 10.9 14 12 14C13.1 14 14 13.1 14 12C14 10.9 13.1 10 12 10ZM12 16C10.9 16 10 16.9 10 18C10 19.1 10.9 20 12 20C13.1 20 14 19.1 14 18C14 16.9 13.1 16 12 16Z")
    val Alerta by icone("Alerta", "M1 21H23L12 2L1 21ZM13 18H11V16H13V18ZM13 14H11V10H13V14Z")
    val Relogio by icone("Relogio", "M11.99 2C6.47 2 2 6.48 2 12C2 17.52 6.47 22 11.99 22C17.52 22 22 17.52 22 12C22 6.48 17.52 2 11.99 2ZM12 20C7.58 20 4 16.42 4 12C4 7.58 7.58 4 12 4C16.42 4 20 7.58 20 12C20 16.42 16.42 20 12 20ZM12.5 7H11V13L16.25 16.15L17 14.92L12.5 12.25V7Z")
    val Editar by icone("Editar", "M3 17.25V21H6.75L17.81 9.94L14.06 6.19L3 17.25ZM20.71 7.04C21.1 6.65 21.1 6.02 20.71 5.63L18.37 3.29C17.98 2.9 17.35 2.9 16.96 3.29L15.13 5.12L18.88 8.87L20.71 7.04Z")
    val Chama by icone("Chama", "M13.5 0.67C13.5 0.67 14.24 3.32 14.24 5.47C14.24 7.53 12.89 9.2 10.83 9.2C8.76 9.2 7.2 7.53 7.2 5.47L7.23 5.11C5.21 7.51 4 10.62 4 14C4 18.42 7.58 22 12 22C16.42 22 20 18.42 20 14C20 8.61 17.41 3.8 13.5 0.67ZM11.71 19C9.93 19 8.49 17.6 8.49 15.86C8.49 14.24 9.54 13.1 11.3 12.74C13.07 12.38 14.9 11.53 15.92 10.16C16.31 11.45 16.51 12.81 16.51 14.2C16.51 16.85 14.36 19 11.71 19Z")
    val Check by icone("Check", traco = "M4 12.5l5 5L20 6")
    val FlocoNeve by icone("FlocoNeve", "M22 11H17.83L21.07 7.76L19.66 6.34L15 11H13V9L17.66 4.34L16.24 2.93L13 6.17V2H11V6.17L7.76 2.93L6.34 4.34L11 9V11H9L4.34 6.34L2.93 7.76L6.17 11H2V13H6.17L2.93 16.24L4.34 17.66L9 13H11V15L6.34 19.66L7.76 21.07L11 17.83V22H13V17.83L16.24 21.07L17.66 19.66L13 15V13H15L19.66 17.66L21.07 16.24L17.83 13H22V11Z")
    val Escudo by icone("Escudo", "M12 2L4 5V11.09C4 16.14 7.41 20.85 12 22C16.59 20.85 20 16.14 20 11.09V5L12 2ZM18 11.09C18 15.09 15.45 18.79 12 19.92C8.55 18.79 6 15.1 6 11.09V6.39L12 4.14L18 6.39V11.09Z")
    val SeloVerificado by icone("SeloVerificado", "M12 2L14.39 4.42L17.79 4.21L18.69 7.48L21.58 9.28L20.6 12.53L22 15.62L19.35 17.73L18.92 21.11L15.54 21.35L13.4 24L12 22.7L10.6 24L8.46 21.35L5.08 21.11L4.65 17.73L2 15.62L3.4 12.53L2.42 9.28L5.31 7.48L6.21 4.21L9.61 4.42L12 2ZM10.5 15.8L16.6 9.7L15.2 8.3L10.5 13L8.3 10.8L6.9 12.2L10.5 15.8Z")
    val Teclado by icone("Teclado", traco = "M3 7h18v11H3zM7 11h.01M11 11h.01M15 11h.01M8 15h8")
    val Pausar by icone("Pausar", traco = "M8 5v14M16 5v14")
    val Busca by icone("Busca", traco = "M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14zM16.5 16.5L21 21")
    val Mais by icone("Mais", traco = "M12 5v14M5 12h14")
    val Enviar by icone("Enviar", traco = "M12 20V5M5 11l7-7 7 7")
    val Ajustes by icone("Ajustes", traco = "M4 7h9M19 7h1M4 17h1M11 17h9M16 4.5v5M8 14.5v5")
    val Olho by icone("Olho", traco = "M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7-10-7-10-7zM12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6z")
    val OlhoFechado by icone(
        "OlhoFechado",
        traco = "M3 3l18 18M10.6 10.6a2 2 0 0 0 2.8 2.8M9.9 5.1A10.7 10.7 0 0 1 12 5c6.5 0 10 7 10 7a18.5 18.5 0 0 1-3.2 4.3M6.6 6.6A18.4 18.4 0 0 0 2 12s3.5 7 10 7a10.4 10.4 0 0 0 4.4-1",
    )
}

private val PRETO = SolidColor(Color.Black)

/** Desenha primeiro o [traco] de 2 dp e depois o [cheio]; o vetor só é montado no primeiro uso. */
private fun icone(
    nome: String,
    cheio: String? = null,
    traco: String? = null,
) = lazy {
    ImageVector
        .Builder(nome, 24.dp, 24.dp, 24f, 24f)
        .apply {
            traco?.let {
                addPath(
                    addPathNodes(it),
                    stroke = PRETO,
                    strokeLineWidth = 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
            cheio?.let { addPath(addPathNodes(it), fill = PRETO) }
        }.build()
}
