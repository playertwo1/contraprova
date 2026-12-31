package contraprova.analise

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.caso.CitarNumeros
import contraprova.caso.FolhaDossieAnalise
import contraprova.caso.MarcacaoNumeros
import contraprova.caso.TelaDossie
import contraprova.caso.citarNumero
import contraprova.caso.numerosMarcados
import contraprova.ia.ErroIa
import contraprova.progresso.MapaPontosCegos
import contraprova.progresso.RegistrarTempoAtivo
import contraprova.ui.Apoio
import contraprova.ui.Balao
import contraprova.ui.BlocoTinta
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoTexto
import contraprova.ui.ChipEscolha
import contraprova.ui.DialogoConfirmacao
import contraprova.ui.DialogoRascunhoPendente
import contraprova.ui.Escala
import contraprova.ui.Espacamento
import contraprova.ui.EsperaCancelavel
import contraprova.ui.EstadoCarregamento
import contraprova.ui.Fileira
import contraprova.ui.Fio
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.PainelErroIa
import contraprova.ui.Secao
import contraprova.ui.Tela
import contraprova.ui.archivo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.UUID

private enum class DestinoPendenteAnalise {
    VOLTAR_DOSSIE,
    AVANCAR_HIPOTESES,
    VOLTAR_INVESTIGACAO,
    AVANCAR_DECISAO,
    VOLTAR_HIPOTESES,
    CONCLUIR_DECISAO,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelaAnalise(
    caso: Caso,
    inicial: SessaoAnalise,
    investigador: Investigador,
    arquivo: ArquivoSessoes,
    arquivoCasos: ArquivoCasos,
    contraditor: Contraditor,
    avaliador: Avaliador,
    onDossie: () -> Unit,
    onInicio: () -> Unit,
    onMapaPontosCegos: (SessaoAnalise) -> Unit = {},
    onSecundaria: (() -> Unit)? = null,
    carregarMapaPontosCegos: (suspend (SessaoAnalise) -> MapaPontosCegos?)? = null,
    marcacao: MarcacaoNumeros? = null,
    notaAntesDaIa: Boolean = false,
    modeloAvaliador: String? = null,
) {
    val modelo = viewModel(key = "analise-${inicial.id}") { AnaliseViewModel(arquivo, inicial) }
    val estado by modelo.estado.collectAsState()
    val sessao = estado.sessao
    val scope = rememberCoroutineScope()
    var pergunta by rememberSaveable { mutableStateOf("") }
    var perguntasAoEnviar by rememberSaveable(inicial.id) { mutableStateOf<Int?>(null) }
    var perguntaEnviada by rememberSaveable(inicial.id) { mutableStateOf("") }
    val carregando = estado.carregandoInvestigacao
    val erroInvestigacao = estado.erroInvestigacao
    var textoNota by rememberSaveable { mutableStateOf("") }
    var tipoNotaNome by rememberSaveable { mutableStateOf(TipoNota.HIPOTESE.name) }
    var citadas by rememberSaveable { mutableStateOf(listOf<String>()) }
    var notaEmEdicaoId by rememberSaveable { mutableStateOf("") }
    var rascunhoCondicao by rememberSaveable(inicial.id) { mutableStateOf("") }
    var destinoPendente by rememberSaveable(inicial.id) { mutableStateOf<String?>(null) }
    var confirmandoDecisao by rememberSaveable(inicial.id) { mutableStateOf(false) }
    var folhaDossie by rememberSaveable(inicial.id) { mutableStateOf(false) }
    var dossieCompleto by rememberSaveable(inicial.id) { mutableStateOf(false) }
    val tipoNota = remember(tipoNotaNome) { TipoNota.entries.find { it.name == tipoNotaNome } ?: TipoNota.HIPOTESE }
    val editandoNota = notaEmEdicaoId.ifBlank { null }
    val temRascunhoCondicao =
        sessao.etapa == Etapa.DECISAO &&
            sessao.decisao.opcao == OpcaoDecisao.APROVAR_COM_CONDICOES &&
            rascunhoCondicao.isNotBlank()
    LaunchedEffect(inicial.id) { modelo.restaurar(inicial.id, inicial) }
    LaunchedEffect(sessao.perguntas.size, carregando, perguntasAoEnviar) {
        val esperada = perguntasAoEnviar ?: return@LaunchedEffect
        if (sessao.perguntas.size > esperada) {
            // O que foi escrito durante a espera é a próxima pergunta e fica no campo.
            if (pergunta.trim() == perguntaEnviada) pergunta = ""
            perguntasAoEnviar = null
        } else if (!carregando) {
            perguntasAoEnviar = null
        }
    }
    RegistrarTempoAtivo(inicial.id)

    fun atualizar(
        nova: SessaoAnalise,
        debounce: Boolean = false,
    ) = modelo.atualizar(nova, if (debounce) 500 else 0)

    fun sessaoComNota(base: SessaoAnalise): SessaoAnalise {
        val nota =
            Nota(
                editandoNota ?: UUID.randomUUID().toString(),
                tipoNota,
                textoNota.trim(),
                citadas,
                System.currentTimeMillis(),
            )
        val notas = if (editandoNota == null) base.notas + nota else base.notas.map { if (it.id == editandoNota) nota else it }
        return base.copy(notas = notas)
    }

    fun descartarNotaRascunho() {
        textoNota = ""
        citadas = emptyList()
        notaEmEdicaoId = ""
    }

    fun salvarCondicaoEmSessao(base: SessaoAnalise): SessaoAnalise {
        val texto = rascunhoCondicao.trim()
        rascunhoCondicao = ""
        return base.copy(decisao = base.decisao.copy(condicoes = base.decisao.condicoes + texto))
    }
    if (estado.restaurando) {
        EstadoCarregamento(
            mensagem = "Recuperando análise…",
            modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        )
        return
    }

    fun voltarEtapa() {
        when (
            resolverVoltarAnalise(
                sessao.etapa,
                folhaAberta = folhaDossie,
                iaAtiva = carregando,
            )
        ) {
            AcaoVoltarAnalise.FECHAR_FOLHA -> folhaDossie = false
            AcaoVoltarAnalise.CANCELAR_IA -> modelo.cancelarInvestigacao()
            AcaoVoltarAnalise.ETAPA_HIPOTESES -> {
                if (temRascunhoCondicao) {
                    destinoPendente = DestinoPendenteAnalise.VOLTAR_HIPOTESES.name
                } else {
                    atualizar(sessao.copy(etapa = Etapa.HIPOTESES))
                }
            }

            AcaoVoltarAnalise.ETAPA_INVESTIGACAO -> {
                if (textoNota.isNotBlank()) {
                    destinoPendente = DestinoPendenteAnalise.VOLTAR_INVESTIGACAO.name
                } else {
                    atualizar(sessao.copy(etapa = Etapa.INVESTIGACAO))
                }
            }

            AcaoVoltarAnalise.IR_DOSSIE -> {
                if (sessao.etapa == Etapa.INVESTIGACAO && pergunta.isNotBlank()) {
                    destinoPendente = DestinoPendenteAnalise.VOLTAR_DOSSIE.name
                } else {
                    onDossie()
                }
            }

            AcaoVoltarAnalise.IR_INICIO -> onInicio()
        }
    }
    BackHandler { voltarEtapa() }
    if (dossieCompleto) {
        TelaDossie(caso, arquivoCasos, { dossieCompleto = false }, marcacao = marcacao)
        return
    }
    val numerosMarcados by remember(caso, marcacao) { derivedStateOf { marcacao.numerosMarcados(caso) } }
    if (sessao.etapa == Etapa.CONTRAPROVA) {
        TelaContraprova(
            caso = caso,
            sessao = sessao,
            contraditor = contraditor,
            onSessao = { atualizar(it) },
            onResposta = { atualizar(it) },
            onInicio = onInicio,
            onSecundaria = onSecundaria,
            onAbrirDossieCompleto = { dossieCompleto = true },
            modelo = modelo,
            numerosMarcados = numerosMarcados,
        )
        return
    }
    val mensagemErro = estado.erroRecuperacao ?: estado.erro
    val textoAcaoErro = if (estado.erroRecuperacao != null) "Tentar recuperar" else "Tentar salvar"
    val aoTentarErro = {
        if (estado.erroRecuperacao != null) {
            modelo.tentarRecuperar(inicial.id, inicial)
        } else {
            modelo.tentarSalvar()
        }
    }
    if (sessao.etapa == Etapa.RESULTADO || sessao.etapa == Etapa.CONCLUIDA) {
        ResultadoNaAnalise(
            caso,
            sessao,
            avaliador,
            modelo,
            scope,
            mensagemErro,
            textoAcaoErro,
            aoTentarErro,
            onInicio,
            onDossie,
            onMapaPontosCegos,
            onSecundaria,
            carregarMapaPontosCegos,
            notaAntesDaIa,
            modeloAvaliador,
        )
        return
    }
    val statusSalvamento =
        statusSalvamentoAnalise(
            etapa = sessao.etapa,
            salvando = estado.salvando,
            erroRecuperacao = estado.erroRecuperacao,
            erro = estado.erro,
            temPerguntaRascunho = pergunta.isNotBlank(),
            temNotaRascunho = textoNota.isNotBlank(),
            temCondicaoRascunho = temRascunhoCondicao,
        )
    val statusComErro = estado.erro != null || estado.erroRecuperacao != null
    val tintas = LocalTintas.current
    val ehInvestigacao = sessao.etapa == Etapa.INVESTIGACAO
    val corFundo = if (ehInvestigacao) tintas.bandeja else tintas.papel
    val rolagem = key(sessao.etapa) { rememberScrollState() }
    LaunchedEffect(sessao.etapa, carregando, erroInvestigacao) {
        // A espera e a falha aparecem no fim da conversa; a resposta pronta quem mostra é a própria pergunta.
        if (ehInvestigacao && (carregando || erroInvestigacao != null)) {
            withFrameNanos {}
            rolagem.animateScrollTo(rolagem.maxValue)
        }
    }

    val enviarPergunta = {
        val texto = pergunta.trim()
        if (texto.isNotBlank() && !carregando) {
            perguntasAoEnviar = sessao.perguntas.size
            perguntaEnviada = texto
            modelo.investigar(caso, investigador, texto)
        }
    }
    val avancarInvestigacao = {
        if (pergunta.isNotBlank()) {
            destinoPendente = DestinoPendenteAnalise.AVANCAR_HIPOTESES.name
        } else {
            atualizar(sessao.copy(etapa = Etapa.HIPOTESES))
        }
    }
    val avancarHipoteses = {
        if (textoNota.isNotBlank()) {
            destinoPendente = DestinoPendenteAnalise.AVANCAR_DECISAO.name
        } else {
            atualizar(sessao.copy(etapa = Etapa.DECISAO))
        }
    }
    val concluirDecisao = {
        if (temRascunhoCondicao) {
            destinoPendente = DestinoPendenteAnalise.CONCLUIR_DECISAO.name
        } else {
            confirmandoDecisao = true
        }
    }

    Tela(
        cor = corFundo,
        corTopo = corFundo,
        corRodape = tintas.papel,
        arranjo = if (ehInvestigacao) Arrangement.spacedBy(12.dp, Alignment.Bottom) else Arrangement.spacedBy(14.dp),
        rolagem = rolagem,
        topo = {
            CabecalhoEtapaAnalise(
                etapa = sessao.etapa,
                onVoltar = ::voltarEtapa,
                subtitulo = statusSalvamento,
                subtituloErro = statusComErro,
                onAbrirDossie = { folhaDossie = true },
                nomeCaso = caso.empresa.nomeFantasia,
                corFundo = corFundo,
            )
        },
        rodape = {
            when (sessao.etapa) {
                Etapa.INVESTIGACAO -> {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        OutlinedTextField(
                            value = pergunta,
                            onValueChange = { pergunta = it },
                            label = { Text("Pergunte sobre o caso") },
                            maxLines = 5,
                            modifier = Modifier.weight(1f),
                        )
                        FilledIconButton(
                            onClick = enviarPergunta,
                            enabled = !carregando && pergunta.isNotBlank(),
                            modifier = Modifier.size(56.dp),
                            shape = CircleShape,
                            colors =
                                IconButtonDefaults.filledIconButtonColors(
                                    containerColor = tintas.azul,
                                    contentColor = tintas.sobreAzul,
                                    disabledContainerColor = tintas.fio,
                                    disabledContentColor = tintas.tinta2,
                                ),
                        ) {
                            Icon(IconesContraprova.Enviar, contentDescription = "Enviar pergunta")
                        }
                    }
                    BotaoTexto(
                        onClick = avancarInvestigacao,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Já tenho o que preciso, seguir") }
                }

                Etapa.HIPOTESES -> {
                    Botao(onClick = avancarHipoteses, modifier = Modifier.fillMaxWidth()) {
                        Text("Ir para a decisão")
                    }
                }

                Etapa.DECISAO -> {
                    Botao(
                        enabled = podeConcluir(sessao.decisao),
                        onClick = concluirDecisao,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Concluir decisão") }
                }

                Etapa.CONTRAPROVA, Etapa.RESULTADO, Etapa.CONCLUIDA -> Unit
            }
        },
    ) {
        mensagemErro?.let { mensagem ->
            BannerErroAnalise(
                mensagem = mensagem,
                textoAcao = textoAcaoErro,
                onAcao = aoTentarErro,
            )
        }
        when (sessao.etapa) {
            Etapa.INVESTIGACAO -> {
                ConteudoInvestigacao(
                    caso = caso,
                    sessao = sessao,
                    investigador = investigador,
                    onSugestao = { pergunta = it },
                    carregando = carregando,
                    erro = erroInvestigacao,
                    onInvestigar = enviarPergunta,
                    onCancelar = modelo::cancelarInvestigacao,
                    onSecundaria = onSecundaria,
                )
            }

            Etapa.HIPOTESES -> {
                Text(
                    "O que não fecha neste caso?",
                    Modifier.padding(horizontal = MARGEM_TELA, vertical = 2.dp).semantics { heading() },
                    style = Escala.titulo2,
                )
                val perguntasPorId = remember(sessao.perguntas) { sessao.perguntas.asReversed().associateBy { it.id } }
                sessao.notas.forEach { n ->
                    Column(Modifier.fillMaxWidth()) {
                        Fio()
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = MARGEM_TELA, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                if (n.tipo == TipoNota.HIPOTESE) "Hipótese" else "Contradição",
                                color = if (n.tipo == TipoNota.HIPOTESE) tintas.azulTexto else tintas.vermelhoTexto,
                                style = Escala.apoio.copy(fontFamily = archivo(620), fontWeight = FontWeight(620)),
                            )
                            Text(
                                n.texto,
                                style = Escala.corpo.copy(fontFamily = archivo(520), fontWeight = FontWeight(520)),
                            )
                            n.citaPerguntas.mapNotNull(perguntasPorId::get).forEach {
                                Apoio("↳ ${it.texto}")
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                BotaoTexto(
                                    onClick = {
                                        textoNota = n.texto
                                        tipoNotaNome = n.tipo.name
                                        citadas = n.citaPerguntas
                                        notaEmEdicaoId = n.id
                                    },
                                    cor = tintas.azulTexto,
                                ) { Text("Editar") }
                                BotaoTexto(
                                    onClick = {
                                        atualizar(sessao.copy(notas = sessao.notas - n))
                                        if (editandoNota == n.id) descartarNotaRascunho()
                                    },
                                    cor = tintas.tinta2,
                                ) { Text("Remover") }
                            }
                        }
                    }
                }
                Fio()
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        textoNota,
                        { textoNota = it },
                        label = { Text("Anotação") },
                        placeholder = { Text("Escreva outra") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    CitarNumeros(numerosMarcados) { textoNota = citarNumero(textoNota, it) }
                    Fileira(Modifier.fillMaxWidth()) {
                        val ehHipotese = tipoNota == TipoNota.HIPOTESE
                        ChipEscolha("Hipótese", ehHipotese, { tipoNotaNome = TipoNota.HIPOTESE.name })
                        val ehContradicao = tipoNota == TipoNota.CONTRADICAO
                        ChipEscolha("Contradição", ehContradicao, { tipoNotaNome = TipoNota.CONTRADICAO.name })
                    }
                    if (sessao.perguntas.isNotEmpty()) {
                        Secao("Perguntas relacionadas")
                        Fileira(Modifier.fillMaxWidth()) {
                            sessao.perguntas.forEach { p ->
                                ChipEscolha(p.texto, p.id in citadas, {
                                    citadas = if (p.id in citadas) citadas - p.id else citadas + p.id
                                })
                            }
                        }
                    }
                    BotaoContorno(
                        enabled = textoNota.isNotBlank(),
                        onClick = {
                            atualizar(sessaoComNota(sessao))
                            descartarNotaRascunho()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        cor = tintas.azulTexto,
                    ) {
                        Text(if (editandoNota == null) "Adicionar anotação" else "Salvar alteração")
                    }
                    if (editandoNota != null) {
                        BotaoTexto(
                            onClick = ::descartarNotaRascunho,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Cancelar edição") }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            Etapa.DECISAO -> {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    FormularioDecisao(
                        decisao = sessao.decisao,
                        onDecisao = { atualizar(sessao.copy(decisao = it), true) },
                        chaveRascunho = sessao.id,
                        rotuloConfianca = { "Sua confiança" },
                        descricaoConfianca = { "Confiança, $it por cento" },
                        avisoConfianca = alertaConfianca(caso, sessao),
                        condicaoRascunho = rascunhoCondicao,
                        onCondicaoRascunho = { rascunhoCondicao = it },
                        numerosMarcados = numerosMarcados,
                    )
                    Apoio("Recusar-se a decidir sem dados essenciais é válido")
                }
                Spacer(Modifier.height(6.dp))
            }

            Etapa.CONTRAPROVA, Etapa.RESULTADO, Etapa.CONCLUIDA -> Unit
        }
    }
    val destinoAtual = destinoPendente?.let { nome -> DestinoPendenteAnalise.entries.find { it.name == nome } }
    destinoAtual?.let { destino ->
        val ehPergunta = destino == DestinoPendenteAnalise.VOLTAR_DOSSIE || destino == DestinoPendenteAnalise.AVANCAR_HIPOTESES
        val ehNota = destino == DestinoPendenteAnalise.VOLTAR_INVESTIGACAO || destino == DestinoPendenteAnalise.AVANCAR_DECISAO
        val tituloDialogo =
            when {
                ehPergunta -> "Pergunta ainda não enviada"
                ehNota -> "Anotação ainda não salva"
                else -> "Condição ainda não adicionada"
            }
        val mensagemDialogo =
            when {
                destino == DestinoPendenteAnalise.VOLTAR_DOSSIE -> {
                    "Você escreveu uma pergunta que ainda não foi enviada. Se sair agora, o texto será perdido."
                }

                destino == DestinoPendenteAnalise.AVANCAR_HIPOTESES -> {
                    "Você escreveu uma pergunta que ainda não foi enviada. Se continuar agora, o texto será perdido."
                }

                ehNota -> "Você escreveu uma anotação que ainda não foi adicionada à lista. Deseja salvá-la antes de continuar?"

                destino == DestinoPendenteAnalise.CONCLUIR_DECISAO -> {
                    "Você digitou uma condição que ainda não foi adicionada à lista. Deseja salvá-la? Ao continuar, a decisão é fechada."
                }

                else -> "Você digitou uma condição que ainda não foi adicionada à lista. Deseja salvá-la antes de continuar?"
            }
        val etapaDestino =
            when (destino) {
                DestinoPendenteAnalise.VOLTAR_DOSSIE -> null
                DestinoPendenteAnalise.AVANCAR_HIPOTESES, DestinoPendenteAnalise.VOLTAR_HIPOTESES -> Etapa.HIPOTESES
                DestinoPendenteAnalise.VOLTAR_INVESTIGACAO -> Etapa.INVESTIGACAO
                DestinoPendenteAnalise.AVANCAR_DECISAO -> Etapa.DECISAO
                DestinoPendenteAnalise.CONCLUIR_DECISAO -> Etapa.CONTRAPROVA
            }
        val acaoSalvar: (() -> Unit)? =
            if (ehPergunta || etapaDestino == null) {
                null
            } else {
                {
                    destinoPendente = null
                    val base =
                        if (ehNota) {
                            sessaoComNota(sessao).also { descartarNotaRascunho() }
                        } else {
                            salvarCondicaoEmSessao(sessao)
                        }
                    atualizar(base.avancarComDecisao(etapaDestino))
                }
            }
        DialogoRascunhoPendente(
            titulo = tituloDialogo,
            mensagem = mensagemDialogo,
            onSalvarEContinuar = acaoSalvar,
            onDescartarEContinuar = {
                destinoPendente = null
                when {
                    ehPergunta -> pergunta = ""
                    ehNota -> descartarNotaRascunho()
                    else -> rascunhoCondicao = ""
                }
                if (etapaDestino == null) onDossie() else atualizar(sessao.avancarComDecisao(etapaDestino))
            },
            onContinuarEditando = { destinoPendente = null },
            rotuloDescartar = if (etapaDestino == null) "Descartar e sair" else "Descartar e continuar",
        )
    }
    if (confirmandoDecisao && sessao.etapa == Etapa.DECISAO) {
        DialogoConfirmacao(
            titulo = "Fechar a decisão?",
            confirmar = "Fechar decisão",
            dispensar = "Continuar editando",
            onConfirmar = {
                confirmandoDecisao = false
                atualizar(sessao.avancarComDecisao(Etapa.CONTRAPROVA))
            },
            onDispensar = { confirmandoDecisao = false },
        ) {
            Text("${rotuloDecisao(sessao.decisao)}. Confiança de ${sessao.decisao.confianca}%.", style = Escala.corpo)
            Text(
                "Ela fica registrada como está. Em seguida, a IA defende o lado oposto e você diz se mantém ou muda.",
                style = Escala.corpo,
            )
        }
    }
    if (folhaDossie) {
        FolhaDossieAnalise(
            caso = caso,
            onDispensar = { folhaDossie = false },
            onAbrirDossieCompleto = {
                folhaDossie = false
                dossieCompleto = true
            },
        )
    }
}

private fun SessaoAnalise.avancarComDecisao(etapa: Etapa): SessaoAnalise = copy(etapa = etapa, confiancaAntes = if (etapa == Etapa.CONTRAPROVA) decisao.confianca else confiancaAntes)

@Composable
private fun ResultadoNaAnalise(
    caso: Caso,
    sessao: SessaoAnalise,
    avaliador: Avaliador,
    modelo: AnaliseViewModel,
    scope: CoroutineScope,
    mensagemErro: String?,
    textoAcaoErro: String,
    aoTentarErro: () -> Unit,
    onInicio: () -> Unit,
    onDossie: () -> Unit,
    onMapaPontosCegos: (SessaoAnalise) -> Unit,
    onSecundaria: (() -> Unit)?,
    carregarMapaPontosCegos: (suspend (SessaoAnalise) -> MapaPontosCegos?)?,
    notaAntesDaIa: Boolean,
    modeloAvaliador: String?,
) {
    Column(Modifier.fillMaxSize()) {
        mensagemErro?.let { mensagem ->
            BannerErroAnalise(
                mensagem = mensagem,
                textoAcao = textoAcaoErro,
                onAcao = aoTentarErro,
                modifier =
                    Modifier
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                            ),
                        ),
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            TelaResultado(
                caso = caso,
                sessao = sessao,
                avaliador = avaliador,
                onSessao = { modelo.atualizar(it) },
                onConcluir = {
                    if (sessao.etapa == Etapa.CONCLUIDA) {
                        onInicio()
                    } else {
                        scope.launch {
                            val concluida =
                                modelo.estado.value.sessao.copy(
                                    etapa = Etapa.CONCLUIDA,
                                    atualizadaEm = System.currentTimeMillis(),
                                )
                            modelo.atualizar(concluida)
                            if (modelo.salvarAntesDeSair() != null) onInicio()
                        }
                    }
                },
                onDossie = {
                    modelo.limparErrosIa()
                    onDossie()
                },
                somenteLeitura = sessao.etapa == Etapa.CONCLUIDA && sessao.avaliacao != null,
                onMapaPontosCegos = {
                    scope.launch {
                        val salva = modelo.salvarAntesDeSair() ?: return@launch
                        onMapaPontosCegos(salva)
                    }
                },
                onSecundaria = onSecundaria,
                carregarMapaPontosCegos = carregarMapaPontosCegos,
                notaAntesDaIa = notaAntesDaIa,
                modeloAvaliador = modeloAvaliador,
                modelo = modelo,
            )
        }
    }
}

@Composable
private fun ConteudoInvestigacao(
    caso: Caso,
    sessao: SessaoAnalise,
    investigador: Investigador,
    onSugestao: (String) -> Unit,
    carregando: Boolean,
    erro: ErroIa?,
    onInvestigar: () -> Unit,
    onCancelar: () -> Unit,
    onSecundaria: (() -> Unit)?,
) {
    val fatosPorId = remember(caso.fatosOcultos) { caso.fatosOcultos.asReversed().associateBy { it.id } }
    val tintas = LocalTintas.current
    val sugestoes = remember(caso.id, sessao.perguntas.size) { investigador.sugestoes(caso, sessao) }

    val ultima = remember { BringIntoViewRequester() }
    LaunchedEffect(sessao.perguntas.size) { if (sessao.perguntas.isNotEmpty()) ultima.bringIntoView() }
    sessao.perguntas.forEachIndexed { i, p ->
        Column(
            if (i == sessao.perguntas.lastIndex) Modifier.bringIntoViewRequester(ultima) else Modifier,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Balao(meu = true, modifier = Modifier.padding(horizontal = MARGEM_TELA)) {
                Text(p.texto)
            }
            Balao(meu = false, modifier = Modifier.padding(horizontal = MARGEM_TELA)) {
                Text(p.resposta)
            }
            p.fatosLiberados.mapNotNull(fatosPorId::get).forEach { fato ->
                BlocoTinta(cor = tintas.fato) {
                    Text(
                        "Fato novo",
                        color = LocalContentColor.current.copy(alpha = 0.8f),
                        style = Escala.apoio,
                    )
                    Text(
                        fato.descricao,
                        style = Escala.titulo2.copy(fontSize = 24.sp, lineHeight = 28.sp),
                    )
                }
            }
        }
    }

    if (sugestoes.isNotEmpty() && !carregando) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            sugestoes.forEach { sugestao ->
                SuggestionChip(
                    onClick = { onSugestao(sugestao) },
                    label = { Text(sugestao, Modifier.padding(vertical = Espacamento.sm)) },
                )
            }
        }
    }

    if (carregando) {
        EsperaCancelavel(
            "Investigando…",
            onCancelar,
            Modifier.padding(horizontal = MARGEM_TELA),
        )
    }
    erro?.let {
        Box(Modifier.padding(horizontal = MARGEM_TELA)) {
            PainelErroIa(it, onTentarDeNovo = onInvestigar, onSecundaria = onSecundaria, compacto = true)
        }
    }
}
