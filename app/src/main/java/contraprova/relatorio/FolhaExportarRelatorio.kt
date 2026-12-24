package contraprova.relatorio

import android.content.ClipData
import android.content.ClipboardManager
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
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import contraprova.ui.IconesContraprova
import contraprova.ui.Raios
import contraprova.ui.numero
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
    var secoesSelecionadas by remember(relatorio.geradoEm, relatorio.nomeArquivoSugerido) {
        mutableStateOf(relatorio.secoesPadrao())
    }
    var processando by remember { mutableStateOf(false) }
    var mensagemStatus by remember { mutableStateOf<String?>(null) }
    var statusErro by remember { mutableStateOf(false) }
    var temporarioPendente by remember { mutableStateOf<File?>(null) }

    val paginasEstimadas =
        remember(relatorio, secoesSelecionadas) {
            estimarQuantidadePaginas(relatorio, secoesSelecionadas)
        }
    val textoPrevia =
        remember(relatorio, secoesSelecionadas) {
            formatarTextoResumo(relatorio, secoesSelecionadas)
        }
    val podeExportar = secoesSelecionadas.isNotEmpty() && !processando

    DisposableEffect(Unit) {
        onDispose {
            val arquivo = temporarioPendente
            temporarioPendente = null
            apagarTemporarioRelatorio(arquivo)
        }
    }

    val salvarDocumento =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/pdf"),
        ) { uri ->
            if (uri == null) {
                statusErro = true
                mensagemStatus = "Salvamento cancelado. Nenhum arquivo foi gravado."
                return@rememberLauncherForActivityResult
            }
            if (processando) return@rememberLauncherForActivityResult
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
                        runCatching {
                            DocumentsContract.deleteDocument(context.contentResolver, uri)
                        }
                    }
                    statusErro = true
                    mensagemStatus =
                        "Não foi possível concluir o PDF. Verifique o espaço disponível e tente novamente."
                } finally {
                    processando = false
                }
            }
        }

    val compartilharDocumento =
        rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult(),
        ) {
            val arquivo = temporarioPendente
            temporarioPendente = null
            scope.launch(Dispatchers.IO) {
                apagarTemporarioRelatorio(arquivo)
            }
        }

    ModalBottomSheet(
        onDismissRequest = {
            if (!processando) {
                apagarTemporarioRelatorio(temporarioPendente)
                temporarioPendente = null
                onDispensar()
            }
        },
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
            // Cabeçalho da folha
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Exportar relatório",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() },
                    )
                    val rotuloPaginas =
                        if (paginasEstimadas == 1) "1 página A4" else "$paginasEstimadas páginas A4"
                    Text(
                        text = "Geração local em PDF · $rotuloPaginas",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = {
                        if (!processando) {
                            apagarTemporarioRelatorio(temporarioPendente)
                            temporarioPendente = null
                            onDispensar()
                        }
                    },
                ) {
                    Icon(
                        imageVector = IconesContraprova.Fechar,
                        contentDescription = "Fechar",
                    )
                }
            }

            // Seleção de seções
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Seções incluídas",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { heading() },
                )
                relatorio.secoes.forEach { secao ->
                    val marcada = secao.id in secoesSelecionadas
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .toggleable(
                                    value = marcada,
                                    role = Role.Checkbox,
                                    onValueChange = { ativo ->
                                        secoesSelecionadas =
                                            if (ativo) {
                                                secoesSelecionadas + secao.id
                                            } else {
                                                secoesSelecionadas - secao.id
                                            }
                                        mensagemStatus = null
                                    },
                                ).padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Checkbox(
                            checked = marcada,
                            onCheckedChange = null,
                        )
                        Text(
                            text = secao.titulo,
                            style = MaterialTheme.typography.bodyMedium,
                            color =
                                if (marcada) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                        )
                    }
                }
                if (secoesSelecionadas.isEmpty()) {
                    Text(
                        text = "Selecione ao menos uma seção para exportar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            // Cartão compacto e rolável de prévia textual acessível
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(Raios.padrao),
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
                    Text(
                        text = relatorio.resumoCurto,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    relatorio.recomendacaoCurta?.let { recomendacao ->
                        Text(
                            text = recomendacao,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (secoesSelecionadas.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = textoPrevia,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Aviso de privacidade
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
                Text(
                    text = relatorio.avisoPrivacidade,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Mensagem de status / erro / recuperação
            mensagemStatus?.let { texto ->
                Text(
                    text = texto,
                    style = MaterialTheme.typography.bodyMedium,
                    color =
                        if (statusErro) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                )
            }

            // Barra de ações separadas: Salvar PDF, Compartilhar e Copiar resumo
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        mensagemStatus = null
                        salvarDocumento.launch(relatorio.nomeArquivoSugerido)
                    },
                    enabled = podeExportar,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(if (processando) "Gerando PDF…" else "Salvar PDF")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            if (!podeExportar) return@OutlinedButton
                            processando = true
                            statusErro = false
                            mensagemStatus = "Preparando compartilhamento…"
                            scope.launch {
                                var criado: File? = null
                                try {
                                    criado =
                                        withContext(Dispatchers.IO) {
                                            val bytes =
                                                RenderizadorPdfAndroid.gerarBytes(
                                                    relatorio,
                                                    secoesSelecionadas,
                                                )
                                            criarArquivoTemporarioRelatorio(
                                                context.cacheDir,
                                                relatorio.nomeArquivoSugerido,
                                                bytes,
                                            )
                                        }
                                    temporarioPendente = criado
                                    val intent =
                                        criarIntentCompartilharPdf(
                                            context,
                                            criado,
                                            relatorio.tituloPrincipal,
                                        )
                                    mensagemStatus = null
                                    compartilharDocumento.launch(intent)
                                } catch (e: CancellationException) {
                                    apagarTemporarioRelatorio(criado)
                                    throw e
                                } catch (e: Exception) {
                                    RegistroFalhas.registrar("compartilhar relatório pdf", e)
                                    apagarTemporarioRelatorio(criado)
                                    temporarioPendente = null
                                    statusErro = true
                                    mensagemStatus =
                                        "Não foi possível preparar o compartilhamento do PDF."
                                } finally {
                                    processando = false
                                }
                            }
                        },
                        enabled = podeExportar,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Text("Compartilhar")
                    }
                    TextButton(
                        onClick = {
                            val gerenciador =
                                context.getSystemService(ClipboardManager::class.java)
                            if (gerenciador != null) {
                                gerenciador.setPrimaryClip(
                                    ClipData.newPlainText(
                                        relatorio.tituloDocumento,
                                        textoPrevia,
                                    ),
                                )
                                statusErro = false
                                mensagemStatus = "Resumo copiado para a área de transferência."
                            } else {
                                statusErro = true
                                mensagemStatus = "Não foi possível copiar o resumo."
                            }
                        },
                        enabled = podeExportar,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Text("Copiar resumo")
                    }
                }
            }
        }
    }
}
