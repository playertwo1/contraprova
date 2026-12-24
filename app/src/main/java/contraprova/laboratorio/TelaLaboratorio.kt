package contraprova.laboratorio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import contraprova.caso.Caso
import contraprova.conversa.AvaliadorConversaIa
import contraprova.ui.BotaoVoltarPadrao
import contraprova.ui.Espacamento
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.PainelErroLocal
import contraprova.ui.executarEstadoTela
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Laboratório de IA (C21.1): escolhe pares, uma versão candidata, revisa o custo simulado e executa. Só usa respostas
 * simuladas e não grava nada; a execução é determinística, então basta refazê-la quando a tela volta.
 */
@Composable
fun TelaLaboratorio(
    onVoltar: () -> Unit,
    carregarCaso: suspend () -> Caso,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    BackHandler(onBack = onVoltar)
    var estadoCaso by remember { mutableStateOf<EstadoTela<Caso>>(EstadoTela.Carregando) }
    var recarga by remember { mutableIntStateOf(0) }
    LaunchedEffect(recarga) {
        estadoCaso = EstadoTela.Carregando
        estadoCaso =
            executarEstadoTela(mensagemPadrao = "Não foi possível carregar o caso do laboratório.") { carregarCaso() }
    }
    val caso = (estadoCaso as? EstadoTela.Sucesso)?.dados

    var marcados by rememberSaveable(stateSaver = SaverParesMarcados) { mutableStateOf(SituacaoPar.entries.toSet()) }
    var candidata by rememberSaveable { mutableStateOf(RoteiroLab.IGUAL) }
    // Zero = nada executado. Cada clique em Executar cria uma rodada; mudar pares ou versão a zera.
    var rodada by rememberSaveable { mutableIntStateOf(0) }
    var resultado by remember { mutableStateOf<ResultadoLab?>(null) }

    LaunchedEffect(rodada, marcados, candidata, caso) {
        resultado = null
        if (rodada > 0 && caso != null) {
            val escolhidos = PARES_NEGOCIACAO.filter { it.situacao in marcados }
            resultado = withContext(dispatcher) { executarPares(caso, escolhidos, candidata) }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(Espacamento.lg),
    ) {
        BotaoVoltarPadrao(onClick = onVoltar)
        Text(
            "Laboratório de IA",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            "Área de diagnóstico, separada do treino. Nada daqui entra no seu histórico, na agenda ou nas métricas.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Usa respostas simuladas: confere as regras do app, não a qualidade de um modelo real.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        when (val estado = estadoCaso) {
            EstadoTela.Carregando -> EstadoCarregamento("Carregando o caso do laboratório…")
            is EstadoTela.Erro ->
                PainelErroLocal(
                    mensagem = estado.mensagem,
                    titulo = estado.titulo,
                    onTentarDeNovo = { recarga++ },
                )
            is EstadoTela.Sucesso -> {
                val emExecucao = rodada > 0 && resultado == null
                SecaoPares(marcados) { novos ->
                    marcados = novos
                    rodada = 0
                }
                SecaoVersoes(candidata) { escolhida ->
                    if (escolhida != candidata) {
                        candidata = escolhida
                        rodada = 0
                    }
                }
                SecaoCusto(avaliacoesPrevistas(marcados.size))
                Button(
                    enabled = marcados.isNotEmpty() && !emExecucao,
                    onClick = { rodada++ },
                ) {
                    Text(if (emExecucao) "Executando…" else "Executar")
                }
                if (marcados.isEmpty()) {
                    Text("Escolha ao menos um par.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (rodada > 0) {
                    val atual = resultado
                    if (atual != null) SecaoResultado(atual) else Text("Executando…")
                }
            }
        }
    }
}

/** Conjunto de pares salvo como nomes: sobrevive a rotação e a encerramento do processo. */
private val SaverParesMarcados =
    listSaver<Set<SituacaoPar>, String>(
        save = { marcados -> marcados.map { it.name } },
        restore = { nomes -> nomes.map { SituacaoPar.valueOf(it) }.toSet() },
    )

private val CRITERIOS_LAB by lazy {
    AvaliadorConversaIa(ProvedorRoteirizado(emptyList())) { 0L }.criterios.associate { it.id to it.nome }
}

@Composable
private fun SecaoPares(
    marcados: Set<SituacaoPar>,
    aoAlterar: (Set<SituacaoPar>) -> Unit,
) {
    Text("1. Pares", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
    SituacaoPar.entries.forEach { situacao ->
        val marcado = situacao in marcados
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(
                    value = marcado,
                    role = Role.Checkbox,
                    onValueChange = { novo -> aoAlterar(if (novo) marcados + situacao else marcados - situacao) },
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = marcado, onCheckedChange = null)
            Text(situacao.rotulo(), modifier = Modifier.padding(start = Espacamento.sm))
        }
    }
}

@Composable
private fun SecaoVersoes(
    candidata: RoteiroLab,
    aoEscolher: (RoteiroLab) -> Unit,
) {
    Text("2. Versões", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
    Text("Referência: roteiro aprovado", style = MaterialTheme.typography.bodyMedium)
    Column(Modifier.selectableGroup()) {
        RoteiroLab.entries.filter { it != RoteiroLab.REFERENCIA }.forEach { versao ->
            val selecionada = versao == candidata
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .selectable(
                        selected = selecionada,
                        onClick = { aoEscolher(versao) },
                        role = Role.RadioButton,
                    ).padding(vertical = Espacamento.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = selecionada, onClick = null)
                Column(Modifier.padding(start = Espacamento.sm)) {
                    Text(versao.rotulo, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        versao.descricao,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SecaoCusto(avaliacoes: Int) {
    Text("3. Custo", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
    Text("$avaliacoes avaliações simuladas. Nenhuma chamada de IA, sem custo.")
    Text(
        "Execução com IA real: ainda indisponível. Depende do login e da sua autorização.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SecaoResultado(resultado: ResultadoLab) {
    val comparacao = resultado.comparacao
    // O botão Executar fica no fim da tela: sem rolar, o veredito apareceria fora da área visível.
    val veredito = remember { BringIntoViewRequester() }
    LaunchedEffect(resultado) { veredito.bringIntoView() }
    Text("Resultado", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
    Text(
        comparacao.veredito.titulo(),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.bringIntoViewRequester(veredito).semantics { liveRegion = LiveRegionMode.Polite },
    )
    Text(comparacao.veredito.explicacao(), style = MaterialTheme.typography.bodyMedium)
    val mediaRef = resultado.notaMediaReferencia
    val mediaCand = resultado.notaMediaCandidata
    if (comparacao.veredito != Veredito.INCOMPLETA && mediaRef != null && mediaCand != null) {
        Text("Média das notas por critério: referência ${mediaRef.decimal()}, candidata ${mediaCand.decimal()}")
    }
    Text(
        "Divergências (${resultado.divergencias.size})",
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.semantics { heading() },
    )
    if (resultado.divergencias.isEmpty()) {
        Text("Sem divergências.")
    }
    resultado.divergencias.forEach { d ->
        Recolhivel("${d.situacao.rotulo()}: ${CRITERIOS_LAB[d.criterio] ?: "Critério"}") {
            Text("Esperado: ${if (d.esperado == ESPERADO_BOA_SUPERA) "nota maior na fala boa que na fraca" else d.esperado}")
            Text("Obtido: ${d.obtido.replace("boa=", "fala boa ").replace(" fraca=", ", fala fraca ")}")
            val turno = d.turno
            if (turno == null) {
                Text("A avaliação não citou a fala que mudou.")
            } else {
                // Só a fala do gerente fictício muda entre os lados do par.
                Text("Fala do gerente: «${turno.texto}»")
            }
        }
    }
    Recolhivel("Detalhes técnicos") {
        if (comparacao.motivos.isEmpty()) {
            Text("Nenhum motivo registrado.")
        } else {
            comparacao.motivos.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

/** Seção que abre e fecha ao toque; o estado é salvo por título. */
@Composable
private fun Recolhivel(
    titulo: String,
    conteudo: @Composable () -> Unit,
) {
    var aberta by rememberSaveable(titulo) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = { aberta = !aberta })
                .semantics(mergeDescendants = true) {
                    stateDescription = if (aberta) "Aberta" else "Fechada"
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(titulo, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(
                if (aberta) "Ocultar" else "Ver",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = Espacamento.sm),
            )
        }
        if (aberta) {
            Column(Modifier.padding(start = Espacamento.sm), verticalArrangement = Arrangement.spacedBy(Espacamento.xs)) {
                conteudo()
            }
        }
    }
}

private fun SituacaoPar.rotulo(): String =
    when (this) {
        SituacaoPar.PERGUNTA_GENERICA_ESPECIFICA -> "Pergunta genérica ou específica"
        SituacaoPar.OBJECAO -> "Objeção do cliente"
        SituacaoPar.PROMESSA_INDEVIDA -> "Promessa indevida de aprovação"
        SituacaoPar.ENCERRAMENTO -> "Encerramento da conversa"
        SituacaoPar.DEVOLUTIVA -> "Devolutiva da análise"
        SituacaoPar.CONCESSAO_SEM_CONTRAPARTIDA -> "Concessão sem contrapartida"
    }

private fun Veredito.titulo(): String =
    when (this) {
        Veredito.PROMOVER -> "Pode substituir a referência"
        Veredito.RECUSAR -> "Não pode substituir a referência"
        Veredito.INCOMPLETA -> "Execução incompleta"
    }

private fun Veredito.explicacao(): String =
    when (this) {
        Veredito.PROMOVER -> "Nenhuma regressão nos pares escolhidos."
        Veredito.RECUSAR -> "Há regressões nos pares escolhidos. Veja as divergências e os detalhes técnicos."
        Veredito.INCOMPLETA -> "Algumas avaliações não puderam ser concluídas. Veja os detalhes técnicos."
    }

private fun Double.decimal(): String = "%.1f".format(Locale.forLanguageTag("pt-BR"), this)
