package contraprova.analise

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import contraprova.caso.Caso
import contraprova.ia.ErroIa
import contraprova.ui.LocalCoresContraprova
import contraprova.ia.TipoErroIa
import contraprova.ui.PainelErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun TelaContraprova(
    caso: Caso,
    sessao: SessaoAnalise,
    contraditor: Contraditor,
    onSessao: (SessaoAnalise) -> Unit,
    onResposta: (SessaoAnalise) -> Unit,
    onInicio: () -> Unit,
    onSecundaria: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val foco = LocalFocusManager.current
    var contraprova by remember(sessao.id) { mutableStateOf(sessao.contraprova) }
    var carregando by remember(sessao.id) { mutableStateOf(false) }
    var erro by remember(sessao.id) { mutableStateOf<ErroIa?>(null) }
    var pedido by remember(sessao.id) { mutableStateOf<Job?>(null) }
    var geracao by remember(sessao.id) { mutableIntStateOf(0) }
    var escolha by rememberSaveable(sessao.id) { mutableStateOf<Escolha?>(sessao.resposta?.escolha) }
    var argumento by rememberSaveable(sessao.id) { mutableStateOf(sessao.resposta?.argumento.orEmpty()) }
    var naoTinhaPensado by rememberSaveable(sessao.id) { mutableStateOf(sessao.resposta?.naoTinhaPensado == true) }
    val decisaoInicial = sessao.resposta?.novaDecisao ?: sessao.decisao
    var opcaoDecisaoNome by rememberSaveable(sessao.id) { mutableStateOf(decisaoInicial.opcao?.name.orEmpty()) }
    var justificativaNova by rememberSaveable(sessao.id) { mutableStateOf(decisaoInicial.justificativa) }
    var condicoesNovas by rememberSaveable(sessao.id) { mutableStateOf(decisaoInicial.condicoes) }
    var confiancaNova by rememberSaveable(sessao.id) { mutableIntStateOf(decisaoInicial.confianca) }
    val decisao = Decisao(opcaoDecisaoNome.takeIf(String::isNotEmpty)?.let(OpcaoDecisao::valueOf), justificativaNova, condicoesNovas, confiancaNova)

    fun gerar() {
        val minha = ++geracao
        pedido?.cancel()
        carregando = true
        erro = null
        pedido = scope.launch {
            try {
                val gerada = contraditor.gerar(caso, sessao)
                if (minha != geracao) return@launch
                contraprova = gerada
                val atualizada = sessao.copy(contraprova = gerada, atualizadaEm = System.currentTimeMillis())
                onSessao(atualizada)
            } catch (e: CancellationException) {
                if (minha == geracao && contraprova == null) erro = ErroIa("A contraprova foi cancelada. Tente de novo.", TipoErroIa.OUTRO)
                throw e
            } catch (e: ErroIa) {
                if (minha == geracao) erro = e
            } catch (_: Exception) {
                if (minha == geracao) erro = ErroIa("Não foi possível preparar a contraprova. Tente novamente.", TipoErroIa.OUTRO)
            } finally {
                if (minha == geracao) carregando = false
            }
        }
    }
    LaunchedEffect(sessao.id, contraprova) { if (contraprova == null && erro == null && !carregando) gerar() }

    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).imePadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TextButton(onClick = onInicio) { Text("← Voltar ao Início") }
        Text("4/5 · Contraprova", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LinearProgressIndicator(progress = { 0.8f }, modifier = Modifier.fillMaxWidth())
        Text("Contraprova", style = MaterialTheme.typography.headlineMedium)
        Text("${caso.empresa.nomeFantasia} · caso fictício", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Sua posição · ${sessao.decisao.confianca}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(rotuloDecisao(sessao.decisao), style = MaterialTheme.typography.titleMedium)
        } }
        if (carregando) {
            CircularProgressIndicator()
            Text("Preparando a contraprova…")
            TextButton(onClick = { pedido?.cancel() }) { Text("Cancelar") }
        }
        erro?.let { PainelErroIa(it, onTentarDeNovo = ::gerar, onSecundaria = onSecundaria) }
        contraprova?.let { cp ->
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Tese oposta", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(cp.teseOposta)
                    cp.argumentos.forEachIndexed { i, texto -> Text("${i + 1}. $texto") }
                }
            }
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = LocalCoresContraprova.current.successContainer)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Fato novo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(cp.fatoNovo)
                }
            }
            OutlinedButton(onClick = { naoTinhaPensado = !naoTinhaPensado }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(containerColor = if (naoTinhaPensado) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface)) {
                Text(if (naoTinhaPensado) "✓ Não tinha pensado nisso" else "Não tinha pensado nisso")
            }
            Text("Como você responde?", style = MaterialTheme.typography.titleLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = escolha == Escolha.SUSTENTO, onClick = { escolha = Escolha.SUSTENTO }, label = { Text("Sustento") })
                FilterChip(selected = escolha == Escolha.REVISO, onClick = { escolha = Escolha.REVISO }, label = { Text("Reviso") })
            }
            OutlinedTextField(argumento, { argumento = it }, modifier = Modifier.fillMaxWidth(), minLines = 3, label = { Text("Seu argumento (mínimo 30 caracteres)") })
            if (escolha == Escolha.REVISO) {
                Text("Nova decisão", style = MaterialTheme.typography.titleMedium)
                listOf(OpcaoDecisao.APROVAR to "Aprovar", OpcaoDecisao.APROVAR_COM_CONDICOES to "Aprovar com condições", OpcaoDecisao.NEGAR to "Negar", OpcaoDecisao.PEDIR_MAIS_INFORMACOES to "Pedir mais informações").forEach { (op, rotulo) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        RadioButton(decisao.opcao == op, { opcaoDecisaoNome = op.name })
                        Text(rotulo)
                    }
                }
                if (decisao.opcao == OpcaoDecisao.APROVAR_COM_CONDICOES) {
                    var condicao by rememberSaveable(sessao.id) { mutableStateOf("") }
                    OutlinedTextField(condicao, { condicao = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Nova condição") })
                    TextButton(enabled = condicao.isNotBlank(), onClick = { condicoesNovas = condicoesNovas + condicao.trim(); condicao = "" }) { Text("Adicionar condição") }
                    decisao.condicoes.forEach { c -> Text("• $c") }
                }
                OutlinedTextField(decisao.justificativa, { justificativaNova = it }, modifier = Modifier.fillMaxWidth(), minLines = 3, label = { Text("Justificativa (mínimo 30 caracteres)") })
                Text("Confiança: ${decisao.confianca}%")
                Slider(decisao.confianca.toFloat(), { confiancaNova = it.toInt() }, valueRange = 0f..100f)
                problemasDecisao(decisao).forEach { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
            Button(
                enabled = podeEnviarResposta(escolha, argumento, decisao),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    foco.clearFocus()
                    val nova = sessao.copy(
                        etapa = Etapa.RESULTADO,
                        resposta = RespostaContraprova(escolha!!, argumento.trim(), if (escolha == Escolha.REVISO) decisao else null, naoTinhaPensado, System.currentTimeMillis()),
                        atualizadaEm = System.currentTimeMillis(),
                    )
                    onResposta(nova)
                },
            ) { Text("Enviar resposta") }
        }
        Spacer(Modifier.height(12.dp))
    }
}
