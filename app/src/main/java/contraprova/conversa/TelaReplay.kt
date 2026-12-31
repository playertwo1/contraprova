package contraprova.conversa

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import contraprova.ui.Apoio
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoTexto
import contraprova.ui.Escala
import contraprova.ui.Espacamento
import contraprova.ui.Etiqueta
import contraprova.ui.Fio
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.ParDeBotoes
import contraprova.ui.Secao
import contraprova.ui.Tela
import contraprova.ui.TopoTela
import contraprova.ui.archivo
import java.util.UUID

/** Resumo da mudança de confiança associada a uma fala do gerente ou do cliente no replay. */
internal data class ResumoMudancaReplay(
    val titulo: String,
    val detalhe: String,
    val mensagemGerenteId: String,
    val indiceFalaGerente: Int,
)

/** Encontra e resume a mudança de confiança ligada à fala, sem dependência de Compose. */
internal fun resumoMudancaConfianca(
    sessao: SessaoConversa,
    mensagemId: String,
): ResumoMudancaReplay? {
    val mudanca =
        sessao.mudancasConfianca.firstOrNull {
            it.mensagemGerenteId == mensagemId || it.mensagemClienteId == mensagemId
        } ?: return null
    val gerente = sessao.mensagens.firstOrNull { it.id == mudanca.mensagemGerenteId && it.autor == Autor.GERENTE } ?: return null
    val indiceGerente = sessao.mensagens.takeWhile { it.id != gerente.id }.count { it.autor == Autor.GERENTE } + 1
    val gerenteAtual = mudanca.mensagemGerenteId == mensagemId
    val direcao =
        when {
            mudanca.para > mudanca.de -> "subiu"
            mudanca.para < mudanca.de -> "caiu"
            else -> "ficou estável"
        }
    val efeito =
        when {
            mudanca.para > mudanca.de -> "elevou"
            mudanca.para < mudanca.de -> "reduziu"
            else -> "manteve"
        }
    val contexto = if (gerenteAtual) "Esta fala $efeito a confiança do cliente" else "Após sua fala #$indiceGerente"
    val detalhe = listOfNotNull(contexto, mudanca.motivo.takeIf { it.isNotBlank() }).joinToString(" · ")
    return ResumoMudancaReplay(
        titulo = "Confiança $direcao (${mudanca.de}→${mudanca.para})",
        detalhe = detalhe,
        mensagemGerenteId = mudanca.mensagemGerenteId,
        indiceFalaGerente = indiceGerente,
    )
}

/** Pesos proporcionais ao tamanho (em palavras, mínimo 1) para a coluna lateral de falas do replay. */
internal fun pesosBlocosReplay(mensagens: List<Mensagem>): List<Float> = mensagens.map { mensagem -> contarPalavras(mensagem.texto).coerceAtLeast(1).toFloat() }

/** Linha do ritmo no replay, por exemplo "Ritmo: 42 s · 128 palavras por minuto · 2 pausas". */
internal fun textoRitmo(ritmo: RitmoFala): String {
    val partes = mutableListOf("Ritmo: ${ritmo.duracaoMs / 1000} s")
    ritmo.palavrasPorMinuto?.let { partes += "$it palavras por minuto" }
    partes +=
        when (ritmo.pausas) {
            0 -> "sem pausas"
            1 -> "1 pausa"
            else -> "${ritmo.pausas} pausas"
        }
    return partes.joinToString(" · ")
}

