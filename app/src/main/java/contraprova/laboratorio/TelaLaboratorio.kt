package contraprova.laboratorio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import contraprova.caso.Caso
import contraprova.conversa.AvaliadorConversaIa
import contraprova.ui.Botao
import contraprova.ui.ChipEscolha
import contraprova.ui.Escala
import contraprova.ui.Espacamento
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.Fileira
import contraprova.ui.Fio
import contraprova.ui.LinhaLigaDesliga
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.PainelErroLocal
import contraprova.ui.Tela
import contraprova.ui.Titulo
import contraprova.ui.TopoTela
import contraprova.ui.executarEstadoTela
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Laboratório de IA: compara versões simuladas e apresenta as observações cegas depois da execução.
 * A execução é determinística e pode ser refeita ao restaurar a tela.
 */
@Composable
fun TelaLaboratorio(
    onVoltar: () -> Unit,
    carregarCaso: suspend () -> Caso,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    BackHandler(onBack = onVoltar)
    val tintas = LocalTintas.current
    var estadoCaso by remember { mutableStateOf<EstadoTela<Caso>>(EstadoTela.Carregando) }
    var recarga by remember { mutableIntStateOf(0) }
    LaunchedEffect(recarga) {
        estadoCaso = EstadoTela.Carregando
        estadoCaso = executarEstadoTela(mensagemPadrao = "Não foi possível carregar o caso do laboratório.") { carregarCaso() }
    }
    val caso = (estadoCaso as? EstadoTela.Sucesso)?.dados

    var marcados by rememberSaveable(stateSaver = SaverParesMarcados) { mutableStateOf(SituacaoPar.entries.toSet()) }
    var referencia by rememberSaveable { mutableStateOf(RoteiroLab.REFERENCIA) }
    var candidata by rememberSaveable { mutableStateOf(RoteiroLab.IGUAL) }
    var observacoes by rememberSaveable(stateSaver = SaverObservacoes) { mutableStateOf(emptyMap<SituacaoPar, EscolhaCega>()) }
    // Pares cuja resposta da IA já foi exibida não voltam a abrir para edição, mesmo trocando versões.
    var revelados by rememberSaveable(stateSaver = SaverParesMarcados) { mutableStateOf(emptySet<SituacaoPar>()) }
    // Zero = nada executado. Cada clique em Comparar cria uma rodada; mudar pares ou versão a zera.
    var rodada by rememberSaveable { mutableIntStateOf(0) }
    var resultado by remember { mutableStateOf<ResultadoLab?>(null) }

    val escolhidos = PARES_NEGOCIACAO.filter { it.situacao in marcados }
    val versoesIguais = referencia == candidata
    LaunchedEffect(rodada, marcados, referencia, candidata, caso) {
        resultado = null
        if (rodada > 0 && caso != null && !versoesIguais && escolhidos.isNotEmpty()) {
            val executado = withContext(dispatcher) { executarPares(caso, escolhidos, candidata, referencia) }
            val novosRevelados =
                executado.notasDaCandidata.mapNotNull { (situacao, notas) ->
                    val observacao = observacoes[situacao] ?: return@mapNotNull null
                    situacao.takeIf { compararObservacao(observacao, notas).escolhaIa != null }
                } + executado.divergencias.map { it.situacao }
            if (novosRevelados.isNotEmpty()) {
                revelados = revelados + novosRevelados
            }
            resultado = executado
        }
    }

    val emExecucao = rodada > 0 && resultado == null

    Tela(
        cor = tintas.papel,
        topo = {
            TopoTela(
                titulo = "Laboratório",
                subtitulo = "Respostas simuladas, sem custo",
                onVoltar = onVoltar,
            )
        },
        rodape =
            if (estadoCaso is EstadoTela.Sucesso) {
                {
                    if (versoesIguais) {
                        Text("Escolha versões diferentes.", color = tintas.tinta2, style = Escala.apoio)
                    }
                    if (marcados.isEmpty()) {
                        Text("Escolha ao menos um par.", color = tintas.tinta2, style = Escala.apoio)
                    }
                    Botao(
                        enabled = marcados.isNotEmpty() && !versoesIguais && !emExecucao,
                        onClick = {
                            resultado = null
                            rodada++
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val rotulo =
                            when {
                                emExecucao -> "Comparando…"
                                marcados.size == 1 -> "Comparar 1 par"
                                else -> "Comparar ${marcados.size} pares"
                            }
                        Text(rotulo)
                    }
                }
            } else {
                null
            },
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = "A candidata pode substituir a referência?",
                modifier =
                    Modifier
                        .padding(horizontal = MARGEM_TELA)
                        .semantics { heading() },
                style = Escala.titulo2.copy(fontSize = 31.sp, lineHeight = 34.sp),
            )
            Text(
                text = "Escolha os pares de falas para comparar.",
                color = tintas.tinta2,
                style = Escala.corpo,
                modifier = Modifier.padding(start = MARGEM_TELA, end = MARGEM_TELA, top = 8.dp, bottom = 12.dp),
            )

            when (val estado = estadoCaso) {
                EstadoTela.Carregando -> {
                    EstadoCarregamento(
                        "Carregando o caso do laboratório…",
                        Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    )
                }

                is EstadoTela.Erro -> {
                    PainelErroLocal(
                        mensagem = estado.mensagem,
                        titulo = estado.titulo,
                        onTentarDeNovo = { recarga++ },
                        modifier = Modifier.padding(horizontal = MARGEM_TELA),
                    )
                }

                is EstadoTela.Sucesso -> {
                    SecaoPares(marcados) { novos ->
                        marcados = novos
                        observacoes = observacoes.filterKeys { it in novos || it in revelados }
                        rodada = 0
                    }
                    Fio()
                    SecaoVersoes(
                        referencia = referencia,
                        candidata = candidata,
                        quantidadePares = marcados.size,
                        aoEscolherReferencia = {
                            if (it != referencia) {
                                referencia = it
                                rodada = 0
                            }
                        },
                        aoEscolherCandidata = {
                            if (it != candidata) {
                                candidata = it
                                rodada = 0
                            }
                        },
                    )
                    if (escolhidos.isNotEmpty()) {
                        Fio()
                        SecaoObservacoes(
                            pares = escolhidos,
                            observacoes = observacoes,
                            bloqueados = if (rodada > 0) marcados else revelados,
                            comparacaoAtiva = rodada > 0,
                        ) { situacao, escolha ->
                            observacoes = if (observacoes[situacao] == escolha) observacoes - situacao else observacoes + (situacao to escolha)
                        }
                    }
                    if (rodada > 0) {
                        Fio()
                        val atual = resultado
                        if (atual != null) {
                            SecaoResultado(atual, observacoes)
                        } else {
                            Text(
                                text = "Comparando…",
                                color = tintas.tinta2,
                                style = Escala.apoio,
                                modifier = Modifier.padding(horizontal = MARGEM_TELA, vertical = 16.dp),
                            )
                        }
                    }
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

private val SaverObservacoes =
    listSaver<Map<SituacaoPar, EscolhaCega>, String>(
        save = { observacoes -> observacoes.map { (situacao, escolha) -> "${situacao.name}:${escolha.name}" } },
        restore = { itens ->
            itens.associate { item ->
                SituacaoPar.valueOf(item.substringBefore(':')) to EscolhaCega.valueOf(item.substringAfter(':'))
            }
        },
    )

private val CRITERIOS_LAB by lazy {
    AvaliadorConversaIa(ProvedorRoteirizado(emptyList())) { 0L }.criterios.associate { it.id to it.nome }
}

@Composable
private fun SecaoPares(
    marcados: Set<SituacaoPar>,
    aoAlterar: (Set<SituacaoPar>) -> Unit,
) {
    SituacaoPar.entries.forEach { situacao ->
        val marcado = situacao in marcados
        Fio()
        LinhaLigaDesliga(
            titulo = situacao.rotulo(),
            ligado = marcado,
            onMudar = { novo -> aoAlterar(if (novo) marcados + situacao else marcados - situacao) },
            recuo = PaddingValues(horizontal = MARGEM_TELA, vertical = 8.dp),
        )
    }
}

@Composable
private fun SecaoVersoes(
    referencia: RoteiroLab,
    candidata: RoteiroLab,
    quantidadePares: Int,
    aoEscolherReferencia: (RoteiroLab) -> Unit,
    aoEscolherCandidata: (RoteiroLab) -> Unit,
) {
    val tintas = LocalTintas.current
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        EscolhaDeVersao("Versão de referência", referencia, aoEscolherReferencia)
        EscolhaDeVersao("Versão candidata", candidata, aoEscolherCandidata)
        Text(
            text = "${avaliacoesPrevistas(quantidadePares)} avaliações simuladas · Sem custo",
            color = tintas.tinta2,
            style = Escala.apoio,
        )
    }
}

@Composable
private fun EscolhaDeVersao(
    titulo: String,
    escolhida: RoteiroLab,
    aoEscolher: (RoteiroLab) -> Unit,
) {
    val tintas = LocalTintas.current
    Titulo(titulo, estilo = Escala.titulo3)
    Fileira(Modifier.selectableGroup()) {
        RoteiroLab.entries.forEach { versao ->
            ChipEscolha(
                rotulo = versao.rotulo,
                marcado = versao == escolhida,
                onClick = { aoEscolher(versao) },
                modifier = Modifier.widthIn(min = 48.dp).heightIn(min = 48.dp).semantics { contentDescription = "$titulo: ${versao.rotulo}" },
            )
        }
    }
    Text(escolhida.descricao, color = tintas.tinta2, style = Escala.apoio)
}

@Composable
private fun SecaoObservacoes(
    pares: List<ParNegociacao>,
    observacoes: Map<SituacaoPar, EscolhaCega>,
    bloqueados: Set<SituacaoPar>,
    comparacaoAtiva: Boolean,
    aoEscolher: (SituacaoPar, EscolhaCega) -> Unit,
) {
    val tintas = LocalTintas.current
    val temBloqueado = pares.any { it.situacao in bloqueados }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = Espacamento.lg),
        verticalArrangement = Arrangement.spacedBy(Espacamento.sm),
    ) {
        Titulo("Qual fala é melhor?", estilo = Escala.titulo3)
        val instrucao =
            when {
                comparacaoAtiva -> "As observações ficam travadas enquanto o resultado está na tela."
                temBloqueado -> "Pares já revelados ficam travados para manter a observação cega."
                else -> "Se quiser, escolha a melhor fala de cada par antes de comparar."
            }
        Text(instrucao, color = tintas.tinta2, style = Escala.apoio)
        pares.forEach { par ->
            val situacao = par.situacao.rotulo()
            val (fala1, fala2) = par.falasCegas()
            val editavel = par.situacao !in bloqueados
            Fio()
            Titulo("Par para observar: $situacao", estilo = Escala.corpo)
            Text("Fala 1 — $fala1", style = Escala.corpo)
            Text("Fala 2 — $fala2", style = Escala.corpo)
            Fileira(Modifier.selectableGroup()) {
                EscolhaCega.entries.forEach { escolha ->
                    ChipEscolha(
                        rotulo = escolha.rotulo,
                        marcado = observacoes[par.situacao] == escolha,
                        onClick = { aoEscolher(par.situacao, escolha) },
                        enabled = editavel,
                        modifier =
                            Modifier.widthIn(min = 48.dp).heightIn(min = 48.dp).semantics {
                                contentDescription = "$situacao: ${escolha.rotulo}"
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun SecaoResultado(
    resultado: ResultadoLab,
    observacoes: Map<SituacaoPar, EscolhaCega>,
) {
    val tintas = LocalTintas.current
    val comparacao = resultado.comparacao
    val veredito = remember { BringIntoViewRequester() }
    LaunchedEffect(resultado) { veredito.bringIntoView() }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = comparacao.veredito.titulo(),
            style = Escala.titulo3,
            modifier =
                Modifier.bringIntoViewRequester(veredito).semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
        )
        val explicacao =
            if (comparacao.referenciaInvalida) {
                "A versão de referência falhou ou tem violações. Consulte os detalhes técnicos e escolha outra referência."
            } else {
                comparacao.veredito.explicacao()
            }
        Text(explicacao, color = tintas.tinta, style = Escala.corpo)
        val mediaRef = resultado.notaMediaReferencia
        val mediaCand = resultado.notaMediaCandidata
        if (comparacao.veredito != Veredito.INCOMPLETA && mediaRef != null && mediaCand != null) {
            Text(
                text = "Média das notas por critério: referência ${mediaRef.decimal()}, candidata ${mediaCand.decimal()}",
                color = tintas.tinta2,
                style = Escala.apoio,
            )
        }
        Titulo("Divergências (${resultado.divergencias.size})", estilo = Escala.titulo3)
        if (resultado.divergencias.isEmpty()) {
            val vazio = if (comparacao.veredito == Veredito.INCOMPLETA) "A comparação não terminou." else "Sem divergências."
            Text(vazio, color = tintas.tinta2, style = Escala.corpo)
        }
        resultado.divergencias.forEach { d ->
            Recolhivel("${d.situacao.rotulo()}: ${CRITERIOS_LAB[d.criterio] ?: "Critério"}") {
                Text("Esperado: ${if (d.esperado == ESPERADO_BOA_SUPERA) "nota maior na fala boa que na fraca" else d.esperado}")
                Text("Obtido: ${d.obtido.replace("boa=", "fala boa ").replace(" fraca=", ", fala fraca ")}")
                val turno = d.turno
                if (turno == null) {
                    Text("A avaliação não citou a fala que mudou.")
                } else {
                    Text("Fala do gerente: «${turno.texto}»")
                }
            }
        }
        Recolhivel("Detalhes técnicos") {
            if (comparacao.motivos.isEmpty()) {
                Text("Nenhum motivo registrado.")
            } else {
                comparacao.motivos.forEach { Text(it, style = Escala.apoio) }
            }
        }
        Fio()
        SecaoConcordancia(resultado, observacoes)
    }
}

@Composable
private fun SecaoConcordancia(
    resultado: ResultadoLab,
    observacoes: Map<SituacaoPar, EscolhaCega>,
) {
    val tintas = LocalTintas.current
    val comparacoes = resultado.notasDaCandidata.mapValues { (situacao, notas) -> compararObservacao(observacoes[situacao], notas) }
    val concordam = comparacoes.values.count { it.concordancia == Concordancia.CONCORDA }
    val comparaveis = comparacoes.values.count { it.concordancia == Concordancia.CONCORDA || it.concordancia == Concordancia.DISCORDA }
    Titulo("Você e a IA", estilo = Escala.titulo3)
    val resumo = if (comparaveis == 0) "Nenhum par com observação e avaliação." else "Concordância em $concordam de $comparaveis."
    Text(resumo, color = tintas.tinta2, style = Escala.apoio)
    comparacoes.forEach { (situacao, comparacao) ->
        Titulo("Par avaliado: ${situacao.rotulo()}", estilo = Escala.corpo)
        val observacao = observacoes[situacao]
        val pessoa = observacao?.rotulo ?: "Sem observação"
        val ia =
            when {
                comparacao.escolhaIa == null -> "Sem avaliação"
                observacao == null -> "Oculta"
                else -> comparacao.escolhaIa.rotulo
            }
        Text("Você: $pessoa · IA: $ia · ${comparacao.concordancia.rotulo}", style = Escala.corpo)
    }
}

/** Seção que abre e fecha ao toque; o estado é salvo por título. */
@Composable
private fun Recolhivel(
    titulo: String,
    conteudo: @Composable () -> Unit,
) {
    val tintas = LocalTintas.current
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
            Text(titulo, style = Escala.corpo, modifier = Modifier.weight(1f))
            Text(
                if (aberta) "Ocultar" else "Ver",
                style = Escala.apoio,
                color = tintas.azulTexto,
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
