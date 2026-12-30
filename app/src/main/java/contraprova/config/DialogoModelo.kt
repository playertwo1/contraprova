package contraprova.config

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.dados.ConfigApp
import contraprova.dados.ESFORCOS_PADRAO
import contraprova.dados.EsforcoRaciocinio
import contraprova.dados.PROVEDORES_PADRAO
import contraprova.dados.TipoProvedorIa
import contraprova.dados.esforcosDisponiveis
import contraprova.dados.modelosSugeridos
import contraprova.ia.Papel
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoTexto
import contraprova.ui.Escala
import contraprova.ui.Espacamento
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.Fileira
import contraprova.ui.Fio
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.PainelErroLocal
import contraprova.ui.Pilula

private const val OUTRO = "__outro__"

internal fun tituloPapelModelo(papel: Papel): String =
    when (papel) {
        Papel.GERADOR -> "Quem inventa os casos"
        Papel.PERSONA -> "Quem faz o cliente"
        Papel.CONTRAPROVA -> "Quem contesta"
        Papel.AVALIADOR -> "Quem dá a nota"
    }

internal fun descricaoPapelModelo(papel: Papel): String =
    when (papel) {
        Papel.GERADOR -> "Escreve a empresa e os números"
        Papel.PERSONA -> "Fala com você e guarda segredos"
        Papel.CONTRAPROVA -> "Defende o lado oposto"
        Papel.AVALIADOR -> "Precisa citar suas frases"
    }

@Composable
internal fun ConteudoModelosPorPapel(
    estadoConfig: EstadoTela<ConfigApp>,
    openAiConectada: Boolean,
    geminiConectada: Boolean,
    abrirConta: () -> Unit,
    aoRecarregar: () -> Unit,
    aoAplicarProvedor: (TipoProvedorIa) -> Unit,
    aoEditarPapel: (Papel) -> Unit,
) {
    val tintas = LocalTintas.current
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = "Use o modelo mais forte no cliente e na contraprova. São os dois que mais mudam o treino.",
            color = tintas.tinta,
            style = Escala.corpo,
            modifier = Modifier.padding(start = MARGEM_TELA, end = MARGEM_TELA, bottom = 16.dp),
        )
        when (estadoConfig) {
            EstadoTela.Carregando -> {
                EstadoCarregamento(
                    mensagem = "Carregando configurações…",
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            is EstadoTela.Erro -> {
                PainelErroLocal(
                    titulo = estadoConfig.titulo,
                    mensagem = "Não foi possível carregar as configurações.",
                    onTentarDeNovo = aoRecarregar,
                    modifier = Modifier.padding(horizontal = MARGEM_TELA),
                )
            }

            is EstadoTela.Sucesso -> {
                val c = estadoConfig.dados
                val statusOpenAi = if (openAiConectada) "conectada" else "desconectada"
                val statusGemini = if (geminiConectada) "conectada" else "desconectada"

                Papel.entries.forEach { papel ->
                    val provedor = c.provedores[papel] ?: PROVEDORES_PADRAO.getValue(papel)
                    val modelo = c.modelos[papel].orEmpty()
                    val esforco = c.esforcos[papel] ?: ESFORCOS_PADRAO.getValue(papel)
                    val provedorConectado =
                        when (provedor) {
                            TipoProvedorIa.OPENAI -> openAiConectada
                            TipoProvedorIa.GEMINI -> geminiConectada
                        }
                    Fio()
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button, onClick = { aoEditarPapel(papel) })
                                .padding(horizontal = MARGEM_TELA, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = tituloPapelModelo(papel),
                            style = Escala.titulo3,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = descricaoPapelModelo(papel),
                            color = tintas.tinta2,
                            style = Escala.apoio,
                        )
                        Spacer(Modifier.height(6.dp))
                        Fileira {
                            Pilula(
                                texto = provedor.rotulo,
                                onClick = { aoEditarPapel(papel) },
                                altura = 44.dp,
                            )
                            if (modelo.isNotBlank()) {
                                Pilula(
                                    texto = modelo,
                                    onClick = { aoEditarPapel(papel) },
                                    altura = 44.dp,
                                )
                            }
                            Pilula(
                                texto = "Esforço ${esforco.rotulo.lowercase()}",
                                onClick = { aoEditarPapel(papel) },
                                altura = 44.dp,
                            )
                        }
                        if (!provedorConectado) {
                            Text(
                                text = "Sem credencial conectada",
                                style = Escala.apoio,
                                color = tintas.tinta,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
                Fio()
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "OpenAI: $statusOpenAi · Google AI Studio: $statusGemini",
                        color = tintas.tinta2,
                        style = Escala.apoio,
                    )
                    Fileira {
                        BotaoContorno(onClick = { aoAplicarProvedor(TipoProvedorIa.OPENAI) }) {
                            Text("Usar OpenAI em todos")
                        }
                        BotaoContorno(onClick = { aoAplicarProvedor(TipoProvedorIa.GEMINI) }) {
                            Text("Usar Google AI Studio em todos")
                        }
                    }
                    BotaoTexto(onClick = abrirConta) {
                        Text("Gerenciar chaves em Conta")
                    }
                }
            }
        }
    }
}

