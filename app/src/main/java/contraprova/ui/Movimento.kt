package contraprova.ui

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Parâmetros físicos de uma mola usada nas transições do Contraprova. */
@Immutable
data class Mola(
    val amortecimento: Float,
    val rigidez: Float,
) {
    /** Converte a mola em uma [SpringSpec] do Compose. */
    fun <T> spec(limiar: T? = null): SpringSpec<T> =
        spring(
            dampingRatio = amortecimento,
            stiffness = rigidez,
            visibilityThreshold = limiar,
        )
}

/** Catálogo de molas nomeadas por elemento em movimento. */
object Molas {
    /** As duas tintas do símbolo entrando em registro na abertura. */
    val registro = Mola(amortecimento = 0.62f, rigidez = 210f)

    /** Raio do disco vermelho que vira a resposta na primeira decisão. */
    val discoResposta = Mola(amortecimento = 1f, rigidez = 95f)

    /** A capa do caso que abre o dossiê. */
    val capa = Mola(amortecimento = 0.82f, rigidez = 300f)

    /** O encaixe final do símbolo quando a geração do caso termina. */
    val encaixe = Mola(amortecimento = 0.5f, rigidez = 380f)

    /** O balão que sai do número circulado a lápis. */
    val balao = Mola(amortecimento = 0.8f, rigidez = 340f)

    /** A folha que vira e mostra a contraprova. */
    val folha = Mola(amortecimento = 1f, rigidez = 130f)

    /** O peso e a largura da letra durante a virada. */
    val letra = Mola(amortecimento = 0.9f, rigidez = 190f)

    /** A tese contrária ganhando peso depois da virada. */
    val tese = Mola(amortecimento = 1f, rigidez = 170f)

    /** O fato impresso onde as duas tintas se cruzam. */
    val fato = Mola(amortecimento = 0.86f, rigidez = 260f)

    /** A fronteira entre você e o cliente, ao soltar o dedo. */
    val fronteira = Mola(amortecimento = 0.7f, rigidez = 320f)

    /** A fronteira na troca de vez da conversa por voz. */
    val voz = Mola(amortecimento = 0.85f, rigidez = 140f)

    /** O peso e a largura da letra ao trocar de cliente. */
    val clientes = Mola(amortecimento = 0.75f, rigidez = 200f)

    /** A divisão da mesa quando muda quem fala. */
    val mesa = Mola(amortecimento = 0.8f, rigidez = 170f)

    /** A resposta que desdobra na revisão. */
    val dobra = Mola(amortecimento = 0.74f, rigidez = 170f)

    /** O símbolo que sai de registro, uma vez só. */
    val erro = Mola(amortecimento = 0.35f, rigidez = 260f)

    /** O avanço e a volta entre telas. */
    val passo = Mola(amortecimento = 1f, rigidez = 520f)

    /** O conteúdo que sobe ao entrar. */
    val sobe = Mola(amortecimento = 1f, rigidez = 420f)

    /** O campo de texto que cresce com o que se escreve. */
    val campo = Mola(amortecimento = 0.9f, rigidez = 360f)

    /** A folha inferior que abre e fecha. */
    val painel = Mola(amortecimento = 0.86f, rigidez = 380f)
}

/** Duração padrão da troca entre abas, em milissegundos. */
const val DURACAO_ABA_MS = 220

/** Indica se as animações devem rodar conforme a escala do sistema. */
fun animacoesLigadas(escala: Float): Boolean = escala != 0f

/** Define se as animações estão ativas na composição atual. */
val LocalAnimacoes = staticCompositionLocalOf { true }

/** Escolhe a [SpringSpec] da mola ou [snap] quando as animações estão desligadas. */
fun <T> escolherSpec(
    mola: Mola,
    ligadas: Boolean,
): FiniteAnimationSpec<T> = if (ligadas) mola.spec() else snap()

/** Retorna a spec da mola quando [LocalAnimacoes] está ativo, ou [snap] caso contrário. */
@Composable
fun <T> Mola.ouDireto(): FiniteAnimationSpec<T> = escolherSpec(this, LocalAnimacoes.current)

/** Observa a escala global de animações do Android e devolve se estão ligadas. */
@Composable
fun observarAnimacoes(): Boolean {
    val resolver = LocalContext.current.contentResolver
    var ligadas by remember(resolver) {
        mutableStateOf(animacoesLigadas(lerEscalaAnimacoes(resolver)))
    }

    DisposableEffect(resolver) {
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    ligadas = animacoesLigadas(lerEscalaAnimacoes(resolver))
                }
            }
        val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        resolver.registerContentObserver(uri, false, observer)
        ligadas = animacoesLigadas(lerEscalaAnimacoes(resolver))
        onDispose {
            resolver.unregisterContentObserver(observer)
        }
    }

    return ligadas
}

/** Traz o conteúdo quando [chave] muda: aparece e sobe 12 dp. A primeira tela já nasce no lugar. */
@Composable
fun Modifier.entrarNaTela(chave: Any): Modifier {
    val ligadas = LocalAnimacoes.current
    val trocas = remember { IntArray(1) }
    val avanco = remember(chave) { Animatable(if (ligadas && trocas[0]++ > 0) 0f else 1f) }
    LaunchedEffect(avanco) { avanco.animateTo(1f, Molas.passo.spec()) }
    return graphicsLayer {
        alpha = avanco.value.coerceIn(0f, 1f)
        translationY = (1f - avanco.value) * 12.dp.toPx()
    }
}

private fun lerEscalaAnimacoes(resolver: ContentResolver): Float =
    Settings.Global.getFloat(
        resolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    )

/** Dispara resposta háptica de confirmação respeitando a preferência do sistema. */
fun View.hapticoConfirmar() {
    val constante =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
    performHapticFeedback(constante)
}

/** Dispara resposta háptica de recusa respeitando a preferência do sistema. */
fun View.hapticoRecusar() {
    val constante =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
    performHapticFeedback(constante)
}
