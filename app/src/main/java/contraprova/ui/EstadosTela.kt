package contraprova.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import contraprova.dados.RegistroFalhas
import kotlinx.coroutines.CancellationException

/** Estado compartilhado de carregamento local para telas apoiadas por Room. */
sealed interface EstadoTela<out T> {
    data object Carregando : EstadoTela<Nothing>

    data class Sucesso<T>(
        val dados: T,
    ) : EstadoTela<T>

    data class Erro(
        val mensagem: String,
        val titulo: String = "Não foi possível carregar",
    ) : EstadoTela<Nothing>
}

/** Executa uma operação assíncrona local preservando o cancelamento de coroutines. */
suspend inline fun <T> executarEstadoTela(
    mensagemPadrao: String,
    titulo: String = "Não foi possível carregar",
    bloco: suspend () -> T,
): EstadoTela<T> =
    try {
        EstadoTela.Sucesso(bloco())
    } catch (cancelamento: CancellationException) {
        throw cancelamento
    } catch (erro: Exception) {
        RegistroFalhas.registrar(mensagemPadrao, erro)
        EstadoTela.Erro(mensagem = mensagemPadrao, titulo = titulo)
    }

@Composable
fun EstadoCarregamento(
    mensagem: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .padding(Espacamento.xxl)
                .semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Polite
                },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Espacamento.md, Alignment.CenterVertically),
    ) {
        Registrando(Modifier.size(64.dp))
        Apoio(mensagem, alinhamento = TextAlign.Center)
    }
}

/** Espera curta no meio da tela, com a saída ao lado. */
@Composable
fun EsperaCancelavel(
    mensagem: String,
    onCancelar: () -> Unit,
    modifier: Modifier = Modifier,
) = Row(
    modifier.fillMaxWidth(),
    Arrangement.spacedBy(Espacamento.md),
    Alignment.CenterVertically,
) {
    Registrando(Modifier.size(32.dp))
    Apoio(mensagem, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
    BotaoTexto(onCancelar) { Text("Cancelar") }
}

@Composable
fun EstadoVazio(
    titulo: String,
    descricao: String,
    modifier: Modifier = Modifier,
    icone: ImageVector? = null,
    acaoPrincipal: String? = null,
    onAcaoPrincipal: (() -> Unit)? = null,
    acaoSecundaria: String? = null,
    onAcaoSecundaria: (() -> Unit)? = null,
) {
    Cartao(modifier, recuo = Espacamento.xxl, espaco = Espacamento.md) {
        icone?.let { Icon(it, contentDescription = null, Modifier.size(28.dp)) }
        Titulo(titulo, estilo = MaterialTheme.typography.titleLarge)
        Apoio(descricao)
        if (acaoPrincipal != null && onAcaoPrincipal != null) {
            Botao(onAcaoPrincipal, Modifier.fillMaxWidth()) { Text(acaoPrincipal, textAlign = TextAlign.Center) }
        }
        if (acaoSecundaria != null && onAcaoSecundaria != null) {
            BotaoContorno(onAcaoSecundaria, Modifier.fillMaxWidth()) { Text(acaoSecundaria, textAlign = TextAlign.Center) }
        }
    }
}

/** O leitor de tela fala [texto] quando o painel entra na tela, sem tirar o foco de onde está. */
internal fun Modifier.anunciaAoAparecer(texto: String) = semantics { paneTitle = texto }

@Composable
fun PainelErroLocal(
    mensagem: String,
    modifier: Modifier = Modifier,
    titulo: String = "Não foi possível concluir",
    acaoTentar: String = "Tentar de novo",
    onTentarDeNovo: (() -> Unit)? = null,
    acaoDispensar: String = "Dispensar",
    onDispensar: (() -> Unit)? = null,
) {
    Cartao(modifier.anunciaAoAparecer(titulo), recuo = Espacamento.xl, espaco = Espacamento.md) {
        SimboloFalha(Modifier.semantics { contentDescription = "Aviso de erro" })
        Titulo(titulo, estilo = MaterialTheme.typography.titleLarge)
        Apoio(mensagem)
        if (onTentarDeNovo != null || onDispensar != null) {
            Fileira {
                onTentarDeNovo?.let { Botao(it) { Text(acaoTentar) } }
                onDispensar?.let { BotaoContorno(it) { Text(acaoDispensar) } }
            }
        }
    }
}
