package contraprova.analise

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import contraprova.caso.Caso
import contraprova.caso.ArquivoCasos
import contraprova.caso.TelaDossie
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.ui.PainelErroIa
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import java.util.UUID

@Composable
fun TelaAnalise(caso: Caso, inicial: SessaoAnalise, investigador: Investigador, arquivo: ArquivoSessoes, arquivoCasos: ArquivoCasos, contraditor: Contraditor, avaliador: Avaliador, onDossie: () -> Unit, onInicio: () -> Unit, onMapaPontosCegos: () -> Unit = {}, onSecundaria: (() -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    var sessao by remember(caso.id) { mutableStateOf(inicial) }
    var pergunta by remember { mutableStateOf("") }
    var carregando by remember { mutableStateOf(false) }
    var investigacaoPendente by remember { mutableStateOf<Job?>(null) }
    var erro by remember { mutableStateOf<ErroIa?>(null) }
    var textoNota by remember { mutableStateOf("") }
    var tipoNota by remember { mutableStateOf(TipoNota.HIPOTESE) }
    var citadas by remember { mutableStateOf(setOf<String>()) }
    var condicao by remember { mutableStateOf("") }
    var folha by remember { mutableStateOf(false) }
    var salvamentoPendente by remember { mutableStateOf<Job?>(null) }
    var ultimaVersaoPendente by remember { mutableStateOf<SessaoAnalise?>(null) }
    val versaoAoSair = rememberUpdatedState(ultimaVersaoPendente)
    DisposableEffect(arquivo, caso.id) {
        onDispose {
            versaoAoSair.value?.let { pendente ->
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { arquivo.salvar(pendente) }
            }
        }
    }
    fun atualizar(nova: SessaoAnalise, debounce: Boolean = false) {
        val atualizada = nova.copy(atualizadaEm = System.currentTimeMillis())
        sessao = atualizada
        ultimaVersaoPendente = atualizada
        salvamentoPendente?.cancel()
        salvamentoPendente = scope.launch {
            if (debounce) delay(500)
            withContext(Dispatchers.IO) { arquivo.salvar(atualizada) }
            if (ultimaVersaoPendente == atualizada) ultimaVersaoPendente = null
        }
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
    if (sessao.etapa == Etapa.RESULTADO || sessao.etapa == Etapa.CONCLUIDA) {
        TelaResultado(
            caso = caso,
            sessao = sessao,
            avaliador = avaliador,
            onSessao = ::atualizar,
            onConcluir = {
                if (sessao.etapa == Etapa.CONCLUIDA) onInicio()
                else scope.launch {
                    val concluida = sessao.copy(etapa = Etapa.CONCLUIDA, atualizadaEm = System.currentTimeMillis())
                    arquivo.salvar(concluida)
                    sessao = concluida
                    onInicio()
                }
            },
            onDossie = onDossie,
            somenteLeitura = sessao.etapa == Etapa.CONCLUIDA,
            onMapaPontosCegos = onMapaPontosCegos,
            onSecundaria = onSecundaria,
        )
        return
    }
    val passos = when (sessao.etapa) { Etapa.INVESTIGACAO -> "1/3 Investigar"; Etapa.HIPOTESES -> "2/3 Hipóteses"; else -> "3/3 Decidir" }
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TextButton(onClick = ::voltarEtapa) { Text("← Voltar") }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(passos, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() }); Text(if (ultimaVersaoPendente != null) "Salvando…" else "Salvo", color = MaterialTheme.colorScheme.primary) }
        when (sessao.etapa) {
            Etapa.INVESTIGACAO -> {
                Text("Investigar", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                OutlinedTextField(pergunta, { pergunta = it }, label = { Text("Faça uma pergunta sobre o caso") }, modifier = Modifier.fillMaxWidth())
                investigador.sugestoes(caso, sessao).forEach { sugestao -> SuggestionChip(onClick = { pergunta = sugestao }, label = { Text(sugestao) }) }
                Button(enabled = !carregando && pergunta.isNotBlank(), onClick = {
                    val texto = pergunta.trim(); carregando = true; erro = null
                    investigacaoPendente = scope.launch { try { val resposta = investigador.perguntar(caso, sessao, texto); atualizar(sessao.copy(perguntas = sessao.perguntas + resposta)); pergunta = "" } catch (_: CancellationException) { } catch (e: ErroIa) { erro = e } catch (_: Exception) { erro = ErroIa("Não foi possível responder. Tente novamente.", TipoErroIa.OUTRO) } finally { carregando = false } }
                }) { Text(if (carregando) "Investigando…" else "Perguntar") }
                if (carregando) TextButton(onClick = { investigacaoPendente?.cancel(); carregando = false }) { Text("Cancelar") }
                erro?.let { PainelErroIa(it, onTentarDeNovo = { val texto = pergunta.trim(); carregando = true; investigacaoPendente = scope.launch { try { val resposta = investigador.perguntar(caso, sessao, texto); atualizar(sessao.copy(perguntas = sessao.perguntas + resposta)); pergunta = "" } catch (_: CancellationException) { } catch (e: ErroIa) { erro = e } catch (_: Exception) { erro = ErroIa("Não foi possível responder. Tente novamente.", TipoErroIa.OUTRO) } finally { carregando = false } } }, onSecundaria = onSecundaria) }
                sessao.perguntas.forEach { p -> Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Text("Você perguntou", style = MaterialTheme.typography.labelLarge); Text(p.texto); Text("Resposta", style = MaterialTheme.typography.labelLarge); Text(p.resposta); p.fatosLiberados.mapNotNull { id -> caso.fatosOcultos.find { it.id == id } }.forEach { Text("Fato novo · ${it.descricao}", color = MaterialTheme.colorScheme.primary) } } } }
                OutlinedButton(onClick = { folha = true }, modifier = Modifier.fillMaxWidth()) { Text("Abrir dossiê") }
                Button(onClick = { atualizar(sessao.copy(etapa = Etapa.HIPOTESES)) }, modifier = Modifier.fillMaxWidth()) { Text("Seguir para hipóteses") }
            }
            Etapa.HIPOTESES -> {
                Text("Hipóteses e contradições", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FilterChip(tipoNota == TipoNota.HIPOTESE, { tipoNota = TipoNota.HIPOTESE }, { Text("Hipótese") }); FilterChip(tipoNota == TipoNota.CONTRADICAO, { tipoNota = TipoNota.CONTRADICAO }, { Text("Contradição") }) }
                OutlinedTextField(textoNota, { textoNota = it }, label = { Text("Anotação") }, modifier = Modifier.fillMaxWidth())
                Text("Perguntas relacionadas")
                sessao.perguntas.forEach { p -> FilterChip(p.id in citadas, { citadas = if (p.id in citadas) citadas - p.id else citadas + p.id }, { Text(p.texto) }) }
                Button(enabled = textoNota.isNotBlank(), onClick = { val nota = Nota(UUID.randomUUID().toString(), tipoNota, textoNota.trim(), citadas.toList(), System.currentTimeMillis()); atualizar(sessao.copy(notas = sessao.notas + nota)); textoNota = ""; citadas = emptySet() }) { Text("Adicionar anotação") }
                sessao.notas.forEach { n -> Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) { Text(if (n.tipo == TipoNota.HIPOTESE) "Hipótese" else "Contradição", style = MaterialTheme.typography.labelLarge); Text(n.texto); n.citaPerguntas.mapNotNull { id -> sessao.perguntas.find { it.id == id } }.forEach { Text("↳ ${it.texto}") }; Row { TextButton(onClick = { textoNota = n.texto; tipoNota = n.tipo; citadas = n.citaPerguntas.toSet(); atualizar(sessao.copy(notas = sessao.notas - n)) }) { Text("Editar") }; TextButton(onClick = { atualizar(sessao.copy(notas = sessao.notas - n)) }) { Text("Remover") } } } } }
                Button(onClick = { atualizar(sessao.copy(etapa = Etapa.DECISAO)) }, modifier = Modifier.fillMaxWidth()) { Text("Seguir para decisão") }
            }
            Etapa.DECISAO -> {
                Text("Decisão", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                Text("Recusar-se a decidir sem dados essenciais é válido", color = MaterialTheme.colorScheme.onSurfaceVariant)
                val opcoes = listOf(OpcaoDecisao.APROVAR to "Aprovar", OpcaoDecisao.APROVAR_COM_CONDICOES to "Aprovar com condições", OpcaoDecisao.NEGAR to "Negar", OpcaoDecisao.PEDIR_MAIS_INFORMACOES to "Pedir mais informações")
                opcoes.forEach { (op, rotulo) -> Row { RadioButton(sessao.decisao.opcao == op, { atualizar(sessao.copy(decisao = sessao.decisao.copy(opcao = op)), true) }); Text(rotulo, Modifier.padding(top = 12.dp)) } }
                if (sessao.decisao.opcao == OpcaoDecisao.APROVAR_COM_CONDICOES) {
                    OutlinedTextField(condicao, { condicao = it }, label = { Text("Condição") }, modifier = Modifier.fillMaxWidth())
                    TextButton(enabled = condicao.isNotBlank(), onClick = { atualizar(sessao.copy(decisao = sessao.decisao.copy(condicoes = sessao.decisao.condicoes + condicao.trim())), true); condicao = "" }) { Text("Adicionar condição") }
                    sessao.decisao.condicoes.forEach { c -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("• $c"); TextButton(onClick = { atualizar(sessao.copy(decisao = sessao.decisao.copy(condicoes = sessao.decisao.condicoes - c)), true) }) { Text("Remover") } } }
                }
                OutlinedTextField(sessao.decisao.justificativa, { atualizar(sessao.copy(decisao = sessao.decisao.copy(justificativa = it)), true) }, label = { Text("Justificativa (mínimo 30 caracteres)") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
                Text("Confiança: ${sessao.decisao.confianca}%")
                Slider(sessao.decisao.confianca.toFloat(), { atualizar(sessao.copy(decisao = sessao.decisao.copy(confianca = it.toInt())), true) }, valueRange = 0f..100f)
                if (sessao.decisao.confianca >= 70 && caso.documentosFaltantes.isNotEmpty()) Text("Confiança alta com ${caso.documentosFaltantes.size} documentos faltando?", color = contraprova.ui.LocalCoresContraprova.current.warning)
                Button(enabled = podeConcluir(sessao.decisao), onClick = { atualizar(sessao.copy(etapa = Etapa.CONTRAPROVA)) }, modifier = Modifier.fillMaxWidth()) { Text("Concluir decisão") }
            }
            Etapa.CONTRAPROVA, Etapa.RESULTADO, Etapa.CONCLUIDA -> Unit
        }
    }
}
