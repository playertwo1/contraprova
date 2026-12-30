package contraprova

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.analise.Etapa
import contraprova.analise.SessaoAnalise
import contraprova.caso.CapaCaso
import contraprova.caso.Caso
import contraprova.conversa.SessaoConversa
import contraprova.progresso.*
import contraprova.treino.RecomendacaoDia
import contraprova.treino.calcularPerfil
import contraprova.treino.recomendarOuPadrao
import contraprova.ui.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

internal fun casoDestaqueInicio(resumo: ResumoInicio): Caso? = resumo.casoDoDia ?: resumo.casos.firstOrNull()

internal fun rotuloEntradaRevisoes(resumo: ResumoInicio): String? =
    when {
        resumo.revisoesPendentes > 0 -> "Revisões pendentes (${resumo.revisoesPendentes})"
        resumo.revisoesProximas > 0 -> "Revisões · ${resumo.revisoesProximas} próximas"
        resumo.revisoesSuspensas > 0 -> "Revisões · ${resumo.revisoesSuspensas} suspensas"
        else -> null
    }

internal sealed interface SessaoParada {
    val caso: Caso
    val etapa: String
    val atualizadaEm: Long

    data class Analise(
        override val caso: Caso,
        val sessao: SessaoAnalise,
    ) : SessaoParada {
        override val atualizadaEm get() = sessao.atualizadaEm
        override val etapa get() =
            when (sessao.etapa) {
                Etapa.INVESTIGACAO -> "Investigar o dossiê"
                Etapa.HIPOTESES -> "Revisar as hipóteses"
                Etapa.DECISAO -> "Falta decidir"
                Etapa.CONTRAPROVA -> "Responder à contraprova"
                Etapa.RESULTADO -> "Ver a devolutiva"
                Etapa.CONCLUIDA -> "Análise concluída"
            }
    }

    data class Conversa(
        override val caso: Caso,
        val sessao: SessaoConversa,
    ) : SessaoParada {
        override val atualizadaEm get() = sessao.atualizadaEm
        override val etapa get() =
            when {
                sessao.persona == null -> "Preparar o cliente"
                sessao.encerramento != null -> "Ver a devolutiva"
                else -> "Continuar a conversa"
            }
    }
}

internal fun escolherSessaoParada(resumo: ResumoInicio): SessaoParada? {
    val casos = resumo.casos.associateBy(Caso::id)
    val analises =
        resumo.sessoes
            .asSequence()
            .filter { it.etapa != Etapa.CONCLUIDA }
            .mapNotNull { sessao -> casos[sessao.casoId]?.let { SessaoParada.Analise(it, sessao) } }
    val conversas =
        resumo.conversas
            .asSequence()
            .filter { it.avaliacao == null }
            .mapNotNull { sessao -> casos[sessao.casoId]?.let { SessaoParada.Conversa(it, sessao) } }
    return (analises + conversas).maxByOrNull { it.atualizadaEm }
}

/** "hoje", "ontem", "há 3 dias" ou a data, para dizer quando a sessão ficou parada. */
internal fun quandoParou(
    ms: Long,
    agora: Long = System.currentTimeMillis(),
    zona: ZoneId = ZoneId.systemDefault(),
): String {
    fun dia(instante: Long) = Instant.ofEpochMilli(instante).atZone(zona).toLocalDate()
    val dias = ChronoUnit.DAYS.between(dia(ms), dia(agora))
    return when {
        dias <= 0 -> "hoje"
        dias == 1L -> "ontem"
        dias < 7 -> "há $dias dias"
        else -> "em ${dataCurta(ms, zona)}"
    }
}

