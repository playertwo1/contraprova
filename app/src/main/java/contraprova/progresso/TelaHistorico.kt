package contraprova.progresso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.analise.ArquivoSessoes
import contraprova.calibracao.avaliacaoVisivel
import contraprova.caso.*
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.SessaoConversa
import contraprova.conversa.clienteElenco
import contraprova.conversa.situacaoEncontro
import contraprova.conversa.situacaoSemNota
import contraprova.normalizarEspacos
import contraprova.ui.*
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
    val encontros: List<SessaoConversa> = emptyList(),
)

private fun filtrarEncontrosHistorico(
    encontros: List<SessaoConversa>,
    modo: FiltroModo,
    busca: String,
): List<SessaoConversa> {
    if (modo != FiltroModo.TODOS && modo != FiltroModo.CONVERSA) return emptyList()
    val termo = normalizarEspacos(busca)
    if (termo.isEmpty()) return encontros
    return encontros.filter { sessao ->
        val cliente = sessao.clienteId?.let(::clienteElenco)
        val situacao = situacaoEncontro(sessao.situacaoId)
        val visivel =
            listOfNotNull(
                cliente?.persona?.nome,
                cliente?.empresa,
                situacao?.nome,
            ).joinToString(" ")
        normalizarEspacos(visivel).contains(termo)
    }
}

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
    abrirCasosProntos: (() -> Unit)? = null,
    abrirEncontro: (SessaoConversa) -> Unit = {},
    abrir: (Caso) -> Unit,
) {
    var estadoTela by remember { mutableStateOf<EstadoTela<DadosHistorico>>(EstadoTela.Carregando) }
    var tentativa by remember { mutableStateOf(0) }
    var modoLocal by rememberSaveable { mutableStateOf(FiltroModo.TODOS) }
    var setorLocal by rememberSaveable { mutableStateOf<String?>(null) }
    var buscaLocal by rememberSaveable { mutableStateOf("") }
    var ordenacaoLocal by rememberSaveable { mutableStateOf(OrdenacaoHistorico.MAIS_RECENTES) }
    var buscando by rememberSaveable { mutableStateOf(false) }
    var mostrarFiltros by rememberSaveable { mutableStateOf(false) }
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
                val encontros =
                    arquivoConversas
                        .listar()
                        .filter { it.ehEncontro }
                        .sortedByDescending { it.atualizadaEm }
                val indice = withContext(Dispatchers.Default) { indexarHistorico(casos, estado) }
                val dados = DadosHistorico(casos, estado, indice, encontros)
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

    val tintas = LocalTintas.current
    Tela(
        cor = tintas.bandeja,
        rolagem = null,
        topo = {
            Row(
                Modifier.fillMaxWidth().padding(start = MARGEM_TELA, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Casos", Modifier.weight(1f).semantics { heading() }, style = Escala.titulo2)
                BotaoIcone(IconesContraprova.Busca, "Buscar caso", { buscando = !buscando })
                novoCaso?.let { BotaoIcone(IconesContraprova.Mais, "Novo caso", it) }
            }
        },
    ) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = Espacamento.lg),
        ) {
            if (buscando || busca.isNotBlank()) {
                item(key = "campo_busca") {
                    OutlinedTextField(
                        value = busca,
                        onValueChange = alterarBusca,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA),
                        label = { Text("Buscar casos") },
                        placeholder = { Text("Buscar por empresa ou setor") },
                        trailingIcon = {
                            if (busca.isNotEmpty()) BotaoIcone(IconesContraprova.Fechar, "Limpar busca", { alterarBusca("") })
                        },
                        singleLine = true,
                    )
                }
            }
            when (val atual = estadoTela) {
                is EstadoTela.Carregando -> {
                    item(key = "carregando") {
                        EstadoCarregamento("Carregando casos…", Modifier.fillMaxWidth().fillParentMaxHeight(0.75f))
                    }
                }
                is EstadoTela.Erro -> {
                    item(key = "erro") {
                        PainelErroLocal(atual.mensagem, Modifier.padding(horizontal = MARGEM_TELA, vertical = 8.dp), titulo = atual.titulo, onTentarDeNovo = { tentativa++ })
                    }
                }
                is EstadoTela.Sucesso -> {
                    val casos = atual.dados.casos
                    val estado = atual.dados.estado
                    val encontrosFiltrados = filtrarEncontrosHistorico(atual.dados.encontros, modo, busca)
                    if (casos.isEmpty() && atual.dados.encontros.isEmpty()) {
                        item(key = "vazio") {
                            Box(Modifier.fillMaxWidth().padding(MARGEM_TELA), Alignment.Center) {
                                EstadoVazio(
                                    titulo = "Nenhum caso salvo ainda",
                                    descricao = "Gere seu primeiro caso para praticar análise de crédito e conversa com clientes.",
                                    icone = IconesContraprova.Casos,
                                    acaoPrincipal = if (abrirCasosProntos != null) "Casos prontos" else "Novo caso",
                                    onAcaoPrincipal = abrirCasosProntos ?: novoCaso,
                                    acaoSecundaria = "Novo caso",
                                    onAcaoSecundaria = novoCaso.takeIf { abrirCasosProntos != null },
                                )
                            }
                        }
                    } else {
                        item(key = "filtros-modo") {
                            Fileira(Modifier.padding(horizontal = MARGEM_TELA)) {
                                FiltroModo.entries.forEach { opcao ->
                                    ChipEscolha(rotuloModo(opcao), modo == opcao, { alterarModo(opcao) })
                                }
                            }
                        }
                        if (casos.isNotEmpty()) {
                            item(key = "mais_filtros") {
                                val temFiltro = setorEfetivo != null || ordenacao != OrdenacaoHistorico.MAIS_RECENTES
                                BotaoTexto({ mostrarFiltros = !mostrarFiltros }, Modifier.padding(start = 10.dp)) {
                                    Text(
                                        when {
                                            mostrarFiltros -> "Ocultar filtros de setor e ordem"
                                            temFiltro -> "Setor e ordem · filtros ativos"
                                            else -> "Setor e ordem"
                                        },
                                    )
                                }
                            }
                            if (mostrarFiltros) {
                                item(key = "filtros_ordenacao") {
                                    GrupoFiltro("Ordenar por", OrdenacaoHistorico.entries, ordenacao, ::rotuloOrdenacao, alterarOrdenacao)
                                }
                                item(key = "filtros-setor") {
                                    GrupoFiltro("Setor", listOf(null) + setores, setorEfetivo, { it ?: "Todos os setores" }, alterarSetor)
                                }
                            }
                            item(key = "contagem-resultados") {
                                Apoio(
                                    textoContagemCasos(filtrados.size, casos.size),
                                    Modifier.padding(horizontal = MARGEM_TELA, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                                    estilo = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        if (filtrados.isEmpty() && encontrosFiltrados.isEmpty()) {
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
                            if (encontrosFiltrados.isNotEmpty()) {
                                item(key = "cabecalho-encontros") {
                                    Secao(
                                        "Encontros",
                                        Modifier.padding(start = MARGEM_TELA, end = MARGEM_TELA, top = 16.dp, bottom = 4.dp),
                                    )
                                }
                                items(encontrosFiltrados, key = { "encontro-${it.id}" }) { encontro ->
                                    CartaoEncontroHistorico(
                                        encontro,
                                        zona,
                                        Modifier.animateItem(Molas.sobe.ouDireto(), Molas.sobe.ouDireto(), Molas.sobe.ouDireto()),
                                    ) { abrirEncontro(encontro) }
                                }
                            }
                        }
                    }
                }
            }
            abrirCasosProntos?.let {
                if (dadosSucesso?.casos?.isNotEmpty() == true) item(key = "prontos") { LinhaIr("Casos prontos", it) }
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
) = Column(Modifier.padding(horizontal = MARGEM_TELA, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(Espacamento.xs)) {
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
) {
    val situacoes =
        listOfNotNull(
            situacao("Análise", resumo?.notaAnalise, comAnalise || resumo?.analiseEmAndamento == true),
            situacao("Conversa", resumo?.notaConversa, comConversa || resumo?.conversaEmAndamento == true),
        )
    val nota = resumo?.menorNota
    LinhaIr(
        titulo = caso.empresa.nomeFantasia,
        onClick = onClick,
        modifier = modifier.background(LocalTintas.current.papel),
        apoio = "${caso.empresa.setor} · ${caso.nivel.rotulo()} · ${dataCurta(resumo?.ultimaAtividadeEm ?: caso.criadoEm, zona)}",
        destaque = situacoes.ifEmpty { listOf("Não praticado") }.joinToString(" · "),
        valor = nota?.toString(),
        recuo = PaddingValues(start = 12.dp, end = MARGEM_TELA, top = 6.dp, bottom = 6.dp),
        antes = { CapaCaso(caso, 68.dp, decorativa = true) },
    )
}

private fun situacao(
    modo: String,
    nota: Int?,
    comecou: Boolean,
): String? =
    when {
        nota != null -> "$modo $nota/100"
        comecou -> "$modo em andamento"
        else -> null
    }

@Composable
private fun CartaoEncontroHistorico(
    encontro: SessaoConversa,
    zona: ZoneId,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val cliente = encontro.clienteId?.let(::clienteElenco)
    val situacao = situacaoEncontro(encontro.situacaoId)
    val avaliacao = encontro.avaliacaoVisivel
    val destaque =
        when {
            encontro.fichaPendente && encontro.avaliacao != null -> "Falta a sua nota"
            avaliacao == null -> encontro.situacaoSemNota()
            avaliacao.missaoCumprida == true -> "Missão cumprida"
            avaliacao.missaoCumprida == false -> "Missão em aberto"
            else -> "Concluído"
        }
    val nomeCliente = cliente?.persona?.nome ?: encontro.persona?.nome ?: "Cliente"
    val nomeSituacao = situacao?.nome ?: "Encontro"
    val empresa = cliente?.empresa ?: "Encontro"
    LinhaIr(
        titulo = "$nomeCliente · $nomeSituacao",
        onClick = onClick,
        modifier = modifier.background(LocalTintas.current.papel),
        apoio = "$empresa · Nível ${encontro.nivelEncontro ?: 1} · ${dataCurta(encontro.atualizadaEm, zona)}",
        destaque = destaque,
        valor = avaliacao?.total?.toString(),
    )
}
