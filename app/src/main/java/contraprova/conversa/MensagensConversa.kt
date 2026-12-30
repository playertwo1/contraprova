package contraprova.conversa

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import contraprova.caso.Caso
import contraprova.caso.FatoOculto
import contraprova.caso.formatarReais
import contraprova.dados.VELOCIDADE_LEITURA_PADRAO
import contraprova.dados.formatarVelocidadeLeitura
import contraprova.dados.normalizarVelocidadeLeitura
import contraprova.ui.Apoio
import contraprova.ui.Balao
import contraprova.ui.BotaoTexto
import contraprova.ui.Cartao
import contraprova.ui.Escala
import contraprova.ui.Espacamento
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.Molas
import contraprova.ui.Pilula
import contraprova.ui.Raios
import contraprova.ui.RotuloComIcone
import contraprova.ui.archivo
import contraprova.ui.numero
import contraprova.ui.ouDireto

internal val FORMA_GERENTE = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 3.dp, bottomStart = 20.dp)

/** Fatos já impressos: a faixa preta onde as duas tintas se cruzaram. Tocar abre todos por inteiro. */
@Composable
internal fun FaixaFatosRevelados(
    fatos: List<FatoOculto>,
    aberto: Boolean,
    aoAlternar: () -> Unit,
) {
    val tintas = LocalTintas.current
    val rotuloContagem = if (fatos.size == 1) "1 fato: " else "${fatos.size} fatos: "
    val resumo =
        remember(fatos) {
            buildAnnotatedString {
                withStyle(Escala.apoio.copy(fontFamily = archivo(680)).toSpanStyle()) {
                    append(rotuloContagem)
                }
                append(fatos.joinToString(", ") { it.descricao })
            }
        }
    Surface(Modifier.fillMaxWidth(), color = tintas.fato, contentColor = tintas.sobreFato) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClick = aoAlternar)
                    .heightIn(min = 48.dp)
                    .padding(horizontal = MARGEM_TELA, vertical = 12.dp),
                Arrangement.spacedBy(18.dp),
                Alignment.CenterVertically,
            ) {
                Text(
                    resumo,
                    Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = Escala.apoio,
                )
                Icon(
                    if (aberto) IconesContraprova.Fechar else IconesContraprova.SetaDireita,
                    contentDescription = if (aberto) "Fechar fatos" else "Ver fatos descobertos",
                    Modifier.size(20.dp),
                )
            }
            AnimatedVisibility(
                aberto,
                enter = fadeIn(Molas.fato.ouDireto()) + expandVertically(Molas.fato.ouDireto()),
                exit = fadeOut(Molas.fato.ouDireto()) + shrinkVertically(Molas.fato.ouDireto()),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = MARGEM_TELA, end = MARGEM_TELA, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    fatos.forEach { fato ->
                        Text("• ${fato.descricao}", style = Escala.corpo)
                    }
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
        "Cumprimente ${nomePersona ?: "o cliente"} e abra a conversa sobre o pedido. Abra Mais opções acima para consultar o dossiê ou a persona sem perder seu rascunho.",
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
        val larguraMaxima = (maxWidth * 0.85f).coerceAtMost(310.dp)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = if (doGerente) Alignment.End else Alignment.Start) {
            val modificadorBalao =
                Modifier.semantics(mergeDescendants = true) {
                    contentDescription = "${if (doGerente) "Gerente" else "Cliente"}: ${mensagem.texto}"
                }
            if (doGerente && editando) {
                Surface(
                    modificadorBalao,
                    shape = FORMA_GERENTE,
                    color = tintas.azul,
                    contentColor = tintas.sobreAzul,
                    border = BorderStroke(3.dp, tintas.fato),
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) {
                        Text("Editando", style = MaterialTheme.typography.labelMedium)
                        Text(mensagem.texto, style = Escala.corpo)
                    }
                }
            } else {
                Balao(meu = doGerente, modifier = modificadorBalao, larguraMaxima = larguraMaxima) {
                    Text(mensagem.texto, style = Escala.corpo)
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

/** Mostra a velocidade de leitura e passa para a próxima ao toque. */
@Composable
internal fun PilulaVelocidade(
    voz: ControleVoz,
    altura: androidx.compose.ui.unit.Dp = 48.dp,
) {
    val rotulo = formatarVelocidadeLeitura(voz.velocidade)
    Pilula(
        rotulo,
        voz::alternarVelocidade,
        Modifier.semantics { contentDescription = "Velocidade de leitura $rotulo" },
        marcada = normalizarVelocidadeLeitura(voz.velocidade) != VELOCIDADE_LEITURA_PADRAO,
        altura = altura,
    )
}
