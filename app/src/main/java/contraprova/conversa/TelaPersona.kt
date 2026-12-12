package contraprova.conversa

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import contraprova.caso.Caso
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.ui.PainelErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun TelaPersona(caso: Caso, inicial: SessaoConversa, gerador: GeradorPersona, arquivo: ArquivoConversas, onSessao: (SessaoConversa) -> Unit, onComecar: (SessaoConversa) -> Unit, onVoltar: () -> Unit, onSecundaria: (() -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    var sessao by remember(inicial.id) { mutableStateOf(inicial) }
    var carregando by remember { mutableStateOf(false) }; var erro by remember { mutableStateOf<ErroIa?>(null) }; var job by remember { mutableStateOf<Job?>(null) }
    BackHandler { if (carregando) job?.cancel() else onVoltar() }
    LaunchedEffect(sessao.id) { if (sessao.persona == null && !carregando && erro == null) {
        carregando = true; job = scope.launch { try { val p = gerador.gerar(caso); val atual = sessao.copy(persona=p, atualizadaEm=System.currentTimeMillis()); arquivo.salvar(atual); sessao=atual; onSessao(atual) } catch (_: CancellationException) { } catch (e: ErroIa) { erro=e } catch (_: Exception) { erro=ErroIa("Não foi possível criar a persona.", TipoErroIa.OUTRO) } finally { carregando=false; job=null } }
    } }
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement=Arrangement.spacedBy(14.dp)) {
        TextButton(onClick=onVoltar) { Text("← Voltar") }; Text("Conheça o cliente", style=MaterialTheme.typography.headlineMedium); Text(caso.empresa.nomeFantasia)
        if (carregando) { CircularProgressIndicator(); Text("Criando uma persona para este caso…"); TextButton(onClick={ job?.cancel(); carregando=false }) { Text("Cancelar") } }
        erro?.let { PainelErroIa(it, onTentarDeNovo = { erro=null; carregando=true; job=scope.launch { try { val p=gerador.gerar(caso); val a=sessao.copy(persona=p,atualizadaEm=System.currentTimeMillis()); arquivo.salvar(a); sessao=a; onSessao(a) } catch (_: CancellationException) { } catch(e: ErroIa) { erro=e } catch(_:Exception) { erro=ErroIa("Não foi possível criar a persona.", TipoErroIa.OUTRO) } finally { carregando=false; job=null } } }, onSecundaria = onSecundaria) }
        sessao.persona?.let { p ->
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(18.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text(p.nome, style=MaterialTheme.typography.titleLarge); Text("${p.idade} anos · ${p.cargo}"); Text("Temperamento · ${p.temperamento}"); Text("Estilo de fala · ${p.estiloFala}")
                listOf("Prioridades" to p.prioridades, "O que irrita" to p.irritaCom, "Objeções esperadas" to p.objecoes).forEach { (t, itens) -> Text(t, style=MaterialTheme.typography.titleMedium); itens.forEach { Text("• $it") } }
            } }
            Button(onClick={ onComecar(sessao) }, modifier=Modifier.fillMaxWidth()) { Text("Começar conversa") }
        }
    }
}