@Composable
fun TelaReplay(
    sessao: SessaoConversa,
    onRepetir: (SessaoConversa) -> Unit = {},
    mensagemDestacadaId: String? = null,
    onVoltar: () -> Unit,
) {
    BackHandler(onBack = onVoltar)
    val tintas = LocalTintas.current
    val mensagens = sessao.mensagens
    val indiceInicial =
        remember(sessao.id, mensagemDestacadaId, mensagens) {
            val achado = mensagemDestacadaId?.let { id -> mensagens.indexOfFirst { it.id == id } } ?: -1
            if (achado >= 0) achado else 0
        }
    var indiceAtual by rememberSaveable(sessao.id, mensagemDestacadaId) { mutableIntStateOf(indiceInicial) }
    val indiceSeguro = if (mensagens.isEmpty()) 0 else indiceAtual.coerceIn(0, mensagens.lastIndex)

    val resumoEntrega = remember(sessao) { sessao.resumoEntregaEfetivo() }
    val entregaPorMensagem = remember(resumoEntrega) { resumoEntrega.entregasPorTurno.associateBy { it.mensagemId } }
    val pesos = remember(mensagens) { pesosBlocosReplay(mensagens) }
    val subtituloTopo =
        remember(sessao.persona?.nome, sessao.avaliacao?.total, sessao.ehEncontro, sessao.situacaoId) {
            val nome = sessao.persona?.nome ?: "Cliente"
            val situacaoNome = if (sessao.ehEncontro) situacaoEncontro(sessao.situacaoId)?.nome else null
            val base = if (situacaoNome != null) "$nome · $situacaoNome" else nome
            sessao.avaliacao?.total?.let { "$base, $it de 100" } ?: base
        }

    Tela(
        cor = tintas.papel,
        rolagem = null,
        topo = {
            TopoTela(
                titulo = "Replay",
                subtitulo = subtituloTopo,
                onVoltar = onVoltar,
            )
        },
        rodape =
            if (mensagens.isNotEmpty()) {
                {
                    ParDeBotoes {
                        BotaoContorno(
                            onClick = { if (indiceSeguro > 0) indiceAtual = indiceSeguro - 1 },
                            modifier = Modifier.weight(1f),
                            enabled = indiceSeguro > 0,
                        ) { Text("Anterior") }
                        Botao(
                            onClick = { if (indiceSeguro < mensagens.lastIndex) indiceAtual = indiceSeguro + 1 },
                            modifier = Modifier.weight(1f),
                            enabled = indiceSeguro < mensagens.lastIndex,
                        ) { Text("Próxima fala") }
                    }
                }
            } else {
                null
            },
    ) {
        if (mensagens.isEmpty()) {
            Box(
                Modifier.weight(1f).fillMaxWidth().padding(MARGEM_TELA),
                contentAlignment = Alignment.Center,
            ) {
                Apoio("Nenhuma fala registrada nesta conversa.")
            }
        } else {
            val atual = mensagens[indiceSeguro]
            val entrega = if (atual.autor == Autor.GERENTE) entregaPorMensagem[atual.id] else null
            val comentarios =
                remember(sessao.avaliacao, atual.id) {
                    sessao.avaliacao
                        ?.comentarios
                        ?.filter { it.mensagemId == atual.id }
                        .orEmpty()
                }
            val minha = atual.autor == Autor.GERENTE
            val palavrasAtual = remember(atual.texto) { contarPalavras(atual.texto) }
            val ehMaiorFala = resumoEntrega.maiorTurno?.mensagemId == atual.id

            Row(Modifier.weight(1f).fillMaxWidth()) {
                Column(
                    Modifier
                        .width(54.dp)
                        .fillMaxHeight()
                        .padding(start = MARGEM_TELA, top = 4.dp, bottom = 8.dp)
                        // O leitor de tela lê a fala antes do índice lateral.
                        .semantics {
                            isTraversalGroup = true
                            traversalIndex = 1f
                        },
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    mensagens.forEachIndexed { indice, mensagem ->
                        val selecionada = indice == indiceSeguro
                        val corBloco = if (mensagem.autor == Autor.GERENTE) tintas.azul else tintas.vermelho
                        val quem = if (mensagem.autor == Autor.GERENTE) "você" else "cliente"
                        val palavras = contarPalavras(mensagem.texto)
                        val mudanca = resumoMudancaConfianca(sessao, mensagem.id)
                        Box(
                            Modifier
                                .weight(pesos[indice])
                                .fillMaxWidth()
                                .alpha(if (selecionada) 1f else 0.32f)
                                .background(corBloco)
                                .clickable(
                                    onClickLabel = "Ir para fala ${indice + 1}",
                                    role = Role.Tab,
                                ) { indiceAtual = indice }
                                .semantics {
                                    selected = selecionada
                                    contentDescription =
                                        buildString {
                                            append("Fala ${indice + 1} de ${mensagens.size}, $quem, ${formatarPalavras(palavras)}")
                                            mudanca?.let { append(". ${it.titulo}. ${it.detalhe}") }
                                        }
                                },
                        )
                    }
                }

                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(key(atual.id) { rememberScrollState() })
                        .padding(start = 14.dp, end = MARGEM_TELA, top = 4.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    val rotuloFala =
                        buildString {
                            append("Fala ${indiceSeguro + 1} de ${mensagens.size}")
                            if (ehMaiorFala) {
                                append(". Sua maior, com ${formatarPalavras(palavrasAtual)}")
                            } else {
                                append(" · ")
                                append(if (atual.autor == Autor.GERENTE) "Você" else (sessao.persona?.nome ?: "Cliente"))
                            }
                        }
                    Text(rotuloFala, color = tintas.tinta2, style = Escala.apoio)

                    Text(
                        "“${atual.texto}”",
                        style =
                            Escala.corpo.copy(
                                fontFamily = archivo(520),
                                fontSize = 23.sp,
                                lineHeight = 32.sp,
                            ),
                    )

                    resumoMudancaConfianca(sessao, atual.id)?.let { mudanca ->
                        Etiqueta(mudanca.titulo)
                        Apoio(mudanca.detalhe, estilo = Escala.apoio)
                        if (atual.autor == Autor.CLIENTE) {
                            BotaoTexto(
                                onClick = {
                                    val indiceGerente = mensagens.indexOfFirst { it.id == mudanca.mensagemGerenteId }
                                    if (indiceGerente >= 0) indiceAtual = indiceGerente
                                },
                                modifier =
                                    Modifier.semantics {
                                        contentDescription = "Ir para fala ${mudanca.indiceFalaGerente} do gerente, que causou: ${mudanca.titulo}"
                                    },
                            ) { Text("Ver fala do gerente #${mudanca.indiceFalaGerente}") }
                        }
                    }

                    if (entrega?.alertaMonologo == true) {
                        Etiqueta("Monólogo longo · ${formatarDetalheEntregaTurno(entrega)}")
                    }
                    atual.ritmo?.let { Text(textoRitmo(it), color = tintas.tinta2, style = Escala.apoio) }
                    entrega?.let { turno ->
                        textoViciosTurno(turno)?.let { linhaVicios ->
                            Apoio(linhaVicios, estilo = Escala.apoio)
                        }
                    }

                    comentarios.forEach { comentario ->
                        Fio()
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Secao(
                                when (comentario.tipo) {
                                    TipoComentario.PONTO_FORTE -> "Ponto forte"
                                    TipoComentario.PONTO_FRACO -> "Dava para melhorar"
                                    TipoComentario.NEUTRO -> "Observação"
                                },
                            )
                            Text(comentario.texto, style = Escala.corpo)
                            comentario.reescrita?.takeIf { it.isNotBlank() }?.let { reescrita ->
                                Surface(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(top = 6.dp)
                                            .semantics { contentDescription = "Como poderia ser: $reescrita" },
                                    shape = FORMA_GERENTE,
                                    color = tintas.azulClaro,
                                    contentColor = tintas.tinta,
                                ) {
                                    Text(
                                        reescrita,
                                        Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                                        style = Escala.corpo.copy(fontSize = 17.sp),
                                    )
                                }
                            }
                        }
                    }

                    // Depois da última resposta que a paciência do nível permite não há o que repetir.
                    val paciencia = sessao.regras?.paciencia
                    val temFalaSobrando =
                        minha || paciencia == null || mensagens.take(indiceSeguro + 1).count { it.autor == Autor.GERENTE } < paciencia
                    if (!temFalaSobrando) return@Column
                    BotaoContorno(
                        onClick = {
                            val novoId = UUID.randomUUID().toString()
                            val agora = System.currentTimeMillis()
                            val nova = if (minha) trocarFala(sessao, atual.id, novoId, agora) else repetirAPartirDe(sessao, atual.id, novoId, agora)
                            nova?.let(onRepetir)
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = Espacamento.xs),
                    ) { Text(if (minha) "Trocar esta fala e seguir" else "Repetir a partir daqui") }
                }
            }
        }
    }
}
