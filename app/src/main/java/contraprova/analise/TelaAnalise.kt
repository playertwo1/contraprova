package contraprova.analise

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import contraprova.caso.Caso
import contraprova.caso.ArquivoCasos
import contraprova.caso.TelaDossie
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.progresso.RegistrarTempoAtivo
import contraprova.ui.PainelErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import java.util.UUID

@Composable
fun TelaAnalise(caso: Caso, inicial: SessaoAnalise, investigador: Investigador, arquivo: ArquivoSessoes, arquivoCasos: ArquivoCasos, contraditor: Contraditor, avaliador: Avaliador, onDossie: () -> Unit, onInicio: () -> Unit, onMapaPontosCegos: (SessaoAnalise) -> Unit = {}, onSecundaria: (() -> Unit)? = null) {
    val modelo = viewModel<AnaliseViewModel>(key = "analise-${inicial.id}", factory = remember(arquivo, inicial.id) { AnaliseViewModel.Factory(arquivo, inicial) })
    val estado by modelo.estado.collectAsState()
    val sessao = estado.sessao
    val scope = rememberCoroutineScope()
    var pergunta by rememberSaveable { mutableStateOf("") }
    val carregando = estado.carregando
    var investigacaoPendente by remember { mutableStateOf<Job?>(null) }
    var rodadaInvestigacao by remember { mutableIntStateOf(0) }
    var erro by remember { mutableStateOf<ErroIa?>(null) }
    var textoNota by rememberSaveable { mutableStateOf("") }
    var tipoNotaNome by rememberSaveable { mutableStateOf(TipoNota.HIPOTESE.name) }
    var citadas by rememberSaveable { mutableStateOf(listOf<String>()) }
    var notaEmEdicaoId by rememberSaveable { mutableStateOf("") }
    var folha by remember { mutableStateOf(false) }
    val tipoNota = TipoNota.entries.find { it.name == tipoNotaNome } ?: TipoNota.HIPOTESE
    val editandoNota = notaEmEdicaoId.ifBlank { null }
    LaunchedEffect(inicial.id) { modelo.restaurar(inicial.id, inicial) }
    RegistrarTempoAtivo(inicial.id)
    fun atualizar(nova: SessaoAnalise, debounce: Boolean = false) = modelo.atualizar(nova, if (debounce) 500 else 0)
    if (estado.restaurando) {
        Column(Modifier.fillMaxSize().safeDrawingPadding(), verticalArrangement = Arrangement.Center) {
            CircularProgressIndicator()
            Text("Recuperando análise…")
        }
        return
    }
    fun voltarEtapa() {
        when (sessao.etapa) {
            Etapa.DECISAO -> atualizar(sessao.copy(etapa = Etapa.HIPOTESES))
            Etapa.HIPOTESES -> atualizar(sessao.copy(etapa = Etapa.INVESTIGACAO))
            Etapa.INVESTIGACAO -> onDossie()
            Etapa.CONTRAPROVA, Etapa.RESULTADO, Etapa.CONCLUIDA -> onInicio()
        }
    }
    BackHandler { if (folha) folha = false else voltarEtapa() }
    if (folha) {
        TelaDossie(caso, arquivoCasos, { folha = false })
        return
    }
    if (sessao.etapa == Etapa.CONTRAPROVA) {
        TelaContraprova(caso, sessao, contraditor, { atualizar(it) }, { atualizar(it) }, onInicio, onSecundaria)
        return
    }
    val mensagemErro = estado.erroRecuperacao ?: estado.erro
    val textoAcaoErro = if (estado.erroRecuperacao != null) "Tentar recuperar" else "Tentar salvar"
    val aoTentarErro = {
        if (estado.erroRecuperacao != null) modelo.tentarRecuperar(inicial.id, inicial)
        else modelo.tentarSalvar()
    }
    if (sessao.etapa == Etapa.RESULTADO || sessao.etapa == Etapa.CONCLUIDA) {
        Column(Modifier.fillMaxSize()) {
            mensagemErro?.let { mensagem ->
                BannerErroAnalise(
                    mensagem = mensagem,
                    textoAcao = textoAcaoErro,
                    onAcao = aoTentarErro,
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                TelaResultado(
                    caso = caso,
                    sessao = sessao,
                    avaliador = avaliador,
                    onSessao = ::atualizar,
                    onConcluir = {
                        if (sessao.etapa == Etapa.CONCLUIDA) onInicio()
                        else scope.launch {
                            val concluida = sessao.copy(etapa = Etapa.CONCLUIDA, atualizadaEm = System.currentTimeMillis())
                            modelo.atualizar(concluida)
                            if (modelo.salvarAntesDeSair() != null) onInicio()
                        }
                    },
                    onDossie = onDossie,
                    somenteLeitura = sessao.etapa == Etapa.CONCLUIDA && sessao.avaliacao != null,
                    onMapaPontosCegos = {
                        scope.launch {
                            val salva = modelo.salvarAntesDeSair() ?: return@launch
                            onMapaPontosCegos(salva)
                        }
                    },
                    onSecundaria = onSecundaria,
                )
            }
        }
        return
    }
    val passos = when (sessao.etapa) { Etapa.INVESTIGACAO -> "1/3 Investigar"; Etapa.HIPOTESES -> "2/3 Hipóteses"; else -> "3/3 Decidir" }
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TextButton(onClick = ::voltarEtapa) { Text("← Voltar") }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(passos, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            Text(when { estado.salvando -> "Salvando…"; estado.erroRecuperacao != null -> "Falha ao recuperar"; estado.erro != null -> "Falha ao salvar"; else -> "Salvo" }, color = if (estado.erro == null && estado.erroRecuperacao == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        }
        mensagemErro?.let { mensagem ->
            BannerErroAnalise(
                mensagem = mensagem,
                textoAcao = textoAcaoErro,
                onAcao = aoTentarErro,
            )
        }
        when (sessao.etapa) {
            Etapa.INVESTIGACAO -> {
                Text("Investigar", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                OutlinedTextField(pergunta, { pergunta = it }, label = { Text("Faça uma pergunta sobre o caso") }, modifier = Modifier.fillMaxWidth())
                investigador.sugestoes(caso, sessao).forEach { sugestao -> SuggestionChip(onClick = { pergunta = sugestao }, label = { Text(sugestao) }) }
                fun investigar() {
                    val texto = pergunta.trim()
                    if (texto.isBlank() || investigacaoPendente?.isActive == true) return
                    val minha = ++rodadaInvestigacao
                    modelo.marcarOperacao(true)
                    erro = null
                    investigacaoPendente = scope.launch {
                        try {
                            val resposta = investigador.perguntar(caso, modelo.estado.value.sessao, texto)
                            if (minha != rodadaInvestigacao) return@launch
                            val atual = modelo.estado.value.sessao
                            atualizar(atual.copy(perguntas = atual.perguntas + resposta))
                            if (minha != rodadaInvestigacao) return@launch
                            pergunta = ""
                            erro = null
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: ErroIa) {
                            if (minha == rodadaInvestigacao) erro = e
                        } catch (_: Exception) {
                            if (minha == rodadaInvestigacao) erro = ErroIa("Não foi possível responder. Tente novamente.", TipoErroIa.OUTRO)
                        } finally {
                            if (minha == rodadaInvestigacao) {
                                modelo.marcarOperacao(false)
                                investigacaoPendente = null
                            }
                        }
                    }
                }
                Button(enabled = !carregando && pergunta.isNotBlank(), onClick = ::investigar) { Text(if (carregando) "Investigando…" else "Perguntar") }
                if (carregando) TextButton(onClick = { investigacaoPendente?.cancel() }) { Text("Cancelar") }
                erro?.let { PainelErroIa(it, onTentarDeNovo = ::investigar, onSecundaria = onSecundaria) }
                sessao.perguntas.forEach { p -> Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Text("Você perguntou", style = MaterialTheme.typography.labelLarge); Text(p.texto); Text("Resposta", style = MaterialTheme.typography.labelLarge); Text(p.resposta); p.fatosLiberados.mapNotNull { id -> caso.fatosOcultos.find { it.id == id } }.forEach { Text("Fato novo · ${it.descricao}", color = MaterialTheme.colorScheme.primary) } } } }
                OutlinedButton(onClick = { folha = true }, modifier = Modifier.fillMaxWidth()) { Text("Abrir dossiê") }
                Button(onClick = { atualizar(sessao.copy(etapa = Etapa.HIPOTESES)) }, modifier = Modifier.fillMaxWidth()) { Text("Seguir para hipóteses") }
            }
            Etapa.HIPOTESES -> {
                Text("Hipóteses e contradições", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FilterChip(tipoNota == TipoNota.HIPOTESE, { tipoNotaNome = TipoNota.HIPOTESE.name }, { Text("Hipótese") }); FilterChip(tipoNota == TipoNota.CONTRADICAO, { tipoNotaNome = TipoNota.CONTRADICAO.name }, { Text("Contradição") }) }
                OutlinedTextField(textoNota, { textoNota = it }, label = { Text("Anotação") }, modifier = Modifier.fillMaxWidth())
                Text("Perguntas relacionadas")
                sessao.perguntas.forEach { p -> FilterChip(p.id in citadas, { citadas = if (p.id in citadas) citadas - p.id else citadas + p.id }, { Text(p.texto) }) }
                Button(enabled = textoNota.isNotBlank(), onClick = {
                    val nota = Nota(editandoNota ?: UUID.randomUUID().toString(), tipoNota, textoNota.trim(), citadas, System.currentTimeMillis())
                    val notas = if (editandoNota == null) sessao.notas + nota else sessao.notas.map { if (it.id == editandoNota) nota else it }
                    atualizar(sessao.copy(notas = notas)); textoNota = ""; citadas = emptyList(); notaEmEdicaoId = ""
                }) { Text(if (editandoNota == null) "Adicionar anotação" else "Salvar alteração") }
                if (editandoNota != null) TextButton(onClick = { notaEmEdicaoId = ""; textoNota = ""; citadas = emptyList() }) { Text("Cancelar edição") }
                sessao.notas.forEach { n -> Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) { Text(if (n.tipo == TipoNota.HIPOTESE) "Hipótese" else "Contradição", style = MaterialTheme.typography.labelLarge); Text(n.texto); n.citaPerguntas.mapNotNull { id -> sessao.perguntas.find { it.id == id } }.forEach { Text("↳ ${it.texto}") }; Row { TextButton(onClick = { textoNota = n.texto; tipoNotaNome = n.tipo.name; citadas = n.citaPerguntas; notaEmEdicaoId = n.id }) { Text("Editar") }; TextButton(onClick = { atualizar(sessao.copy(notas = sessao.notas - n)); if (editandoNota == n.id) { notaEmEdicaoId = ""; textoNota = ""; citadas = emptyList() } }) { Text("Remover") } } } } }
                Button(onClick = { atualizar(sessao.copy(etapa = Etapa.DECISAO)) }, modifier = Modifier.fillMaxWidth()) { Text("Seguir para decisão") }
            }
            Etapa.DECISAO -> {
                Text("Decisão", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                Text("Recusar-se a decidir sem dados essenciais é válido", color = MaterialTheme.colorScheme.onSurfaceVariant)
                FormularioDecisao(
                    decisao = sessao.decisao,
                    onDecisao = { atualizar(sessao.copy(decisao = it), true) },
                    chaveRascunho = sessao.id,
                    rotuloConfianca = { "Confiança antes da contraprova: $it%" },
                    descricaoConfianca = { "Confiança antes da contraprova: $it por cento" },
                    avisoConfianca = alertaConfianca(caso, sessao),
                )
                Button(enabled = podeConcluir(sessao.decisao), onClick = { atualizar(sessao.copy(etapa = Etapa.CONTRAPROVA, confiancaAntes = sessao.decisao.confianca)) }, modifier = Modifier.fillMaxWidth()) { Text("Concluir decisão") }
            }
            Etapa.CONTRAPROVA, Etapa.RESULTADO, Etapa.CONCLUIDA -> Unit
        }
    }
}
