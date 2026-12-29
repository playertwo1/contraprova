package contraprova.relatorio

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.dados.RegistroFalhas
import contraprova.ui.Apoio
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoTexto
import contraprova.ui.IconesContraprova
import contraprova.ui.Raios
import contraprova.ui.Titulo
import contraprova.ui.numero
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Folha modal reutilizável para prévia, seleção de seções, salvamento local em PDF A4,
 * compartilhamento explícito via `FileProvider` e cópia do resumo textual (C20).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolhaExportarRelatorio(
    relatorio: RelatorioCoaching,
    onDispensar: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val estadoFolha = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val estado =
        remember(relatorio.geradoEm, relatorio.nomeArquivoSugerido, context, scope) {
            EstadoExportacaoRelatorio(relatorio, context, scope)
        }
    // O relatório pode ser corrigido com o mesmo nome e horário: a seleção fica, o documento acompanha.
    SideEffect { estado.relatorio = relatorio }
    val salvarDocumento =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/pdf"),
        ) { uri -> estado.aoEscolherDestinoSalvar(uri) }

    ModalBottomSheet(
        onDismissRequest = { if (!estado.processando) onDispensar() },
        sheetState = estadoFolha,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            CabecalhoFolhaRelatorio(
                paginasEstimadas = estado.paginasEstimadas,
                onFechar = { if (!estado.processando) onDispensar() },
            )
            SecoesIncluidasRelatorio(
                secoes = relatorio.secoes,
                selecionadas = estado.secoesSelecionadas,
                onAlternar = estado::alternarSecao,
            )
            PreviaTextoRelatorio(relatorio, estado.secoesSelecionadas, estado.textoPrevia)
            AvisoPrivacidadeRelatorio(relatorio.avisoPrivacidade)
            estado.mensagemStatus?.let { texto ->
                Text(
                    text = texto,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (estado.statusErro) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
            AcoesExportarRelatorio(
                processando = estado.processando,
                podeExportar = estado.podeExportar,
                onSalvar = {
                    estado.limparStatus()
                    salvarDocumento.launch(relatorio.nomeArquivoSugerido)
                },
                onCompartilhar = estado::compartilharPdf,
                onCopiar = estado::copiarResumo,
            )
        }
    }
}

@Stable
private class EstadoExportacaoRelatorio(
    relatorioInicial: RelatorioCoaching,
    private val context: Context,
    private val scope: CoroutineScope,
) {
    var relatorio by mutableStateOf(relatorioInicial)
    var secoesSelecionadas by mutableStateOf(relatorioInicial.secoesPadrao())
        private set
    var processando by mutableStateOf(false)
        private set
    var mensagemStatus by mutableStateOf<String?>(null)
        private set
    var statusErro by mutableStateOf(false)
        private set

    val paginasEstimadas by derivedStateOf { estimarQuantidadePaginas(relatorio, secoesSelecionadas) }
    val textoPrevia by derivedStateOf { formatarTextoResumo(relatorio, secoesSelecionadas) }

    val podeExportar: Boolean
        get() = secoesSelecionadas.isNotEmpty() && !processando

    fun alternarSecao(
        id: String,
        ativo: Boolean,
    ) {
        secoesSelecionadas = if (ativo) secoesSelecionadas + id else secoesSelecionadas - id
        mensagemStatus = null
    }

    fun limparStatus() {
        mensagemStatus = null
    }

    fun aoEscolherDestinoSalvar(uri: Uri?) {
        if (uri == null) {
            statusErro = true
            mensagemStatus = "Salvamento cancelado. Nenhum arquivo foi gravado."
            return
        }
        if (processando) return
        processando = true
        statusErro = false
        mensagemStatus = "Gerando PDF…"
        scope.launch {
            try {
                val bytes =
                    withContext(Dispatchers.IO) {
                        RenderizadorPdfAndroid.gerarBytes(relatorio, secoesSelecionadas)
                    }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { saida ->
                        saida.write(bytes)
                        saida.flush()
                    } ?: error("Não foi possível abrir o destino escolhido.")
                }
                statusErro = false
                mensagemStatus = "PDF salvo localmente."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RegistroFalhas.registrar("salvar relatório pdf", e)
                withContext(Dispatchers.IO) {
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
                }
                statusErro = true
                mensagemStatus = "Não foi possível concluir o PDF. Verifique o espaço disponível e tente novamente."
            } finally {
                processando = false
            }
        }
    }

    fun compartilharPdf() {
        if (!podeExportar) return
        processando = true
        statusErro = false
        mensagemStatus = "Preparando compartilhamento…"
        scope.launch {
            var criado: File? = null
            try {
                val arquivo =
                    withContext(Dispatchers.IO) {
                        val bytes = RenderizadorPdfAndroid.gerarBytes(relatorio, secoesSelecionadas)
                        criarArquivoTemporarioRelatorio(
                            context.cacheDir,
                            relatorio.nomeArquivoSugerido,
                            bytes,
                        ).also { criado = it }
                    }
                val intent = criarIntentCompartilharPdf(context, arquivo, relatorio.tituloPrincipal)
                mensagemStatus = null
                context.startActivity(intent)
            } catch (e: Exception) {
                criado?.let { withContext(NonCancellable + Dispatchers.IO) { apagarTemporarioRelatorio(it) } }
                if (e is CancellationException) throw e
                RegistroFalhas.registrar("compartilhar relatório pdf", e)
                statusErro = true
                mensagemStatus = "Não foi possível preparar o compartilhamento do PDF."
            } finally {
                processando = false
            }
        }
    }

    fun copiarResumo() {
        val gerenciador = context.getSystemService(ClipboardManager::class.java)
        if (gerenciador != null) {
            gerenciador.setPrimaryClip(ClipData.newPlainText(relatorio.tituloDocumento, textoPrevia))
            statusErro = false
            mensagemStatus = "Resumo copiado para a área de transferência."
        } else {
            statusErro = true
            mensagemStatus = "Não foi possível copiar o resumo."
        }
    }
}

