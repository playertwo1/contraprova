package contraprova.diagnostico

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import contraprova.dados.EsforcoRaciocinio
import contraprova.dados.RepositorioConfig
import contraprova.dados.TipoProvedorIa
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import contraprova.ui.Botao
import contraprova.ui.Escala
import contraprova.ui.LinhaDado
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.PainelErroIa
import contraprova.ui.Registrando
import contraprova.ui.Simbolo
import contraprova.ui.Tela
import contraprova.ui.TituloGrande
import contraprova.ui.TopoTela
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

private const val SCHEMA_EMPRESA =
    """{"type":"object","properties":{"empresa":{"type":"string"},"setor":{"type":"string"}},"required":["empresa","setor"],"additionalProperties":false}"""

private val PT_BR: Locale = Locale.forLanguageTag("pt-BR")

private data class ModeloUsado(
    val modelo: String,
    val provedor: TipoProvedorIa,
    val esforco: EsforcoRaciocinio,
)

private fun formatarTempoTeste(tempoMs: Long): String =
    if (tempoMs >= 1_000L) {
        String.format(PT_BR, "%.1f s", tempoMs / 1000.0)
    } else {
        "$tempoMs ms"
    }

internal fun extrairEmpresaValida(json: String): String? =
    runCatching {
        val objeto = Json.parseToJsonElement(json).jsonObject
        val empresa =
            objeto["empresa"]
                ?.jsonPrimitive
                ?.takeIf { it.isString }
                ?.content
                ?.takeIf { it.isNotBlank() } ?: return null
        objeto["setor"]
            ?.jsonPrimitive
            ?.takeIf { it.isString }
            ?.content
            ?.takeIf { it.isNotBlank() } ?: return null
        empresa
    }.getOrNull()

@Composable
fun TelaTesteIa(
    provedorIa: ProvedorIa,
    repositorioConfig: RepositorioConfig,
    onVoltar: () -> Unit,
    onSecundaria: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val tintas = LocalTintas.current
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
                val duracao = (System.nanoTime() - inicio) / 1_000_000
                if (extrairEmpresaValida(resposta) == null) {
                    throw ErroIa("A IA respondeu, mas fora do formato pedido. Teste de novo ou troque o modelo em Ajustes.", TipoErroIa.OUTRO)
                }
                tempoMs = duracao
                json = resposta
            } catch (e: CancellationException) {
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

    Tela(
        cor = tintas.papel,
        topo = { TopoTela("Testar a IA", onVoltar = onVoltar) },
        rodape = {
            Botao(
                enabled = !ocupado,
                onClick = ::testar,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    when {
                        ocupado -> "Consultando…"
                        json != null || erro != null -> "Testar de novo"
                        else -> "Testar a IA"
                    },
                )
            }
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when {
                ocupado -> {
                    Registrando(Modifier.size(160.dp, 120.dp))
                    Spacer(Modifier.height(4.dp))
                    TituloGrande("Consultando a IA…")
                    Text(
                        text = "Pedimos uma empresa inventada para conferir se a resposta chega no formato certo.",
                        color = tintas.tinta2,
                        style = Escala.corpo.copy(fontSize = 18.sp, lineHeight = 24.5.sp),
                    )
                    modelo?.let { TabelaModeloTeste(it, null, null) }
                }
                erro != null -> {
                    PainelErroIa(
                        erro = erro!!,
                        onTentarDeNovo = ::testar,
                        onSecundaria = onSecundaria,
                    )
                    modelo?.let { TabelaModeloTeste(it, null, null) }
                }
                json != null -> {
                    val respostaJson = json!!
                    val empresa = remember(respostaJson) { extrairEmpresaValida(respostaJson) }
                    Simbolo(Modifier.size(160.dp, 120.dp), fora = { 0f })
                    Spacer(Modifier.height(4.dp))
                    TituloGrande("Está respondendo.")
                    Text(
                        text = "Pedimos uma empresa inventada e a resposta chegou no formato certo.",
                        color = tintas.tinta,
                        style = Escala.corpo.copy(fontSize = 18.sp, lineHeight = 24.5.sp),
                    )
                    modelo?.let { TabelaModeloTeste(it, tempoMs, empresa) }
                }
                else -> {
                    Simbolo(Modifier.size(160.dp, 120.dp), fora = { 0f })
                    Spacer(Modifier.height(4.dp))
                    TituloGrande("Conferir se a IA responde.")
                    Text(
                        text = "Pedimos uma empresa inventada para conferir se o provedor e o modelo respondem no formato certo.",
                        color = tintas.tinta2,
                        style = Escala.corpo.copy(fontSize = 18.sp, lineHeight = 24.5.sp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TabelaModeloTeste(
    usado: ModeloUsado,
    tempoMs: Long?,
    empresa: String?,
) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        var primeiro = true
        if (tempoMs != null) {
            LinhaDado("Tempo", formatarTempoTeste(tempoMs), fio = false)
            primeiro = false
        }
        LinhaDado("Provedor", usado.provedor.rotulo, fio = !primeiro)
        LinhaDado("Modelo", usado.modelo)
        LinhaDado("Esforço", usado.esforco.rotulo)
        if (empresa != null) {
            LinhaDado("Empresa", empresa)
        }
    }
}
