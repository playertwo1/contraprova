package contraprova.conversa

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import contraprova.caso.Caso
import contraprova.caso.FatoOculto
import contraprova.caso.formatarReais
import contraprova.ui.Apoio
import contraprova.ui.BotaoTexto
import contraprova.ui.Cartao
import contraprova.ui.Espacamento
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalTintas
import contraprova.ui.Molas
import contraprova.ui.Raios
import contraprova.ui.RotuloComIcone
import contraprova.ui.numero
import contraprova.ui.ouDireto

internal val FORMA_GERENTE = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 3.dp, bottomStart = 20.dp)
private val FORMA_CLIENTE = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 3.dp)

/** Fatos já impressos: a faixa preta onde as duas tintas se cruzaram. Tocar num fato abre o texto inteiro. */
@Composable
internal fun FaixaFatosRevelados(
    fatos: List<FatoOculto>,
    aberto: FatoOculto?,
    aoTocar: (FatoOculto) -> Unit,
) {
    val tintas = LocalTintas.current
    // Guarda o último fato para o texto não sumir antes de a faixa terminar de fechar.
    var ultimo by remember { mutableStateOf(aberto) }
    if (aberto != null) ultimo = aberto
    Surface(Modifier.fillMaxWidth(), color = tintas.fato, contentColor = tintas.sobreFato) {
        Column {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Espacamento.lg),
                Arrangement.spacedBy(Espacamento.sm),
                Alignment.CenterVertically,
            ) {
                Text("Fatos (${fatos.size})", style = MaterialTheme.typography.labelLarge)
                fatos.forEach { fato ->
                    val marcado = fato.id == aberto?.id
                    Surface(
                        onClick = { aoTocar(fato) },
                        modifier =
                            Modifier.semantics {
                                role = Role.Checkbox
                                selected = marcado
                            },
                        shape = RoundedCornerShape(Raios.escolha),
                        color = if (marcado) tintas.sobreFato else tintas.fato,
                        contentColor = if (marcado) tintas.fato else tintas.sobreFato,
                        border = BorderStroke(1.5.dp, tintas.sobreFato.copy(alpha = if (marcado) 1f else 0.45f)),
                    ) {
                        Text(
                            fato.descricao,
                            Modifier.widthIn(max = 220.dp).padding(horizontal = 14.dp, vertical = Espacamento.sm),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
            AnimatedVisibility(
                aberto != null,
                enter = fadeIn(Molas.fato.ouDireto()) + expandVertically(Molas.fato.ouDireto()),
                exit = fadeOut(Molas.fato.ouDireto()) + shrinkVertically(Molas.fato.ouDireto()),
            ) {
                Row(Modifier.fillMaxWidth().padding(start = Espacamento.lg, end = Espacamento.xs, bottom = Espacamento.sm)) {
                    Column(Modifier.weight(1f).padding(vertical = Espacamento.sm)) {
                        Text("Fato novo", style = MaterialTheme.typography.labelMedium)
                        Text(ultimo?.descricao.orEmpty(), style = MaterialTheme.typography.bodyLarge)
                    }
                    IconButton({ aberto?.let(aoTocar) }) { Icon(IconesContraprova.Fechar, "Fechar fato") }
                }
            }
        }
    }
}

@Composable
internal fun CartaoAberturaConversa(
    caso: Caso,
    nomePersona: String?,
) = Cartao {
    Text("Abertura da reunião", style = MaterialTheme.typography.labelLarge)
    Text(caso.empresa.nomeFantasia, style = MaterialTheme.typography.titleLarge)
    Text(
        "${caso.pedido.linha} · ${formatarReais(caso.pedido.valor)} · ${caso.pedido.prazoMeses} meses",
        style = MaterialTheme.typography.numero,
    )
    Apoio(caso.pedido.finalidade)
    Apoio(
        "Cumprimente ${nomePersona ?: "o cliente"} e abra a conversa sobre o pedido. Use Contexto acima para consultar o dossiê ou a persona sem perder seu rascunho.",
        estilo = MaterialTheme.typography.bodySmall,
    )
}

@Composable
internal fun BannerEdicaoFala(
    contexto: ContextoEdicaoMensagem,
    onCancelar: () -> Unit,
) {
    val consequencia =
        when (val descartados = contexto.turnosSeguintesDescartados) {
            0 -> "A resposta será refeita"
            1 -> "1 turno seguinte será descartado"
            else -> "$descartados turnos seguintes serão descartados"
        }
    val texto = "Editando fala ${contexto.numeroFala} · $consequencia"
    Row(
        Modifier
            .fillMaxWidth()
            .background(LocalTintas.current.azulClaro, RoundedCornerShape(Raios.papel))
            .padding(start = Espacamento.md)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = texto
            },
        Arrangement.spacedBy(Espacamento.sm),
        Alignment.CenterVertically,
    ) {
        Icon(IconesContraprova.Editar, null, Modifier.size(18.dp))
        Text(texto, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
        BotaoTexto(onCancelar) { Text("Cancelar edição") }
    }
}

/**
 * Azul é quem treina; vermelho-claro é o cliente. [voz] só vem quando a fala pode ser ouvida
 * e [onEditar], quando ela pode ser refeita.
 */
@Composable
internal fun BolhaMensagem(
    mensagem: Mensagem,
    modifier: Modifier = Modifier,
    voz: ControleVoz? = null,
    editando: Boolean = false,
    esmaecida: Boolean = false,
    numeroFala: Int? = null,
    onEditar: (() -> Unit)? = null,
) {
    val tintas = LocalTintas.current
    val doGerente = mensagem.autor == Autor.GERENTE
    BoxWithConstraints(modifier.fillMaxWidth().alpha(if (esmaecida) 0.5f else 1f)) {
        val larguraMaxima = maxWidth * 0.85f
        Column(Modifier.fillMaxWidth(), horizontalAlignment = if (doGerente) Alignment.End else Alignment.Start) {
            Surface(
                Modifier.widthIn(max = larguraMaxima).semantics(mergeDescendants = true) {
                    contentDescription = "${if (doGerente) "Gerente" else "Cliente"}: ${mensagem.texto}"
                },
                shape = if (doGerente) FORMA_GERENTE else FORMA_CLIENTE,
                color = if (doGerente) tintas.azul else tintas.vermelhoClaro,
                contentColor = if (doGerente) tintas.sobreAzul else tintas.tinta,
                border = if (doGerente && editando) BorderStroke(3.dp, tintas.fato) else null,
            ) {
                Column(Modifier.padding(horizontal = Espacamento.lg, vertical = Espacamento.md)) {
                    if (doGerente && editando) Text("Editando", style = MaterialTheme.typography.labelMedium)
                    Text(mensagem.texto, style = MaterialTheme.typography.bodyLarge)
                }
            }
            if (onEditar != null && !editando) {
                BotaoTexto(
                    onEditar,
                    Modifier.semantics { contentDescription = numeroFala?.let { "Editar fala $it" } ?: "Editar fala" },
                ) { RotuloComIcone("Editar", IconesContraprova.Editar) }
            }
            if (voz != null) {
                val lendo = voz.lendoId == mensagem.id
                Row(Modifier.heightIn(min = 48.dp), Arrangement.spacedBy(Espacamento.sm), Alignment.CenterVertically) {
                    BotaoTexto({ voz.alternarLeitura(mensagem) }) {
                        if (lendo) {
                            RotuloComIcone("Parar áudio", IconesContraprova.Parar)
                        } else {
                            RotuloComIcone("Ouvir", IconesContraprova.AltoFalante)
                        }
                    }
                    PilulaVelocidade(voz, altura = 32.dp)
                }
            }
        }
    }
}
