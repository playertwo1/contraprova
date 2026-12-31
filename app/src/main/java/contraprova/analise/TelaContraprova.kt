package contraprova.analise

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import contraprova.caso.Caso
import contraprova.caso.FolhaDossieAnalise
import contraprova.caso.NumeroDossie
import contraprova.ui.Apoio
import contraprova.ui.BlocoTinta
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoIcone
import contraprova.ui.DialogoRascunhoPendente
import contraprova.ui.Escala
import contraprova.ui.EsperaCancelavel
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalAnimacoes
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.Molas
import contraprova.ui.PainelErroIa
import contraprova.ui.ParDeBotoes
import contraprova.ui.Secao
import contraprova.ui.Tela
import contraprova.ui.TituloInteiro
import contraprova.ui.TopoTela
import contraprova.ui.archivo
import contraprova.ui.larguraDaConfianca
import contraprova.ui.ouDireto
import contraprova.ui.pesoDaConfianca
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun TelaContraprova(
    caso: Caso,
    sessao: SessaoAnalise,
    contraditor: Contraditor,
    onSessao: (SessaoAnalise) -> Unit,
    onResposta: (SessaoAnalise) -> Unit,
    onInicio: () -> Unit,
    onSecundaria: (() -> Unit)? = null,
    onAbrirDossieCompleto: (() -> Unit)? = null,
    modelo: AnaliseViewModel,
    numerosMarcados: List<NumeroDossie> = emptyList(),
) {
    val foco = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val tintas = LocalTintas.current
    val animacoesLigadas = LocalAnimacoes.current
    val estadoAnalise by modelo.estado.collectAsState()
    val contraprova = estadoAnalise.sessao.contraprova ?: sessao.contraprova
    val carregando = estadoAnalise.carregandoContraprova
    val erro = estadoAnalise.erroContraprova

    var folhaDossie by rememberSaveable(sessao.id) { mutableStateOf(false) }
    var emResposta by rememberSaveable(sessao.id) { mutableStateOf(false) }
    var ultimaViradaExibidaEm by rememberSaveable(sessao.id) {
        mutableStateOf(if (sessao.resposta != null) sessao.contraprova?.geradaEm else null)
    }
    var escolha by rememberSaveable(sessao.id) {
        mutableStateOf<Escolha?>(sessao.resposta?.escolha)
    }
    var argumento by rememberSaveable(sessao.id) {
        mutableStateOf(sessao.resposta?.argumento.orEmpty())
    }
    var naoTinhaPensado by rememberSaveable(sessao.id) { mutableStateOf(sessao.resposta?.naoTinhaPensado == true) }
    val decisaoInicial = sessao.resposta?.novaDecisao ?: sessao.decisao
    var opcaoDecisaoNome by rememberSaveable(sessao.id) {
        mutableStateOf(decisaoInicial.opcao?.name.orEmpty())
    }
    var justificativaNova by rememberSaveable(sessao.id) {
        mutableStateOf(decisaoInicial.justificativa)
    }
    var condicoesNovas by rememberSaveable(sessao.id) { mutableStateOf(decisaoInicial.condicoes) }
    var confiancaNova by rememberSaveable(sessao.id) { mutableIntStateOf(decisaoInicial.confianca) }
    var rascunhoCondicao by rememberSaveable(sessao.id) { mutableStateOf("") }
    var confirmarRascunhoCondicao by rememberSaveable(sessao.id) { mutableStateOf(false) }
    var confirmarSaida by rememberSaveable(sessao.id) { mutableStateOf(false) }

    val decisao =
        Decisao(
            opcaoDecisaoNome.takeIf(String::isNotEmpty)?.let(OpcaoDecisao::valueOf),
            justificativaNova,
            condicoesNovas,
            confiancaNova,
        )
    val temRascunho =
        temRascunhoContraprova(
            sessao = sessao,
            escolha = escolha,
            argumento = argumento,
            naoTinhaPensado = naoTinhaPensado,
            decisaoRevisada = decisao,
            rascunhoCondicao = rascunhoCondicao,
        )
    val statusSalvamento =
        statusSalvamentoContraprova(
            salvando = estadoAnalise.salvando,
            erroRecuperacao = estadoAnalise.erroRecuperacao,
            erro = estadoAnalise.erro,
            temRascunho = temRascunho,
        )
    val statusComErro = estadoAnalise.erro != null || estadoAnalise.erroRecuperacao != null
    val metaEtapa = remember { metadadosEtapaAnalise(Etapa.CONTRAPROVA) }

    fun gerar() = modelo.gerarContraprova(caso, contraditor)

    fun cancelarGeracao() = modelo.cancelarContraprova()

    fun enviarResposta(decisaoFinal: Decisao) {
        foco.clearFocus()
        val nova =
            sessao.copy(
                contraprova = contraprova ?: sessao.contraprova,
                etapa = Etapa.RESULTADO,
                resposta =
                    RespostaContraprova(
                        escolha!!,
                        argumento.trim(),
                        if (escolha == Escolha.REVISO) decisaoFinal else null,
                        naoTinhaPensado,
                        System.currentTimeMillis(),
                    ),
                atualizadaEm = System.currentTimeMillis(),
            )
        onResposta(nova)
    }

    LaunchedEffect(sessao.id, contraprova) {
        if (contraprova == null && erro == null && !carregando) {
            gerar()
        }
    }

    fun voltarOuCancelar() {
        when (
            resolverVoltarAnalise(
                Etapa.CONTRAPROVA,
                folhaAberta = folhaDossie,
                iaAtiva = carregando,
            )
        ) {
            AcaoVoltarAnalise.FECHAR_FOLHA -> folhaDossie = false
            AcaoVoltarAnalise.CANCELAR_IA -> cancelarGeracao()
            else -> {
                if (emResposta) {
                    emResposta = false
                } else if (temRascunho) {
                    confirmarSaida = true
                } else {
                    onInicio()
                }
            }
        }
    }
    BackHandler { voltarOuCancelar() }

    val corBlocoFato = if (tintas.papel.luminance() > 0.5f) tintas.fato else tintas.bandeja
    val corTextoBlocoFato = if (tintas.papel.luminance() > 0.5f) tintas.sobreFato else tintas.tinta
    val corBotaoSobrePreto = if (tintas.papel.luminance() > 0.5f) tintas.papel else tintas.fato

    val cp = contraprova
    if (cp == null) {
        Tela(
            cor = tintas.papel,
            corTopo = tintas.papel,
            topo = {
                CabecalhoEtapaAnalise(
                    etapa = Etapa.CONTRAPROVA,
                    onVoltar = ::voltarOuCancelar,
                    subtitulo = statusSalvamento,
                    subtituloErro = statusComErro,
                    onAbrirDossie = { folhaDossie = true },
                    nomeCaso = caso.empresa.nomeFantasia,
                    corFundo = tintas.papel,
                )
            },
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (carregando) {
                    EsperaCancelavel("Preparando a contraprova…", ::cancelarGeracao)
                }
                erro?.let { PainelErroIa(it, onTentarDeNovo = ::gerar, onSecundaria = onSecundaria, guardado = "Perguntas, hipóteses e decisão") }
            }
        }
    } else if (!emResposta) {
        val deveTocar =
            deveTocarViradaContraprova(
                geradaEm = cp.geradaEm,
                ultimaViradaExibidaEm = ultimaViradaExibidaEm,
                emResposta = false,
                animacoesLigadas = animacoesLigadas,
                jaRespondida = sessao.resposta != null,
            )
        val virada = remember(cp.geradaEm) { Animatable(if (deveTocar) 0f else 1f) }
        val specFolha = Molas.folha.ouDireto<Float>()
        LaunchedEffect(cp.geradaEm, animacoesLigadas, specFolha) {
            if (deveTocarViradaContraprova(cp.geradaEm, ultimaViradaExibidaEm, false, animacoesLigadas, sessao.resposta != null)) {
                ultimaViradaExibidaEm = cp.geradaEm
                virada.snapTo(0f)
                virada.animateTo(1f, specFolha)
            } else {
                ultimaViradaExibidaEm = cp.geradaEm
                virada.snapTo(1f)
            }
        }

        // O valor da virada é lido só no desenho; a tela recompõe uma vez no meio e outra no fim, não a cada quadro.
        val mostrandoFrente by remember(virada) { derivedStateOf { virada.value < 0.5f } }
        val virando by remember(virada) { derivedStateOf { virada.value < 0.98f } }
        val densidade = LocalDensity.current.density

        Box(Modifier.fillMaxSize()) {
            if (mostrandoFrente) {
                Tela(
                    cor = tintas.papel,
                    corTopo = tintas.papel,
                    modifier =
                        Modifier.graphicsLayer {
                            rotationY = -virada.value.coerceIn(0f, 1f) * 180f
                            cameraDistance = 16f * densidade
                        },
                    topo = {
                        CabecalhoEtapaAnalise(
                            etapa = Etapa.DECISAO,
                            onVoltar = ::voltarOuCancelar,
                            nomeCaso = caso.empresa.nomeFantasia,
                            corFundo = tintas.papel,
                        )
                    },
                ) {
                    val peso = pesoDaConfianca(sessao.decisao.confianca)
                    val largura = larguraDaConfianca(sessao.decisao.confianca)
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Você", color = tintas.tinta2, style = Escala.apoio)
                        Text(
                            rotuloDecisao(sessao.decisao),
                            color = tintas.azulTexto,
                            style =
                                Escala.titulo1.copy(
                                    fontFamily = archivo(peso, largura),
                                    fontWeight = FontWeight(peso),
                                    fontSize = 48.sp,
                                    lineHeight = 46.sp,
                                ),
                        )
                    }
                }
            } else {
                val corTopoContraprova = tintas.azul
                val pesoDecisao = pesoDaConfianca(sessao.decisao.confianca)
                val larguraDecisao = larguraDaConfianca(sessao.decisao.confianca)
                Tela(
                    cor = tintas.vermelho,
                    corTopo = corTopoContraprova,
                    corRodape = corBlocoFato,
                    arranjo = Arrangement.SpaceBetween,
                    modifier =
                        Modifier.graphicsLayer {
                            val avanco = virada.value.coerceIn(0f, 1f)
                            if (avanco < 0.999f) {
                                rotationY = 180f - avanco * 180f
                                cameraDistance = 16f * densidade
                            }
                        },
                    topo = {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .padding(start = 8.dp, end = MARGEM_TELA, top = 4.dp, bottom = 4.dp)
                                .semantics {
                                    contentDescription = metaEtapa.descricaoProgresso
                                    stateDescription = statusSalvamento
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            BotaoIcone(IconesContraprova.Voltar, "Voltar", ::voltarOuCancelar)
                            Text(
                                "Você",
                                color = tintas.sobreAzul.copy(alpha = 0.85f),
                                style = Escala.corpo,
                            )
                            Text(
                                rotuloDecisao(sessao.decisao),
                                color = tintas.sobreAzul,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End,
                                style =
                                    Escala.corpo.copy(
                                        fontFamily = archivo(pesoDecisao, larguraDecisao),
                                        fontWeight = FontWeight(pesoDecisao),
                                    ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    },
                    rodape = {
                        HorizontalDivider(color = tintas.fio.copy(alpha = 0.3f))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .toggleable(
                                    value = naoTinhaPensado,
                                    role = Role.Switch,
                                    onValueChange = { naoTinhaPensado = it },
                                ).padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                "Não tinha pensado nisso",
                                modifier = Modifier.weight(1f),
                                color = corTextoBlocoFato,
                                style = Escala.corpo.copy(fontFamily = archivo(640), fontWeight = FontWeight(640)),
                            )
                            Switch(
                                checked = naoTinhaPensado,
                                onCheckedChange = null,
                                colors =
                                    SwitchDefaults.colors(
                                        checkedThumbColor = tintas.sobreAzul,
                                        checkedTrackColor = tintas.azul,
                                    ),
                            )
                        }
                        Botao(
                            onClick = { emResposta = true },
                            modifier = Modifier.fillMaxWidth(),
                            cor = corBotaoSobrePreto,
                        ) { Text("Responder") }
                    },
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = MARGEM_TELA, vertical = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        TituloInteiro(
                            cp.teseOposta,
                            cor = tintas.sobreVermelho,
                            estilo =
                                Escala.titulo1.copy(
                                    fontFamily = archivo(780, 88f),
                                    fontWeight = FontWeight(780),
                                    fontSize = tamanhoDaTese(cp.teseOposta),
                                    lineHeight = tamanhoDaTese(cp.teseOposta) * 1.03f,
                                ),
                        )
                        cp.argumentos.forEach { texto ->
                            Text(
                                texto,
                                color = tintas.sobreVermelho,
                                style = Escala.corpo.copy(fontSize = 18.sp, lineHeight = 25.sp),
                            )
                        }
                    }
                    BlocoTinta(cor = corBlocoFato) {
                        Text(
                            "Fato que você não tinha",
                            color = corTextoBlocoFato.copy(alpha = 0.8f),
                            style = Escala.apoio,
                        )
                        Text(
                            cp.fatoNovo,
                            color = corTextoBlocoFato,
                            style = Escala.titulo2.copy(fontSize = 24.sp, lineHeight = 28.sp),
                        )
                    }
                }
            }

            if (virando) {
                Box(
                    Modifier
                        .fillMaxSize()
                        // Atalho só do toque: o leitor de tela já encontra a contraprova inteira embaixo.
                        .clearAndSetSemantics {}
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            ultimaViradaExibidaEm = cp.geradaEm
                            scope.launch { virada.snapTo(1f) }
                        },
                )
            }
        }
    } else {
        val fracaoFronteira = remember(sessao.id) { Animatable(if (escolha == Escolha.REVISO) 1f else 0f) }
        val specFronteira = Molas.fronteira.ouDireto<Float>()
        LaunchedEffect(escolha, specFronteira) {
            when (escolha) {
                Escolha.SUSTENTO -> fracaoFronteira.animateTo(0f, specFronteira)
                Escolha.REVISO -> fracaoFronteira.animateTo(1f, specFronteira)
                null -> Unit
            }
        }
        val alcancePx = with(LocalDensity.current) { 86.dp.toPx() }
        val q = fracaoFronteira.value.coerceIn(0f, 1f)
        val alturaAzul = lerp(190.dp, 118.dp, q)
        val alturaVermelho = lerp(118.dp, 190.dp, q)

        Tela(
            cor = tintas.papel,
            corTopo = tintas.azul,
            corRodape = tintas.papel,
            topo = {
                TopoTela(
                    titulo = null,
                    onVoltar = { emResposta = false },
                    modifier =
                        Modifier.semantics {
                            contentDescription = metaEtapa.descricaoProgresso
                            stateDescription = statusSalvamento
                        },
                    acoes = {
                        BotaoIcone(IconesContraprova.Documento, "Abrir dossiê", { folhaDossie = true })
                    },
                )
            },
            rodape = {
                Botao(
                    enabled = podeEnviarResposta(escolha, argumento, decisao),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val temCondicaoPendente =
                            escolha == Escolha.REVISO &&
                                decisao.opcao == OpcaoDecisao.APROVAR_COM_CONDICOES &&
                                rascunhoCondicao.isNotBlank()
                        if (temCondicaoPendente) {
                            confirmarRascunhoCondicao = true
                        } else {
                            enviarResposta(decisao)
                        }
                    },
                ) { Text("Enviar resposta") }
            },
        ) {
            Column(Modifier.fillMaxWidth()) {
                // A pega fica presa à base do bloco azul, na altura que o texto pedir.
                Box(Modifier.fillMaxWidth().zIndex(1f), contentAlignment = Alignment.BottomCenter) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = alturaAzul)
                            .background(tintas.azul)
                            .padding(start = MARGEM_TELA, end = MARGEM_TELA, top = 8.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Text(
                            "Você, com ${sessao.decisao.confianca}% de confiança",
                            color = tintas.sobreAzul.copy(alpha = 0.9f),
                            style = Escala.apoio,
                        )
                        val tamAzul = lerp(38.sp, 24.sp, q)
                        val pesoAzul = 720 - 60 * (5 * q).roundToInt()
                        Text(
                            rotuloDecisao(sessao.decisao),
                            color = tintas.sobreAzul,
                            style =
                                Escala.titulo1.copy(
                                    fontFamily = archivo(pesoAzul),
                                    fontWeight = FontWeight(pesoAzul),
                                    fontSize = tamAzul,
                                    lineHeight = tamAzul * 1.05f,
                                ),
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    val estadoPega =
                        when (escolha) {
                            Escolha.SUSTENTO -> "Sustento selecionado"
                            Escolha.REVISO -> "Reviso selecionado"
                            null -> "Arraste para escolher Sustento ou Reviso"
                        }
                    Surface(
                        shape = CircleShape,
                        color = corBlocoFato,
                        contentColor = corTextoBlocoFato,
                        modifier =
                            Modifier
                                .offset(y = 24.dp)
                                .zIndex(2f)
                                .size(width = 68.dp, height = 48.dp)
                                .draggable(
                                    orientation = Orientation.Vertical,
                                    state =
                                        rememberDraggableState { delta ->
                                            scope.launch {
                                                val proximo = (fracaoFronteira.value - delta / alcancePx).coerceIn(0f, 1f)
                                                fracaoFronteira.snapTo(proximo)
                                            }
                                        },
                                    onDragStopped = { velocidade ->
                                        val destino =
                                            if (fracaoFronteira.value > 0.5f || velocidade < -300f) {
                                                Escolha.REVISO
                                            } else {
                                                Escolha.SUSTENTO
                                            }
                                        escolha = destino
                                        scope.launch {
                                            fracaoFronteira.animateTo(
                                                if (destino == Escolha.REVISO) 1f else 0f,
                                                specFronteira,
                                            )
                                        }
                                    },
                                ).semantics {
                                    contentDescription = "Fronteira entre Sustento e Reviso"
                                    stateDescription = estadoPega
                                },
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            SetasFronteira(corTextoBlocoFato)
                        }
                    }
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = alturaVermelho)
                        .background(tintas.vermelho)
                        .padding(start = MARGEM_TELA, end = MARGEM_TELA, top = 28.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.Top,
                ) {
                    Text(
                        "O outro lado",
                        color = tintas.sobreVermelho.copy(alpha = 0.85f),
                        style = Escala.apoio,
                    )
                    val tamVerm = lerp(24.sp, tamanhoDaTese(cp.teseOposta) * 0.82f, q)
                    val pesoVerm = 660 + 20 * (5 * q).roundToInt()
                    Text(
                        cp.teseOposta,
                        color = tintas.sobreVermelho,
                        style =
                            Escala.titulo2.copy(
                                fontFamily = archivo(pesoVerm),
                                fontWeight = FontWeight(pesoVerm),
                                fontSize = tamVerm,
                                lineHeight = tamVerm * 1.06f,
                            ),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MARGEM_TELA, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    "Como você responde?",
                    Modifier.semantics { heading() },
                    style = Escala.titulo3,
                )
                ParDeBotoes {
                    if (escolha == Escolha.SUSTENTO) {
                        Botao({ escolha = Escolha.SUSTENTO }, Modifier.weight(1f).semantics { selected = true }) { Text("Sustento") }
                    } else {
                        BotaoContorno({ escolha = Escolha.SUSTENTO }, Modifier.weight(1f).semantics { selected = false }) { Text("Sustento") }
                    }
                    if (escolha == Escolha.REVISO) {
                        Botao({ escolha = Escolha.REVISO }, Modifier.weight(1f).semantics { selected = true }) { Text("Reviso") }
                    } else {
                        BotaoContorno({ escolha = Escolha.REVISO }, Modifier.weight(1f).semantics { selected = false }) { Text("Reviso") }
                    }
                }
                Secao("Seu argumento")
                OutlinedTextField(
                    argumento,
                    { argumento = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    label = { Text("Seu argumento (mínimo 30 caracteres)") },
                )
                Apoio("Conta na nota em Justificativa e em Incerteza.")
                if (escolha == Escolha.REVISO) {
                    Secao("Nova decisão")
                    FormularioDecisao(
                        decisao = decisao,
                        onDecisao = { nova ->
                            opcaoDecisaoNome = nova.opcao?.name.orEmpty()
                            justificativaNova = nova.justificativa
                            condicoesNovas = nova.condicoes
                            confiancaNova = nova.confianca
                        },
                        chaveRascunho = sessao.id,
                        rotuloCondicao = "Nova condição",
                        rotuloConfianca = { "Sua confiança" },
                        descricaoConfianca = { "Confiança, $it por cento" },
                        condicaoRascunho = rascunhoCondicao,
                        onCondicaoRascunho = { rascunhoCondicao = it },
                        mostrarDecisaoGrande = false,
                        numerosMarcados = numerosMarcados,
                    )
                }
            }
        }
    }

    if (confirmarRascunhoCondicao) {
        DialogoRascunhoPendente(
            titulo = "Condição ainda não adicionada",
            mensagem = "Você digitou uma condição que ainda não foi adicionada à lista. Deseja salvá-la antes de continuar?",
            onSalvarEContinuar = {
                confirmarRascunhoCondicao = false
                val texto = rascunhoCondicao.trim()
                val novas = condicoesNovas + texto
                condicoesNovas = novas
                rascunhoCondicao = ""
                enviarResposta(decisao.copy(condicoes = novas))
            },
            onDescartarEContinuar = {
                confirmarRascunhoCondicao = false
                rascunhoCondicao = ""
                enviarResposta(decisao)
            },
            onContinuarEditando = { confirmarRascunhoCondicao = false },
        )
    }
    if (confirmarSaida) {
        DialogoRascunhoPendente(
            titulo = "Sair sem enviar a resposta?",
            mensagem = "Você começou a escrever sua resposta à contraprova. Se sair agora, o rascunho será perdido.",
            onDescartarEContinuar = {
                confirmarSaida = false
                onInicio()
            },
            onContinuarEditando = { confirmarSaida = false },
            rotuloDescartar = "Descartar e sair",
        )
    }
    if (folhaDossie) {
        FolhaDossieAnalise(
            caso = caso,
            onDispensar = { folhaDossie = false },
            onAbrirDossieCompleto =
                onAbrirDossieCompleto?.let { abrir ->
                    {
                        folhaDossie = false
                        abrir()
                    }
                },
        )
    }
}

/** A IA às vezes escreve uma tese de três linhas: a letra diminui para o fato novo continuar à vista. */
private fun tamanhoDaTese(tese: String): TextUnit =
    when {
        tese.length <= 45 -> 44.sp
        tese.length <= 100 -> 34.sp
        else -> 27.sp
    }

@Composable
private fun SetasFronteira(cor: Color) {
    Canvas(Modifier.size(24.dp)) {
        val w = size.width
        val h = size.height
        val traco =
            Path().apply {
                moveTo(w * 0.5f, h * 0.125f)
                lineTo(w * 0.5f, h * 0.875f)
                moveTo(w * 0.29f, h * 0.33f)
                lineTo(w * 0.5f, h * 0.125f)
                lineTo(w * 0.71f, h * 0.33f)
                moveTo(w * 0.29f, h * 0.67f)
                lineTo(w * 0.5f, h * 0.875f)
                lineTo(w * 0.71f, h * 0.67f)
            }
        drawPath(traco, cor, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
