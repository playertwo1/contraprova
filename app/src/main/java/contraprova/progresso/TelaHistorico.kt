package contraprova.progresso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import contraprova.analise.ArquivoSessoes
import contraprova.caso.*
import contraprova.conversa.ArquivoConversas
import contraprova.ui.Apoio
import contraprova.ui.Cartao
import contraprova.ui.ChipEscolha
import contraprova.ui.Espacamento
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.EstadoVazio
import contraprova.ui.Etiqueta
import contraprova.ui.Fileira
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalTintas
import contraprova.ui.Molas
import contraprova.ui.PainelErroLocal
import contraprova.ui.Secao
import contraprova.ui.Titulo
import contraprova.ui.executarEstadoTela
import contraprova.ui.ouDireto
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

/** Compara por identidade: cada carregamento é um conjunto novo. */
private class DadosHistorico(
    val casos: List<Caso>,
    val estado: EstadoDosCasos,
    val indice: List<CasoHistoricoIndexado>,
)

private data class FiltroAplicado(
    val dados: DadosHistorico,
    val modo: FiltroModo,
    val setor: String?,
    val busca: String,
    val ordenacao: OrdenacaoHistorico,
) {
    suspend fun aplicar(): List<Caso> = withContext(Dispatchers.Default) { filtrarEOrdenarHistoricoIndexado(dados.indice, modo, setor, busca, ordenacao) }
}

/**
 * Lista de casos salvos. Título, filtros e linhas rolam juntos no mesmo LazyColumn para manter
 * espaço útil a fonte 200%, e o estado de todos os casos vem de duas consultas em lote (M05).
 */
