package contraprova.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Azul = você, vermelho = o outro lado (nunca erro), fato = onde as duas se cruzam. */
@Immutable
data class Tintas(
    val bandeja: Color,
    val papel: Color,
    val tinta: Color,
    val tinta2: Color,
    val fio: Color,
    val azul: Color,
    val azulTexto: Color,
    val azulClaro: Color,
    val vermelho: Color,
    val vermelhoTexto: Color,
    val vermelhoClaro: Color,
    val fato: Color,
    val sobreAzul: Color,
    val sobreVermelho: Color,
    val sobreFato: Color,
)

val TintasClaras =
    Tintas(
        bandeja = Color(0xFFECEBE7),
        papel = Color(0xFFFFFFFF),
        tinta = Color(0xFF17161A),
        tinta2 = Color(0xFF5B5960),
        fio = Color(0xFFCECCC6),
        azul = Color(0xFF1F3BB3),
        azulTexto = Color(0xFF1F3BB3),
        azulClaro = Color(0xFFDDE3FA),
        vermelho = Color(0xFFE8452C),
        vermelhoTexto = Color(0xFFB3260E),
        vermelhoClaro = Color(0xFFFBDAD3),
        fato = Color(0xFF17161A),
        sobreAzul = Color(0xFFFFFFFF),
        sobreVermelho = Color(0xFF17161A),
        sobreFato = Color(0xFFFFFFFF),
    )

val TintasEscuras =
    Tintas(
        bandeja = Color(0xFF111014),
        papel = Color(0xFF1D1C22),
        tinta = Color(0xFFF2F1EC),
        tinta2 = Color(0xFFAAA8B1),
        fio = Color(0xFF3A3841),
        azul = Color(0xFF3450DB),
        azulTexto = Color(0xFFA3B4FF),
        azulClaro = Color(0xFF232D5E),
        vermelho = Color(0xFFEE5238),
        vermelhoTexto = Color(0xFFFF8F79),
        vermelhoClaro = Color(0xFF51231B),
        fato = Color(0xFFF2F1EC),
        sobreAzul = Color(0xFFFFFFFF),
        sobreVermelho = Color(0xFF17161A),
        sobreFato = Color(0xFF17161A),
    )

val LocalTintas = staticCompositionLocalOf { TintasClaras }
