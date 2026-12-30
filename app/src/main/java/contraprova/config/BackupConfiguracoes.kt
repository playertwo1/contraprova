package contraprova.config

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import contraprova.dados.PlanoImportacao
import contraprova.dados.TAMANHO_MINIMO_SENHA
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.Cartao
import contraprova.ui.Escala
import contraprova.ui.Espacamento
import contraprova.ui.Fio
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.PainelErroLocal
import contraprova.ui.ParDeBotoes
import contraprova.ui.Raios
import contraprova.ui.Registrando
import contraprova.ui.TituloGrande
import contraprova.ui.archivo

internal const val AVISO_BACKUP =
    "O backup leva casos, sessões, anotações, o diário \"levei para o trabalho\" e o histórico dos exercícios rápidos. Sem senha, o arquivo fica legível para quem o abrir. Credenciais da conta não entram no arquivo."

internal class ControleBackupEmAndamento(
    statusInicial: String? = null,
) {
    var statusEmAndamento by mutableStateOf(statusInicial)
        private set

    val ocupado: Boolean
        get() = statusEmAndamento != null

    fun iniciar(mensagem: String): Boolean {
        if (ocupado) return false
        statusEmAndamento = mensagem
        return true
    }

    fun finalizar() {
        statusEmAndamento = null
    }

    suspend inline fun executar(
        mensagem: String,
        bloco: suspend () -> Unit,
    ): Boolean {
        if (!iniciar(mensagem)) return false
        try {
            bloco()
        } finally {
            finalizar()
        }
        return true
    }
}

@Composable
internal fun SecaoBackup(
    controle: ControleBackupEmAndamento,
    feedbackBackup: FeedbackBackup?,
    aoExportar: () -> Unit,
    aoImportar: () -> Unit,
    aoDispensarFeedback: () -> Unit,
) {
    val tintas = LocalTintas.current
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(AVISO_BACKUP, color = tintas.tinta2, style = Escala.corpo)
        ParDeBotoes {
            BotaoContorno(
                enabled = !controle.ocupado,
                onClick = { if (!controle.ocupado) aoImportar() },
                modifier = Modifier.weight(1f),
            ) { Text("Importar backup") }
            Botao(
                enabled = !controle.ocupado,
                onClick = { if (!controle.ocupado) aoExportar() },
                modifier = Modifier.weight(1f),
            ) { Text("Exportar backup") }
        }
        controle.statusEmAndamento?.let { status ->
            IndicadorBackupEmAndamento(status)
        }
        feedbackBackup?.let { feedback ->
            when (feedback) {
                is FeedbackBackup.Erro -> {
                    PainelErroLocal(
                        titulo = feedback.titulo,
                        mensagem = feedback.mensagem,
                        onDispensar = aoDispensarFeedback,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }

                is FeedbackBackup.Sucesso -> {
                    PainelConfirmacaoBackup(
                        titulo = feedback.titulo,
                        mensagem = feedback.mensagem,
                        onDispensar = aoDispensarFeedback,
                    )
                }
            }
        }
    }
}

@Composable
internal fun PainelConfirmacaoBackup(
    titulo: String,
    mensagem: String,
    onDispensar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tintas = LocalTintas.current
    Cartao(
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        cor = tintas.azulClaro,
        recuo = Espacamento.xl,
        espaco = Espacamento.md,
    ) {
        Text(
            text = titulo,
            style = Escala.titulo3,
            color = tintas.azulTexto,
            modifier = Modifier.semantics { heading() },
        )
        Text(mensagem, style = Escala.corpo, color = tintas.azulTexto)
        BotaoContorno(onDispensar, cor = tintas.azulTexto) { Text("Dispensar") }
    }
}

@Composable
internal fun IndicadorBackupEmAndamento(
    mensagem: String,
    modifier: Modifier = Modifier,
) {
    val tintas = LocalTintas.current
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = Espacamento.xs)
                .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
    ) {
        Registrando(Modifier.size(20.dp))
        Text(mensagem, color = tintas.tinta2, style = Escala.apoio)
    }
}