@Composable
fun TelaHistorico(
    arquivoCasos: ArquivoCasos,
    arquivoSessoes: ArquivoSessoes,
    arquivoConversas: ArquivoConversas,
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
    val alterarModo = onModoSelecionado ?: { modoLocal = it }
    val alterarSetor = onSetorSelecionado ?: { setorLocal = it }
    val alterarBusca = onBuscaAlterada ?: { buscaLocal = it }
    val alterarOrdenacao = onOrdenacaoSelecionada ?: { ordenacaoLocal = it }

    BackHandler(onBack = voltar)

    var filtrados by remember { mutableStateOf<List<Caso>>(emptyList()) }
    var aplicado by remember { mutableStateOf<FiltroAplicado?>(null) }

    LaunchedEffect(tentativa) {
        estadoTela = EstadoTela.Carregando
        filtrados = emptyList()
        aplicado = null
        estadoTela =
            executarEstadoTela("Não foi possível carregar o histórico de casos.") {
                val casos = arquivoCasos.listar()
                val estado = carregarEstadoDosCasos(arquivoSessoes, arquivoConversas)
                val indice = withContext(Dispatchers.Default) { indexarHistorico(casos, estado) }
                val dados = DadosHistorico(casos, estado, indice)
                // A primeira lista já nasce filtrada, sem passar um quadro com todos os casos.
                val filtro = FiltroAplicado(dados, modo, setor?.takeIf { s -> casos.any { it.empresa.setor == s } }, busca, ordenacao)
                filtrados = filtro.aplicar()
                aplicado = filtro
                dados
            }
    }

    val dadosSucesso = (estadoTela as? EstadoTela.Sucesso)?.dados
    val setores =
        remember(dadosSucesso) {
            dadosSucesso
                ?.casos
                .orEmpty()
                .map { it.empresa.setor }
                .distinct()
        }
    val setorEfetivo = setor?.takeIf { it in setores }
    LaunchedEffect(dadosSucesso, setor) {
        if (dadosSucesso != null && setor != null && setorEfetivo == null) alterarSetor(null)
    }
    LaunchedEffect(dadosSucesso, modo, setorEfetivo, busca, ordenacao) {
        val filtro = FiltroAplicado(dadosSucesso ?: return@LaunchedEffect, modo, setorEfetivo, busca, ordenacao)
        val anterior = aplicado
        if (filtro == anterior) return@LaunchedEffect
        // Só a digitação espera; limpar a busca e trocar chips valem na hora.
        if (busca.isNotEmpty() && anterior?.copy(busca = busca) == filtro) delay(DEBOUNCE_BUSCA_MS)
        filtrados = filtro.aplicar()
        aplicado = filtro
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        contentPadding = PaddingValues(horizontal = Espacamento.xl, vertical = Espacamento.md),
        verticalArrangement = Arrangement.spacedBy(Espacamento.md),
    ) {
        item(key = "titulo") { Titulo("Casos") }
        when (val atual = estadoTela) {
            is EstadoTela.Carregando -> {
                item(key = "carregando") {
                    EstadoCarregamento("Carregando casos…", Modifier.fillMaxWidth().fillParentMaxHeight(0.75f))
                }
            }
            is EstadoTela.Erro -> {
                item(key = "erro") {
                    PainelErroLocal(atual.mensagem, titulo = atual.titulo, onTentarDeNovo = { tentativa++ })
                }
            }
            is EstadoTela.Sucesso -> {
                val casos = atual.dados.casos
                val estado = atual.dados.estado
                if (casos.isEmpty()) {
                    item(key = "vazio") {
                        Box(Modifier.fillMaxWidth().fillParentMaxHeight(0.75f), Alignment.Center) {
                            EstadoVazio(
                                titulo = "Nenhum caso salvo ainda",
                                descricao = "Gere seu primeiro caso para praticar análise de crédito e conversa com clientes.",
                                icone = IconesContraprova.Casos,
                                acaoPrincipal = "Novo caso",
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
                            leadingIcon = { Icon(IconesContraprova.Busca, null) },
                            trailingIcon = {
                                if (busca.isNotEmpty()) IconButton({ alterarBusca("") }) { Icon(IconesContraprova.Fechar, "Limpar busca") }
                            },
                            singleLine = true,
                        )
                    }
                    item(key = "filtros_ordenacao") {
                        GrupoFiltro("Ordenar por", OrdenacaoHistorico.entries, ordenacao, ::rotuloOrdenacao, alterarOrdenacao)
                    }
                    item(key = "filtros-modo") { GrupoFiltro("Modo", FiltroModo.entries, modo, ::rotuloModo, alterarModo) }
                    item(key = "filtros-setor") {
                        GrupoFiltro("Setor", listOf(null) + setores, setorEfetivo, { it ?: "Todos os setores" }, alterarSetor)
                    }
                    item(key = "contagem-resultados") {
                        Apoio(
                            textoContagemCasos(filtrados.size, casos.size),
                            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            estilo = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (filtrados.isEmpty()) {
                        item(key = "vazio-filtrado") {
                            Box(Modifier.padding(vertical = Espacamento.xl)) {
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
                                    acaoSecundaria = "Novo caso",
                                    onAcaoSecundaria = novoCaso,
                                )
                            }
                        }
                    } else {
                        items(filtrados, key = { it.id }) { caso ->
                            CartaoCasoHistorico(
                                caso,
                                estado.resumos[caso.id],
                                comAnalise = caso.id in estado.comAnalise,
                                comConversa = caso.id in estado.comConversa,
                                zona,
                                Modifier.animateItem(Molas.sobe.ouDireto(), Molas.sobe.ouDireto(), Molas.sobe.ouDireto()),
                            ) { abrir(caso) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> GrupoFiltro(
    titulo: String,
    opcoes: List<T>,
    atual: T,
    rotulo: (T) -> String,
    onEscolher: (T) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(Espacamento.xs)) {
    Secao(titulo)
    Fileira(entreLinhas = Espacamento.xs) {
        opcoes.forEach { opcao -> ChipEscolha(rotulo(opcao), opcao == atual, { onEscolher(opcao) }) }
    }
}

@Composable
private fun CartaoCasoHistorico(
    caso: Caso,
    resumo: ResumoHistoricoCaso?,
    comAnalise: Boolean,
    comConversa: Boolean,
    zona: ZoneId,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) = Cartao(modifier, onClick = onClick) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Espacamento.md), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(Espacamento.sm)) {
            Text(caso.empresa.nomeFantasia, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            Apoio(
                "${caso.empresa.setor} · ${caso.nivel.rotulo()} · ${dataCurta(resumo?.ultimaAtividadeEm ?: caso.criadoEm, zona)}",
                estilo = MaterialTheme.typography.bodySmall,
            )
            val analise = situacao("Análise", resumo?.notaAnalise, comAnalise || resumo?.analiseEmAndamento == true)
            val conversa = situacao("Conversa", resumo?.notaConversa, comConversa || resumo?.conversaEmAndamento == true)
            Fileira(entreLinhas = Espacamento.xs) {
                listOfNotNull(analise, conversa).ifEmpty { listOf("Não praticado" to false) }.forEach { (texto, comNota) ->
                    val tintas = LocalTintas.current
                    if (comNota) Etiqueta(texto, cor = tintas.azulClaro, corTexto = tintas.tinta) else Etiqueta(texto)
                }
            }
        }
        Icon(IconesContraprova.SetaDireita, contentDescription = null)
    }
}

/** Texto da etiqueta de um modo e se ele já tem nota; nulo quando o modo não foi praticado. */
private fun situacao(
    modo: String,
    nota: Int?,
    comecou: Boolean,
): Pair<String, Boolean>? =
    when {
        nota != null -> "$modo $nota/100" to true
        comecou -> "$modo em andamento" to false
        else -> null
    }
