package contraprova.relatorio

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import contraprova.dados.RegistroFalhas
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoTexto
import contraprova.ui.Escala
import contraprova.ui.Fio
import contraprova.ui.IconesContraprova
import contraprova.ui.LinhaLigaDesliga
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.ParDeBotoes
import contraprova.ui.Raios
import contraprova.ui.Simbolo
import contraprova.ui.TintasClaras
import contraprova.ui.TopoTela
import contraprova.ui.archivo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.ZoneId

private val REGEX_RAZAO_NOTA = Regex("(\\d+(?:[.,]\\d+)?)\\s*(?:de|/)\\s*(\\d+(?:[.,]\\d+)?)")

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
    val tintas = LocalTintas.current
    val estadoFolha = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // Sobrevive à recriação da tela com o seletor de destino aberto: o PDF sai com as seções escolhidas.
    val secoes = rememberSaveable { mutableStateOf(ArrayList(relatorio.secoesPadrao())) }
    val estado = remember(context, scope) { EstadoExportacaoRelatorio(relatorio, secoes, context, scope) }
    // O relatório pode ser corrigido com o mesmo nome e horário: a seleção fica, o documento acompanha.
    SideEffect { estado.relatorio = relatorio }
    val salvarDocumento =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/pdf"),
        ) { uri -> estado.aoEscolherDestinoSalvar(uri) }

    ModalBottomSheet(
        onDismissRequest = { if (!estado.processando) onDispensar() },
        sheetState = estadoFolha,
        containerColor = tintas.bandeja,
        contentColor = tintas.tinta,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
        ) {
            TopoTela(
                titulo = "Exportar relatório",
                onVoltar = { if (!estado.processando) onDispensar() },
                iconeVoltar = IconesContraprova.Fechar,
                descricaoVoltar = "Fechar",
            )
            Column(
                modifier =
                    Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PreviaPaginaRelatorio(
                    relatorio = relatorio,
                    secoesSelecionadas = estado.secoesSelecionadas,
                )
                val rotuloPaginas =
                    if (estado.totalPaginas == 1) {
                        "Prévia · 1 página A4"
                    } else {
                        "Prévia · ${estado.totalPaginas} páginas A4"
                    }
                Text(
                    text = rotuloPaginas,
                    color = tintas.tinta2,
                    style = Escala.apoio,
                    modifier = Modifier.padding(top = 10.dp, bottom = 14.dp),
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(Raios.papel),
                    color = tintas.papel,
                    contentColor = tintas.tinta,
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        Text(
                            text = "Seções incluídas",
                            style = Escala.apoio.copy(fontFamily = archivo(640), fontWeight = FontWeight(640)),
                            color = tintas.tinta2,
                            modifier =
                                Modifier
                                    .padding(horizontal = MARGEM_TELA, vertical = 10.dp)
                                    .semantics { heading() },
                        )
                        relatorio.secoes.forEach { secao ->
                            Fio()
                            LinhaLigaDesliga(
                                titulo = secao.titulo,
                                ligado = secao.id in estado.secoesSelecionadas,
                                onMudar = { ativo -> estado.alternarSecao(secao.id, ativo) },
                                recuo = PaddingValues(horizontal = MARGEM_TELA, vertical = 6.dp),
                            )
                        }
                        if (estado.secoesSelecionadas.isEmpty()) {
                            Text(
                                text = "Selecione ao menos uma seção para exportar.",
                                color = tintas.tinta,
                                style = Escala.apoio,
                                modifier = Modifier.padding(horizontal = MARGEM_TELA, vertical = 8.dp),
                            )
                        }
                        Fio()
                        AvisoPrivacidadeRelatorio(
                            avisoPrivacidade = relatorio.avisoPrivacidade,
                            modifier = Modifier.padding(horizontal = MARGEM_TELA, vertical = 12.dp),
                        )
                        estado.mensagemStatus?.let { texto ->
                            Text(
                                text = texto,
                                style = Escala.apoio,
                                color = if (estado.statusErro) tintas.tinta else tintas.azulTexto,
                                modifier =
                                    Modifier
                                        .padding(start = MARGEM_TELA, end = MARGEM_TELA, bottom = 12.dp)
                                        .semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                    }
                }
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = tintas.papel,
                contentColor = tintas.tinta,
            ) {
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
}

@Stable
private class EstadoExportacaoRelatorio(
    relatorioInicial: RelatorioCoaching,
    private val secoes: MutableState<ArrayList<String>>,
    private val context: Context,
    private val scope: CoroutineScope,
) {
    var relatorio by mutableStateOf(relatorioInicial)
    val secoesSelecionadas: Set<String>
        get() = secoes.value.toSet()
    var processando by mutableStateOf(false)
        private set
    var mensagemStatus by mutableStateOf<String?>(null)
        private set
    var statusErro by mutableStateOf(false)
        private set

    val totalPaginas by derivedStateOf { RenderizadorPdfAndroid.contarPaginas(relatorio, secoesSelecionadas) }
    val textoPrevia by derivedStateOf { formatarTextoResumo(relatorio, secoesSelecionadas) }

    val podeExportar: Boolean
        get() = secoesSelecionadas.isNotEmpty() && !processando

    fun alternarSecao(
        id: String,
        ativo: Boolean,
    ) {
        secoes.value = ArrayList(if (ativo) secoesSelecionadas + id else secoesSelecionadas - id)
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
                    // "wt" trunca: sem isso, substituir um PDF maior deixa sobras do antigo no fim do arquivo.
                    context.contentResolver.openOutputStream(uri, "wt")?.use { saida ->
                        saida.write(bytes)
                        saida.flush()
                    } ?: error("Não foi possível abrir o destino escolhido.")
                }
                statusErro = false
                mensagemStatus = "PDF salvo localmente."
            } catch (e: Exception) {
                withContext(NonCancellable + Dispatchers.IO) {
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
                }
                if (e is CancellationException) throw e
                RegistroFalhas.registrar("salvar relatório pdf", e)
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
private fun PreviaPaginaRelatorio(
    relatorio: RelatorioCoaching,
    secoesSelecionadas: Set<String>,
) {
    val zona = remember { ZoneId.systemDefault() }
    val dataFormatada = remember(relatorio.geradoEm) { formatarDataRelatorio(relatorio.geradoEm, zona) }
    val ativas = relatorio.secoesAtivas(secoesSelecionadas)
    val criterios =
        ativas
            .flatMap { it.blocos }
            .filterIsInstance<BlocoRelatorio.BlocoCriterio>()
            .take(6)
    val metas =
        ativas
            .flatMap { it.blocos }
            .filterIsInstance<BlocoRelatorio.BlocoMeta>()
            .take(4)
    val citacao =
        criterios.firstNotNullOfOrNull { it.citacoes.firstOrNull() }
            ?: relatorio.recomendacaoCurta

    // A folha A4 impressa é sempre papel claro, inclusive quando o app está no tema escuro.
    CompositionLocalProvider(LocalTintas provides TintasClaras) {
        Surface(
            modifier = Modifier.widthIn(max = 264.dp).fillMaxWidth().padding(horizontal = 16.dp),
            shape = RoundedCornerShape(Raios.papel),
            color = TintasClaras.papel,
            contentColor = TintasClaras.tinta,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Simbolo(Modifier.size(34.dp, 26.dp))
                    Text(
                        text = dataFormatada,
                        color = TintasClaras.tinta2,
                        style = Escala.apoio.copy(fontSize = 9.sp, lineHeight = 12.sp),
                    )
                }
                Text(
                    text = relatorio.tituloPrincipal,
                    color = TintasClaras.tinta,
                    style =
                        Escala.titulo2.copy(
                            fontSize = 17.sp,
                            lineHeight = 19.sp,
                            fontFamily = archivo(720, 88f),
                            fontWeight = FontWeight(720),
                        ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = relatorio.subtitulo,
                    color = TintasClaras.tinta2,
                    style = Escala.apoio.copy(fontSize = 8.5.sp, lineHeight = 11.5.sp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                relatorio.pontuacaoDestaque?.let { nota ->
                    Text(
                        text = nota,
                        color = TintasClaras.tinta,
                        style =
                            Escala.nota.copy(
                                fontSize = 36.sp,
                                lineHeight = 36.sp,
                                fontFamily = archivo(780, 80f),
                                fontWeight = FontWeight(780),
                            ),
                    )
                }
                when {
                    criterios.isNotEmpty() -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            criterios.forEach { criterio ->
                                val fracao = fracaoDaNota(criterio.notaTexto)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = criterio.nome,
                                        color = TintasClaras.tinta,
                                        style = Escala.corpo.copy(fontSize = 8.sp, lineHeight = 10.sp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1.2f),
                                    )
                                    if (fracao != null) {
                                        Box(Modifier.weight(1f).height(5.dp).background(TintasClaras.fio)) {
                                            Box(Modifier.fillMaxWidth(fracao).height(5.dp).background(TintasClaras.azul))
                                        }
                                    }
                                    Text(
                                        text = criterio.notaTexto,
                                        color = TintasClaras.tinta,
                                        style = Escala.numero.copy(fontSize = 8.sp, lineHeight = 10.sp),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                    metas.isNotEmpty() -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            metas.forEach { meta ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = meta.nome,
                                        color = TintasClaras.tinta,
                                        style = Escala.corpo.copy(fontSize = 8.sp, lineHeight = 10.sp),
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = meta.status,
                                        color = TintasClaras.tinta2,
                                        style = Escala.apoio.copy(fontSize = 8.sp, lineHeight = 10.sp),
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        Text(
                            text = relatorio.resumoCurto,
                            color = TintasClaras.tinta2,
                            style = Escala.apoio.copy(fontSize = 8.5.sp, lineHeight = 11.5.sp),
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                citacao?.takeIf { it.isNotBlank() && ativas.isNotEmpty() }?.let { trecho ->
                    Text(
                        text = trecho,
                        color = TintasClaras.tinta,
                        style = Escala.apoio.copy(fontSize = 8.sp, lineHeight = 11.sp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Nula quando o texto não traz "x de y": sem fração, a prévia não desenha barra. */
internal fun fracaoDaNota(notaTexto: String): Float? {
    val match = REGEX_RAZAO_NOTA.find(notaTexto) ?: return null
    val num = match.groupValues[1].replace(',', '.').toFloatOrNull() ?: return null
    val den = match.groupValues[2].replace(',', '.').toFloatOrNull() ?: return null
    return if (den > 0f) (num / den).coerceIn(0f, 1f) else null
}

@Composable
private fun AvisoPrivacidadeRelatorio(
    avisoPrivacidade: String,
    modifier: Modifier = Modifier,
) {
    val tintas = LocalTintas.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = IconesContraprova.Cadeado,
            contentDescription = null,
            tint = tintas.tinta2,
            modifier = Modifier.size(16.dp),
        )
        Text(avisoPrivacidade, color = tintas.tinta2, style = Escala.apoio)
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
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ParDeBotoes {
            BotaoContorno(
                onClick = onCompartilhar,
                enabled = podeExportar,
                modifier = Modifier.weight(0.9f),
            ) {
                Text("Compartilhar")
            }
            Botao(
                onClick = onSalvar,
                enabled = podeExportar,
                modifier = Modifier.weight(1f),
            ) {
                Text(if (processando) "Gerando PDF…" else "Salvar PDF")
            }
        }
        BotaoTexto(
            onClick = onCopiar,
            enabled = podeExportar,
        ) {
            Text("Copiar resumo")
        }
    }
}
