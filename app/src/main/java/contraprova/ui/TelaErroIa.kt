package contraprova.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa

/** Abre a tela de Conta; o App fornece. Usado pelo painel quando a sessão expira. */
val LocalAbrirConta = staticCompositionLocalOf<(() -> Unit)?> { null }

data class TextoErro(
    val titulo: String,
    val acao: String,
)

fun textoErro(tipo: TipoErroIa): TextoErro =
    when (tipo) {
        TipoErroIa.SEM_INTERNET -> TextoErro("Sem conexão", "Tentar de novo")
        TipoErroIa.COTA -> TextoErro("Sua cota de IA acabou por agora", "Tentar de novo")
        TipoErroIa.AUTENTICACAO -> TextoErro("Entre de novo na sua conta", "Tentar de novo")
        TipoErroIa.AVALIACAO_INVALIDA -> TextoErro("Nenhuma nota desta vez.", "Avaliar de novo")
        TipoErroIa.CASO_INVALIDO -> TextoErro("Os números deste caso não fecharam.", "Gerar outro")
        TipoErroIa.OUTRO -> TextoErro("Não foi possível concluir", "Tentar de novo")
    }

/**
 * Falha de uma ação de IA: o que houve, o que ficou guardado e o que fazer agora. [guardado] diz o que não se perdeu.
 * [compacto] serve para quando a falha divide a tela com uma conversa ou um formulário.
 * [onCasosProntos] é a saída quando a IA não conseguiu gerar um caso coerente.
 */
@Composable
fun PainelErroIa(
    erro: ErroIa,
    onTentarDeNovo: () -> Unit,
    onSecundaria: (() -> Unit)? = null,
    guardado: String? = null,
    compacto: Boolean = false,
    onCasosProntos: (() -> Unit)? = null,
) {
    val tintas = LocalTintas.current
    val texto = textoErro(erro.tipo)
    // Cota leva a Ajustes (trocar modelo); autenticação leva à Conta e a Ajustes. Os outros erros só repetem.
    val semAcesso = erro.tipo == TipoErroIa.AUTENTICACAO
    val abrirConta = LocalAbrirConta.current.takeIf { semAcesso }
    val abrirAjustes = onSecundaria.takeIf { semAcesso || erro.tipo == TipoErroIa.COTA }
    val abrirProntos = onCasosProntos.takeIf { erro.tipo == TipoErroIa.CASO_INVALIDO }
    val descricao = descricaoErro(erro, temCasosProntos = abrirProntos != null)

    if (compacto) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp).anunciaAoAparecer(texto.titulo), Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                SimboloFalha(Modifier.size(48.dp, 36.dp))
                Titulo(texto.titulo, Modifier.weight(1f), Escala.titulo3)
            }
            Text(descricao, style = Escala.corpo)
            Fileira {
                Botao(onTentarDeNovo) { Text(texto.acao) }
                abrirConta?.let { BotaoContorno(it) { Text("Abrir Conta") } }
                abrirAjustes?.let { BotaoContorno(it) { Text("Ajustes") } }
                abrirProntos?.let { BotaoContorno(it) { Text("Escolher um caso pronto") } }
            }
        }
        return
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp).anunciaAoAparecer(texto.titulo), Arrangement.spacedBy(16.dp)) {
        SimboloFalha(Modifier.size(160.dp, 120.dp))
        TituloGrande(texto.titulo)
        Text(descricao, color = tintas.tinta, style = Escala.corpo.copy(fontSize = 18.sp, lineHeight = 24.5.sp))
        val fatos = fatosDoErro(erro.tipo, guardado)
        if (fatos.isNotEmpty()) {
            Column(Modifier.fillMaxWidth()) {
                fatos.forEachIndexed { i, (rotulo, valor) -> LinhaDado(rotulo, valor, fio = i > 0) }
            }
        }
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            Botao(onTentarDeNovo, Modifier.fillMaxWidth()) { Text(texto.acao) }
            abrirConta?.let { BotaoContorno(it, Modifier.fillMaxWidth()) { Text("Abrir Conta") } }
            abrirAjustes?.let { BotaoTexto(it, Modifier.fillMaxWidth()) { Text("Ajustes") } }
            abrirProntos?.let { BotaoContorno(it, Modifier.fillMaxWidth()) { Text("Escolher um caso pronto") } }
        }
    }
}

private fun descricaoErro(
    erro: ErroIa,
    temCasosProntos: Boolean = false,
): String =
    when (erro.tipo) {
        TipoErroIa.SEM_INTERNET -> "O que você já concluiu continua salvo neste aparelho." + (erro.message?.let { "\n$it" } ?: "")
        TipoErroIa.COTA -> "A ação parou antes de concluir. Espere um pouco ou troque o modelo em Ajustes."
        TipoErroIa.AUTENTICACAO ->
            "A IA recusou o acesso ou falta uma credencial conectada. Confira a chave em Conta ou troque o provedor em Ajustes."
        TipoErroIa.AVALIACAO_INVALIDA -> "A resposta da IA não passou na conferência do app, então foi descartada."

        TipoErroIa.CASO_INVALIDO -> {
            "Tentamos três vezes e o balanço continuou sem bater. " +
                if (temCasosProntos) "Gere outro ou treine com um caso pronto, já conferido." else "Melhor começar outro."
        }

        TipoErroIa.OUTRO -> erro.message ?: "Tente novamente."
    }

internal fun fatosDoErro(
    tipo: TipoErroIa,
    guardado: String?,
): List<Pair<String, String>> =
    listOfNotNull(guardado?.let { "Guardado" to it }) +
        when (tipo) {
            TipoErroIa.SEM_INTERNET -> listOf("Funciona agora" to "Casos salvos e revisões", "Espera a rede" to "Conversar, gerar e avaliar")
            TipoErroIa.AVALIACAO_INVALIDA -> listOf("Progresso" to "Não mudou")
            else -> emptyList()
        }
