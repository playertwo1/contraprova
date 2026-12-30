package contraprova.caso

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import contraprova.ui.Apoio
import contraprova.ui.Fileira
import contraprova.ui.Pilula
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Liga a tela às marcas guardadas: o círculo aparece no toque e a gravação vem depois. */
@Stable
internal class MarcacaoCaso(
    private val casoId: String,
    private val arquivo: ArquivoMarcas,
    private val scope: CoroutineScope,
) : MarcacaoNumeros {
    private var numeros by mutableStateOf(emptyList<String>())
    private var toques = 0
    private var gravando = 0

    override fun marcado(id: String) = id in numeros

    override fun alternar(id: String) {
        numeros = if (id in numeros) numeros - id else numeros + id
        toques++
        gravando++
        scope.launch {
            val guardados =
                try {
                    arquivo.alternar(casoId, id).numeros
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                } finally {
                    gravando--
                }
            // O que ficou guardado vale mais que o palpite do toque, dado talvez antes da primeira leitura.
            if (gravando == 0) {
                if (guardados != null) {
                    numeros = guardados
                } else {
                    carregar()
                }
            }
        }
    }

    /** Falha de leitura vira dossiê sem marcas: a marca é apoio e não pode impedir o treino. */
    suspend fun carregar() {
        val antes = toques
        val lidos =
            try {
                arquivo.doCaso(casoId).numeros
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
        // Um toque durante a leitura já deixou este resultado velho; a gravação dele atualiza a tela.
        if (toques == antes && gravando == 0) numeros = lidos
    }
}

/** Chame fora das rotas: a gravação de uma marca feita ao sair do dossiê precisa terminar. */
@Composable
internal fun rememberMarcacaoCaso(
    casoId: String?,
    arquivo: ArquivoMarcas,
): MarcacaoNumeros? {
    val scope = rememberCoroutineScope()
    val marcacao = remember(casoId, arquivo) { casoId?.let { MarcacaoCaso(it, arquivo, scope) } }
    LaunchedEffect(marcacao) { marcacao?.carregar() }
    return marcacao
}

/** Os números que o autor circulou no dossiê, na ordem do dossiê. */
fun MarcacaoNumeros?.numerosMarcados(caso: Caso): List<NumeroDossie> = if (this == null) emptyList() else CatalogoNumerosDossie.todos(caso).filter { marcado(it.id) }

/** Acrescenta o número ao fim do texto, sem mexer no que já foi escrito. */
fun citarNumero(
    texto: String,
    numero: NumeroDossie,
): String {
    val citacao = "${numero.rotulo}: ${numero.valor}"
    return if (texto.isBlank()) "$citacao " else "${texto.trimEnd()} $citacao "
}

/** Um toque leva para o texto o número circulado; sem marcas, não ocupa espaço. */
@Composable
fun CitarNumeros(
    numeros: List<NumeroDossie>,
    onCitar: (NumeroDossie) -> Unit,
) {
    if (numeros.isEmpty()) return
    Apoio("Citar um número que você marcou")
    Fileira(Modifier.fillMaxWidth()) {
        numeros.forEach { Pilula("${it.rotulo}: ${it.valor}", { onCitar(it) }) }
    }
}
