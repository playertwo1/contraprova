package contraprova.conversa

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import contraprova.dados.VELOCIDADE_LEITURA_PADRAO
import contraprova.dados.formatarVelocidadeLeitura
import contraprova.dados.normalizarVelocidadeLeitura
import contraprova.ui.Espacamento
import contraprova.ui.Etiqueta
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalTintas
import contraprova.ui.Pilula

@Composable
internal fun CabecalhoConversa(
    sessao: SessaoConversa,
    nomeEmpresa: String,
    limiteFalas: Int,
    voz: ControleVoz,
    emLinhaUnica: Boolean,
    mostrarDica: Boolean,
    mostrarMaosLivres: Boolean,
    onVoltar: () -> Unit,
    onAbrirDica: () -> Unit,
    onAbrirContexto: () -> Unit,
) {
    val tintas = LocalTintas.current
    // Os mesmos elementos aparecem em uma linha (celular deitado) ou em duas (em pé); só o contêiner muda.
    val identidade: @Composable RowScope.() -> Unit = {
        IconButton(onVoltar) { Icon(IconesContraprova.Voltar, "Voltar", tint = tintas.tinta) }
        Column(Modifier.weight(1f)) {
            Text(
                sessao.persona?.nome ?: "Cliente",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                "$nomeEmpresa · ${formatarHumor(sessao.humor)}",
                color = tintas.tinta2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        val falas = falasDoGerente(sessao)
        Etiqueta("$falas/$limiteFalas", Modifier.semantics { contentDescription = "$falas de $limiteFalas falas" })
    }
    val acoes: @Composable () -> Unit = {
        if (mostrarDica) Pilula("Dica", onAbrirDica, icone = IconesContraprova.Dica)
        Pilula("Contexto", onAbrirContexto, icone = IconesContraprova.Documento)
        if (voz.leituraDisponivel) {
            PilulaAlternar("Leitura automática", IconesContraprova.AltoFalante, voz.leituraAutomatica, voz::alternarLeituraAutomatica)
        }
        if (mostrarMaosLivres) PilulaAlternar("Modo mãos livres", IconesContraprova.Microfone, voz.maosLivres, voz::alternarMaosLivres)
        if (voz.leituraDisponivel) PilulaVelocidade(voz)
    }
    Column(Modifier.fillMaxWidth().background(tintas.papel)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = Espacamento.lg, top = 6.dp, bottom = 6.dp),
            Arrangement.spacedBy(Espacamento.sm),
            Alignment.CenterVertically,
        ) {
            identidade()
            if (emLinhaUnica) {
                Row(
                    Modifier.weight(2f, fill = false).horizontalScroll(rememberScrollState()),
                    Arrangement.spacedBy(Espacamento.sm),
                ) { acoes() }
            }
        }
        if (!emLinhaUnica) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = Espacamento.lg, end = Espacamento.lg, bottom = Espacamento.sm),
                Arrangement.spacedBy(Espacamento.sm),
            ) { acoes() }
        }
    }
}

@Composable
private fun PilulaAlternar(
    texto: String,
    icone: ImageVector,
    ligada: Boolean,
    onClick: () -> Unit,
) = Pilula(
    texto,
    onClick,
    Modifier.semantics {
        role = Role.Switch
        stateDescription = if (ligada) "Ativada" else "Desativada"
    },
    icone,
    ligada,
)

/** Mostra a velocidade de leitura e passa para a próxima ao toque. */
@Composable
internal fun PilulaVelocidade(
    voz: ControleVoz,
    altura: Dp = 48.dp,
) {
    val rotulo = formatarVelocidadeLeitura(voz.velocidade)
    Pilula(
        rotulo,
        voz::alternarVelocidade,
        Modifier.semantics { contentDescription = "Velocidade de leitura $rotulo" },
        marcada = normalizarVelocidadeLeitura(voz.velocidade) != VELOCIDADE_LEITURA_PADRAO,
        altura = altura,
    )
}
