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
    val tintas = LocalTintas.current
    var estadoCaso by remember { mutableStateOf<EstadoTela<Caso>>(EstadoTela.Carregando) }
    var recarga by remember { mutableIntStateOf(0) }
    LaunchedEffect(recarga) {
        estadoCaso = EstadoTela.Carregando
        estadoCaso = executarEstadoTela(mensagemPadrao = "Não foi possível carregar o caso do laboratório.") { carregarCaso() }
    }
    val caso = (estadoCaso as? EstadoTela.Sucesso)?.dados

    var marcados by rememberSaveable(stateSaver = SaverParesMarcados) { mutableStateOf(SituacaoPar.entries.toSet()) }
    var candidata by rememberSaveable { mutableStateOf(RoteiroLab.IGUAL) }
    // Zero = nada executado. Cada clique em Comparar cria uma rodada; mudar pares ou versão a zera.
    var rodada by rememberSaveable { mutableIntStateOf(0) }
    var resultado by remember { mutableStateOf<ResultadoLab?>(null) }

    LaunchedEffect(rodada, marcados, candidata, caso) {
        resultado = null
        if (rodada > 0 && caso != null) {
            val escolhidos = PARES_NEGOCIACAO.filter { it.situacao in marcados }
            resultado = withContext(dispatcher) { executarPares(caso, escolhidos, candidata) }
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
                    if (marcados.isEmpty()) {
                        Text(
                            text = "Escolha ao menos um par.",
                            color = tintas.tinta2,
                            style = Escala.apoio,
                        )
                    }
                    Botao(
                        enabled = marcados.isNotEmpty() && !emExecucao,
                        onClick = { rodada++ },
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
                text = "A versão nova pode substituir a atual?",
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
                EstadoTela.Carregando ->
                    EstadoCarregamento(
                        "Carregando o caso do laboratório…",
                        Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    )
                is EstadoTela.Erro ->
                    PainelErroLocal(
                        mensagem = estado.mensagem,
                        titulo = estado.titulo,
                        onTentarDeNovo = { recarga++ },
                        modifier = Modifier.padding(horizontal = MARGEM_TELA),
                    )
                is EstadoTela.Sucesso -> {
                    SecaoPares(marcados) { novos ->
                        marcados = novos
                        rodada = 0
                    }
                    Fio()
                    SecaoVersoes(candidata, marcados.size) { escolhida ->
                        if (escolhida != candidata) {
                            candidata = escolhida
                            rodada = 0
                        }
                    }
                    if (rodada > 0) {
                        Fio()
                        val atual = resultado
                        if (atual != null) {
                            SecaoResultado(atual)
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
    candidata: RoteiroLab,
    quantidadePares: Int,
    aoEscolher: (RoteiroLab) -> Unit,
) {
    val tintas = LocalTintas.current
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Versão candidata",
            style = Escala.titulo3,
            modifier = Modifier.semantics { heading() },
        )
        Fileira(Modifier.selectableGroup()) {
            RoteiroLab.entries.filter { it != RoteiroLab.REFERENCIA }.forEach { versao ->
                ChipEscolha(
                    rotulo = versao.rotulo,
                    marcado = versao == candidata,
                    onClick = { aoEscolher(versao) },
                )
            }
        }
        Text(candidata.descricao, color = tintas.tinta2, style = Escala.apoio)
        Text(
            text = "${avaliacoesPrevistas(quantidadePares)} avaliações simuladas · Sem custo",
            color = tintas.tinta2,
            style = Escala.apoio,
        )
    }
}

@Composable
private fun SecaoResultado(resultado: ResultadoLab) {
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
            modifier = Modifier.bringIntoViewRequester(veredito).semantics { liveRegion = LiveRegionMode.Polite },
        )
        Text(comparacao.veredito.explicacao(), color = tintas.tinta, style = Escala.corpo)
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
            Text("Sem divergências.", color = tintas.tinta2, style = Escala.corpo)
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