@Composable
internal fun TelaInicio(
    progresso: ServicoProgresso,
    avisoRestauracao: String? = null,
    onDispensarAvisoRestauracao: () -> Unit = {},
    erroAcao: String? = null,
    onDispensarErroAcao: () -> Unit = {},
    onResumoCarregado: (RecomendacaoDia) -> Unit = {},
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
    onAbrirAjustes: () -> Unit = {},
    onRetomar: (SessaoParada) -> Unit = {},
    carregarCapasProntas: suspend () -> List<Caso> = { emptyList() },
) {
    var estadoTela by remember { mutableStateOf<EstadoTela<Pair<ResumoInicio, RecomendacaoDia>>>(EstadoTela.Carregando) }
    var tentativa by remember { mutableStateOf(0) }
    var capas by remember { mutableStateOf(emptyList<Caso>()) }
    LaunchedEffect(tentativa) {
        estadoTela = EstadoTela.Carregando
        estadoTela =
            executarEstadoTela("Não foi possível carregar o resumo inicial.") {
                val resumo = progresso.resumoInicio()
                val recomendacao = recomendarOuPadrao { calcularPerfil(resumo.sessoes, resumo.conversas, resumo.mapas, resumo.revisoes) }
                onResumoCarregado(recomendacao)
                resumo to recomendacao
            }
        if ((estadoTela as? EstadoTela.Sucesso)
                ?.dados
                ?.first
                ?.casos
                ?.isEmpty() == true
        ) {
            val biblioteca = executarEstadoTela("Não foi possível carregar as capas.") { carregarCapasProntas() }
            capas = (biblioteca as? EstadoTela.Sucesso)?.dados.orEmpty()
        }
    }

    val tintas = LocalTintas.current
    val temHistorico =
        (estadoTela as? EstadoTela.Sucesso)
            ?.dados
            ?.first
            ?.casos
            ?.isNotEmpty() == true
    val hoje =
        remember {
            LocalDate
                .now()
                .format(DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", Locale.forLanguageTag("pt-BR")))
                .replaceFirstChar { it.titlecase() }
        }
    Tela(
        cor = tintas.bandeja,
        topo = {
            Row(
                Modifier.fillMaxWidth().padding(start = MARGEM_TELA, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (temHistorico) hoje else "", Modifier.weight(1f))
                BotaoIcone(IconesContraprova.Ajustes, "Ajustes", onAbrirAjustes)
            }
        },
    ) {
        avisoRestauracao?.let { PainelErroLocal(it, Modifier.padding(horizontal = MARGEM_TELA, vertical = 8.dp), titulo = "Não foi possível restaurar a sessão", onDispensar = onDispensarAvisoRestauracao) }
        erroAcao?.let { PainelErroLocal(it, Modifier.padding(horizontal = MARGEM_TELA, vertical = 8.dp), titulo = "Não foi possível abrir a sessão", onDispensar = onDispensarErroAcao) }
        when (val atual = estadoTela) {
            EstadoTela.Carregando -> EstadoCarregamento("Carregando seu resumo…", Modifier.fillMaxWidth().padding(vertical = 32.dp))
            is EstadoTela.Erro -> PainelErroLocal(atual.mensagem, Modifier.padding(horizontal = MARGEM_TELA, vertical = 8.dp), titulo = atual.titulo, onTentarDeNovo = { tentativa++ })
            is EstadoTela.Sucesso -> {
                val (resumo, recomendacao) = atual.dados
                val parada = escolherSessaoParada(resumo)
                val destaque = parada?.caso ?: casoDestaqueInicio(resumo)
                if (destaque == null) {
                    TituloGrande("Escolha um caso e decida.", Modifier.padding(horizontal = MARGEM_TELA))
                    Column(
                        Modifier
                            .padding(horizontal = MARGEM_TELA, vertical = 24.dp)
                            .fillMaxWidth()
                            .background(tintas.papel)
                            .clickable(role = Role.Button, onClick = onAbrirCasosReferencia)
                            .padding(18.dp),
                    ) {
                        if (capas.isNotEmpty()) {
                            BoxWithConstraints(Modifier.fillMaxWidth()) {
                                val lado = minOf(maxWidth / 3, 118.dp)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    listOf(0, 5, 10).mapNotNull { capas.getOrNull(it) }.forEach { CapaCaso(it, lado, decorativa = true) }
                                }
                            }
                        }
                        Text(if (capas.isEmpty()) "Casos prontos" else "${capas.size} casos prontos", style = Escala.titulo2)
                        Text("Dossiê completo, funcionam sem internet.", style = Escala.apoio)
                    }
                } else {
                    Column(
                        Modifier
                            .padding(horizontal = MARGEM_TELA)
                            .fillMaxWidth()
                            .background(tintas.papel)
                            .padding(18.dp),
                        Arrangement.spacedBy(12.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            CapaCaso(destaque, 136.dp, decorativa = true)
                            Text(destaque.empresa.nomeFantasia, Modifier.weight(1f).semantics { heading() }, style = Escala.titulo2)
                        }
                        if (parada != null) {
                            Text("${parada.etapa}. Você parou ${quandoParou(parada.atualizadaEm)}.")
                            Botao({ onRetomar(parada) }, Modifier.fillMaxWidth()) { Text("Continuar") }
                        } else {
                            ParDeBotoes {
                                Botao({ onAbrirCaso(destaque) }, Modifier.weight(1f)) { Text("Abrir caso") }
                                BotaoContorno({ onConversar(destaque) }, Modifier.weight(1f)) { Text("Conversar") }
                            }
                        }
                    }
                }
                val metricas = resumo.metricas
                if (destaque != null || metricas.sessoesNaSemana > 0 || metricas.sequencia.diasConsecutivos > 0) {
                    SemanaInicio(metricas, onAbrirProgresso)
                }
                Column(Modifier.fillMaxWidth().background(if (destaque == null) tintas.bandeja else tintas.papel)) {
                    val revisoes = rotuloEntradaRevisoes(resumo)
                    revisoes?.let { LinhaIr(it, onAbrirRevisoes, fio = false) }
                    if (destaque != null || conectada) {
                        LinhaIr("Treinar ${recomendacao.competencia.rotulo.lowercase()}", onAbrirTreino, apoio = recomendacao.justificativa, fio = revisoes != null)
                        LinhaIr("Novo caso", onNovoCaso, apoio = "A IA inventa a empresa e os números")
                    }
                    if (destaque != null) LinhaIr("Casos prontos", onAbrirCasosReferencia)
                    LinhaIr("Exercício de 5 minutos", onAbrirExerciciosRapidos, apoio = "Uma pergunta sobre um caso da biblioteca")
                    if (!conectada) LinhaIr("Conectar conta de IA", onAbrirConta, apoio = "Para gerar casos e conversar com clientes")
                }
            }
        }
    }
}

@Composable
private fun SemanaInicio(
    metricas: MetricasD9,
    abrirProgresso: () -> Unit,
) {
    val sequencia = metricas.sequencia
    val dias = textoDiasSeguidos(sequencia.diasConsecutivos)
    val protecao =
        when {
            sequencia.protecaoUsadaNaSemana -> "Proteção usada"
            sequencia.protecaoPendenteHoje -> "Proteção pendente"
            else -> "Proteção disponível"
        }
    val descricao =
        when {
            sequencia.protecaoUsadaNaSemana -> "Proteção semanal usada nesta semana."
            sequencia.protecaoPendenteHoje -> "Pratique hoje para ativar a proteção semanal."
            else -> "Proteção semanal disponível."
        }
    Column(Modifier.padding(MARGEM_TELA)) {
        DiasDaSemana(sequencia)
        Text("${textoMetaSemanal(metricas.sessoesNaSemana, metricas.metaSemanal)} nesta semana", style = Escala.apoio)
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = abrirProgresso)
                .semantics { contentDescription = "Sequência atual: $dias. $descricao" },
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically,
        ) {
            Text(dias, style = Escala.apoio)
            Text(protecao, style = Escala.apoio)
        }
    }
}
