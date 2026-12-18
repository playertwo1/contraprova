package contraprova.conversa

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.caso.Caso
import contraprova.caso.FatoOculto
import contraprova.caso.coberturaDivida
import contraprova.caso.formatarPercentual
import contraprova.caso.formatarReais
import contraprova.caso.formatarVezes
import contraprova.caso.margemEbitda
import contraprova.progresso.RegistrarTempoAtivo
import contraprova.ui.IconesContraprova
import contraprova.ui.PainelErroIa
import contraprova.ui.Raios
import contraprova.ui.numero

private enum class AbaContextoConversa { DOSSIE, PERSONA }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaConversa(
    caso: Caso,
    inicial: SessaoConversa,
    cliente: ClienteVirtual,
    arquivo: ArquivoConversas,
    onSessao: (SessaoConversa) -> Unit,
    onAvaliar: (SessaoConversa) -> Unit,
    onVoltar: () -> Unit,
    onSecundaria: (() -> Unit)? = null,
) {
    val fabrica = remember(caso, inicial.id, cliente, arquivo) {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ConversaViewModel(caso, inicial, cliente, arquivo) as T
        }
    }
    val modelo = viewModel<ConversaViewModel>(key = "conversa-${inicial.id}", factory = fabrica)
    // O ViewModel sobrevive à recriação; o callback da tela não: registra ao entrar e solta ao sair.
    DisposableEffect(modelo, onSessao) {
        modelo.definirAoSessao(onSessao)
        onDispose { modelo.definirAoSessao(null) }
    }
    val estado by modelo.estado.collectAsState()
    val estadoLista = rememberLazyListState()
    var mostrarContexto by rememberSaveable(inicial.id) { mutableStateOf(false) }
    var abaContextoNome by rememberSaveable(inicial.id) { mutableStateOf(AbaContextoConversa.DOSSIE.name) }
    var fatoSelecionadoId by rememberSaveable(inicial.id) { mutableStateOf<String?>(null) }

    val fatosRevelados = remember(caso.fatosOcultos, estado.sessao.fatosRevelados) {
        resolverFatosRevelados(caso, estado.sessao.fatosRevelados)
    }
    val fatoSelecionado = remember(fatosRevelados, fatoSelecionadoId) {
        fatosRevelados.find { it.id == fatoSelecionadoId }
    }
    val voltarOuCancelar: () -> Unit = {
        if (estado.carregando) modelo.cancelar() else onVoltar()
    }

    RegistrarTempoAtivo(inicial.id)
    BackHandler(onBack = voltarOuCancelar)

    LaunchedEffect(estado.sessao.mensagens.size, estado.carregando) {
        val alvo = ultimoIndiceRolagemConversa(estado.sessao.mensagens.size) ?: return@LaunchedEffect
        estadoLista.animateScrollToItem(alvo)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .imePadding(),
    ) {
        CabecalhoConversa(
            nomePersona = estado.sessao.persona?.nome ?: "Cliente",
            nomeEmpresa = caso.empresa.nomeFantasia,
            humor = estado.sessao.humor,
            falas = falasDoGerente(estado.sessao),
            limiteFalas = cliente.limiteFalas,
            onVoltar = voltarOuCancelar,
            onAbrirContexto = { mostrarContexto = true },
        )

        if (fatosRevelados.isNotEmpty()) {
            FaixaFatosRevelados(
                fatos = fatosRevelados,
                selecionadoId = fatoSelecionado?.id,
                aoTocar = { fato ->
                    fatoSelecionadoId = if (fatoSelecionadoId == fato.id) null else fato.id
                },
            )
            fatoSelecionado?.let { fato ->
                CartaoFatoSelecionado(
                    fato = fato,
                    onFechar = { fatoSelecionadoId = null },
                )
            }
        }

        LazyColumn(
            state = estadoLista,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (estado.sessao.mensagens.isEmpty()) {
                item(key = "abertura-conversa") {
                    CartaoAberturaConversa(
                        caso = caso,
                        nomePersona = estado.sessao.persona?.nome,
                    )
                }
            } else {
                items(estado.sessao.mensagens, key = { it.id }) { mensagem ->
                    BolhaMensagem(mensagem = mensagem)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            estado.erro?.let { falha ->
                PainelErroIa(falha, onTentarDeNovo = modelo::enviar, onSecundaria = onSecundaria)
            }
            if (estado.carregando) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "O cliente está respondendo…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = modelo::cancelar) { Text("Cancelar") }
                }
            }
            val fechado = estado.sessao.encerramento != null || falasDoGerente(estado.sessao) >= cliente.limiteFalas
            if (!fechado) {
                OutlinedTextField(
                    value = estado.texto,
                    onValueChange = modelo::editar,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Sua fala") },
                    enabled = !estado.carregando,
                )
                Button(
                    onClick = modelo::enviar,
                    enabled = podeEnviar(estado.sessao, cliente.limiteFalas, estado.texto, estado.carregando),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Enviar")
                }
            }
            estado.sessao.encerramento?.let {
                Text("O cliente encerrou: $it", style = MaterialTheme.typography.bodyMedium)
            }
            // Nunca avalia com resposta pendente, nem no limite de falas: a avaliação espera o último turno chegar.
            if (podeAvaliar(estado.sessao) && !estado.carregando) {
                OutlinedButton(
                    onClick = { onAvaliar(estado.sessao) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (fechado) "Ver avaliação" else "Encerrar e avaliar")
                }
            }
        }
    }

    if (mostrarContexto) {
        val abaAtual = AbaContextoConversa.entries.find { it.name == abaContextoNome } ?: AbaContextoConversa.DOSSIE
        FolhaContextoConversa(
            caso = caso,
            persona = estado.sessao.persona,
            abaAtual = abaAtual,
            onSelecionarAba = { abaContextoNome = it.name },
            onDispensar = { mostrarContexto = false },
        )
    }
}

