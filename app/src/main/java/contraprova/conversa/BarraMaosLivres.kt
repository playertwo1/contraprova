package contraprova.conversa

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import contraprova.ia.ErroIa
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoTexto
import contraprova.ui.Escala
import contraprova.ui.Espacamento
import contraprova.ui.Fileira
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalAnimacoes
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.Molas
import contraprova.ui.ParDeBotoes
import contraprova.ui.Pilula
import contraprova.ui.Raios
import contraprova.ui.RotuloComIcone
import contraprova.ui.Tela
import contraprova.ui.TopoTela
import contraprova.ui.archivo
import contraprova.ui.ouDireto
import kotlin.math.PI
import kotlin.math.sin

internal fun textoEstadoMaosLivres(
    estado: EstadoMaosLivres,
    primeiroNomeCliente: String,
    restanteContagemMs: Long = DURACAO_CONTAGEM_ENVIO_MS,
): String =
    when (estado) {
        EstadoMaosLivres.CLIENTE_FALANDO -> "$primeiroNomeCliente está falando"
        EstadoMaosLivres.CLIENTE_PENSANDO -> "$primeiroNomeCliente está pensando"
        EstadoMaosLivres.OUVINDO -> "Sua vez, pode falar"
        EstadoMaosLivres.CONTAGEM_ENVIO -> "Enviando em ${segundosRestantesContagem(restanteContagemMs)}s"
        EstadoMaosLivres.PAUSADO -> "Pausado"
    }