@Composable
internal fun DialogoModelo(
    papel: Papel,
    provedorAtual: TipoProvedorIa,
    modeloAtual: String,
    esforcoAtual: EsforcoRaciocinio,
    onConfirmar: (TipoProvedorIa, String, EsforcoRaciocinio) -> Unit,
    onCancelar: () -> Unit,
) {
    val eSugerido = modeloAtual in modelosSugeridos(provedorAtual)
    var provedor by rememberSaveable(papel) { mutableStateOf(provedorAtual) }
    var selecao by rememberSaveable(papel) { mutableStateOf(if (eSugerido) modeloAtual else OUTRO) }
    var outroId by rememberSaveable(papel) { mutableStateOf(if (eSugerido) "" else modeloAtual) }
    var esforco by rememberSaveable(papel) {
        mutableStateOf(
            if (esforcoAtual in esforcosDisponiveis(provedorAtual)) esforcoAtual else EsforcoRaciocinio.ALTO,
        )
    }
    val valorFinal = if (selecao == OUTRO) outroId.trim() else selecao

    fun trocarProvedor(novo: TipoProvedorIa) {
        if (novo == provedor) return
        provedor = novo
        val sugeridos = modelosSugeridos(novo)
        if (selecao != OUTRO && selecao !in sugeridos) selecao = sugeridos.first()
        if (esforco !in esforcosDisponiveis(novo)) esforco = EsforcoRaciocinio.ALTO
    }

    DialogoComAcoesTexto(
        titulo = tituloPapelModelo(papel),
        confirmar = "Salvar",
        onConfirmar = { onConfirmar(provedor, valorFinal, esforco) },
        onDispensar = onCancelar,
        podeConfirmar = valorFinal.isNotBlank(),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            GrupoRadioModelo("Provedor", TipoProvedorIa.entries, provedor, { it.rotulo }, ::trocarProvedor)
            Spacer(Modifier.height(12.dp))
            GrupoRadioModelo("Modelo", modelosSugeridos(provedor) + OUTRO, selecao, { if (it == OUTRO) "Outro ID" else it }, { selecao = it })
            if (selecao == OUTRO) {
                OutlinedTextField(
                    value = outroId,
                    onValueChange = { outroId = it },
                    singleLine = true,
                    label = { Text("ID do modelo") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(12.dp))
            GrupoRadioModelo("Esforço de raciocínio", esforcosDisponiveis(provedor), esforco, { it.rotulo }, { esforco = it })
        }
    }
}

@Composable
private fun <T> GrupoRadioModelo(
    titulo: String,
    opcoes: List<T>,
    selecao: T,
    rotulo: (T) -> String,
    aoSelecionar: (T) -> Unit,
) {
    Text(titulo, style = MaterialTheme.typography.titleSmall)
    Column(Modifier.selectableGroup()) {
        opcoes.forEach { opcao ->
            OpcaoRadioDialogo(rotulo(opcao), opcao == selecao, { aoSelecionar(opcao) })
        }
    }
}

@Composable
internal fun OpcaoRadioDialogo(
    texto: String,
    selecionada: Boolean,
    onSelecionar: () -> Unit,
    enabled: Boolean = true,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .selectable(
                selected = selecionada,
                enabled = enabled,
                onClick = onSelecionar,
                role = Role.RadioButton,
            ).padding(vertical = Espacamento.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selecionada, enabled = enabled, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(texto)
    }
}

@Composable
internal fun DialogoComAcoesTexto(
    titulo: String,
    confirmar: String,
    onConfirmar: () -> Unit,
    onDispensar: () -> Unit,
    dispensar: String = "Cancelar",
    podeConfirmar: Boolean = true,
    ocupado: Boolean = false,
    corpo: @Composable () -> Unit,
) {
    val tintas = LocalTintas.current
    AlertDialog(
        onDismissRequest = { if (!ocupado) onDispensar() },
        containerColor = tintas.papel,
        titleContentColor = tintas.tinta,
        textContentColor = tintas.tinta,
        title = { Text(titulo) },
        text = corpo,
        confirmButton = { BotaoTexto(onConfirmar, enabled = podeConfirmar && !ocupado) { Text(confirmar) } },
        dismissButton = { BotaoTexto(onDispensar, enabled = !ocupado) { Text(dispensar) } },
    )
}