@Composable
private fun CabecalhoFolhaRelatorio(
    paginasEstimadas: Int,
    onFechar: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Titulo("Exportar relatório", estilo = MaterialTheme.typography.headlineSmall)
            val rotuloPaginas = if (paginasEstimadas == 1) "1 página A4" else "$paginasEstimadas páginas A4"
            Apoio("Geração local em PDF · $rotuloPaginas")
        }
        IconButton(onClick = onFechar) {
            Icon(imageVector = IconesContraprova.Fechar, contentDescription = "Fechar")
        }
    }
}

@Composable
private fun SecoesIncluidasRelatorio(
    secoes: List<SecaoRelatorio>,
    selecionadas: Set<String>,
    onAlternar: (String, Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "Seções incluídas",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { heading() },
        )
        secoes.forEach { secao ->
            val marcada = secao.id in selecionadas
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(
                            value = marcada,
                            role = Role.Checkbox,
                            onValueChange = { ativo -> onAlternar(secao.id, ativo) },
                        ).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Checkbox(checked = marcada, onCheckedChange = null)
                Text(
                    text = secao.titulo,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (marcada) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (selecionadas.isEmpty()) {
            Text(
                text = "Selecione ao menos uma seção para exportar.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun PreviaTextoRelatorio(
    relatorio: RelatorioCoaching,
    secoesSelecionadas: Set<String>,
    textoPrevia: String,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Raios.papel),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 112.dp, max = 188.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = relatorio.tituloDocumento,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "PDF",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = relatorio.tituloPrincipal,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                relatorio.pontuacaoDestaque?.let { nota ->
                    Text(
                        text = nota,
                        style = MaterialTheme.typography.numero,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Apoio(relatorio.resumoCurto, estilo = MaterialTheme.typography.bodySmall)
            relatorio.recomendacaoCurta?.let { recomendacao ->
                Apoio(recomendacao, estilo = MaterialTheme.typography.bodySmall)
            }
            if (secoesSelecionadas.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Apoio(textoPrevia, estilo = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun AvisoPrivacidadeRelatorio(avisoPrivacidade: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = IconesContraprova.Cadeado,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Apoio(avisoPrivacidade, estilo = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun AcoesExportarRelatorio(
    processando: Boolean,
    podeExportar: Boolean,
    onSalvar: () -> Unit,
    onCompartilhar: () -> Unit,
    onCopiar: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Botao(
            onClick = onSalvar,
            enabled = podeExportar,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (processando) "Gerando PDF…" else "Salvar PDF")
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BotaoContorno(
                onClick = onCompartilhar,
                enabled = podeExportar,
                modifier = Modifier.weight(1f),
            ) {
                Text("Compartilhar")
            }
            BotaoTexto(
                onClick = onCopiar,
                enabled = podeExportar,
                modifier = Modifier.weight(1f),
            ) {
                Text("Copiar resumo")
            }
        }
    }
}
