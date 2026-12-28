package contraprova.progresso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import contraprova.caso.*
import contraprova.ui.Espacamento
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.EstadoVazio
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalCoresContraprova
import contraprova.ui.PainelErroLocal
import contraprova.ui.Raios
import contraprova.ui.executarEstadoTela
import contraprova.ui.numero
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.ZoneId

private const val DEBOUNCE_BUSCA_MS = 150L

private fun rotuloModo(modo: FiltroModo) =
    when (modo) {
        FiltroModo.TODOS -> "Todos"
        FiltroModo.ANALISE -> "Análise"
        FiltroModo.CONVERSA -> "Conversa"
    }

private fun rotuloOrdenacao(ordenacao: OrdenacaoHistorico) =
    when (ordenacao) {
        OrdenacaoHistorico.MAIS_RECENTES -> "Mais recentes"
        OrdenacaoHistorico.MENOR_NOTA -> "Menor nota"
        OrdenacaoHistorico.NAO_PRATICADOS -> "Não praticados"
    }

private fun textoContagemCasos(
    exibidos: Int,
    total: Int,
): String =
    when {
        exibidos == total && total == 1 -> "1 caso"
        exibidos == total -> "$total casos"
        exibidos == 1 -> "1 de $total casos"
        else -> "$exibidos de $total casos"
    }

private val IconeBusca: ImageVector by lazy {
    ImageVector
        .Builder(
            name = "BuscaHistorico",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(15.5f, 14f)
                horizontalLineTo(14.71f)
                lineTo(14.43f, 13.73f)
                curveTo(15.41f, 12.59f, 16f, 11.11f, 16f, 9.5f)
                curveTo(16f, 5.91f, 13.09f, 3f, 9.5f, 3f)
                curveTo(5.91f, 3f, 3f, 5.91f, 3f, 9.5f)
                curveTo(3f, 13.09f, 5.91f, 16f, 9.5f, 16f)
                curveTo(11.11f, 16f, 12.59f, 15.41f, 13.73f, 14.43f)
                lineTo(14f, 14.71f)
                verticalLineTo(15.5f)
                lineTo(19f, 20.49f)
                lineTo(20.49f, 19f)
                lineTo(15.5f, 14f)
                close()
                moveTo(9.5f, 14f)
                curveTo(7.01f, 14f, 5f, 11.99f, 5f, 9.5f)
                curveTo(5f, 7.01f, 7.01f, 5f, 9.5f, 5f)
                curveTo(11.99f, 5f, 14f, 7.01f, 14f, 9.5f)
                curveTo(14f, 11.99f, 11.99f, 14f, 9.5f, 14f)
                close()
            }
        }.build()
}

private val IconeCheck: ImageVector by lazy {
    ImageVector
        .Builder(
            name = "CheckHistorico",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(9f, 16.17f)
                lineTo(4.83f, 12f)
                lineTo(3.41f, 13.41f)
                lineTo(9f, 19f)
                lineTo(21f, 7f)
                lineTo(19.59f, 5.59f)
                lineTo(9f, 16.17f)
                close()
            }
        }.build()
}

private val IconeSetaDireita: ImageVector by lazy {
    ImageVector
        .Builder(
            name = "SetaDireitaHistorico",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(10f, 6f)
                lineTo(8.59f, 7.41f)
                lineTo(13.17f, 12f)
                lineTo(8.59f, 16.59f)
                lineTo(10f, 18f)
                lineTo(16f, 12f)
                close()
            }
        }.build()
}

private data class DadosHistorico(
    val casos: List<Caso>,
    val estado: EstadoDosCasos,
    val indice: List<CasoHistoricoIndexado>,
)

private class ChaveFiltroHistorico(
    val dados: DadosHistorico,
    val modo: FiltroModo,
    val setor: String?,
    val busca: String,
    val ordenacao: OrdenacaoHistorico,
) {
    fun corresponde(outra: ChaveFiltroHistorico?): Boolean =
        outra != null &&
            dados === outra.dados &&
            modo == outra.modo &&
            setor == outra.setor &&
            busca == outra.busca &&
            ordenacao == outra.ordenacao
}

