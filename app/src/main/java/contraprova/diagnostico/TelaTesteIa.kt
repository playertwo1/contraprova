package contraprova.diagnostico

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import contraprova.dados.EsforcoRaciocinio
import contraprova.dados.RepositorioConfig
import contraprova.dados.TipoProvedorIa
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import contraprova.ui.Botao
import contraprova.ui.BotaoVoltarPadrao
import contraprova.ui.PainelErroIa
import contraprova.ui.Titulo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val SCHEMA_EMPRESA = """{"type":"object","properties":{"empresa":{"type":"string"},"setor":{"type":"string"}},"required":["empresa","setor"],"additionalProperties":false}"""

private data class ModeloUsado(
    val modelo: String,
    val provedor: TipoProvedorIa,
    val esforco: EsforcoRaciocinio,
)

@Composable
fun TelaTesteIa(
    provedorIa: ProvedorIa,
    repositorioConfig: RepositorioConfig,
    onVoltar: () -> Unit,
    onSecundaria: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    var ocupado by remember { mutableStateOf(false) }
    var modelo by remember { mutableStateOf<ModeloUsado?>(null) }
    var json by remember { mutableStateOf<String?>(null) }
    var tempoMs by remember { mutableStateOf<Long?>(null) }
    var erro by remember { mutableStateOf<ErroIa?>(null) }
    BackHandler(onBack = onVoltar)

    fun testar() {
        scope.launch {
            ocupado = true
            erro = null
            json = null
            modelo = null
            tempoMs = null
            try {
                val configurada = repositorioConfig.carregar()
                val usado =
                    ModeloUsado(
                        modelo = configurada.modelos.getValue(Papel.GERADOR),
                        provedor = configurada.provedores.getValue(Papel.GERADOR),
                        esforco = configurada.esforcos.getValue(Papel.GERADOR),
                    )
                modelo = usado
                val inicio = System.nanoTime()
                val resposta =
                    provedorIa.gerarJson(
                        Papel.GERADOR,
                        "Invente uma empresa fictícia e indique seu setor econômico. Responda apenas no formato solicitado.",
                        SCHEMA_EMPRESA,
                    )
                tempoMs = (System.nanoTime() - inicio) / 1_000_000
                json = resposta
            } catch (
                e: CancellationException,
            ) {
                throw e
            } catch (e: ErroIa) {
                erro = e
            } catch (_: Exception) {
                erro = ErroIa("Não foi possível preparar o teste.", TipoErroIa.OUTRO)
            } finally {
                ocupado = false
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BotaoVoltarPadrao(onClick = onVoltar)
        Titulo("Teste de IA")
        Botao(enabled = !ocupado, onClick = ::testar) {
            Text(if (ocupado) "Consultando…" else "Testar IA")
        }

        erro?.let { PainelErroIa(it, onTentarDeNovo = ::testar, onSecundaria = onSecundaria) }
        modelo?.let {
            Text("Modelo usado: ${it.modelo} (${it.provedor.rotulo} · Esforço: ${it.esforco.rotulo})")
        }
        tempoMs?.let { Text("Tempo: $it ms") }
        json?.let {
            Text("JSON recebido", style = MaterialTheme.typography.titleMedium)
            Text(it, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
