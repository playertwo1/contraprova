package contraprova.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Ícones vetoriais leves para a navegação principal e estados vazios, sem depender de material-icons-extended. */
object IconesContraprova {
    val Inicio: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Inicio",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(12f, 3f)
                    lineTo(4f, 9f)
                    verticalLineTo(21f)
                    horizontalLineTo(10f)
                    verticalLineTo(14f)
                    horizontalLineTo(14f)
                    verticalLineTo(21f)
                    horizontalLineTo(20f)
                    verticalLineTo(9f)
                    lineTo(12f, 3f)
                    close()
                    moveTo(18f, 19f)
                    horizontalLineTo(16f)
                    verticalLineTo(12f)
                    horizontalLineTo(8f)
                    verticalLineTo(19f)
                    horizontalLineTo(6f)
                    verticalLineTo(10f)
                    lineTo(12f, 5.5f)
                    lineTo(18f, 10f)
                    verticalLineTo(19f)
                    close()
                }
            }.build()
    }

    val Casos: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Casos",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(20f, 6f)
                    horizontalLineTo(12f)
                    lineTo(10f, 4f)
                    horizontalLineTo(4f)
                    curveTo(2.9f, 4f, 2f, 4.9f, 2f, 6f)
                    verticalLineTo(18f)
                    curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f)
                    horizontalLineTo(20f)
                    curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f)
                    verticalLineTo(8f)
                    curveTo(22f, 6.9f, 21.1f, 6f, 20f, 6f)
                    close()
                    moveTo(20f, 18f)
                    horizontalLineTo(4f)
                    verticalLineTo(8f)
                    horizontalLineTo(20f)
                    verticalLineTo(18f)
                    close()
                }
            }.build()
    }

    val Progresso: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Progresso",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(16f, 6f)
                    lineTo(18.29f, 8.29f)
                    lineTo(13.41f, 13.17f)
                    lineTo(9.41f, 9.17f)
                    lineTo(2f, 16.59f)
                    lineTo(3.41f, 18f)
                    lineTo(9.41f, 12f)
                    lineTo(13.41f, 16f)
                    lineTo(19.71f, 9.71f)
                    lineTo(22f, 12f)
                    verticalLineTo(6f)
                    horizontalLineTo(16f)
                    close()
                }
            }.build()
    }

    val Ajustes: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Ajustes",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(19.14f, 12.94f)
                    curveTo(19.18f, 12.64f, 19.2f, 12.33f, 19.2f, 12f)
                    curveTo(19.2f, 11.68f, 19.18f, 11.36f, 19.13f, 11.06f)
                    lineTo(21.16f, 9.48f)
                    curveTo(21.34f, 9.34f, 21.39f, 9.07f, 21.28f, 8.87f)
                    lineTo(19.36f, 5.55f)
                    curveTo(19.24f, 5.33f, 18.99f, 5.26f, 18.77f, 5.33f)
                    lineTo(16.38f, 6.29f)
                    curveTo(15.88f, 5.91f, 15.35f, 5.59f, 14.76f, 5.35f)
                    lineTo(14.4f, 2.81f)
                    curveTo(14.36f, 2.57f, 14.16f, 2.4f, 13.92f, 2.4f)
                    horizontalLineTo(10.08f)
                    curveTo(9.84f, 2.4f, 9.65f, 2.57f, 9.61f, 2.81f)
                    lineTo(9.25f, 5.35f)
                    curveTo(8.66f, 5.59f, 8.12f, 5.92f, 7.63f, 6.29f)
                    lineTo(5.24f, 5.33f)
                    curveTo(5.02f, 5.25f, 4.77f, 5.33f, 4.65f, 5.55f)
                    lineTo(2.74f, 8.87f)
                    curveTo(2.62f, 9.08f, 2.66f, 9.34f, 2.86f, 9.48f)
                    lineTo(4.89f, 11.06f)
                    curveTo(4.84f, 11.36f, 4.8f, 11.69f, 4.8f, 12f)
                    curveTo(4.8f, 12.31f, 4.82f, 12.64f, 4.87f, 12.94f)
                    lineTo(2.84f, 14.52f)
                    curveTo(2.66f, 14.66f, 2.61f, 14.93f, 2.72f, 15.13f)
                    lineTo(4.64f, 18.45f)
                    curveTo(4.76f, 18.67f, 5.01f, 18.74f, 5.23f, 18.67f)
                    lineTo(7.62f, 17.71f)
                    curveTo(8.12f, 18.09f, 8.65f, 18.41f, 9.24f, 18.65f)
                    lineTo(9.6f, 21.19f)
                    curveTo(9.65f, 21.43f, 9.84f, 21.6f, 10.08f, 21.6f)
                    horizontalLineTo(13.92f)
                    curveTo(14.16f, 21.6f, 14.36f, 21.43f, 14.39f, 21.19f)
                    lineTo(14.75f, 18.65f)
                    curveTo(15.34f, 18.41f, 15.88f, 18.09f, 16.37f, 17.71f)
                    lineTo(18.76f, 18.67f)
                    curveTo(18.98f, 18.75f, 19.23f, 18.67f, 19.35f, 18.45f)
                    lineTo(21.27f, 15.13f)
                    curveTo(21.39f, 14.91f, 21.34f, 14.66f, 21.15f, 14.52f)
                    lineTo(19.14f, 12.94f)
                    close()
                    moveTo(12f, 15.6f)
                    curveTo(10.02f, 15.6f, 8.4f, 13.98f, 8.4f, 12f)
                    curveTo(8.4f, 10.02f, 10.02f, 8.4f, 12f, 8.4f)
                    curveTo(13.98f, 8.4f, 15.6f, 10.02f, 15.6f, 12f)
                    curveTo(15.6f, 13.98f, 13.98f, 15.6f, 12f, 15.6f)
                    close()
                }
            }.build()
    }

    val BuscaVazia: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "BuscaVazia",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                ) {
                    // Lupa
                    moveTo(11f, 4f)
                    arcTo(6.5f, 6.5f, 0f, true, true, 10.99f, 4f)
                    close()
                    moveTo(15.6f, 15.1f)
                    lineTo(20f, 19.5f)
                    // X interno indicando nenhum resultado
                    moveTo(8.8f, 8.3f)
                    lineTo(13.2f, 12.7f)
                    moveTo(13.2f, 8.3f)
                    lineTo(8.8f, 12.7f)
                }
            }.build()
    }

    val Voltar: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Voltar",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(20f, 11f)
                    horizontalLineTo(7.83f)
                    lineTo(13.42f, 5.41f)
                    lineTo(12f, 4f)
                    lineTo(4f, 12f)
                    lineTo(12f, 20f)
                    lineTo(13.41f, 18.59f)
                    lineTo(7.83f, 13f)
                    horizontalLineTo(20f)
                    verticalLineTo(11f)
                    close()
                }
            }.build()
    }

    val Documento: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Documento",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(14f, 2f)
                    horizontalLineTo(6f)
                    curveTo(4.9f, 2f, 4f, 2.9f, 4f, 4f)
                    verticalLineTo(20f)
                    curveTo(4f, 21.1f, 4.89f, 22f, 5.99f, 22f)
                    horizontalLineTo(18f)
                    curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f)
                    verticalLineTo(8f)
                    lineTo(14f, 2f)
                    close()
                    moveTo(16f, 18f)
                    horizontalLineTo(8f)
                    verticalLineTo(16f)
                    horizontalLineTo(16f)
                    verticalLineTo(18f)
                    close()
                    moveTo(16f, 14f)
                    horizontalLineTo(8f)
                    verticalLineTo(12f)
                    horizontalLineTo(16f)
                    verticalLineTo(14f)
                    close()
                    moveTo(13f, 9f)
                    verticalLineTo(3.5f)
                    lineTo(18.5f, 9f)
                    horizontalLineTo(13f)
                    close()
                }
            }.build()
    }

    val Fechar: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Fechar",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(19f, 6.41f)
                    lineTo(17.59f, 5f)
                    lineTo(12f, 10.59f)
                    lineTo(6.41f, 5f)
                    lineTo(5f, 6.41f)
                    lineTo(10.59f, 12f)
                    lineTo(5f, 17.59f)
                    lineTo(6.41f, 19f)
                    lineTo(12f, 13.41f)
                    lineTo(17.59f, 19f)
                    lineTo(19f, 17.59f)
                    lineTo(13.41f, 12f)
                    close()
                }
            }.build()
    }

    val ModoOffline: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "ModoOffline",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(19.35f, 10.04f)
                    curveTo(18.67f, 6.59f, 15.64f, 4f, 12f, 4f)
                    curveTo(10.52f, 4f, 9.15f, 4.43f, 7.99f, 5.17f)
                    lineTo(9.45f, 6.63f)
                    curveTo(10.21f, 6.23f, 11.08f, 6f, 12f, 6f)
                    curveTo(15.04f, 6f, 17.5f, 8.46f, 17.5f, 11.5f)
                    verticalLineTo(12f)
                    horizontalLineTo(19f)
                    curveTo(20.66f, 12f, 22f, 13.34f, 22f, 15f)
                    curveTo(22f, 16.13f, 21.37f, 17.11f, 20.44f, 17.62f)
                    lineTo(21.89f, 19.07f)
                    curveTo(23.16f, 18.16f, 24f, 16.68f, 24f, 15f)
                    curveTo(24f, 12.36f, 21.95f, 10.22f, 19.35f, 10.04f)
                    close()
                    moveTo(3f, 5.27f)
                    lineTo(5.75f, 8.01f)
                    curveTo(2.56f, 8.15f, 0f, 10.77f, 0f, 14f)
                    curveTo(0f, 17.31f, 2.69f, 20f, 6f, 20f)
                    horizontalLineTo(17.73f)
                    lineTo(19.73f, 22f)
                    lineTo(21f, 20.73f)
                    lineTo(4.27f, 4f)
                    lineTo(3f, 5.27f)
                    close()
                    moveTo(7.73f, 10f)
                    lineTo(15.73f, 18f)
                    horizontalLineTo(6f)
                    curveTo(3.79f, 18f, 2f, 16.21f, 2f, 14f)
                    curveTo(2f, 11.79f, 3.79f, 10f, 6f, 10f)
                    horizontalLineTo(7.73f)
                    close()
                }
            }.build()
    }

    val Dica: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Dica",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(9f, 21f)
                    curveTo(9f, 21.55f, 9.45f, 22f, 10f, 22f)
                    horizontalLineTo(14f)
                    curveTo(14.55f, 22f, 15f, 21.55f, 15f, 21f)
                    verticalLineTo(20f)
                    horizontalLineTo(9f)
                    verticalLineTo(21f)
                    close()
                    moveTo(12f, 2f)
                    curveTo(8.14f, 2f, 5f, 5.14f, 5f, 9f)
                    curveTo(5f, 11.38f, 6.19f, 13.47f, 8f, 14.74f)
                    verticalLineTo(17f)
                    curveTo(8f, 17.55f, 8.45f, 18f, 9f, 18f)
                    horizontalLineTo(15f)
                    curveTo(15.55f, 18f, 16f, 17.55f, 16f, 17f)
                    verticalLineTo(14.74f)
                    curveTo(17.81f, 13.47f, 19f, 11.38f, 19f, 9f)
                    curveTo(19f, 5.14f, 15.86f, 2f, 12f, 2f)
                    close()
                    moveTo(14.85f, 13.1f)
                    lineTo(14f, 13.7f)
                    verticalLineTo(16f)
                    horizontalLineTo(10f)
                    verticalLineTo(13.7f)
                    lineTo(9.15f, 13.1f)
                    curveTo(7.8f, 12.16f, 7f, 10.63f, 7f, 9f)
                    curveTo(7f, 6.24f, 9.24f, 4f, 12f, 4f)
                    curveTo(14.76f, 4f, 17f, 6.24f, 17f, 9f)
                    curveTo(17f, 10.63f, 16.2f, 12.16f, 14.85f, 13.1f)
                    close()
                }
            }.build()
    }

    val Alvo: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Alvo",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                ) {
                    moveTo(12f, 3f)
                    arcTo(9f, 9f, 0f, true, true, 11.99f, 3f)
                    close()
                    moveTo(12f, 7f)
                    arcTo(5f, 5f, 0f, true, true, 11.99f, 7f)
                    close()
                }
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(12f, 10f)
                    arcTo(2f, 2f, 0f, true, true, 11.99f, 10f)
                    close()
                }
            }.build()
    }

    val IaBrilho: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "IaBrilho",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(19f, 9f)
                    lineTo(20.25f, 6.25f)
                    lineTo(23f, 5f)
                    lineTo(20.25f, 3.75f)
                    lineTo(19f, 1f)
                    lineTo(17.75f, 3.75f)
                    lineTo(15f, 5f)
                    lineTo(17.75f, 6.25f)
                    lineTo(19f, 9f)
                    close()
                    moveTo(11.5f, 9.5f)
                    lineTo(9f, 4f)
                    lineTo(6.5f, 9.5f)
                    lineTo(1f, 12f)
                    lineTo(6.5f, 14.5f)
                    lineTo(9f, 20f)
                    lineTo(11.5f, 14.5f)
                    lineTo(17f, 12f)
                    lineTo(11.5f, 9.5f)
                    close()
                    moveTo(19f, 15f)
                    lineTo(17.75f, 17.75f)
                    lineTo(15f, 19f)
                    lineTo(17.75f, 20.25f)
                    lineTo(19f, 23f)
                    lineTo(20.25f, 20.25f)
                    lineTo(23f, 19f)
                    lineTo(20.25f, 17.75f)
                    lineTo(19f, 15f)
                    close()
                }
            }.build()
    }

    val Microfone: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Microfone",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(12f, 14f)
                    curveTo(13.66f, 14f, 15f, 12.66f, 15f, 11f)
                    verticalLineTo(5f)
                    curveTo(15f, 3.34f, 13.66f, 2f, 12f, 2f)
                    curveTo(10.34f, 2f, 9f, 3.34f, 9f, 5f)
                    verticalLineTo(11f)
                    curveTo(9f, 12.66f, 10.34f, 14f, 12f, 14f)
                    close()
                    moveTo(17.3f, 11f)
                    curveTo(17.3f, 14f, 14.76f, 16.1f, 12f, 16.1f)
                    curveTo(9.24f, 16.1f, 6.7f, 14f, 6.7f, 11f)
                    horizontalLineTo(5f)
                    curveTo(5f, 14.41f, 7.72f, 17.23f, 11f, 17.72f)
                    verticalLineTo(21f)
                    horizontalLineTo(13f)
                    verticalLineTo(17.72f)
                    curveTo(16.28f, 17.23f, 19f, 14.41f, 19f, 11f)
                    horizontalLineTo(17.3f)
                    close()
                }
            }.build()
    }

    val AltoFalante: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "AltoFalante",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(3f, 9f)
                    verticalLineTo(15f)
                    horizontalLineTo(7f)
                    lineTo(12f, 20f)
                    verticalLineTo(4f)
                    lineTo(7f, 9f)
                    horizontalLineTo(3f)
                    close()
                    moveTo(16.5f, 12f)
                    curveTo(16.5f, 10.23f, 15.48f, 8.71f, 14f, 7.97f)
                    verticalLineTo(16.02f)
                    curveTo(15.48f, 15.29f, 16.5f, 13.77f, 16.5f, 12f)
                    close()
                    moveTo(14f, 3.23f)
                    verticalLineTo(5.29f)
                    curveTo(16.89f, 6.15f, 19f, 8.83f, 19f, 12f)
                    curveTo(19f, 15.17f, 16.89f, 17.85f, 14f, 18.71f)
                    verticalLineTo(20.77f)
                    curveTo(18.01f, 19.86f, 21f, 16.28f, 21f, 12f)
                    curveTo(21f, 7.72f, 18.01f, 4.14f, 14f, 3.23f)
                    close()
                }
            }.build()
    }

    val Parar: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Parar",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(6f, 6f)
                    horizontalLineTo(18f)
                    verticalLineTo(18f)
                    horizontalLineTo(6f)
                    close()
                }
            }.build()
    }

    val Cadeado: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Cadeado",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(18f, 8f)
                    horizontalLineTo(17f)
                    verticalLineTo(6f)
                    curveTo(17f, 3.24f, 14.76f, 1f, 12f, 1f)
                    curveTo(9.24f, 1f, 7f, 3.24f, 7f, 6f)
                    verticalLineTo(8f)
                    horizontalLineTo(6f)
                    curveTo(4.9f, 8f, 4f, 8.9f, 4f, 10f)
                    verticalLineTo(20f)
                    curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f)
                    horizontalLineTo(18f)
                    curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f)
                    verticalLineTo(10f)
                    curveTo(20f, 8.9f, 19.1f, 8f, 18f, 8f)
                    close()
                    moveTo(9f, 6f)
                    curveTo(9f, 4.34f, 10.34f, 3f, 12f, 3f)
                    curveTo(13.66f, 3f, 15f, 4.34f, 15f, 6f)
                    verticalLineTo(8f)
                    horizontalLineTo(9f)
                    verticalLineTo(6f)
                    close()
                    moveTo(18f, 20f)
                    horizontalLineTo(6f)
                    verticalLineTo(10f)
                    horizontalLineTo(18f)
                    verticalLineTo(20f)
                    close()
                    moveTo(12f, 17f)
                    curveTo(13.1f, 17f, 14f, 16.1f, 14f, 15f)
                    curveTo(14f, 13.9f, 13.1f, 13f, 12f, 13f)
                    curveTo(10.9f, 13f, 10f, 13.9f, 10f, 15f)
                    curveTo(10f, 16.1f, 10.9f, 17f, 12f, 17f)
                    close()
                }
            }.build()
    }

    val Exportar: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Exportar",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(19f, 12f)
                    verticalLineTo(19f)
                    horizontalLineTo(5f)
                    verticalLineTo(12f)
                    horizontalLineTo(3f)
                    verticalLineTo(19f)
                    curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f)
                    horizontalLineTo(19f)
                    curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
                    verticalLineTo(12f)
                    horizontalLineTo(19f)
                    close()
                    moveTo(13f, 12.67f)
                    lineTo(15.59f, 10.09f)
                    lineTo(17f, 11.5f)
                    lineTo(12f, 16.5f)
                    lineTo(7f, 11.5f)
                    lineTo(8.41f, 10.09f)
                    lineTo(11f, 12.67f)
                    verticalLineTo(3f)
                    horizontalLineTo(13f)
                    verticalLineTo(12.67f)
                    close()
                }
            }.build()
    }

    val SetaDireita: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "SetaDireita",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(10f, 6f)
                    lineTo(8.59f, 7.41f)
                    lineTo(13.17f, 12f)
                    lineTo(8.59f, 16.59f)
                    lineTo(10f, 18f)
                    lineTo(16f, 12f)
                    close()
                }
            }.build()
    }

    val MaisOpcoes: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "MaisOpcoes",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(12f, 8f)
                    curveTo(13.1f, 8f, 14f, 7.1f, 14f, 6f)
                    curveTo(14f, 4.9f, 13.1f, 4f, 12f, 4f)
                    curveTo(10.9f, 4f, 10f, 4.9f, 10f, 6f)
                    curveTo(10f, 7.1f, 10.9f, 8f, 12f, 8f)
                    close()
                    moveTo(12f, 10f)
                    curveTo(10.9f, 10f, 10f, 10.9f, 10f, 12f)
                    curveTo(10f, 13.1f, 10.9f, 14f, 12f, 14f)
                    curveTo(13.1f, 14f, 14f, 13.1f, 14f, 12f)
                    curveTo(14f, 10.9f, 13.1f, 10f, 12f, 10f)
                    close()
                    moveTo(12f, 16f)
                    curveTo(10.9f, 16f, 10f, 16.9f, 10f, 18f)
                    curveTo(10f, 19.1f, 10.9f, 20f, 12f, 20f)
                    curveTo(13.1f, 20f, 14f, 19.1f, 14f, 18f)
                    curveTo(14f, 16.9f, 13.1f, 16f, 12f, 16f)
                    close()
                }
            }.build()
    }

    val Alerta: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Alerta",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(1f, 21f)
                    horizontalLineTo(23f)
                    lineTo(12f, 2f)
                    lineTo(1f, 21f)
                    close()
                    moveTo(13f, 18f)
                    horizontalLineTo(11f)
                    verticalLineTo(16f)
                    horizontalLineTo(13f)
                    verticalLineTo(18f)
                    close()
                    moveTo(13f, 14f)
                    horizontalLineTo(11f)
                    verticalLineTo(10f)
                    horizontalLineTo(13f)
                    verticalLineTo(14f)
                    close()
                }
            }.build()
    }

    val Relogio: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Relogio",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(11.99f, 2f)
                    curveTo(6.47f, 2f, 2f, 6.48f, 2f, 12f)
                    curveTo(2f, 17.52f, 6.47f, 22f, 11.99f, 22f)
                    curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
                    curveTo(22f, 6.48f, 17.52f, 2f, 11.99f, 2f)
                    close()
                    moveTo(12f, 20f)
                    curveTo(7.58f, 20f, 4f, 16.42f, 4f, 12f)
                    curveTo(4f, 7.58f, 7.58f, 4f, 12f, 4f)
                    curveTo(16.42f, 4f, 20f, 7.58f, 20f, 12f)
                    curveTo(20f, 16.42f, 16.42f, 20f, 12f, 20f)
                    close()
                    moveTo(12.5f, 7f)
                    horizontalLineTo(11f)
                    verticalLineTo(13f)
                    lineTo(16.25f, 16.15f)
                    lineTo(17f, 14.92f)
                    lineTo(12.5f, 12.25f)
                    verticalLineTo(7f)
                    close()
                }
            }.build()
    }

    val Editar: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Editar",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(3f, 17.25f)
                    verticalLineTo(21f)
                    horizontalLineTo(6.75f)
                    lineTo(17.81f, 9.94f)
                    lineTo(14.06f, 6.19f)
                    lineTo(3f, 17.25f)
                    close()
                    moveTo(20.71f, 7.04f)
                    curveTo(21.1f, 6.65f, 21.1f, 6.02f, 20.71f, 5.63f)
                    lineTo(18.37f, 3.29f)
                    curveTo(17.98f, 2.9f, 17.35f, 2.9f, 16.96f, 3.29f)
                    lineTo(15.13f, 5.12f)
                    lineTo(18.88f, 8.87f)
                    lineTo(20.71f, 7.04f)
                    close()
                }
            }.build()
    }

    val Chama: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Chama",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(13.5f, 0.67f)
                    curveTo(13.5f, 0.67f, 14.24f, 3.32f, 14.24f, 5.47f)
                    curveTo(14.24f, 7.53f, 12.89f, 9.2f, 10.83f, 9.2f)
                    curveTo(8.76f, 9.2f, 7.2f, 7.53f, 7.2f, 5.47f)
                    lineTo(7.23f, 5.11f)
                    curveTo(5.21f, 7.51f, 4f, 10.62f, 4f, 14f)
                    curveTo(4f, 18.42f, 7.58f, 22f, 12f, 22f)
                    curveTo(16.42f, 22f, 20f, 18.42f, 20f, 14f)
                    curveTo(20f, 8.61f, 17.41f, 3.8f, 13.5f, 0.67f)
                    close()
                    moveTo(11.71f, 19f)
                    curveTo(9.93f, 19f, 8.49f, 17.6f, 8.49f, 15.86f)
                    curveTo(8.49f, 14.24f, 9.54f, 13.1f, 11.3f, 12.74f)
                    curveTo(13.07f, 12.38f, 14.9f, 11.53f, 15.92f, 10.16f)
                    curveTo(16.31f, 11.45f, 16.51f, 12.81f, 16.51f, 14.2f)
                    curveTo(16.51f, 16.85f, 14.36f, 19f, 11.71f, 19f)
                    close()
                }
            }.build()
    }

    val Check: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Check",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(9f, 16.17f)
                    lineTo(4.83f, 12f)
                    lineTo(3.41f, 13.41f)
                    lineTo(9f, 19f)
                    lineTo(21f, 7f)
                    lineTo(19.59f, 5.59f)
                    lineTo(9f, 16.17f)
                    close()
                }
            }.build()
    }

    val FlocoNeve: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "FlocoNeve",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(22f, 11f)
                    horizontalLineTo(17.83f)
                    lineTo(21.07f, 7.76f)
                    lineTo(19.66f, 6.34f)
                    lineTo(15f, 11f)
                    horizontalLineTo(13f)
                    verticalLineTo(9f)
                    lineTo(17.66f, 4.34f)
                    lineTo(16.24f, 2.93f)
                    lineTo(13f, 6.17f)
                    verticalLineTo(2f)
                    horizontalLineTo(11f)
                    verticalLineTo(6.17f)
                    lineTo(7.76f, 2.93f)
                    lineTo(6.34f, 4.34f)
                    lineTo(11f, 9f)
                    verticalLineTo(11f)
                    horizontalLineTo(9f)
                    lineTo(4.34f, 6.34f)
                    lineTo(2.93f, 7.76f)
                    lineTo(6.17f, 11f)
                    horizontalLineTo(2f)
                    verticalLineTo(13f)
                    horizontalLineTo(6.17f)
                    lineTo(2.93f, 16.24f)
                    lineTo(4.34f, 17.66f)
                    lineTo(9f, 13f)
                    horizontalLineTo(11f)
                    verticalLineTo(15f)
                    lineTo(6.34f, 19.66f)
                    lineTo(7.76f, 21.07f)
                    lineTo(11f, 17.83f)
                    verticalLineTo(22f)
                    horizontalLineTo(13f)
                    verticalLineTo(17.83f)
                    lineTo(16.24f, 21.07f)
                    lineTo(17.66f, 19.66f)
                    lineTo(13f, 15f)
                    verticalLineTo(13f)
                    horizontalLineTo(15f)
                    lineTo(19.66f, 17.66f)
                    lineTo(21.07f, 16.24f)
                    lineTo(17.83f, 13f)
                    horizontalLineTo(22f)
                    verticalLineTo(11f)
                    close()
                }
            }.build()
    }

    val Escudo: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Escudo",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(12f, 2f)
                    lineTo(4f, 5f)
                    verticalLineTo(11.09f)
                    curveTo(4f, 16.14f, 7.41f, 20.85f, 12f, 22f)
                    curveTo(16.59f, 20.85f, 20f, 16.14f, 20f, 11.09f)
                    verticalLineTo(5f)
                    lineTo(12f, 2f)
                    close()
                    moveTo(18f, 11.09f)
                    curveTo(18f, 15.09f, 15.45f, 18.79f, 12f, 19.92f)
                    curveTo(8.55f, 18.79f, 6f, 15.1f, 6f, 11.09f)
                    verticalLineTo(6.39f)
                    lineTo(12f, 4.14f)
                    lineTo(18f, 6.39f)
                    verticalLineTo(11.09f)
                    close()
                }
            }.build()
    }

    val SeloVerificado: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "SeloVerificado",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(12f, 2f)
                    lineTo(14.39f, 4.42f)
                    lineTo(17.79f, 4.21f)
                    lineTo(18.69f, 7.48f)
                    lineTo(21.58f, 9.28f)
                    lineTo(20.6f, 12.53f)
                    lineTo(22f, 15.62f)
                    lineTo(19.35f, 17.73f)
                    lineTo(18.92f, 21.11f)
                    lineTo(15.54f, 21.35f)
                    lineTo(13.4f, 24f)
                    lineTo(12f, 22.7f)
                    lineTo(10.6f, 24f)
                    lineTo(8.46f, 21.35f)
                    lineTo(5.08f, 21.11f)
                    lineTo(4.65f, 17.73f)
                    lineTo(2f, 15.62f)
                    lineTo(3.4f, 12.53f)
                    lineTo(2.42f, 9.28f)
                    lineTo(5.31f, 7.48f)
                    lineTo(6.21f, 4.21f)
                    lineTo(9.61f, 4.42f)
                    lineTo(12f, 2f)
                    close()
                    moveTo(10.5f, 15.8f)
                    lineTo(16.6f, 9.7f)
                    lineTo(15.2f, 8.3f)
                    lineTo(10.5f, 13f)
                    lineTo(8.3f, 10.8f)
                    lineTo(6.9f, 12.2f)
                    lineTo(10.5f, 15.8f)
                    close()
                }
            }.build()
    }

    val Teclado: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Teclado",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(20f, 5f)
                    horizontalLineTo(4f)
                    curveTo(2.9f, 5f, 2.01f, 5.9f, 2.01f, 7f)
                    lineTo(2f, 17f)
                    curveTo(2f, 18.1f, 2.9f, 19f, 4f, 19f)
                    horizontalLineTo(20f)
                    curveTo(21.1f, 19f, 22f, 18.1f, 22f, 17f)
                    verticalLineTo(7f)
                    curveTo(22f, 5.9f, 21.1f, 5f, 20f, 5f)
                    close()
                    moveTo(20f, 17f)
                    horizontalLineTo(4f)
                    verticalLineTo(7f)
                    horizontalLineTo(20f)
                    verticalLineTo(17f)
                    close()
                    moveTo(11f, 8f)
                    horizontalLineTo(13f)
                    verticalLineTo(10f)
                    horizontalLineTo(11f)
                    close()
                    moveTo(11f, 11f)
                    horizontalLineTo(13f)
                    verticalLineTo(13f)
                    horizontalLineTo(11f)
                    close()
                    moveTo(8f, 8f)
                    horizontalLineTo(10f)
                    verticalLineTo(10f)
                    horizontalLineTo(8f)
                    close()
                    moveTo(8f, 11f)
                    horizontalLineTo(10f)
                    verticalLineTo(13f)
                    horizontalLineTo(8f)
                    close()
                    moveTo(5f, 11f)
                    horizontalLineTo(7f)
                    verticalLineTo(13f)
                    horizontalLineTo(5f)
                    close()
                    moveTo(5f, 8f)
                    horizontalLineTo(7f)
                    verticalLineTo(10f)
                    horizontalLineTo(5f)
                    close()
                    moveTo(8f, 14f)
                    horizontalLineTo(16f)
                    verticalLineTo(16f)
                    horizontalLineTo(8f)
                    close()
                    moveTo(14f, 11f)
                    horizontalLineTo(16f)
                    verticalLineTo(13f)
                    horizontalLineTo(14f)
                    close()
                    moveTo(14f, 8f)
                    horizontalLineTo(16f)
                    verticalLineTo(10f)
                    horizontalLineTo(14f)
                    close()
                    moveTo(17f, 11f)
                    horizontalLineTo(19f)
                    verticalLineTo(13f)
                    horizontalLineTo(17f)
                    close()
                    moveTo(17f, 8f)
                    horizontalLineTo(19f)
                    verticalLineTo(10f)
                    horizontalLineTo(17f)
                    close()
                }
            }.build()
    }

    val Pausar: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Pausar",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(6f, 19f)
                    horizontalLineTo(10f)
                    verticalLineTo(5f)
                    horizontalLineTo(6f)
                    verticalLineTo(19f)
                    close()
                    moveTo(14f, 5f)
                    verticalLineTo(19f)
                    horizontalLineTo(18f)
                    verticalLineTo(5f)
                    horizontalLineTo(14f)
                    close()
                }
            }.build()
    }

    val Busca: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "Busca",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                path(
                    fill = SolidColor(Color.Black),
                ) {
                    moveTo(15.5f, 14f)
                    horizontalLineTo(14.71f)
                    lineTo(14.43f, 13.73f)
                    curveTo(15.41f, 12.59f, 16f, 11.11f, 16f, 9.5f)
                    curveTo(16f, 5.91f, 13.09f, 3f, 9.5f, 3f)
                    curveTo(5.91f, 3f, 3f, 5.91f, 3f, 9.5f)
                    curveTo(3f, 13.09f, 5.91f, 16f, 9.5f, 16f)
                    curveTo(11.11f, 16f, 12.59f, 15.41f, 13.73f, 14.43f)
                    lineTo(14f, 14.71f)
                    verticalLineTo(15.5f)
                    lineTo(19f, 20.49f)
                    lineTo(20.49f, 19f)
                    lineTo(15.5f, 14f)
                    close()
                    moveTo(9.5f, 14f)
                    curveTo(7.01f, 14f, 5f, 11.99f, 5f, 9.5f)
                    curveTo(5f, 7.01f, 7.01f, 5f, 9.5f, 5f)
                    curveTo(11.99f, 5f, 14f, 7.01f, 14f, 9.5f)
                    curveTo(14f, 11.99f, 11.99f, 14f, 9.5f, 14f)
                    close()
                }
            }.build()
    }
}
