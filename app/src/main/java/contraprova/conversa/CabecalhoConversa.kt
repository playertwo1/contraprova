package contraprova.conversa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import contraprova.dados.formatarVelocidadeLeitura
import contraprova.ui.BotaoIcone
import contraprova.ui.Escala
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalTintas
import contraprova.ui.TopoTela

@Composable
internal fun CabecalhoConversa(
    sessao: SessaoConversa,
    limiteFalas: Int,
    voz: ControleVoz,
    mostrarDica: Boolean,
    mostrarMaosLivres: Boolean,
    onVoltar: () -> Unit,
    onAbrirDica: () -> Unit,
    onAbrirContexto: () -> Unit,
) {
    val falas = falasDoGerente(sessao)
    var menuAberto by remember { mutableStateOf(false) }

    TopoTela(
        titulo = sessao.persona?.nome ?: "Cliente",
        subtitulo = "${formatarHumor(sessao.humor)}, $falas de ${sessao.limiteDeFalas(limiteFalas)} falas",
        onVoltar = onVoltar,
    ) {
        if (mostrarDica && sessao.treinadorLigado) {
            BotaoIcone(IconesContraprova.Dica, "Dica", onAbrirDica)
        }
        when {
            mostrarMaosLivres ->
                BotaoIcone(
                    IconesContraprova.AltoFalante,
                    "Modo mãos livres",
                    voz::alternarMaosLivres,
                    Modifier.semantics {
                        role = Role.Switch
                        stateDescription = if (voz.maosLivres) "Ativada" else "Desativada"
                    },
                )
            voz.leituraDisponivel ->
                BotaoIcone(
                    IconesContraprova.AltoFalante,
                    "Leitura automática",
                    voz::alternarLeituraAutomatica,
                    Modifier.semantics {
                        role = Role.Switch
                        stateDescription = if (voz.leituraAutomatica) "Ativada" else "Desativada"
                    },
                )
        }
        Box {
            BotaoIcone(IconesContraprova.MaisOpcoes, "Mais opções", onClick = { menuAberto = true })
            DropdownMenu(
                expanded = menuAberto,
                onDismissRequest = { menuAberto = false },
                containerColor = LocalTintas.current.papel,
            ) {
                DropdownMenuItem(
                    text = { Text("Contexto", style = Escala.corpo) },
                    leadingIcon = { Icon(IconesContraprova.Documento, null) },
                    onClick = {
                        menuAberto = false
                        onAbrirContexto()
                    },
                )
                if (voz.leituraDisponivel) {
                    DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Leitura automática", Modifier.weight(1f).padding(end = 12.dp), style = Escala.corpo)
                                Switch(checked = voz.leituraAutomatica, onCheckedChange = null)
                            }
                        },
                        modifier =
                            Modifier.semantics(mergeDescendants = true) {
                                role = Role.Switch
                                stateDescription = if (voz.leituraAutomatica) "Ativada" else "Desativada"
                            },
                        onClick = { voz.alternarLeituraAutomatica() },
                    )
                    DropdownMenuItem(
                        text = { Text("Velocidade: ${formatarVelocidadeLeitura(voz.velocidade)}", style = Escala.corpo) },
                        modifier =
                            Modifier.semantics {
                                contentDescription = "Velocidade de leitura ${formatarVelocidadeLeitura(voz.velocidade)}"
                            },
                        onClick = { voz.alternarVelocidade() },
                    )
                }
            }
        }
    }
}