/** Tela dividida do modo mãos livres: vermelho para o cliente em cima, azul para você embaixo. */
@Composable
internal fun TelaMaosLivres(
    sessao: SessaoConversa,
    limiteFalas: Int,
    voz: ControleVoz,
    transcricao: String,
    erro: ErroIa?,
    onTentarDeNovo: () -> Unit,
    onCancelarTurno: () -> Unit,
) {
    val tintas = LocalTintas.current
    val nomeCliente = sessao.persona?.nome ?: "Cliente"
    val primeiroNome =
        remember(nomeCliente) {
            nomeCliente
                .trim()
                .split(Regex("\\s+"))
                .firstOrNull()
                ?.takeIf { it.isNotEmpty() } ?: "Cliente"
        }
    val falas = falasDoGerente(sessao)
    val ultimaFalaCliente = remember(sessao.mensagens) { sessao.mensagens.lastOrNull { it.autor == Autor.CLIENTE }?.texto }
    val animacoes = LocalAnimacoes.current
    val estado = voz.estado

    val fracaoAlvo =
        when (estado) {
            EstadoMaosLivres.CLIENTE_FALANDO, EstadoMaosLivres.CLIENTE_PENSANDO -> 0.50f
            EstadoMaosLivres.OUVINDO, EstadoMaosLivres.CONTAGEM_ENVIO -> 0.28f
            EstadoMaosLivres.PAUSADO -> 0.40f
        }
    val fracao by animateFloatAsState(fracaoAlvo, Molas.voz.ouDireto(), label = "fronteiraVoz")

    val amplitudeAlvoDp =
        if (!animacoes) {
            0f
        } else {
            when (estado) {
                EstadoMaosLivres.CLIENTE_FALANDO, EstadoMaosLivres.OUVINDO -> 14f
                EstadoMaosLivres.CLIENTE_PENSANDO, EstadoMaosLivres.CONTAGEM_ENVIO -> 5f
                EstadoMaosLivres.PAUSADO -> 0f
            }
        }
    val amplitudeDp by animateFloatAsState(amplitudeAlvoDp, Molas.voz.ouDireto(), label = "amplitudeOnda")
    val fase =
        if (animacoes && amplitudeAlvoDp > 0f) {
            rememberInfiniteTransition(label = "ondaVoz")
                .animateFloat(
                    initialValue = 0f,
                    targetValue = (PI * 2.0).toFloat(),
                    animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
                    label = "faseOnda",
                ).value
        } else {
            0f
        }

    Tela(
        cor = tintas.azul,
        corTopo = tintas.vermelho,
        corRodape = tintas.azul,
        rolagem = null,
        topo = {
            TopoTela(
                titulo = nomeCliente,
                onVoltar = voz::sairParaTeclado,
                iconeVoltar = IconesContraprova.Fechar,
                descricaoVoltar = "Sair do modo mãos livres",
            ) {
                Text(
                    "$falas de $limiteFalas falas",
                    Modifier.padding(end = 10.dp),
                    style = Escala.apoio,
                )
            }
        },
    ) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val alturaTotal = maxHeight
            val alturaVermelha = (alturaTotal * fracao).coerceAtLeast(96.dp)
            val alturaAzul = (alturaTotal - alturaVermelha).coerceAtLeast(220.dp)
            val clienteComDestaque = estado == EstadoMaosLivres.CLIENTE_FALANDO || estado == EstadoMaosLivres.CLIENTE_PENSANDO
            val fonteFalaCliente = if (clienteComDestaque) 34.sp else 21.sp
            val alturaLinhaCliente = if (clienteComDestaque) 38.sp else 25.sp

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(alturaVermelha + 32.dp)
                    .background(tintas.vermelho),
            ) {
                CompositionLocalProvider(LocalContentColor provides tintas.sobreVermelho) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .height(alturaVermelha)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = MARGEM_TELA, vertical = 16.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            ultimaFalaCliente ?: "Fale para iniciar a conversa com $primeiroNome.",
                            style =
                                Escala.titulo1.copy(
                                    fontFamily = archivo(if (clienteComDestaque) 720 else 560, 92f),
                                    fontSize = fonteFalaCliente,
                                    lineHeight = alturaLinhaCliente,
                                ),
                        )
                    }
                }
            }

            val caminhoOnda = remember { Path() }
            Canvas(Modifier.fillMaxSize().clearAndSetSemantics {}) {
                val baseY = (size.height * fracao).coerceIn(96.dp.toPx(), size.height - 220.dp.toPx())
                val ampPx = amplitudeDp.dp.toPx()
                if (ampPx < 0.5f) {
                    drawRect(
                        color = tintas.azul,
                        topLeft = Offset(0f, baseY),
                        size = Size(size.width, size.height - baseY),
                    )
                } else {
                    caminhoOnda.reset()
                    caminhoOnda.moveTo(0f, baseY)
                    val passos = 64
                    val dx = size.width / passos
                    for (i in 0..passos) {
                        val x = i * dx
                        val t = x / size.width
                        val envoltoria = sin(t * PI.toFloat())
                        val xDp = x / density
                        val deslocamento =
                            (sin(xDp * 0.045f + fase) + 0.6f * sin(xDp * 0.021f - fase * 1.4f)) * ampPx * envoltoria
                        caminhoOnda.lineTo(x, baseY + deslocamento)
                    }
                    caminhoOnda.lineTo(size.width, size.height)
                    caminhoOnda.lineTo(0f, size.height)
                    caminhoOnda.close()
                    drawPath(caminhoOnda, tintas.azul)
                }
            }

            CompositionLocalProvider(LocalContentColor provides tintas.sobreAzul) {
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(alturaAzul)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                        .padding(start = MARGEM_TELA, end = MARGEM_TELA, top = 28.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val rotuloEstado by remember(voz, primeiroNome) {
                        derivedStateOf { textoEstadoMaosLivres(voz.estado, primeiroNome, voz.restanteContagemMs) }
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            rotuloEstado,
                            style = Escala.titulo3.copy(fontFamily = archivo(640)),
                        )
                        val temTranscricao = transcricao.isNotBlank() && (estado == EstadoMaosLivres.OUVINDO || estado == EstadoMaosLivres.CONTAGEM_ENVIO)
                        val detalhe = if (temTranscricao) transcricao else instrucaoMaosLivres(estado)
                        if (detalhe.isNotEmpty()) {
                            Text(
                                detalhe,
                                maxLines = if (temTranscricao) 4 else 2,
                                overflow = TextOverflow.Ellipsis,
                                style =
                                    if (temTranscricao) {
                                        Escala.titulo2.copy(fontFamily = archivo(640), fontSize = 24.sp, lineHeight = 29.sp)
                                    } else {
                                        Escala.corpo
                                    },
                            )
                        }
                    }

                    when (estado) {
                        EstadoMaosLivres.CONTAGEM_ENVIO ->
                            LinearProgressIndicator(
                                progress = { progressoContagemEnvio(voz.restanteContagemMs, voz.duracaoContagemMs) },
                                modifier = Modifier.fillMaxWidth().height(6.dp),
                                color = tintas.sobreAzul,
                                trackColor = tintas.sobreAzul.copy(alpha = 0.28f),
                            )
                        EstadoMaosLivres.CLIENTE_PENSANDO ->
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(6.dp),
                                color = tintas.sobreAzul,
                                trackColor = tintas.sobreAzul.copy(alpha = 0.28f),
                            )
                        else -> Unit
                    }

                    voz.aviso?.let { aviso ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(tintas.sobreAzul.copy(alpha = 0.14f), RoundedCornerShape(Raios.papel))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .semantics { liveRegion = LiveRegionMode.Assertive },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(aviso, Modifier.weight(1f), style = Escala.apoio)
                            BotaoTexto(voz::fecharAviso, cor = tintas.sobreAzul) { Text("Fechar") }
                        }
                    }
                    erro?.let {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(tintas.sobreAzul.copy(alpha = 0.14f), RoundedCornerShape(Raios.papel))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(it.message ?: "Não foi possível enviar a fala.", Modifier.weight(1f), style = Escala.apoio)
                            BotaoTexto(onTentarDeNovo, cor = tintas.sobreAzul) { Text("Tentar de novo") }
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    when (estado) {
                        EstadoMaosLivres.CLIENTE_FALANDO ->
                            BotaoPrincipalVoz("Interromper e falar", IconesContraprova.Microfone, voz::interromperEFalar)
                        EstadoMaosLivres.PAUSADO ->
                            BotaoPrincipalVoz("Retomar", IconesContraprova.Microfone, voz::retomar)
                        EstadoMaosLivres.OUVINDO ->
                            BotaoPrincipalVoz("Pausar", IconesContraprova.Pausar) { voz.pausar() }
                        EstadoMaosLivres.CONTAGEM_ENVIO ->
                            ParDeBotoes {
                                BotaoContorno(
                                    onClick = voz::editarContagem,
                                    modifier = Modifier.weight(1f),
                                    cor = tintas.sobreAzul,
                                ) { Text("Editar") }
                                BotaoContorno(
                                    onClick = voz::cancelarContagem,
                                    modifier = Modifier.weight(1f),
                                    cor = tintas.sobreAzul,
                                ) { Text("Cancelar") }
                            }
                        EstadoMaosLivres.CLIENTE_PENSANDO ->
                            BotaoContorno(
                                onClick = onCancelarTurno,
                                modifier = Modifier.fillMaxWidth(),
                                cor = tintas.sobreAzul,
                            ) { Text("Cancelar") }
                    }

                    Row(
                        Modifier.fillMaxWidth(),
                        Arrangement.SpaceEvenly,
                        Alignment.CenterVertically,
                    ) {
                        if (estado != EstadoMaosLivres.PAUSADO && estado != EstadoMaosLivres.OUVINDO) {
                            BotaoTexto({ voz.pausar() }, cor = tintas.sobreAzul) {
                                RotuloComIcone("Pausar", IconesContraprova.Pausar)
                            }
                        }
                        BotaoTexto(voz::sairParaTeclado, cor = tintas.sobreAzul) {
                            RotuloComIcone("Teclado", IconesContraprova.Teclado)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BotaoPrincipalVoz(
    rotulo: String,
    icone: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    val tintas = LocalTintas.current
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = tintas.sobreAzul, contentColor = tintas.sobreVermelho),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
    ) {
        Icon(icone, contentDescription = null, Modifier.size(20.dp))
        Spacer(Modifier.size(Espacamento.sm))
        Text(rotulo, style = Escala.botao)
    }
}

/** Versão compacta usada quando a tela é baixa demais (celular deitado) para dividir em cima/embaixo. */
@Composable
internal fun BarraModoMaosLivres(
    voz: ControleVoz,
    transcricao: String,
    compacta: Boolean,
    onCancelarTurno: () -> Unit,
) {
    val estado = voz.estado
    val tintas = LocalTintas.current
    val corVez =
        when (estado) {
            EstadoMaosLivres.PAUSADO -> tintas.fio
            EstadoMaosLivres.CLIENTE_PENSANDO, EstadoMaosLivres.CLIENTE_FALANDO -> tintas.vermelho
            EstadoMaosLivres.OUVINDO, EstadoMaosLivres.CONTAGEM_ENVIO -> tintas.azul
        }
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Raios.campo),
        color = tintas.papel,
        border = BorderStroke(2.dp, corVez),
    ) {
        if (compacta) {
            Column {
                Row(
                    Modifier.padding(horizontal = Espacamento.md, vertical = 6.dp),
                    Arrangement.spacedBy(Espacamento.sm),
                    Alignment.CenterVertically,
                ) {
                    RotuloVez(voz, Modifier.weight(1f), maxLines = 1)
                    when (estado) {
                        EstadoMaosLivres.CLIENTE_FALANDO -> Pilula("Interromper e falar", voz::interromperEFalar)
                        EstadoMaosLivres.PAUSADO -> Pilula("Retomar", voz::retomar)
                        else -> Pilula("Pausar", { voz.pausar() })
                    }
                    Pilula("Teclado", voz::sairParaTeclado, icone = IconesContraprova.Teclado)
                }
                AndamentoVez(voz)
            }
        } else {
            Column(Modifier.padding(Espacamento.lg), verticalArrangement = Arrangement.spacedBy(Espacamento.md)) {
                RotuloVez(voz, Modifier.fillMaxWidth())
                AndamentoVez(voz)
                val temTranscricao = transcricao.isNotBlank()
                val previa = if (temTranscricao) transcricao else instrucaoMaosLivres(estado)
                if (previa.isNotEmpty()) {
                    Text(previa, color = if (temTranscricao) tintas.tinta else tintas.tinta2, style = MaterialTheme.typography.bodyMedium)
                }
                Fileira {
                    when (estado) {
                        EstadoMaosLivres.CONTAGEM_ENVIO -> {
                            BotaoContorno(voz::editarContagem) { Text("Editar") }
                            BotaoContorno(voz::cancelarContagem) { Text("Cancelar") }
                        }
                        EstadoMaosLivres.CLIENTE_FALANDO ->
                            Botao(voz::interromperEFalar) { RotuloComIcone("Interromper e falar", IconesContraprova.Microfone) }
                        EstadoMaosLivres.CLIENTE_PENSANDO -> BotaoContorno(onCancelarTurno) { Text("Cancelar") }
                        EstadoMaosLivres.PAUSADO -> Botao(voz::retomar) { RotuloComIcone("Retomar", IconesContraprova.Microfone) }
                        EstadoMaosLivres.OUVINDO -> Unit
                    }
                    if (estado != EstadoMaosLivres.PAUSADO) BotaoContorno({ voz.pausar() }) { Text("Pausar") }
                    BotaoTexto(voz::sairParaTeclado) { RotuloComIcone("Teclado", IconesContraprova.Teclado) }
                }
            }
        }
    }
}

