package contraprova.conversa

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import contraprova.caso.Caso
import contraprova.dados.VELOCIDADE_LEITURA_PADRAO
import contraprova.dados.normalizarVelocidadeLeitura
import contraprova.progresso.RegistrarTempoAtivo
import contraprova.ui.Apoio
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoTexto
import contraprova.ui.DialogoConfirmacao
import contraprova.ui.Espacamento
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalTintas
import contraprova.ui.Molas
import contraprova.ui.PainelErroIa
import contraprova.ui.Raios
import contraprova.ui.Registrando
import contraprova.ui.ouDireto

@Composable
fun TelaConversa(
    caso: Caso,
    inicial: SessaoConversa,
    cliente: ClienteVirtual,
    arquivo: ArquivoConversas,
    onSessao: (SessaoConversa) -> Unit,
    onAvaliar: (SessaoConversa) -> Unit,
    onVoltar: () -> Unit,
    onSecundaria: (() -> Unit)? = null,
    treinadorIa: TreinadorConversa? = null,
    reconhecedorVoz: ReconhecedorVoz? = null,
    leitorVoz: LeitorVoz? = null,
    consentimentoVozInicial: Boolean? = null,
    permissaoAudioInicial: Boolean? = null,
    velocidadeLeituraInicial: Float = VELOCIDADE_LEITURA_PADRAO,
    onAlterarVelocidadeLeitura: (Float) -> Unit = {},
    duracaoContagemEnvioMs: Long = DURACAO_CONTAGEM_ENVIO_MS,
    atrasoReaberturaMicrofoneMs: Long = ATRASO_REABERTURA_MICROFONE_MS,
) {
    val fabrica =
        remember(caso, inicial.id, cliente, arquivo, treinadorIa) {
            viewModelFactory {
                initializer {
                    ConversaViewModel(caso, inicial, cliente, arquivo, treinadorIa = treinadorIa, salvo = createSavedStateHandle())
                }
            }
        }
    val modelo = viewModel<ConversaViewModel>(key = "conversa-${inicial.id}", factory = fabrica)
    // O ViewModel sobrevive à recriação; o callback da tela não: registra ao entrar e solta ao sair.
    DisposableEffect(modelo, onSessao) {
        modelo.definirAoSessao(onSessao)
        onDispose { modelo.definirAoSessao(null) }
    }
    val estado by modelo.estado.collectAsState()
    val sessao = estado.sessao

    val contexto = LocalContext.current
    val reconhecedor = remember(reconhecedorVoz, contexto) { reconhecedorVoz ?: ReconhecedorVozAndroid(contexto) }
    val leitor = remember(leitorVoz, contexto) { leitorVoz ?: LeitorVozAndroid(contexto) }
    DisposableEffect(reconhecedor, leitor) {
        onDispose {
            reconhecedor.liberar()
            leitor.liberar()
        }
    }
    val leituraAutomatica = rememberSaveable(inicial.id) { mutableStateOf(false) }
    val aoMudarVelocidade by rememberUpdatedState(onAlterarVelocidadeLeitura)
    val voz =
        remember(modelo, reconhecedor, leitor, duracaoContagemEnvioMs) {
            ControleVoz(
                contexto = contexto,
                modelo = modelo,
                limiteFalas = cliente.limiteFalas,
                reconhecedor = reconhecedor,
                leitor = leitor,
                consentimentoInicial = consentimentoVozInicial,
                permissaoInicial = permissaoAudioInicial,
                duracaoContagemMs = duracaoContagemEnvioMs,
                velocidadeInicial = normalizarVelocidadeLeitura(velocidadeLeituraInicial),
                leituraAutomaticaSalva = leituraAutomatica,
                aoMudarVelocidade = { aoMudarVelocidade(it) },
            )
        }
    LaunchedEffect(voz, velocidadeLeituraInicial) { voz.velocidade = normalizarVelocidadeLeitura(velocidadeLeituraInicial) }

    var mostrarContexto by rememberSaveable(inicial.id) { mutableStateOf(false) }
    var abaContexto by rememberSaveable(inicial.id) { mutableStateOf(AbaContextoConversa.DOSSIE) }
    var fatoSelecionadoId by rememberSaveable(inicial.id) { mutableStateOf<String?>(null) }
    var confirmarAvaliacao by rememberSaveable(inicial.id) { mutableStateOf(false) }
    var confirmarReenvioEdicao by rememberSaveable(inicial.id) { mutableStateOf(false) }

    val fatosRevelados = remember(caso.fatosOcultos, sessao.fatosRevelados) { resolverFatosRevelados(caso, sessao.fatosRevelados) }
    val fatoSelecionado = remember(fatosRevelados, fatoSelecionadoId) { fatosRevelados.find { it.id == fatoSelecionadoId } }
    val numerosFalas =
        remember(sessao.mensagens) {
            sessao.mensagens
                .filter { it.autor == Autor.GERENTE }
                .withIndex()
                .associate { (indice, fala) -> fala.id to indice + 1 }
        }
    val fechado = sessao.fechada(cliente.limiteFalas)
    val edicao = remember(sessao, estado.editandoMensagemId) { estado.edicao() }
    val mostrarCompositor = !fechado || edicao != null

    // Celular deitado tem pouca altura: cabeçalho e ações ficam em uma linha só para sobrar espaço para as mensagens.
    val telaBaixa = LocalConfiguration.current.screenHeightDp < 480
    // Deitado com o teclado aberto sobram uns 120 dp: ficam só o campo e Enviar, e o resto da parte de baixo rola.
    var semEspaco by remember { mutableStateOf(false) }
    val alturaMinima = with(LocalDensity.current) { 200.dp.roundToPx() }

    fun enviarMensagem() {
        voz.antesDeEnviar()
        modelo.enviar()
    }

    fun iniciarEdicao(mensagemId: String) {
        if (voz.maosLivres) voz.sairParaTeclado()
        voz.interromperDitado()
        voz.pararLeitura()
        confirmarReenvioEdicao = false
        modelo.iniciarEdicao(mensagemId)
    }

    fun cancelarEdicao() {
        voz.interromperDitado()
        confirmarReenvioEdicao = false
        modelo.cancelarEdicao()
    }

    fun enviarOuConfirmarReenvio() {
        if (edicao != null && edicao.turnosSeguintesDescartados > 0) {
            voz.interromperDitado()
            confirmarReenvioEdicao = true
        } else {
            enviarMensagem()
        }
    }

    fun cancelarTurno() {
        voz.pararLeitura()
        voz.pausarTurno()
        modelo.cancelar()
    }

    fun voltar() {
        when {
            voz.maosLivres && voz.estado != EstadoMaosLivres.PAUSADO -> if (estado.carregando) cancelarTurno() else voz.pausar()
            voz.gravando -> {
                voz.interromperDitado()
                voz.pararLeitura()
            }
            estado.carregando -> cancelarTurno()
            edicao != null -> cancelarEdicao()
            else -> {
                if (voz.maosLivres) voz.sairParaTeclado()
                voz.interromperDitado()
                voz.pararLeitura()
                onVoltar()
            }
        }
    }

    fun encerrarEAvaliar() {
        voz.reiniciarContagem()
        if (voz.maosLivres) voz.pausar()
        voz.interromperDitado()
        if (fechado) {
            voz.pararLeitura()
            onAvaliar(sessao)
        } else {
            confirmarAvaliacao = true
        }
    }

    RegistrarTempoAtivo(inicial.id)
    BackHandler(onBack = ::voltar)
    EfeitosVoz(voz, estado, cliente.limiteFalas, atrasoReaberturaMicrofoneMs, ::enviarMensagem)

    val estadoLista = rememberLazyListState()
    val focoCompositor = remember { FocusRequester() }
    LaunchedEffect(estado.editandoMensagemId, mostrarCompositor) {
        if (estado.editandoMensagemId != null && mostrarCompositor && !estado.carregando) focoCompositor.requestFocus()
    }
    LaunchedEffect(sessao.mensagens.size, estado.carregando) {
        ultimoIndiceRolagemConversa(sessao.mensagens.size)?.let { estadoLista.animateScrollToItem(it) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .imePadding()
            .onSizeChanged { semEspaco = it.height < alturaMinima },
    ) {
        if (!semEspaco) {
            CabecalhoConversa(
                sessao = sessao,
                nomeEmpresa = caso.empresa.nomeFantasia,
                limiteFalas = cliente.limiteFalas,
                voz = voz,
                emLinhaUnica = telaBaixa,
                mostrarDica = !fechado && !estado.carregando && edicao == null,
                mostrarMaosLivres = !fechado && edicao == null && voz.ditadoDisponivel,
                onVoltar = ::voltar,
                onAbrirDica = modelo::abrirDica,
                onAbrirContexto = { mostrarContexto = true },
            )
            if (fatosRevelados.isNotEmpty()) {
                FaixaFatosRevelados(fatosRevelados, fatoSelecionado) { fato ->
                    fatoSelecionadoId = fato.id.takeIf { it != fatoSelecionadoId }
                }
            }
        }

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            estadoLista,
            contentPadding = PaddingValues(Espacamento.lg),
            verticalArrangement = Arrangement.spacedBy(Espacamento.md),
        ) {
            if (sessao.mensagens.isEmpty()) item(key = "abertura-conversa") { CartaoAberturaConversa(caso, sessao.persona?.nome) }
            val podeEditar = sessao.avaliacao == null && !estado.carregando
            itemsIndexed(sessao.mensagens, key = { _, it -> it.id }) { indice, mensagem ->
                val doGerente = mensagem.autor == Autor.GERENTE
                val emEdicao = edicao?.takeUnless { estado.carregando }
                BolhaMensagem(
                    mensagem = mensagem,
                    modifier = Modifier.animateItem(Molas.sobe.ouDireto(), Molas.sobe.ouDireto(), fadeOutSpec = null),
                    voz = voz.takeIf { !doGerente && it.leituraDisponivel },
                    editando = emEdicao?.mensagemId == mensagem.id,
                    esmaecida = emEdicao != null && indice > emEdicao.indice,
                    numeroFala = numerosFalas[mensagem.id],
                    onEditar = { iniciarEdicao(mensagem.id) }.takeIf { podeEditar && doGerente },
                )
            }
        }

        // Invertida: começa pelo campo, que fica embaixo; avisos longos são vistos rolando para cima.
        val rolagemEntrada = rememberScrollState()
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (telaBaixa || semEspaco) Modifier.verticalScroll(rolagemEntrada, reverseScrolling = true) else Modifier)
                .padding(horizontal = Espacamento.lg, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val botaoEnviar: @Composable (Modifier) -> Unit = { modificador ->
                Botao(
                    onClick = ::enviarOuConfirmarReenvio,
                    enabled = podeEnviar(sessao, cliente.limiteFalas, estado.texto, estado.carregando, editando = edicao != null),
                    modifier = modificador,
                ) { Text(if (edicao != null) "Reenviar" else "Enviar") }
            }
            // Nunca avalia com resposta pendente, em edição ou no limite de falas: a avaliação espera o último turno chegar.
            val mostrarAvaliar = podeAvaliar(sessao) && !estado.carregando && edicao == null
            val botaoAvaliar: @Composable (Modifier) -> Unit = { modificador ->
                BotaoContorno(::encerrarEAvaliar, modificador) { Text(if (fechado) "Ver avaliação" else "Encerrar e avaliar") }
            }
            val maosLivresVisivel = voz.maosLivres && mostrarCompositor
            val comTeclado = mostrarCompositor && !maosLivresVisivel

            if (semEspaco && mostrarAvaliar) botaoAvaliar(Modifier.fillMaxWidth())
            estado.erro?.let { PainelErroIa(it, onTentarDeNovo = ::enviarMensagem, onSecundaria = onSecundaria) }
            voz.aviso?.let { AvisoVoz(it, voz::fecharAviso) }
            AnimatedVisibility(
                voz.gravando && !maosLivresVisivel,
                enter = fadeIn(Molas.sobe.ouDireto()) + expandVertically(Molas.sobe.ouDireto()),
                exit = fadeOut(Molas.sobe.ouDireto()) + shrinkVertically(Molas.sobe.ouDireto()),
            ) { FaixaGravando(voz) }
            if (estado.carregando && !maosLivresVisivel) {
                Row(horizontalArrangement = Arrangement.spacedBy(Espacamento.md), verticalAlignment = Alignment.CenterVertically) {
                    Registrando(Modifier.size(28.dp))
                    Apoio("O cliente está respondendo…", Modifier.weight(1f))
                    BotaoTexto(::cancelarTurno) { Text("Cancelar") }
                }
            }
            if (edicao != null && !estado.carregando) BannerEdicaoFala(edicao, ::cancelarEdicao)
            if (maosLivresVisivel) {
                BarraModoMaosLivres(voz, estado.texto, compacta = telaBaixa || semEspaco, onCancelarTurno = ::cancelarTurno)
            } else if (mostrarCompositor) {
                Row(horizontalArrangement = Arrangement.spacedBy(Espacamento.sm), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = estado.texto,
                        onValueChange = {
                            voz.interromperDitado()
                            modelo.editar(it)
                        },
                        modifier = Modifier.weight(1f).focusRequester(focoCompositor),
                        label = { Text("Sua fala") },
                        enabled = !estado.carregando,
                    )
                    if (voz.ditadoDisponivel) {
                        IconButton(onClick = voz::tocarMicrofone, enabled = !estado.carregando) {
                            if (voz.gravando) {
                                Icon(IconesContraprova.Parar, "Parar ditado", tint = LocalTintas.current.azulTexto)
                            } else {
                                Icon(IconesContraprova.Microfone, "Ditar fala")
                            }
                        }
                    }
                    if (semEspaco) botaoEnviar(Modifier)
                }
            }
            // Sem espaço, Enviar já está ao lado do campo e Encerrar, no alto desta parte rolável.
            if (telaBaixa && comTeclado && mostrarAvaliar && !semEspaco) {
                Row(horizontalArrangement = Arrangement.spacedBy(Espacamento.sm)) {
                    botaoEnviar(Modifier.weight(1f))
                    botaoAvaliar(Modifier.weight(1f))
                }
            } else {
                if (comTeclado && !semEspaco) botaoEnviar(Modifier.fillMaxWidth())
                sessao.encerramento?.let { Text("O cliente encerrou: $it", style = MaterialTheme.typography.bodyMedium) }
                if (mostrarAvaliar && !semEspaco) botaoAvaliar(Modifier.fillMaxWidth())
            }
        }
    }

    if (confirmarReenvioEdicao && edicao != null) {
        DialogoConfirmacao(
            titulo = "Reenviar fala ${edicao.numeroFala}?",
            confirmar = "Reenviar",
            onConfirmar = {
                confirmarReenvioEdicao = false
                enviarMensagem()
            },
            dispensar = "Voltar",
            onDispensar = { confirmarReenvioEdicao = false },
        ) {
            val descartados =
                edicao.turnosSeguintesDescartados.let { if (it == 1) "1 turno seguinte será descartado" else "$it turnos seguintes serão descartados" }
            Text("$descartados e o cliente responderá novamente a partir desta fala.")
        }
    }
    if (confirmarAvaliacao) {
        DialogoConfirmacao(
            titulo = "Encerrar e avaliar agora?",
            confirmar = "Encerrar e avaliar",
            onConfirmar = {
                confirmarAvaliacao = false
                voz.pararLeitura()
                onAvaliar(sessao)
            },
            dispensar = "Continuar conversa",
            onDispensar = { confirmarAvaliacao = false },
        ) {
            val rascunho = if (estado.texto.isNotBlank()) " O rascunho ainda não enviado no campo será descartado." else ""
            Text("A avaliação encerra esta conversa e impede novas falas.$rascunho")
        }
    }
    if (voz.pedindoConsentimento) {
        DialogoConfirmacao(
            titulo = "Usar ditado por voz",
            confirmar = "Continuar",
            onConfirmar = voz::aceitarConsentimento,
            dispensar = "Agora não",
            onDispensar = voz::recusarConsentimento,
        ) { Text(textoConsentimentoDitado(voz.reconhecimentoLocal)) }
    }
    if (mostrarContexto) {
        FolhaContextoConversa(caso, sessao.persona, abaContexto, { abaContexto = it }, onDispensar = { mostrarContexto = false })
    }
    if (estado.folhaDicaAberta) {
        FolhaDicaTreinador(
            estado = estado,
            onAplicarDica = { sugestao ->
                if (voz.maosLivres) voz.sairParaTeclado()
                voz.interromperDitado()
                modelo.aplicarDica(sugestao)
            },
            onSolicitarDicaIa = modelo::solicitarDicaIa,
            onCancelarDicaIa = modelo::cancelarDicaIa,
            onSecundaria = onSecundaria,
            onDispensar = modelo::fecharDica,
        )
    }
}

@Composable
private fun AvisoVoz(
    aviso: String,
    onFechar: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(LocalTintas.current.papel, RoundedCornerShape(Raios.papel))
            .padding(start = Espacamento.md)
            .semantics { liveRegion = LiveRegionMode.Assertive },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(aviso, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        IconButton(onFechar) { Icon(IconesContraprova.Fechar, "Fechar aviso de voz") }
    }
}

@Composable
private fun FaixaGravando(voz: ControleVoz) {
    val tintas = LocalTintas.current
    Surface(
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(Raios.campo),
        color = tintas.papel,
        border = BorderStroke(2.dp, tintas.azulTexto),
    ) {
        Row(
            Modifier.padding(start = Espacamento.lg, end = Espacamento.xs),
            Arrangement.spacedBy(Espacamento.sm),
            Alignment.CenterVertically,
        ) {
            Icon(IconesContraprova.Microfone, null, Modifier.size(18.dp), tintas.azulTexto)
            Text("Gravando · pt-BR", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            BotaoTexto(voz::pararDitado) { Text("Parar") }
            BotaoTexto(voz::cancelarDitado) { Text("Cancelar") }
        }
    }
}