@Composable
private fun CabecalhoConversa(
    nomePersona: String,
    nomeEmpresa: String,
    humor: String,
    falas: Int,
    limiteFalas: Int,
    onVoltar: () -> Unit,
    onAbrirContexto: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = onVoltar) {
                        Icon(
                            imageVector = IconesContraprova.Voltar,
                            contentDescription = "Voltar",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = iniciaisPersona(nomePersona),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = nomePersona,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$nomeEmpresa · ${formatarHumor(humor)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.semantics {
                        contentDescription = "$falas de $limiteFalas falas"
                    },
                ) {
                    Text(
                        text = "$falas/$limiteFalas",
                        style = MaterialTheme.typography.numero.copy(fontSize = 12.sp, lineHeight = 16.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }

                OutlinedButton(
                    onClick = onAbrirContexto,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.heightIn(min = 40.dp),
                ) {
                    Icon(
                        imageVector = IconesContraprova.Documento,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Contexto",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        }
    }
}

@Composable
private fun FaixaFatosRevelados(
    fatos: List<FatoOculto>,
    selecionadoId: String?,
    aoTocar: (FatoOculto) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Fatos (${fatos.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                fatos.forEach { fato ->
                    FilterChip(
                        selected = selecionadoId == fato.id,
                        onClick = { aoTocar(fato) },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selecionadoId == fato.id,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            selectedBorderColor = MaterialTheme.colorScheme.primary,
                        ),
                        label = {
                            Text(
                                text = fato.descricao,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 200.dp),
                            )
                        },
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
    }
}

@Composable
private fun CartaoFatoSelecionado(
    fato: FatoOculto,
    onFechar: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        shape = RoundedCornerShape(Raios.padrao),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 8.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Fato novo",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = fato.descricao,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            IconButton(onClick = onFechar) {
                Icon(
                    imageVector = IconesContraprova.Fechar,
                    contentDescription = "Fechar fato",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CartaoAberturaConversa(
    caso: Caso,
    nomePersona: String?,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(Raios.lg),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Abertura da reunião",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = caso.empresa.nomeFantasia,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "${caso.pedido.linha} · ${formatarReais(caso.pedido.valor)} · ${caso.pedido.prazoMeses} meses",
                style = MaterialTheme.typography.numero,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = caso.pedido.finalidade,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Cumprimente ${nomePersona ?: "o cliente"} e abra a conversa sobre o pedido. Use Contexto acima para consultar o dossiê ou a persona sem perder seu rascunho.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BolhaMensagem(mensagem: Mensagem) {
    val ehGerente = mensagem.autor == Autor.GERENTE
    val forma = if (ehGerente) {
        RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
    } else {
        RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
    }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val larguraMaxima = maxWidth * 0.85f
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (ehGerente) Arrangement.End else Arrangement.Start,
        ) {
            Surface(
                shape = forma,
                color = if (ehGerente) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                contentColor = if (ehGerente) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                border = if (ehGerente) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .widthIn(max = larguraMaxima)
                    .semantics(mergeDescendants = true) {
                        contentDescription = if (ehGerente) "Gerente" else "Cliente"
                    },
            ) {
                Text(
                    text = mensagem.texto,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolhaContextoConversa(
    caso: Caso,
    persona: PersonaCliente?,
    abaAtual: AbaContextoConversa,
    onSelecionarAba: (AbaContextoConversa) -> Unit,
    onDispensar: () -> Unit,
) {
    val estadoFolha = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    ModalBottomSheet(
        onDismissRequest = onDispensar,
        sheetState = estadoFolha,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        val indiceAba = if (abaAtual == AbaContextoConversa.DOSSIE) 0 else 1
        PrimaryTabRow(
            selectedTabIndex = indiceAba,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Tab(
                selected = abaAtual == AbaContextoConversa.DOSSIE,
                onClick = { onSelecionarAba(AbaContextoConversa.DOSSIE) },
                text = { Text("Dossiê") },
            )
            Tab(
                selected = abaAtual == AbaContextoConversa.PERSONA,
                onClick = { onSelecionarAba(AbaContextoConversa.PERSONA) },
                text = { Text("Persona") },
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (abaAtual) {
                AbaContextoConversa.DOSSIE -> ConteudoDossieConversa(caso)
                AbaContextoConversa.PERSONA -> ConteudoPersonaConversa(persona)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ConteudoDossieConversa(caso: Caso) {
    val margemTexto = if (caso.dre.receitaLiquida > 0) formatarPercentual(margemEbitda(caso)) else "—"
    val coberturaTexto = if (caso.fluxo.servicoDividaComPedido > 0) formatarVezes(coberturaDivida(caso)) else "—"

    SecaoContexto("Pedido") {
        LinhaContexto("Linha", caso.pedido.linha)
        LinhaContexto("Valor solicitado", formatarReais(caso.pedido.valor))
        LinhaContexto("Prazo", "${caso.pedido.prazoMeses} meses")
        LinhaContexto("Carência", "${caso.pedido.carenciaMeses} meses")
        LinhaContexto("Finalidade", caso.pedido.finalidade, divisoria = false)
    }

    SecaoContexto("Empresa") {
        LinhaContexto("Nome fantasia", caso.empresa.nomeFantasia)
        LinhaContexto("Razão social", caso.empresa.razaoSocial)
        LinhaContexto("Setor", "${caso.empresa.setor} · ${caso.empresa.cidadeUf}")
        LinhaContexto("Fundação", caso.empresa.fundadaEm.toString())
        LinhaContexto("Funcionários", "${caso.empresa.funcionarios} pessoas")
        LinhaContexto("História", caso.empresa.historia, divisoria = false)
    }

    SecaoContexto("DRE · ${caso.dre.periodo}") {
        LinhaContexto("Receita bruta", formatarReais(caso.dre.receitaBruta))
        LinhaContexto("Deduções", formatarReais(caso.dre.deducoes))
        LinhaContexto("Receita líquida", formatarReais(caso.dre.receitaLiquida))
        LinhaContexto("CMV", formatarReais(caso.dre.cmv))
        LinhaContexto("Despesas operacionais", formatarReais(caso.dre.despesasOperacionais))
        LinhaContexto("EBITDA", formatarReais(caso.dre.ebitda))
        LinhaContexto("Margem EBITDA", margemTexto)
        LinhaContexto("Depreciação", formatarReais(caso.dre.depreciacao))
        LinhaContexto("Resultado financeiro", formatarReais(caso.dre.resultadoFinanceiro))
        LinhaContexto("Lucro líquido", formatarReais(caso.dre.lucroLiquido), divisoria = false)
    }

    SecaoContexto("Balanço · ${caso.balanco.dataBase}") {
        LinhaContexto("Ativo circulante", formatarReais(caso.balanco.ativoCirculante))
        LinhaContexto("Ativo não circulante", formatarReais(caso.balanco.ativoNaoCirculante))
        LinhaContexto("Ativo total", formatarReais(caso.balanco.ativoTotal))
        LinhaContexto("Passivo circulante", formatarReais(caso.balanco.passivoCirculante))
        LinhaContexto("Passivo não circulante", formatarReais(caso.balanco.passivoNaoCirculante))
        LinhaContexto("Patrimônio líquido", formatarReais(caso.balanco.patrimonioLiquido))
        LinhaContexto("Passivo total + PL", formatarReais(caso.balanco.passivoTotalMaisPl))
        LinhaContexto("Prazo de recebimento", "${caso.balanco.prazoMedioRecebimentoDias} dias")
        LinhaContexto("Prazo de pagamento", "${caso.balanco.prazoMedioPagamentoDias} dias")
        LinhaContexto("Prazo de estoque", "${caso.balanco.prazoMedioEstoqueDias} dias", divisoria = false)
    }

    SecaoContexto("Fluxo e cobertura · ${caso.fluxo.periodo}") {
        LinhaContexto("Geração operacional", formatarReais(caso.fluxo.geracaoOperacional))
        LinhaContexto("Serviço da dívida atual", formatarReais(caso.fluxo.servicoDividaAtual))
        LinhaContexto("Serviço da dívida com pedido", formatarReais(caso.fluxo.servicoDividaComPedido))
        LinhaContexto("Cobertura da dívida com pedido", coberturaTexto, divisoria = false)
    }

    SecaoContexto("Dívidas") {
        if (caso.dividas.isEmpty()) {
            Text(
                "Nenhuma dívida informada",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            caso.dividas.forEachIndexed { indice, divida ->
                LinhaContexto(
                    rotulo = divida.credor,
                    valor = "Saldo ${formatarReais(divida.saldo)} · parcela ${formatarReais(divida.parcelaMensal)} · venc. ${divida.vencimentoFinal}",
                    divisoria = indice < caso.dividas.lastIndex,
                )
            }
        }
    }

    SecaoContexto("Garantias") {
        if (caso.garantias.isEmpty()) {
            Text(
                "Nenhuma garantia informada",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            caso.garantias.forEachIndexed { indice, garantia ->
                LinhaContexto(
                    rotulo = garantia.tipo,
                    valor = "${garantia.descricao} · avaliação ${formatarReais(garantia.valorAvaliado)}",
                    divisoria = indice < caso.garantias.lastIndex,
                )
            }
        }
    }

    SecaoContexto("Documentos faltantes") {
        if (caso.documentosFaltantes.isEmpty()) {
            Text(
                "Nenhum documento pendente",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            caso.documentosFaltantes.forEach { documento ->
                Text("• $documento", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun ConteudoPersonaConversa(persona: PersonaCliente?) {
    if (persona == null) {
        Text(
            "Persona ainda não disponível.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = persona.nome,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = "${persona.idade} anos · ${persona.cargo}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LinhaContexto("Temperamento", persona.temperamento)
        LinhaContexto("Estilo de fala", persona.estiloFala, divisoria = false)

        listOf(
            "Prioridades" to persona.prioridades,
            "O que irrita" to persona.irritaCom,
            "Objeções esperadas" to persona.objecoes,
        ).forEach { (titulo, itens) ->
            SecaoContexto(titulo) {
                if (itens.isEmpty()) {
                    Text(
                        "Nenhum item registrado",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    itens.forEach { item ->
                        Text("• $item", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun SecaoContexto(
    titulo: String,
    conteudo: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = titulo,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        conteudo()
    }
}

@Composable
private fun LinhaContexto(
    rotulo: String,
    valor: String,
    divisoria: Boolean = true,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .padding(vertical = 8.dp)
                .semantics(mergeDescendants = true) { contentDescription = "$rotulo, $valor" },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = rotulo,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = valor,
                style = if (valor.any(Char::isDigit)) MaterialTheme.typography.numero else MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
        }
        if (divisoria) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        }
    }
}
