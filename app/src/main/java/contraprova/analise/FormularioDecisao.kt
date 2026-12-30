package contraprova.analise

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import contraprova.caso.CitarNumeros
import contraprova.caso.NumeroDossie
import contraprova.caso.citarNumero
import contraprova.ui.BotaoTexto
import contraprova.ui.Escala
import contraprova.ui.Fileira
import contraprova.ui.Fio
import contraprova.ui.LocalTintas
import contraprova.ui.Raios
import contraprova.ui.Secao
import contraprova.ui.archivo
import contraprova.ui.larguraDaConfianca
import contraprova.ui.pesoDaConfianca
import kotlin.math.roundToInt

private val OPCOES_DECISAO =
    listOf(
        OpcaoDecisao.APROVAR to "Aprovar",
        OpcaoDecisao.APROVAR_COM_CONDICOES to "Aprovar com condições",
        OpcaoDecisao.NEGAR to "Negar",
        OpcaoDecisao.PEDIR_MAIS_INFORMACOES to "Pedir mais informações",
    )

@Composable
fun FormularioDecisao(
    decisao: Decisao,
    onDecisao: (Decisao) -> Unit,
    modifier: Modifier = Modifier,
    chaveRascunho: Any? = null,
    rotuloCondicao: String = "Condição",
    rotuloConfianca: (Int) -> String = { "Sua confiança" },
    descricaoConfianca: (Int) -> String = { "Confiança, $it por cento" },
    avisoConfianca: String? = null,
    condicaoRascunho: String? = null,
    onCondicaoRascunho: ((String) -> Unit)? = null,
    mostrarDecisaoGrande: Boolean = true,
    numerosMarcados: List<NumeroDossie> = emptyList(),
) {
    var condicaoLocal by rememberSaveable(chaveRascunho) { mutableStateOf("") }
    val condicao = condicaoRascunho ?: condicaoLocal
    val definirCondicao: (String) -> Unit = onCondicaoRascunho ?: { condicaoLocal = it }

    val tintas = LocalTintas.current
    val view = LocalView.current
    val confianca = decisao.confianca.coerceIn(0, 100)
    val peso = pesoDaConfianca(confianca)
    val largura = larguraDaConfianca(confianca)
    // A família variável muda só em passos inteiros de confiança, sem animar quadro a quadro.
    val arquivoConfianca = remember(peso, largura) { archivo(peso, largura) }
    val arquivoOpcaoMarcada = remember { archivo(620) }
    val arquivoPorcentagem = remember { archivo(700) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (mostrarDecisaoGrande) {
            val textoDecisao = if (decisao.opcao != null) rotuloDecisao(decisao) else "Escolha uma decisão"
            val corDecisao = if (decisao.opcao != null) tintas.azulTexto else tintas.tinta2
            Text(
                text = textoDecisao,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                color = corDecisao,
                maxLines = 3,
                autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = 50.sp),
                style =
                    Escala.titulo1.copy(
                        fontFamily = arquivoConfianca,
                        fontWeight = FontWeight(peso),
                        fontSize = 50.sp,
                        lineHeight = 48.sp,
                        letterSpacing = (-0.02).em,
                    ),
            )
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(rotuloConfianca(confianca), style = Escala.corpo)
                Text(
                    "$confianca%",
                    style =
                        Escala.numero.copy(
                            fontFamily = arquivoPorcentagem,
                            fontWeight = FontWeight(700),
                            fontSize = 22.sp,
                        ),
                )
            }
            Slider(
                value = confianca.toFloat(),
                onValueChange = { novo ->
                    val inteiro = novo.roundToInt().coerceIn(0, 100)
                    if (inteiro != confianca) {
                        onDecisao(decisao.copy(confianca = inteiro))
                    }
                },
                onValueChangeFinished = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                },
                valueRange = 0f..100f,
                colors =
                    SliderDefaults.colors(
                        thumbColor = tintas.azul,
                        activeTrackColor = tintas.azul,
                        inactiveTrackColor = tintas.fio,
                    ),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .onPreviewKeyEvent { evento ->
                            if (evento.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            val delta =
                                when (evento.key) {
                                    Key.DirectionLeft -> -5
                                    Key.DirectionRight -> 5
                                    else -> 0
                                }
                            if (delta != 0) {
                                val proximo = (confianca + delta).coerceIn(0, 100)
                                onDecisao(decisao.copy(confianca = proximo))
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                true
                            } else {
                                false
                            }
                        }.semantics {
                            contentDescription = descricaoConfianca(confianca)
                        },
            )
        }
        Fileira(Modifier.fillMaxWidth().selectableGroup()) {
            OPCOES_DECISAO.forEach { (op, rotulo) ->
                val selecionada = decisao.opcao == op
                Surface(
                    shape = RoundedCornerShape(Raios.escolha),
                    color = if (selecionada) tintas.fato else tintas.papel,
                    contentColor = if (selecionada) tintas.sobreFato else tintas.tinta,
                    border = if (selecionada) null else BorderStroke(1.5.dp, tintas.fio),
                    modifier =
                        Modifier
                            .heightIn(min = 48.dp)
                            .selectable(
                                selected = selecionada,
                                onClick = { onDecisao(decisao.copy(opcao = op)) },
                                role = Role.RadioButton,
                            ),
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            rotulo,
                            style =
                                if (selecionada) {
                                    Escala.apoio.copy(
                                        fontSize = 15.sp,
                                        fontFamily = arquivoOpcaoMarcada,
                                        fontWeight = FontWeight(620),
                                    )
                                } else {
                                    Escala.apoio.copy(fontSize = 15.sp)
                                },
                        )
                    }
                }
            }
        }
        if (decisao.opcao == OpcaoDecisao.APROVAR_COM_CONDICOES) {
            Secao("Condições")
            decisao.condicoes.forEachIndexed { indice, item ->
                Column(Modifier.fillMaxWidth()) {
                    if (indice > 0) Fio()
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("• $item", modifier = Modifier.weight(1f), style = Escala.corpo)
                        BotaoTexto(
                            onClick = {
                                onDecisao(decisao.copy(condicoes = decisao.condicoes.filterIndexed { i, _ -> i != indice }))
                            },
                            cor = tintas.azulTexto,
                        ) { Text("Remover") }
                    }
                }
            }
            OutlinedTextField(
                value = condicao,
                onValueChange = definirCondicao,
                label = { Text(rotuloCondicao) },
                modifier = Modifier.fillMaxWidth(),
            )
            BotaoTexto(
                enabled = condicao.isNotBlank(),
                onClick = {
                    onDecisao(decisao.copy(condicoes = decisao.condicoes + condicao.trim()))
                    definirCondicao("")
                },
                cor = tintas.azulTexto,
            ) {
                Text("Adicionar condição")
            }
        }
        Secao("Por quê")
        OutlinedTextField(
            value = decisao.justificativa,
            onValueChange = { onDecisao(decisao.copy(justificativa = it)) },
            label = { Text("Justificativa (mínimo 30 caracteres)") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
        )
        CitarNumeros(numerosMarcados) { onDecisao(decisao.copy(justificativa = citarNumero(decisao.justificativa, it))) }
        avisoConfianca?.let { aviso ->
            Text(aviso, color = tintas.tinta, style = Escala.apoio)
        }
        problemasDecisao(decisao).forEach { problema ->
            Text(
                text = problema,
                color = tintas.tinta2,
                style = Escala.apoio,
            )
        }
    }
}