@Composable
internal fun DialogoExportar(
    onConfirmar: (String?) -> Unit,
    onCancelar: () -> Unit,
    ocupado: Boolean = false,
) {
    var comSenha by rememberSaveable { mutableStateOf(false) }
    var senha by rememberSaveable { mutableStateOf("") }
    var confirmacao by rememberSaveable { mutableStateOf("") }
    val senhaCurta = senha.isNotEmpty() && senha.length < TAMANHO_MINIMO_SENHA
    val confirmacaoDivergente = confirmacao.isNotEmpty() && senha != confirmacao
    val senhaValida = senha.length >= TAMANHO_MINIMO_SENHA && senha == confirmacao
    DialogoComAcoesTexto(
        titulo = "Exportar backup",
        confirmar = "Exportar",
        onConfirmar = { onConfirmar(if (comSenha) senha else null) },
        onDispensar = onCancelar,
        ocupado = ocupado,
        podeConfirmar = !comSenha || senhaValida,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(
                "O arquivo inclui o diário e todas as suas anotações. Guarde-o em local seguro.",
            )
            Column(Modifier.selectableGroup()) {
                listOf(
                    false to "Sem senha",
                    true to "Com senha (recomendado)",
                ).forEach { (valor, rotulo) ->
                    OpcaoRadioDialogo(
                        texto = rotulo,
                        selecionada = comSenha == valor,
                        enabled = !ocupado,
                        onSelecionar = { comSenha = valor },
                    )
                }
            }
            if (comSenha) {
                OutlinedTextField(
                    value = senha,
                    onValueChange = { senha = it },
                    enabled = !ocupado,
                    singleLine = true,
                    isError = senhaCurta,
                    label = { Text("Senha (mín. $TAMANHO_MINIMO_SENHA caracteres)") },
                    supportingText = {
                        if (senhaCurta) {
                            Text("Use pelo menos $TAMANHO_MINIMO_SENHA caracteres.")
                        }
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirmacao,
                    onValueChange = { confirmacao = it },
                    enabled = !ocupado,
                    singleLine = true,
                    isError = confirmacaoDivergente,
                    label = { Text("Repita a senha") },
                    supportingText = {
                        if (confirmacaoDivergente) {
                            Text("As senhas não conferem.")
                        }
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Sem a senha não há como recuperar o arquivo.",
                    style = Escala.apoio,
                )
            }
        }
    }
}

@Composable
internal fun DialogoSenhaImportacao(
    erro: String?,
    onConfirmar: (String) -> Unit,
    onCancelar: () -> Unit,
    ocupado: Boolean = false,
    statusOcupado: String? = null,
) {
    val tintas = LocalTintas.current
    var senha by rememberSaveable { mutableStateOf("") }
    DialogoComAcoesTexto(
        titulo = "Backup protegido por senha",
        confirmar = "Abrir",
        onConfirmar = { onConfirmar(senha) },
        onDispensar = onCancelar,
        ocupado = ocupado,
        podeConfirmar = senha.isNotEmpty(),
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Espacamento.sm),
        ) {
            OutlinedTextField(
                value = senha,
                onValueChange = { senha = it },
                enabled = !ocupado,
                singleLine = true,
                label = { Text("Senha") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            if (ocupado) {
                IndicadorBackupEmAndamento(statusOcupado ?: "Abrindo backup…")
            }
            erro?.let { Text(it, color = tintas.tinta, style = Escala.apoio) }
        }
    }
}

@Composable
internal fun DialogoPrevia(
    plano: PlanoImportacao,
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit,
    ocupado: Boolean = false,
) {
    val tintas = LocalTintas.current
    val entram = plano.resumos.sumOf { it.novos }
    val trocam = plano.resumos.sumOf { it.substituidos }
    val resumoPrincipal =
        if (entram == 0 && trocam == 0) {
            "Nenhum registro novo para importar."
        } else {
            val textoEntram = if (entram == 1) "1 registro entra" else "$entram registros entram"
            val textoTrocam = if (trocam == 1) "1 é trocado" else "$trocam são trocados"
            "$textoEntram e $textoTrocam."
        }
    val trocados = plano.conflitos.filter { it.backupSubstitui }
    val mantidos = plano.conflitos.filterNot { it.backupSubstitui }

    Dialog(
        onDismissRequest = { if (!ocupado) onCancelar() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            shape = RoundedCornerShape(Raios.folha),
            color = tintas.papel,
            contentColor = tintas.tinta,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "Prévia da importação",
                    style = Escala.titulo3,
                    color = tintas.tinta2,
                    modifier = Modifier.semantics { heading() },
                )
                Column(
                    modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TituloGrande(resumoPrincipal)
                    if (plano.resumos.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = "entram",
                                color = tintas.tinta2,
                                style = Escala.apoio,
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(64.dp),
                            )
                            Text(
                                text = "trocam",
                                color = tintas.tinta2,
                                style = Escala.apoio,
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(64.dp),
                            )
                        }
                        plano.resumos.forEach { r ->
                            Fio()
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(r.tipo, Modifier.weight(1f), style = Escala.corpo)
                                Text(
                                    text = r.novos.toString(),
                                    style = Escala.numero.copy(fontFamily = archivo(640), fontWeight = FontWeight(640)),
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(64.dp),
                                )
                                Text(
                                    text = r.substituidos.toString(),
                                    style = Escala.numero.copy(fontFamily = archivo(640), fontWeight = FontWeight(640)),
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(64.dp),
                                )
                            }
                        }
                    }
                    if (plano.conflitos.isEmpty()) {
                        Text("Nenhum conflito.", color = tintas.tinta2, style = Escala.corpo)
                    } else {
                        if (trocados.isNotEmpty()) {
                            Text(
                                text = "Trocados pela versão do arquivo",
                                style = Escala.titulo3,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                            trocados.take(LIMITE_CONFLITOS_VISIVEIS).forEach {
                                Text("${it.tipo}: ${it.rotulo}", style = Escala.corpo)
                                Fio()
                            }
                        }
                        if (mantidos.isNotEmpty()) {
                            Text(
                                text = "Mantidos por serem mais recentes",
                                style = Escala.titulo3,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                            mantidos.take(LIMITE_CONFLITOS_VISIVEIS).forEach {
                                Text("${it.tipo}: ${it.rotulo}", style = Escala.corpo)
                                Fio()
                            }
                        }
                        val exibidos = minOf(trocados.size, LIMITE_CONFLITOS_VISIVEIS) + minOf(mantidos.size, LIMITE_CONFLITOS_VISIVEIS)
                        if (plano.conflitos.size > exibidos) {
                            Text(
                                "… e mais ${plano.conflitos.size - exibidos} conflito(s).",
                                color = tintas.tinta2,
                                style = Escala.apoio,
                            )
                        }
                    }
                    Text(
                        "Se algo falhar no meio, nada muda. Modelos e tema do arquivo substituem os atuais.",
                        color = tintas.tinta2,
                        style = Escala.apoio,
                    )
                }
                ParDeBotoes {
                    BotaoContorno(
                        onClick = onCancelar,
                        enabled = !ocupado,
                        modifier = Modifier.weight(0.8f),
                    ) { Text("Cancelar") }
                    Botao(
                        onClick = onConfirmar,
                        enabled = !ocupado,
                        modifier = Modifier.weight(1f),
                    ) { Text("Importar") }
                }
            }
        }
    }
}

private const val LIMITE_CONFLITOS_VISIVEIS = 20
