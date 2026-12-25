package contraprova.progresso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.semantics.heading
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
import java.time.ZoneId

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
)

/**
 * Histórico de casos. Os filtros quebram de linha (F06) para continuarem inteiros a fonte 200%; a lista usa LazyColumn
 * e o estado de todos os casos vem de duas consultas em lote (M05).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelaHistorico(
    arquivoCasos: ArquivoCasos,
    arquivoSessoes: contraprova.analise.ArquivoSessoes,
    arquivoConversas: contraprova.conversa.ArquivoConversas,
    voltar: () -> Unit,
    novoCaso: (() -> Unit)? = null,
    abrir: (Caso) -> Unit,
) {
    var estadoTela by remember { mutableStateOf<EstadoTela<DadosHistorico>>(EstadoTela.Carregando) }
    var tentativa by remember { mutableStateOf(0) }
    var modo by remember { mutableStateOf(FiltroModo.TODOS) }
    var setor by remember { mutableStateOf<String?>(null) }
    var busca by remember { mutableStateOf("") }
    var ordenacao by remember { mutableStateOf(OrdenacaoHistorico.MAIS_RECENTES) }
    val zona = remember { ZoneId.systemDefault() }

    BackHandler(onBack = voltar)

    LaunchedEffect(tentativa) {
        estadoTela = EstadoTela.Carregando
        estadoTela =
            executarEstadoTela("Não foi possível carregar o histórico de casos.") {
                val casos = arquivoCasos.listar()
                val estado = carregarEstadoDosCasos(arquivoSessoes, arquivoConversas)
                DadosHistorico(casos, estado)
            }
    }

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Histórico de casos",
            style = MaterialTheme.typography.headlineMedium,
            modifier =
                Modifier.semantics {
                    heading()
                },
        )
        when (val atual = estadoTela) {
            is EstadoTela.Carregando -> {
                EstadoCarregamento("Carregando casos…", Modifier.fillMaxWidth().weight(1f))
            }
            is EstadoTela.Erro -> {
                PainelErroLocal(
                    titulo = atual.titulo,
                    mensagem = atual.mensagem,
                    onTentarDeNovo = { tentativa++ },
                )
            }
            is EstadoTela.Sucesso -> {
                val casos = atual.dados.casos
                val estado = atual.dados.estado
                if (casos.isEmpty()) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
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
                } else {
                    val setores = remember(casos) { casos.map { it.empresa.setor }.distinct() }
                    val filtrados =
                        remember(casos, estado, modo, setor, busca, ordenacao) {
                            filtrarEOrdenarHistorico(
                                casos = casos,
                                modo = modo,
                                estado = estado,
                                setor = setor,
                                busca = busca,
                                ordenacao = ordenacao,
                            )
                        }
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(Espacamento.md),
                    ) {
                        item(key = "campo_busca") {
                            OutlinedTextField(
                                value = busca,
                                onValueChange = { busca = it },
                                modifier = Modifier.fillMaxWidth(),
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
                                            IconButton(onClick = { busca = "" }) {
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
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                OrdenacaoHistorico.entries.forEach { opcao ->
                                    val selecionado = ordenacao == opcao
                                    FilterChip(
                                        selected = selecionado,
                                        onClick = { ordenacao = opcao },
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
                        item(key = "filtros_modo") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                FiltroModo.entries.forEach {
                                    FilterChip(
                                        selected = modo == it,
                                        onClick = { modo = it },
                                        label = { Text(rotuloModo(it)) },
                                    )
                                }
                            }
                        }
                        item(key = "filtros_setor") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                (listOf<String?>(null) + setores).forEach { s ->
                                    FilterChip(
                                        selected = setor == s,
                                        onClick = { setor = s },
                                        label = { Text(s ?: "Todos os setores") },
                                    )
                                }
                            }
                        }
                        if (filtrados.isEmpty()) {
                            item(key = "estado_vazio_filtrado") {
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
                                            modo = FiltroModo.TODOS
                                            setor = null
                                            busca = ""
                                            ordenacao = OrdenacaoHistorico.MAIS_RECENTES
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
        modifier = Modifier.fillMaxWidth(),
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