private class ReferenciaFiltroHistorico(
    var atual: ChaveFiltroHistorico? = null,
)

/**
 * Lista de casos salvos. Título, filtros e linhas rolam juntos no mesmo LazyColumn para manter
 * espaço útil a fonte 200%, e o estado de todos os casos vem de duas consultas em lote (M05).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelaHistorico(
    arquivoCasos: ArquivoCasos,
    arquivoSessoes: contraprova.analise.ArquivoSessoes,
    arquivoConversas: contraprova.conversa.ArquivoConversas,
    voltar: () -> Unit,
    novoCaso: (() -> Unit)? = null,
    modoSelecionado: FiltroModo? = null,
    setorSelecionado: String? = null,
    buscaAtual: String? = null,
    ordenacaoSelecionada: OrdenacaoHistorico? = null,
    onModoSelecionado: ((FiltroModo) -> Unit)? = null,
    onSetorSelecionado: ((String?) -> Unit)? = null,
    onBuscaAlterada: ((String) -> Unit)? = null,
    onOrdenacaoSelecionada: ((OrdenacaoHistorico) -> Unit)? = null,
    abrir: (Caso) -> Unit,
) {
    var estadoTela by remember { mutableStateOf<EstadoTela<DadosHistorico>>(EstadoTela.Carregando) }
    var tentativa by remember { mutableStateOf(0) }
    var modoLocal by rememberSaveable { mutableStateOf(FiltroModo.TODOS) }
    var setorLocal by rememberSaveable { mutableStateOf<String?>(null) }
    var buscaLocal by rememberSaveable { mutableStateOf("") }
    var ordenacaoLocal by rememberSaveable { mutableStateOf(OrdenacaoHistorico.MAIS_RECENTES) }
    val zona = remember { ZoneId.systemDefault() }

    val modo = modoSelecionado ?: modoLocal
    val setor = if (onSetorSelecionado != null) setorSelecionado else setorLocal
    val busca = if (onBuscaAlterada != null) buscaAtual.orEmpty() else buscaLocal
    val ordenacao = ordenacaoSelecionada ?: ordenacaoLocal
    val alterarModo: (FiltroModo) -> Unit = { novo ->
        if (onModoSelecionado != null) onModoSelecionado(novo) else modoLocal = novo
    }
    val alterarSetor: (String?) -> Unit = { novo ->
        if (onSetorSelecionado != null) onSetorSelecionado(novo) else setorLocal = novo
    }
    val alterarBusca: (String) -> Unit = { nova ->
        if (onBuscaAlterada != null) onBuscaAlterada(nova) else buscaLocal = nova
    }
    val alterarOrdenacao: (OrdenacaoHistorico) -> Unit = { nova ->
        if (onOrdenacaoSelecionada != null) onOrdenacaoSelecionada(nova) else ordenacaoLocal = nova
    }

    BackHandler(onBack = voltar)

    var filtrados by remember { mutableStateOf<List<Caso>>(emptyList()) }
    val ultimoFiltroAplicado = remember { ReferenciaFiltroHistorico() }

    LaunchedEffect(tentativa) {
        estadoTela = EstadoTela.Carregando
        filtrados = emptyList()
        ultimoFiltroAplicado.atual = null
        estadoTela =
            executarEstadoTela("Não foi possível carregar o histórico de casos.") {
                val casos = arquivoCasos.listar()
                val estado = carregarEstadoDosCasos(arquivoSessoes, arquivoConversas)
                val modoInicial = modo
                val setorInicial = setor?.takeIf { s -> casos.any { it.empresa.setor == s } }
                val buscaInicial = busca
                val ordenacaoInicial = ordenacao
                val (indice, iniciais) =
                    withContext(Dispatchers.Default) {
                        val idx = indexarHistorico(casos, estado)
                        val lista =
                            filtrarEOrdenarHistoricoIndexado(
                                indice = idx,
                                modo = modoInicial,
                                setor = setorInicial,
                                busca = buscaInicial,
                                ordenacao = ordenacaoInicial,
                            )
                        idx to lista
                    }
                val dados = DadosHistorico(casos, estado, indice)
                filtrados = iniciais
                ultimoFiltroAplicado.atual =
                    ChaveFiltroHistorico(
                        dados = dados,
                        modo = modoInicial,
                        setor = setorInicial,
                        busca = buscaInicial,
                        ordenacao = ordenacaoInicial,
                    )
                dados
            }
    }

    val dadosSucesso = (estadoTela as? EstadoTela.Sucesso)?.dados
    val setores =
        remember(dadosSucesso?.casos) {
            dadosSucesso
                ?.casos
                ?.map { it.empresa.setor }
                ?.distinct()
                .orEmpty()
        }
    LaunchedEffect(dadosSucesso != null, setores, setor) {
        if (dadosSucesso != null && setor != null && setor !in setores) {
            alterarSetor(null)
        }
    }
    val setorEfetivo = setor?.takeIf { it in setores }
    LaunchedEffect(dadosSucesso, modo, setorEfetivo, busca, ordenacao) {
        val dados = dadosSucesso
        if (dados == null) {
            filtrados = emptyList()
            ultimoFiltroAplicado.atual = null
            return@LaunchedEffect
        }
        val chaveAtual =
            ChaveFiltroHistorico(
                dados = dados,
                modo = modo,
                setor = setorEfetivo,
                busca = busca,
                ordenacao = ordenacao,
            )
        val anterior = ultimoFiltroAplicado.atual
        if (chaveAtual.corresponde(anterior)) {
            return@LaunchedEffect
        }
        val deveAplicarDebounce =
            anterior != null &&
                anterior.dados === dados &&
                anterior.modo == modo &&
                anterior.setor == setorEfetivo &&
                anterior.ordenacao == ordenacao &&
                anterior.busca != busca &&
                busca.isNotEmpty()
        if (deveAplicarDebounce) {
            delay(DEBOUNCE_BUSCA_MS)
        }
        val resultado =
            withContext(Dispatchers.Default) {
                filtrarEOrdenarHistoricoIndexado(
                    indice = dados.indice,
                    modo = modo,
                    setor = setorEfetivo,
                    busca = busca,
                    ordenacao = ordenacao,
                )
            }
        filtrados = resultado
        ultimoFiltroAplicado.atual = chaveAtual
    }

    LazyColumn(
        modifier =
            Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
        contentPadding = PaddingValues(horizontal = Espacamento.xl, vertical = Espacamento.md),
        verticalArrangement = Arrangement.spacedBy(Espacamento.md),
    ) {
        item(key = "titulo") {
            Text(
                "Casos",
                style = MaterialTheme.typography.headlineMedium,
                modifier =
                    Modifier.semantics {
                        heading()
                    },
            )
        }
        when (val atual = estadoTela) {
            is EstadoTela.Carregando -> {
                item(key = "carregando") {
                    EstadoCarregamento(
                        "Carregando casos…",
                        Modifier
                            .fillMaxWidth()
                            .fillParentMaxHeight(0.75f),
                    )
                }
            }
            is EstadoTela.Erro -> {
                item(key = "erro") {
                    PainelErroLocal(
                        titulo = atual.titulo,
                        mensagem = atual.mensagem,
                        onTentarDeNovo = { tentativa++ },
                    )
                }
            }
            is EstadoTela.Sucesso -> {
                val casos = atual.dados.casos
                val estado = atual.dados.estado
                if (casos.isEmpty()) {
                    item(key = "vazio") {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .fillParentMaxHeight(0.75f),
                            contentAlignment = Alignment.Center,
                        ) {
                            EstadoVazio(
                                titulo = "Nenhum caso salvo ainda",
                                descricao = "Gere seu primeiro caso para praticar análise de crédito e conversa com clientes.",
                                icone = IconesContraprova.Casos,
                                acaoPrincipal = if (novoCaso != null) "Novo caso" else null,
                                onAcaoPrincipal = novoCaso,
                            )
                        }
                    }
                } else {
                    item(key = "campo_busca") {
                        OutlinedTextField(
                            value = busca,
                            onValueChange = alterarBusca,
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Buscar casos") },
                            placeholder = { Text("Buscar por empresa ou setor") },
                            leadingIcon = {
                                Icon(
                                    imageVector = IconeBusca,
                                    contentDescription = null,
                                )
                            },
                            trailingIcon =
                                if (busca.isNotEmpty()) {
                                    {
                                        IconButton(onClick = { alterarBusca("") }) {
                                            Icon(
                                                imageVector = IconesContraprova.Fechar,
                                                contentDescription = "Limpar busca",
                                            )
                                        }
                                    }
                                } else {
                                    null
                                },
                            singleLine = true,
                            shape = RoundedCornerShape(Raios.sm),
                        )
                    }
                    item(key = "filtros_ordenacao") {
                        Column(verticalArrangement = Arrangement.spacedBy(Espacamento.xs)) {
                            Text(
                                "Ordenar por",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.semantics { heading() },
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
                                verticalArrangement = Arrangement.spacedBy(Espacamento.xs),
                            ) {
                                OrdenacaoHistorico.entries.forEach { opcao ->
                                    val selecionado = ordenacao == opcao
                                    FilterChip(
                                        selected = selecionado,
                                        onClick = { alterarOrdenacao(opcao) },
                                        leadingIcon =
                                            if (selecionado) {
                                                {
                                                    Icon(
                                                        imageVector = IconeCheck,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(FilterChipDefaults.IconSize),
                                                    )
                                                }
                                            } else {
                                                null
                                            },
                                        label = { Text(rotuloOrdenacao(opcao)) },
                                    )
                                }
                            }
                        }
                    }
                    item(key = "filtros-modo") {
                        Column(verticalArrangement = Arrangement.spacedBy(Espacamento.xs)) {
                            Text(
                                "Modo",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.semantics { heading() },
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
                                verticalArrangement = Arrangement.spacedBy(Espacamento.xs),
                            ) {
                                FiltroModo.entries.forEach { opcao ->
                                    val selecionado = modo == opcao
                                    FilterChip(
                                        selected = selecionado,
                                        onClick = { alterarModo(opcao) },
                                        leadingIcon =
                                            if (selecionado) {
                                                {
                                                    Icon(
                                                        imageVector = IconeCheck,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(FilterChipDefaults.IconSize),
                                                    )
                                                }
                                            } else {
                                                null
                                            },
                                        label = { Text(rotuloModo(opcao)) },
                                    )
                                }
                            }
                        }
                    }
                    item(key = "filtros-setor") {
                        Column(verticalArrangement = Arrangement.spacedBy(Espacamento.xs)) {
                            Text(
                                "Setor",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.semantics { heading() },
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
                                verticalArrangement = Arrangement.spacedBy(Espacamento.xs),
                            ) {
                                (listOf<String?>(null) + setores).forEach { opcaoSetor ->
                                    val selecionado = setorEfetivo == opcaoSetor
                                    FilterChip(
                                        selected = selecionado,
                                        onClick = { alterarSetor(opcaoSetor) },
                                        leadingIcon =
                                            if (selecionado) {
                                                {
                                                    Icon(
                                                        imageVector = IconeCheck,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(FilterChipDefaults.IconSize),
                                                    )
                                                }
                                            } else {
                                                null
                                            },
                                        label = { Text(opcaoSetor ?: "Todos os setores") },
                                    )
                                }
                            }
                        }
                    }
                    item(key = "contagem-resultados") {
                        Text(
                            text = textoContagemCasos(filtrados.size, casos.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    if (filtrados.isEmpty()) {
                        item(key = "vazio-filtrado") {
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = Espacamento.xl),
                                contentAlignment = Alignment.Center,
                            ) {
                                EstadoVazio(
                                    titulo = "Nenhum caso com estes filtros",
                                    descricao = "Limpe os filtros ativos para ver seus casos salvos ou gere um novo caso.",
                                    icone = IconesContraprova.BuscaVazia,
                                    acaoPrincipal = "Limpar filtros",
                                    onAcaoPrincipal = {
                                        alterarModo(FiltroModo.TODOS)
                                        alterarSetor(null)
                                        alterarBusca("")
                                        alterarOrdenacao(OrdenacaoHistorico.MAIS_RECENTES)
                                    },
                                    acaoSecundaria = if (novoCaso != null) "Novo caso" else null,
                                    onAcaoSecundaria = novoCaso,
                                )
                            }
                        }
                    } else {
                        items(filtrados, key = { it.id }) { caso ->
                            CartaoCasoHistorico(
                                caso = caso,
                                resumo = estado.resumos[caso.id],
                                comAnalise = caso.id in estado.comAnalise,
                                comConversa = caso.id in estado.comConversa,
                                zona = zona,
                                onClick = { abrir(caso) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CartaoCasoHistorico(
    caso: Caso,
    resumo: ResumoHistoricoCaso?,
    comAnalise: Boolean,
    comConversa: Boolean,
    zona: ZoneId,
    onClick: () -> Unit,
) {
    val dataReferencia = resumo?.ultimaAtividadeEm ?: caso.criadoEm
    val notaAnalise = resumo?.notaAnalise
    val notaConversa = resumo?.notaConversa
    val analiseEmAndamento = resumo?.analiseEmAndamento == true || (notaAnalise == null && comAnalise)
    val conversaEmAndamento = resumo?.conversaEmAndamento == true || (notaConversa == null && comConversa)
    val praticado = notaAnalise != null || notaConversa != null || analiseEmAndamento || conversaEmAndamento

    OutlinedCard(
        onClick = onClick,
        modifier =
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .semantics(mergeDescendants = true) {},
        shape = RoundedCornerShape(Raios.padrao),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(Espacamento.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espacamento.md),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Espacamento.sm),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = caso.empresa.nomeFantasia,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${caso.empresa.setor} · ${caso.nivel.rotulo()} · ${dataCurta(dataReferencia, zona)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
                    verticalArrangement = Arrangement.spacedBy(Espacamento.xs),
                ) {
                    if (!praticado) {
                        SeloStatusHistorico("Não praticado")
                    } else {
                        if (notaAnalise != null) {
                            SeloNotaHistorico("Análise", notaAnalise)
                        } else if (analiseEmAndamento) {
                            SeloStatusHistorico("Análise em andamento")
                        }
                        if (notaConversa != null) {
                            SeloNotaHistorico("Conversa", notaConversa)
                        } else if (conversaEmAndamento) {
                            SeloStatusHistorico("Conversa em andamento")
                        }
                    }
                }
            }
            Icon(
                imageVector = IconeSetaDireita,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SeloNotaHistorico(
    modo: String,
    nota: Int,
) {
    val cores = LocalCoresContraprova.current
    val (fundo, texto) =
        when {
            nota >= 80 -> cores.successContainer to cores.onSuccessContainer
            nota >= 60 -> cores.warningContainer to cores.onWarningContainer
            else -> cores.dangerContainer to cores.onDangerContainer
        }
    Surface(
        color = fundo,
        contentColor = texto,
        shape = RoundedCornerShape(Raios.sm),
    ) {
        Text(
            text = "$modo $nota/100",
            style =
                MaterialTheme.typography.numero.copy(
                    fontSize = MaterialTheme.typography.labelMedium.fontSize,
                    lineHeight = MaterialTheme.typography.labelMedium.lineHeight,
                    fontWeight = FontWeight.SemiBold,
                ),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun SeloStatusHistorico(rotulo: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(Raios.sm),
    ) {
        Text(
            text = rotulo,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}
