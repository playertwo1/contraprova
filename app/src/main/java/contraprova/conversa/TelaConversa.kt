package contraprova.conversa

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.caso.Caso
import contraprova.dados.VELOCIDADE_LEITURA_PADRAO
import contraprova.dados.normalizarVelocidadeLeitura
import contraprova.progresso.RegistrarTempoAtivo
import contraprova.ui.Apoio
import contraprova.ui.BotaoIcone
import contraprova.ui.BotaoTexto
import contraprova.ui.Cartao
import contraprova.ui.DialogoConfirmacao
import contraprova.ui.Escala
import contraprova.ui.Espacamento
import contraprova.ui.EsperaCancelavel
import contraprova.ui.Fio
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.Molas
import contraprova.ui.PainelErroIa
import contraprova.ui.Raios
import contraprova.ui.RotuloComIcone
import contraprova.ui.Secao
import contraprova.ui.Tela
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
    val modelo =
        viewModel(key = "conversa-${inicial.id}${inicial.nivelDificuldade?.let { "-$it" }.orEmpty()}") {
            ConversaViewModel(caso, inicial, cliente, arquivo, treinadorIa = treinadorIa, salvo = createSavedStateHandle())
        }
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
        remember(modelo, reconhecedor, leitor) {
            ControleVoz(
                contexto = contexto,
                modelo = modelo,
                limiteFalas = cliente.limiteFalas,
                reconhecedor = reconhecedor,
                leitor = leitor,
                consentimentoInicial = consentimentoVozInicial,
                permissaoInicial = permissaoAudioInicial,
                duracaoContagemInicialMs = duracaoContagemEnvioMs,
                velocidadeInicial = normalizarVelocidadeLeitura(velocidadeLeituraInicial),
                leituraAutomaticaSalva = leituraAutomatica,
                aoMudarVelocidade = { aoMudarVelocidade(it) },
            )
        }
    SideEffect { voz.atualizarParametros(consentimentoVozInicial, permissaoAudioInicial, duracaoContagemEnvioMs) }
    LaunchedEffect(voz, velocidadeLeituraInicial) { voz.velocidade = normalizarVelocidadeLeitura(velocidadeLeituraInicial) }

    var mostrarContexto by rememberSaveable(inicial.id) { mutableStateOf(false) }
    var abaContexto by rememberSaveable(inicial.id) { mutableStateOf(AbaContextoConversa.DOSSIE) }
    var fatosAbertos by rememberSaveable(inicial.id) { mutableStateOf(false) }
    var confirmarAvaliacao by rememberSaveable(inicial.id) { mutableStateOf(false) }
    var confirmarReenvioEdicao by rememberSaveable(inicial.id) { mutableStateOf(false) }

    val fatosRevelados = remember(caso.fatosOcultos, sessao.fatosRevelados) { resolverFatosRevelados(caso, sessao.fatosRevelados) }
    val numerosFalas =
        remember(sessao.mensagens) {
            sessao.mensagens
                .filter { it.autor == Autor.GERENTE }
                .withIndex()
                .associate { (indice, fala) -> fala.id to indice + 1 }
        }
    val limiteFalas = sessao.limiteDeFalas(cliente.limiteFalas)
    val fechado = sessao.fechada(limiteFalas)
    val situacao = remember(sessao.ehEncontro, sessao.situacaoId) { if (sessao.ehEncontro) situacaoEncontro(sessao.situacaoId) else null }
    val edicao = remember(sessao, estado.editandoMensagemId) { estado.edicao() }
    val mostrarCompositor = !fechado || edicao != null

    val telaBaixa = LocalConfiguration.current.screenHeightDp < 480
    var semEspaco by remember { mutableStateOf(false) }
    // O campo muda de lugar na tela quando falta altura; sem devolver o foco, o teclado fecharia no meio da digitação.
    var campoFocado by remember { mutableStateOf(false) }
    var devolverFoco by remember { mutableStateOf(false) }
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
        if (edicao != null && edicao.turnosSeguintesDescartados > 0 && detectarDadosBancariosReais(estado.texto).isEmpty()) {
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

    // Sem leitura em voz alta, o leitor de tela anuncia a resposta nova sem tirar o foco do campo.
    val vista = LocalView.current
    val ultimaMensagem = sessao.mensagens.lastOrNull()
    var ultimoIdAnunciado by rememberSaveable(inicial.id) { mutableStateOf(inicial.mensagens.lastOrNull()?.id) }
    LaunchedEffect(ultimaMensagem?.id) {
        val ultima = ultimaMensagem ?: return@LaunchedEffect
        if (ultima.id != ultimoIdAnunciado && ultima.autor == Autor.CLIENTE && !leituraAutomatica.value) {
            @Suppress("DEPRECATION")
            vista.announceForAccessibility("${sessao.persona?.nome ?: "Cliente"}: ${ultima.texto}")
        }
        ultimoIdAnunciado = ultima.id
    }

    // A última fala permitida já fecha a sessão; a tela dividida fica até a resposta do cliente chegar.
    val maosLivresVisivel = voz.maosLivres && (mostrarCompositor || estado.carregando)
    val tintas = LocalTintas.current

    if (maosLivresVisivel && !telaBaixa && !semEspaco) {
        TelaMaosLivres(
            sessao = sessao,
            limiteFalas = cliente.limiteFalas,
            voz = voz,
            transcricao = estado.texto,
            erro = estado.erro,
            onTentarDeNovo = ::enviarMensagem,
            onCancelarTurno = ::cancelarTurno,
        )
    } else {
        val rolagemEntrada = rememberScrollState()
        LaunchedEffect(semEspaco) {
            if (devolverFoco) {
                devolverFoco = false
                focoCompositor.requestFocus()
            }
            rolagemEntrada.scrollTo(0)
        }

        val entradaCompositor: @Composable () -> Unit = {
            val podeEnviarAgora = podeEnviar(sessao, limiteFalas, estado.texto, estado.carregando, editando = edicao != null)
            val mostrarAvaliar = podeAvaliar(sessao) && !estado.carregando && edicao == null
            val comTeclado = mostrarCompositor && !maosLivresVisivel

            if (semEspaco && mostrarAvaliar) {
                BotaoTexto(::encerrarEAvaliar, Modifier.fillMaxWidth()) {
                    Text(if (fechado) "Ver avaliação" else "Encerrar e avaliar")
                }
            }
            estado.erro?.let { PainelErroIa(it, onTentarDeNovo = ::enviarMensagem, onSecundaria = onSecundaria, compacto = true) }
            estado.avisoDadosReais?.let { AvisoDadosReaisBanner(it) }
            voz.aviso?.let { AvisoVoz(it, voz::fecharAviso) }
            AnimatedVisibility(
                voz.gravando && !maosLivresVisivel,
                enter = fadeIn(Molas.sobe.ouDireto()) + expandVertically(Molas.sobe.ouDireto()),
                exit = fadeOut(Molas.sobe.ouDireto()) + shrinkVertically(Molas.sobe.ouDireto()),
            ) { FaixaGravando(voz) }
            if (estado.carregando && !maosLivresVisivel) {
                EsperaCancelavel("O cliente está respondendo…", ::cancelarTurno)
            }
            if (edicao != null && !estado.carregando) BannerEdicaoFala(edicao, ::cancelarEdicao)
            if (maosLivresVisivel) {
                BarraModoMaosLivres(voz, transcricao = estado.texto)
            } else if (comTeclado) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    OutlinedTextField(
                        value = estado.texto,
                        onValueChange = {
                            voz.interromperDitado()
                            modelo.editar(it)
                        },
                        modifier =
                            Modifier
                                .weight(1f)
                                .focusRequester(focoCompositor)
                                .onFocusChanged { campoFocado = it.isFocused }
                                .animateContentSize(Molas.campo.ouDireto()),
                        label = { Text("Sua fala") },
                        enabled = !estado.carregando,
                        maxLines = 5,
                        shape = RoundedCornerShape(Raios.campo),
                        colors =
                            OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = tintas.papel,
                                unfocusedContainerColor = tintas.papel,
                                disabledContainerColor = tintas.papel,
                                focusedBorderColor = tintas.azulTexto,
                                unfocusedBorderColor = tintas.tinta2,
                            ),
                    )
                    if (semEspaco && voz.ditadoDisponivel) {
                        // Sem altura, o ditado divide a linha com o campo em vez de empurrá-lo para fora.
                        BotaoIcone(
                            if (voz.gravando) IconesContraprova.Parar else IconesContraprova.Microfone,
                            if (voz.gravando) "Parar ditado" else "Ditar fala",
                            voz::tocarMicrofone,
                            enabled = !estado.carregando,
                        )
                    }
                    BotaoEnviarRedondo(
                        editando = edicao != null,
                        habilitado = podeEnviarAgora,
                        onClick = ::enviarOuConfirmarReenvio,
                    )
                }
            }
            sessao.encerramento?.let { motivo ->
                val cansaco = sessao.tipoEncerramento == TipoEncerramento.CANSACO
                Text(if (cansaco) motivo else "O cliente encerrou: $motivo", style = Escala.apoio)
                if (sessao.tipoEncerramento == TipoEncerramento.DESISTENCIA) {
                    sessao.mensagens
                        .firstOrNull { it.id == sessao.encerramentoMensagemId && it.autor == Autor.GERENTE }
                        ?.let { Text("Encerrou depois desta fala: “${it.texto}”", style = Escala.apoio) }
                }
            }
            if (!semEspaco && (comTeclado || mostrarAvaliar)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (comTeclado && voz.ditadoDisponivel) {
                        BotaoTexto(
                            onClick = voz::tocarMicrofone,
                            enabled = !estado.carregando,
                            modifier =
                                Modifier.semantics {
                                    contentDescription = if (voz.gravando) "Parar ditado" else "Ditar fala"
                                },
                            cor = if (voz.gravando) tintas.azulTexto else tintas.tinta,
                        ) {
                            RotuloComIcone(
                                if (voz.gravando) "Parar ditado" else "Ditar",
                                if (voz.gravando) IconesContraprova.Parar else IconesContraprova.Microfone,
                            )
                        }
                    } else {
                        Spacer(Modifier)
                    }
                    if (mostrarAvaliar) {
                        BotaoTexto(::encerrarEAvaliar) {
                            Text(if (fechado) "Ver avaliação" else "Encerrar e avaliar")
                        }
                    }
                }
            }
        }

        Tela(
            // A altura que conta é a que sobra acima do teclado.
            modifier =
                Modifier.imePadding().onSizeChanged {
                    val falta = it.height < alturaMinima
                    if (falta != semEspaco) {
                        devolverFoco = campoFocado
                        semEspaco = falta
                    }
                },
            cor = tintas.bandeja,
            corTopo = tintas.papel,
            corRodape = tintas.papel,
            rolagem = null,
            topo =
                if (!semEspaco) {
                    {
                        CabecalhoConversa(
                            sessao = sessao,
                            limiteFalas = cliente.limiteFalas,
                            voz = voz,
                            mostrarDica = sessao.treinadorLigado && !fechado && !estado.carregando && edicao == null,
                            mostrarMaosLivres = !fechado && edicao == null && voz.ditadoDisponivel,
                            onVoltar = ::voltar,
                            onAbrirDica = modelo::abrirDica,
                            onAbrirContexto = { mostrarContexto = true },
                        )
                    }
                } else {
                    null
                },
            rodape =
                if (!semEspaco) {
                    {
                        // Com erro ou aviso numa tela baixa, a entrada rola e o campo continua embaixo, à vista.
                        Column(
                            Modifier.fillMaxWidth().verticalScroll(rolagemEntrada, reverseScrolling = true),
                            verticalArrangement = Arrangement.spacedBy(Espacamento.xs),
                        ) { entradaCompositor() }
                    }
                } else {
                    null
                },
        ) {
            if (!semEspaco && fatosRevelados.isNotEmpty()) {
                FaixaFatosRevelados(fatosRevelados, fatosAbertos) { fatosAbertos = !fatosAbertos }
            }
            if (!semEspaco) {
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    estadoLista,
                    contentPadding = PaddingValues(horizontal = MARGEM_TELA, vertical = Espacamento.lg),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (sessao.mensagens.isEmpty()) {
                        item(key = "abertura-conversa") {
                            if (situacao != null) {
                                val sinalChegada =
                                    sessao.clienteId
                                        ?.let(::clienteElenco)
                                        ?.aberturas
                                        ?.getOrNull(sessao.aberturaIndice ?: -1)
                                CartaoAberturaEncontro(situacao, sessao.persona?.nome, sinalChegada)
                            } else {
                                CartaoAberturaConversa(caso, sessao.persona?.nome)
                            }
                        }
                    }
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
            } else {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(tintas.papel)
                        .verticalScroll(rolagemEntrada, reverseScrolling = true)
                        .padding(horizontal = MARGEM_TELA, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    entradaCompositor()
                }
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
        if (sessao.ehEncontro && situacao != null) {
            FolhaContextoEncontro(situacao, onDispensar = { mostrarContexto = false })
        } else {
            FolhaContextoConversa(caso, sessao.persona, abaContexto, { abaContexto = it }, onDispensar = { mostrarContexto = false })
        }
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
private fun BotaoEnviarRedondo(
    editando: Boolean,
    habilitado: Boolean,
    onClick: () -> Unit,
) {
    val tintas = LocalTintas.current
    val rotulo = if (editando) "Reenviar fala" else "Enviar fala"
    Surface(
        onClick = onClick,
        enabled = habilitado,
        modifier =
            Modifier
                .size(56.dp)
                .semantics {
                    role = Role.Button
                    contentDescription = rotulo
                },
        shape = CircleShape,
        color = if (habilitado) tintas.azul else tintas.fio,
        contentColor = if (habilitado) tintas.sobreAzul else tintas.tinta2,
    ) {
        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
            Icon(IconesContraprova.Enviar, contentDescription = null, Modifier.size(22.dp))
        }
    }
}

@Composable
private fun AvisoDadosReaisBanner(aviso: AvisoDadosReais) {
    val tintas = LocalTintas.current
    Surface(
        Modifier
            .fillMaxWidth()
            .semantics {
                liveRegion = LiveRegionMode.Assertive
                contentDescription = aviso.mensagem
            },
        shape = RoundedCornerShape(Raios.papel),
        color = tintas.bandeja,
        border = BorderStroke(1.5.dp, tintas.fato),
    ) {
        Row(
            Modifier.padding(horizontal = Espacamento.md, vertical = Espacamento.sm),
            horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(IconesContraprova.Escudo, contentDescription = null, Modifier.size(18.dp), tint = tintas.fato)
            Text(
                aviso.mensagem,
                Modifier.weight(1f),
                color = tintas.tinta,
                style = MaterialTheme.typography.bodySmall,
            )
        }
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
private fun CartaoAberturaEncontro(
    situacao: SituacaoEncontro,
    nomePersona: String?,
    sinalChegada: String? = null,
) = Cartao {
    Text("Abertura do encontro", style = MaterialTheme.typography.labelLarge)
    Text(situacao.nome, style = MaterialTheme.typography.titleLarge)
    Apoio(situacao.contexto)
    Text("Missão: ${situacao.missao}", style = Escala.corpo)
    sinalChegada?.takeIf(String::isNotBlank)?.let {
        Apoio("Ao chegar: “$it”", estilo = MaterialTheme.typography.bodySmall)
    }
    Apoio(
        "Cumprimente ${nomePersona ?: "o cliente"} e abra a conversa. Abra Mais opções acima para rever a situação sem perder seu rascunho.",
        estilo = MaterialTheme.typography.bodySmall,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolhaContextoEncontro(
    situacao: SituacaoEncontro,
    onDispensar: () -> Unit,
) {
    val tintas = LocalTintas.current
    ModalBottomSheet(onDispensar, containerColor = tintas.papel, contentColor = tintas.tinta) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = Espacamento.lg, top = Espacamento.md, end = Espacamento.lg, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(Espacamento.md),
        ) {
            Secao("Situação do encontro")
            Text(situacao.nome, style = Escala.titulo2)
            Apoio(situacao.contexto)
            Fio()
            Secao("Missão")
            Text(situacao.missao, style = Escala.corpo)
        }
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
            BotaoTexto({ if (voz.gravando) voz.pararDitado() }) { Text("Parar") }
            BotaoTexto({ if (voz.gravando) voz.cancelarDitado() }) { Text("Cancelar") }
        }
    }
}
