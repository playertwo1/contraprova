package contraprova

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.caso.Caso
import contraprova.conversa.*
import contraprova.progresso.*
import contraprova.treino.CartaoTreinoDeHoje
import contraprova.treino.RecomendacaoDia
import contraprova.treino.calcularPerfil
import contraprova.treino.recomendarTreino
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalCoresContraprova
import contraprova.ui.PainelErroLocal
import contraprova.ui.Raios
import contraprova.ui.executarEstadoTela
import kotlinx.coroutines.CancellationException

internal fun casoDestaqueInicio(resumo: ResumoInicio): Caso? = resumo.casoDoDia ?: resumo.casos.firstOrNull()

internal fun rotuloEntradaRevisoes(resumo: ResumoInicio): String? =
    when {
        resumo.revisoesPendentes > 0 -> "Revisões pendentes (${resumo.revisoesPendentes})"
        resumo.revisoesProximas > 0 -> "Revisões · ${resumo.revisoesProximas} próximas"
        resumo.revisoesSuspensas > 0 -> "Revisões · ${resumo.revisoesSuspensas} suspensas"
        else -> null
    }

@Composable
private fun CartaoBannerOffline(onAbrirConta: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
            ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = IconesContraprova.ModoOffline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Modo offline",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        "Conecte uma conta para gerar novos casos e conversar com clientes",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                FilledTonalButton(onClick = onAbrirConta) {
                    Text("Conectar conta de IA")
                }
            }
        }
    }
}

