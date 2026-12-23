package contraprova.progresso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.caso.*
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.EstadoVazio
import contraprova.ui.IconesContraprova
import contraprova.ui.PainelErroLocal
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
        TextButton(onClick = voltar) { Text("← Voltar") }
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
                        remember(casos, estado, modo, setor) {
                            filtrarHistorico(casos, modo, estado.comAnalise, estado.comConversa, setor)
                        }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FiltroModo.values().forEach {
                            FilterChip(selected = modo == it, onClick = {
                                modo = it
                            }, label = { Text(rotuloModo(it)) })
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        (listOf<String?>(null) + setores).forEach { s ->
                            FilterChip(selected = setor == s, onClick = { setor = s }, label = {
                                Text(
                                    s ?: "Todos os setores",
                                )
                            })
                        }
                    }
                    if (filtrados.isEmpty()) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState()),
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
                                },
                                acaoSecundaria = if (novoCaso != null) "Novo caso" else null,
                                onAcaoSecundaria = novoCaso,
                            )
                        }
                    } else {
                        LazyColumn(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(filtrados, key = { it.id }) { c ->
                                OutlinedButton(onClick = {
                                    abrir(c)
                                }, modifier = Modifier.fillMaxWidth()) {
                                    Text("${c.empresa.nomeFantasia} · ${c.empresa.setor}")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
