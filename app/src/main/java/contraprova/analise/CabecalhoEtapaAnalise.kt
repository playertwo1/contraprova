package contraprova.analise

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.progressSemantics
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import contraprova.ui.BotaoIcone
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.TopoTela

/** Metadados visuais e de acessibilidade para cada etapa do fluxo de análise. */
data class MetadadosEtapaAnalise(
    val rotulo: String,
    val progresso: Float,
    val porcentagem: Int,
    val permiteDossie: Boolean,
) {
    val descricaoProgresso: String get() = "Progresso da análise: $porcentagem por cento"
}

/** Mapeia as 5 etapas contínuas da análise (1/5 a 5/5). */
fun metadadosEtapaAnalise(etapa: Etapa): MetadadosEtapaAnalise =
    when (etapa) {
        Etapa.INVESTIGACAO -> MetadadosEtapaAnalise("1/5 · Investigar", 0.2f, 20, permiteDossie = true)
        Etapa.HIPOTESES -> MetadadosEtapaAnalise("2/5 · Hipóteses", 0.4f, 40, permiteDossie = true)
        Etapa.DECISAO -> MetadadosEtapaAnalise("3/5 · Decidir", 0.6f, 60, permiteDossie = true)
        Etapa.CONTRAPROVA -> MetadadosEtapaAnalise("4/5 · Contraprova", 0.8f, 80, permiteDossie = true)
        Etapa.RESULTADO, Etapa.CONCLUIDA -> MetadadosEtapaAnalise("5/5 · Resultado", 1f, 100, permiteDossie = false)
    }

/** Título curto da etapa no cabeçalho. */
fun tituloEtapaAnalise(etapa: Etapa): String =
    when (etapa) {
        Etapa.INVESTIGACAO -> "Investigar"
        Etapa.HIPOTESES -> "Hipóteses e contradições"
        Etapa.DECISAO -> "Decisão"
        Etapa.CONTRAPROVA -> "Contraprova"
        Etapa.RESULTADO, Etapa.CONCLUIDA -> "Resultado da análise"
    }

internal fun indiceEtapaAnalise(etapa: Etapa): Int =
    when (etapa) {
        Etapa.INVESTIGACAO -> 1
        Etapa.HIPOTESES -> 2
        Etapa.DECISAO -> 3
        Etapa.CONTRAPROVA -> 4
        Etapa.RESULTADO, Etapa.CONCLUIDA -> 5
    }

/** Prioridade do botão Voltar nas telas de análise: fechar folha, cancelar IA ou navegar. */
enum class AcaoVoltarAnalise {
    FECHAR_FOLHA,
    CANCELAR_IA,
    ETAPA_HIPOTESES,
    ETAPA_INVESTIGACAO,
    IR_DOSSIE,
    IR_INICIO,
}

/** Resolve o comportamento unificado de voltar para todas as etapas do fluxo de análise. */
fun resolverVoltarAnalise(
    etapa: Etapa,
    folhaAberta: Boolean,
    iaAtiva: Boolean,
): AcaoVoltarAnalise =
    when {
        folhaAberta -> AcaoVoltarAnalise.FECHAR_FOLHA
        iaAtiva -> AcaoVoltarAnalise.CANCELAR_IA
        else -> {
            when (etapa) {
                Etapa.DECISAO -> AcaoVoltarAnalise.ETAPA_HIPOTESES
                Etapa.HIPOTESES -> AcaoVoltarAnalise.ETAPA_INVESTIGACAO
                Etapa.INVESTIGACAO -> AcaoVoltarAnalise.IR_DOSSIE
                Etapa.CONTRAPROVA -> AcaoVoltarAnalise.IR_INICIO
                Etapa.RESULTADO, Etapa.CONCLUIDA -> AcaoVoltarAnalise.IR_DOSSIE
            }
        }
    }

/** Cabeçalho compartilhado e fixo no topo para as 5 etapas da análise, com régua de 5 segmentos e acesso ao dossiê. */
@Composable
fun CabecalhoEtapaAnalise(
    etapa: Etapa,
    onVoltar: () -> Unit,
    modifier: Modifier = Modifier,
    subtitulo: String? = null,
    subtituloErro: Boolean = false,
    onAbrirDossie: (() -> Unit)? = null,
    rotuloVoltar: String? = null,
    nomeCaso: String? = null,
    corFundo: Color = LocalTintas.current.papel,
) {
    val meta = metadadosEtapaAnalise(etapa)
    val tintas = LocalTintas.current
    val etapaAtual = indiceEtapaAnalise(etapa)
    val tituloVisivel = if (rotuloVoltar != null && nomeCaso != null) nomeCaso else tituloEtapaAnalise(etapa)
    val subtituloVisivel =
        when {
            subtitulo != null && (subtitulo != "Salvo" || subtituloErro || nomeCaso == null) ->
                if (nomeCaso != null) "$nomeCaso · $subtitulo" else subtitulo
            nomeCaso != null && rotuloVoltar != null -> tituloEtapaAnalise(etapa)
            else -> nomeCaso
        }
    val descricaoEstado = subtitulo?.takeIf { it.isNotBlank() }

    Column(
        modifier
            .fillMaxWidth()
            .background(corFundo)
            .semantics {
                if (descricaoEstado != null) stateDescription = descricaoEstado
            },
    ) {
        TopoTela(
            titulo = tituloVisivel,
            onVoltar = onVoltar,
            subtitulo = subtituloVisivel,
            descricaoVoltar = rotuloVoltar?.removePrefix("← ")?.trim()?.ifBlank { "Voltar" } ?: "Voltar",
            acoes = {
                if (meta.permiteDossie && onAbrirDossie != null) {
                    BotaoIcone(IconesContraprova.Documento, "Abrir dossiê", onAbrirDossie)
                }
            },
        )
        ReguaEtapasAnalise(
            etapaAtual = etapaAtual,
            progresso = meta.progresso,
            descricaoProgresso = meta.descricaoProgresso,
        )
    }
}

@Composable
internal fun ReguaEtapasAnalise(
    etapaAtual: Int,
    progresso: Float,
    descricaoProgresso: String,
    modifier: Modifier = Modifier,
) {
    val tintas = LocalTintas.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = MARGEM_TELA, end = MARGEM_TELA, bottom = 14.dp)
            .semantics { contentDescription = descricaoProgresso }
            .progressSemantics(progresso),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        for (indice in 1..5) {
            val corSegmento =
                when {
                    indice > etapaAtual -> tintas.fio
                    indice == 4 -> tintas.vermelho
                    else -> tintas.azul
                }
            Box(Modifier.weight(1f).height(7.dp).background(corSegmento))
        }
    }
}