@Composable
internal fun TelaInicio(
    progresso: ServicoProgresso,
    avisoRestauracao: String? = null,
    onDispensarAvisoRestauracao: () -> Unit = {},
    erroAcao: String? = null,
    onDispensarErroAcao: () -> Unit = {},
    onResumoCarregado: (ResumoInicio, RecomendacaoDia) -> Unit = { _, _ -> },
    onAbrirTreino: () -> Unit = {},
    onAbrirExerciciosRapidos: () -> Unit = {},
    onAbrirCaso: (Caso) -> Unit = {},
    onConversar: (Caso) -> Unit = {},
    onNovoCaso: () -> Unit = {},
    onAbrirRevisoes: () -> Unit = {},
    onAbrirCasosReferencia: () -> Unit = {},
    onAbrirProgresso: () -> Unit = {},
    conectada: Boolean = true,
    onAbrirConta: () -> Unit = {},
) {
    var estadoTela by remember {
        mutableStateOf<EstadoTela<Pair<ResumoInicio, RecomendacaoDia>>>(EstadoTela.Carregando)
    }
    var tentativa by remember { mutableStateOf(0) }

    androidx.compose.runtime.LaunchedEffect(tentativa) {
        estadoTela = EstadoTela.Carregando
        estadoTela =
            executarEstadoTela("Não foi possível carregar o resumo inicial.") {
                val resumo = progresso.resumoInicio()
                val recomendacaoCalculada =
                    try {
                        recomendarTreino(
                            calcularPerfil(
                                resumo.sessoes,
                                resumo.conversas,
                                resumo.mapas,
                                resumo.revisoes,
                            ),
                        )
                    } catch (cancelamento: CancellationException) {
                        throw cancelamento
                    } catch (_: Exception) {
                        recomendarTreino(calcularPerfil(emptyList(), emptyList(), emptyList(), emptyList()))
                    }
                onResumoCarregado(resumo, recomendacaoCalculada)
                resumo to recomendacaoCalculada
            }
    }

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            "Início",
            style = MaterialTheme.typography.headlineMedium,
            modifier =
                Modifier.semantics {
                    heading()
                },
        )
        avisoRestauracao?.let { aviso ->
            PainelErroLocal(
                titulo = "Não foi possível restaurar a sessão",
                mensagem = aviso,
                onDispensar = onDispensarAvisoRestauracao,
            )
        }
        erroAcao?.let { mensagem ->
            PainelErroLocal(
                titulo = "Não foi possível abrir a sessão",
                mensagem = mensagem,
                onDispensar = onDispensarErroAcao,
            )
        }
        when (val atual = estadoTela) {
            is EstadoTela.Carregando -> {
                EstadoCarregamento(
                    "Carregando seu resumo…",
                    Modifier.fillMaxWidth().padding(vertical = 32.dp),
                )
            }
            is EstadoTela.Erro -> {
                PainelErroLocal(
                    titulo = atual.titulo,
                    mensagem = atual.mensagem,
                    onTentarDeNovo = { tentativa++ },
                )
            }
            is EstadoTela.Sucesso -> {
                val (resumo, recomendacao) = atual.dados
                val metricas = resumo.metricas
                val recentes = resumo.casos
                val casoDestaque = casoDestaqueInicio(resumo)
                val inicioOfflineVazio = !conectada && recentes.isEmpty()
                if (!conectada) {
                    CartaoBannerOffline(onAbrirConta = onAbrirConta)
                }
                Text(
                    "${textoMetaSemanal(
                        metricas.sessoesNaSemana,
                        metricas.metaSemanal,
                    )} nesta semana",
                    style = MaterialTheme.typography.titleLarge,
                )
                ResumoSequenciaInicio(
                    sequencia = metricas.sequencia,
                    onAbrirProgresso = onAbrirProgresso,
                )
                if (inicioOfflineVazio) {
                    Card(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                "Pratique offline antes de conectar",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.semantics { heading() },
                            )
                            Text(
                                "Explore 12 casos de referência com dossiê completo ou faça exercícios rápidos de 5 minutos sem precisar conectar ChatGPT ou chave de API.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = onAbrirCasosReferencia,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Explorar 12 casos de referência")
                            }
                            OutlinedButton(
                                onClick = onAbrirExerciciosRapidos,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Fazer exercício de 5 minutos")
                            }
                        }
                    }
                    rotuloEntradaRevisoes(resumo)?.let { rotuloRevisoes ->
                        TextButton(
                            onClick = onAbrirRevisoes,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(rotuloRevisoes)
                        }
                    }
                } else {
                    CartaoTreinoDeHoje(
                        recomendacao,
                        onAbrir = onAbrirTreino,
                        onRapidos = onAbrirExerciciosRapidos,
                    )
                    Button(onClick = onNovoCaso, modifier = Modifier.fillMaxWidth()) {
                        Text("Novo caso")
                    }
                    rotuloEntradaRevisoes(resumo)?.let { rotuloRevisoes ->
                        TextButton(
                            onClick = onAbrirRevisoes,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(rotuloRevisoes)
                        }
                    }
                    Text(
                        "Casos recentes",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() },
                    )
                    if (casoDestaque == null) {
                        Text(
                            "Seus casos gerados aparecerão aqui.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Card(Modifier.fillMaxWidth()) {
                            Column(
                                Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    "${casoDestaque.empresa.nomeFantasia} · ${casoDestaque.empresa.setor}",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { onAbrirCaso(casoDestaque) }) {
                                        Text("Abrir caso")
                                    }
                                    OutlinedButton(onClick = { onConversar(casoDestaque) }) {
                                        Text("Conversar")
                                    }
                                }
                            }
                        }
                        recentes
                            .filter { it.id != casoDestaque.id }
                            .forEach { caso ->
                                TextButton(onClick = { onAbrirCaso(caso) }) {
                                    Text("${caso.empresa.nomeFantasia} · ${caso.empresa.setor}")
                                }
                            }
                    }
                    OutlinedButton(
                        onClick = onAbrirCasosReferencia,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Casos de referência")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ResumoSequenciaInicio(
    sequencia: ResumoSequencia,
    onAbrirProgresso: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val cores = LocalCoresContraprova.current
    val textoDias = textoDiasSeguidos(sequencia.diasConsecutivos)
    val textoProtecao =
        when {
            sequencia.protecaoUsadaNaSemana -> "Proteção usada"
            sequencia.protecaoPendenteHoje -> "Proteção pendente"
            else -> "Proteção disponível"
        }
    val descricaoCompleta =
        when {
            sequencia.protecaoUsadaNaSemana ->
                "Sequência atual: $textoDias. Proteção semanal usada nesta semana."
            sequencia.protecaoPendenteHoje ->
                "Sequência atual: $textoDias. Pratique hoje para ativar a proteção semanal."
            else ->
                "Sequência atual: $textoDias. Proteção semanal disponível."
        }
    val destaqueAviso = sequencia.protecaoUsadaNaSemana || sequencia.protecaoPendenteHoje
    val fundoProtecao = if (destaqueAviso) cores.warningContainer else cores.successContainer
    val bordaProtecao = if (destaqueAviso) cores.warning.copy(alpha = 0.6f) else cores.success.copy(alpha = 0.4f)
    val corTextoProtecao = if (destaqueAviso) cores.onWarningContainer else cores.onSuccessContainer

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(Raios.sm))
                .clickable(
                    role = Role.Button,
                    onClickLabel = "Abrir progresso",
                    onClick = onAbrirProgresso,
                ).padding(vertical = 4.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = descricaoCompleta
                },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(Raios.sm))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = IconesContraprova.Chama,
                    contentDescription = null,
                    tint =
                        if (sequencia.diasConsecutivos > 0) {
                            cores.success
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = textoDias,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Row(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(Raios.sm))
                        .background(fundoProtecao)
                        .border(BorderStroke(1.dp, bordaProtecao), RoundedCornerShape(Raios.sm))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = IconesContraprova.Escudo,
                    contentDescription = null,
                    tint = corTextoProtecao,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = textoProtecao,
                    style = MaterialTheme.typography.labelMedium,
                    color = corTextoProtecao,
                )
            }
        }
        Icon(
            imageVector = IconesContraprova.SetaDireita,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}
