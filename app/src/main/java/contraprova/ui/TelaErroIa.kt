package contraprova.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

@Composable
fun PainelErroIa(
    erro: ErroIa,
    onTentarDeNovo: () -> Unit,
    onSecundaria: (() -> Unit)? = null,
    guardado: String? = null,
) {
    val tintas = LocalTintas.current
    val texto = textoErro(erro.tipo)
    val semAcesso = erro.tipo == TipoErroIa.AUTENTICACAO
    val abrirConta = LocalAbrirConta.current.takeIf { semAcesso }
    val abrirAjustes = onSecundaria.takeIf { semAcesso || erro.tipo == TipoErroIa.COTA }

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SimboloFalha(
            Modifier
                .size(160.dp, 120.dp)
                .semantics { contentDescription = "Símbolo fora de registro indicando falha" },
        )
        TituloGrande(texto.titulo)
        val descricao =
            when (erro.tipo) {
                TipoErroIa.SEM_INTERNET ->
                    (guardado ?: "O que você já concluiu continua salvo neste aparelho.") +
                        (erro.message?.let { "\n$it" } ?: "")
                TipoErroIa.COTA ->
                    guardado?.let { "$it Ela continua daqui quando a cota voltar." }
                        ?: "A ação parou antes de concluir. Ela pode ser retomada quando a cota voltar."
                TipoErroIa.AUTENTICACAO ->
                    "A IA recusou o acesso ou falta uma credencial conectada. Confira a chave em Conta ou troque o provedor em Ajustes."
                TipoErroIa.AVALIACAO_INVALIDA ->
                    "A avaliação veio sem citar o que você escreveu, então o app não aceitou."
                TipoErroIa.CASO_INVALIDO ->
                    "Tentamos três vezes e o balanço continuou sem bater. Melhor começar outro."
                TipoErroIa.OUTRO -> erro.message ?: "Tente novamente."
            }
        Text(
            text = descricao,
            color = tintas.tinta,
            style = Escala.corpo.copy(fontSize = 18.sp, lineHeight = 24.5.sp),
        )
        when (erro.tipo) {
            TipoErroIa.SEM_INTERNET -> {
                Column(Modifier.fillMaxWidth()) {
                    LinhaDado("Funciona agora", "Casos salvos e revisões", fio = false)
                    LinhaDado("Espera a rede", "Conversar, gerar e avaliar")
                }
            }
            TipoErroIa.COTA -> {
                if (guardado != null) {
                    Column(Modifier.fillMaxWidth()) {
                        LinhaDado("Guardado", guardado, fio = false)
                    }
                }
            }
            TipoErroIa.AVALIACAO_INVALIDA -> {
                Column(Modifier.fillMaxWidth()) {
                    guardado?.let { LinhaDado("Guardado", it, fio = false) }
                    LinhaDado("Progresso", "Não mudou", fio = guardado != null)
                }
            }
            TipoErroIa.CASO_INVALIDO -> {
                Column(Modifier.fillMaxWidth()) {
                    LinhaDado("Conferido", "Ativo igual a passivo mais patrimônio", fio = false)
                    guardado?.let { LinhaDado("Suas escolhas", it) }
                }
            }
            TipoErroIa.AUTENTICACAO, TipoErroIa.OUTRO -> {
                if (guardado != null) {
                    Column(Modifier.fillMaxWidth()) {
                        LinhaDado("Guardado", guardado, fio = false)
                    }
                }
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Botao(onTentarDeNovo, Modifier.fillMaxWidth()) { Text(texto.acao) }
            abrirConta?.let { BotaoContorno(it, Modifier.fillMaxWidth()) { Text("Abrir Conta") } }
            abrirAjustes?.let { BotaoTexto(it, Modifier.fillMaxWidth()) { Text("Ajustes") } }
        }
    }
}