@Composable
private fun RotuloVez(
    voz: ControleVoz,
    modifier: Modifier,
    maxLines: Int = Int.MAX_VALUE,
) {
    val rotulo by remember(voz) { derivedStateOf { rotuloEstadoMaosLivres(voz.estado, voz.restanteContagemMs) } }
    val icone =
        when (voz.estado) {
            EstadoMaosLivres.OUVINDO, EstadoMaosLivres.CONTAGEM_ENVIO -> IconesContraprova.Microfone
            EstadoMaosLivres.CLIENTE_PENSANDO -> IconesContraprova.Relogio
            EstadoMaosLivres.CLIENTE_FALANDO -> IconesContraprova.AltoFalante
            EstadoMaosLivres.PAUSADO -> IconesContraprova.Pausar
        }
    Row(
        modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(Espacamento.sm),
        Alignment.CenterVertically,
    ) {
        Icon(icone, contentDescription = null, Modifier.size(20.dp))
        Text(rotulo, maxLines = maxLines, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun AndamentoVez(voz: ControleVoz) {
    val tintas = LocalTintas.current
    val modifier = Modifier.fillMaxWidth().height(6.dp)
    when (voz.estado) {
        EstadoMaosLivres.CONTAGEM_ENVIO ->
            LinearProgressIndicator(
                progress = { progressoContagemEnvio(voz.restanteContagemMs, voz.duracaoContagemMs) },
                modifier = modifier,
                color = tintas.azul,
                trackColor = tintas.fio,
            )
        EstadoMaosLivres.CLIENTE_PENSANDO -> LinearProgressIndicator(modifier, tintas.vermelho, tintas.fio)
        else -> Unit
    }
}

private fun instrucaoMaosLivres(estado: EstadoMaosLivres): String =
    when (estado) {
        EstadoMaosLivres.OUVINDO -> "Fale naturalmente em português (pt-BR)…"
        EstadoMaosLivres.CLIENTE_PENSANDO -> "Aguardando a resposta…"
        EstadoMaosLivres.CLIENTE_FALANDO -> "Para responder antes do fim, toque em interromper."
        EstadoMaosLivres.PAUSADO -> "Toque em Retomar ou mude para o teclado."
        EstadoMaosLivres.CONTAGEM_ENVIO -> ""
    }
