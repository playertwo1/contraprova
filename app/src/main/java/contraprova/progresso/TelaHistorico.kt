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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.caso.*
import contraprova.ui.Espacamento
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.EstadoVazio
import contraprova.ui.IconesContraprova
import contraprova.ui.PainelErroLocal
import contraprova.ui.Raios
import contraprova.ui.executarEstadoTela

private fun rotuloModo(modo: FiltroModo) =
    when (modo) {
        FiltroModo.TODOS -> "Todos"
        FiltroModo.ANALISE -> "Análise"
        FiltroModo.CONVERSA -> "Conversa"
    }

private data class DadosHistorico(
    val casos: List<Caso>,
    val estado: EstadoDosCasos,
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
    onModoSelecionado: ((FiltroModo) -> Unit)? = null,
    onSetorSelecionado: ((String?) -> Unit)? = null,
    abrir: (Caso) -> Unit,
) {
    var estadoTela by remember { mutableStateOf<EstadoTela<DadosHistorico>>(EstadoTela.Carregando) }
    var tentativa by remember { mutableStateOf(0) }
    var modoLocal by rememberSaveable { mutableStateOf(FiltroModo.TODOS) }
    var setorLocal by rememberSaveable { mutableStateOf<String?>(null) }

    val modo = modoSelecionado ?: modoLocal
    val setor = if (onSetorSelecionado != null) setorSelecionado else setorLocal
    val alterarModo: (FiltroModo) -> Unit = { novo ->
        if (onModoSelecionado != null) onModoSelecionado(novo) else modoLocal = novo
    }
    val alterarSetor: (String?) -> Unit = { novo ->
        if (onSetorSelecionado != null) onSetorSelecionado(novo) else setorLocal = novo
    }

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
    val filtrados =
        remember(dadosSucesso, modo, setorEfetivo) {
            dadosSucesso
                ?.let { dados ->
                    filtrarHistorico(
                        dados.casos,
                        modo,
                        dados.estado.comAnalise,
                        dados.estado.comConversa,
                        setorEfetivo,
                    )
                }.orEmpty()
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
                    item(key = "filtros-modo") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
                            verticalArrangement = Arrangement.spacedBy(Espacamento.xs),
                        ) {
                            FiltroModo.entries.forEach { opcao ->
                                FilterChip(
                                    selected = modo == opcao,
                                    onClick = { alterarModo(opcao) },
                                    label = { Text(rotuloModo(opcao)) },
                                )
                            }
                        }
                    }
                    item(key = "filtros-setor") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
                            verticalArrangement = Arrangement.spacedBy(Espacamento.xs),
                        ) {
                            (listOf<String?>(null) + setores).forEach { opcaoSetor ->
                                FilterChip(
                                    selected = setorEfetivo == opcaoSetor,
                                    onClick = { alterarSetor(opcaoSetor) },
                                    label = {
                                        Text(opcaoSetor ?: "Todos os setores")
                                    },
                                )
                            }
                        }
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
                                    },
                                    acaoSecundaria = if (novoCaso != null) "Novo caso" else null,
                                    onAcaoSecundaria = novoCaso,
                                )
                            }
                        }
                    } else {
                        items(filtrados, key = { it.id }) { caso ->
                            val status = rotuloEstadoCaso(caso.id, estado)
                            OutlinedCard(
                                onClick = { abrir(caso) },
                                shape = RoundedCornerShape(Raios.padrao),
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .semantics(mergeDescendants = true) {},
                            ) {
                                Column(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                horizontal = Espacamento.lg,
                                                vertical = Espacamento.md,
                                            ),
                                    verticalArrangement = Arrangement.spacedBy(Espacamento.xs),
                                ) {
                                    Text(
                                        text = caso.empresa.nomeFantasia,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${caso.empresa.setor} · $status",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
