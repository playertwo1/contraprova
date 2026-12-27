package contraprova.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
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
        CircularProgressIndicator()
        Text(
            text = mensagem,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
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
    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Raios.padrao),
        colors =
            CardDefaults.outlinedCardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(Espacamento.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Espacamento.md),
        ) {
            if (icone != null) {
                Box(
                    modifier =
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            Text(
                text = titulo,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = descricao,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if ((acaoPrincipal != null && onAcaoPrincipal != null) ||
                (acaoSecundaria != null && onAcaoSecundaria != null)
            ) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(top = Espacamento.xs),
                    verticalArrangement = Arrangement.spacedBy(Espacamento.md),
                ) {
                    if (acaoPrincipal != null && onAcaoPrincipal != null) {
                        Button(
                            onClick = onAcaoPrincipal,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                        ) {
                            Text(acaoPrincipal, textAlign = TextAlign.Center)
                        }
                    }
                    if (acaoSecundaria != null && onAcaoSecundaria != null) {
                        OutlinedButton(
                            onClick = onAcaoSecundaria,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                        ) {
                            Text(acaoSecundaria, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(Espacamento.xl),
            verticalArrangement = Arrangement.spacedBy(Espacamento.md),
        ) {
            Text(
                text = "ⓘ",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { contentDescription = "Aviso de erro" },
            )
            Text(
                text = titulo,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = mensagem,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (onTentarDeNovo != null || onDispensar != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
                    verticalArrangement = Arrangement.spacedBy(Espacamento.sm),
                ) {
                    if (onTentarDeNovo != null) {
                        Button(onClick = onTentarDeNovo) { Text(acaoTentar) }
                    }
                    if (onDispensar != null) {
                        OutlinedButton(onClick = onDispensar) { Text(acaoDispensar) }
                    }
                }
            }
        }
    }
}
