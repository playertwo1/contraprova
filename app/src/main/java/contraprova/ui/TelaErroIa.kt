package contraprova.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
        TipoErroIa.AVALIACAO_INVALIDA -> TextoErro("Nenhuma nota foi dada", "Avaliar de novo")
        TipoErroIa.CASO_INVALIDO -> TextoErro("O caso gerado não fechou as contas", "Gerar outro")
        TipoErroIa.OUTRO -> TextoErro("Não foi possível concluir", "Tentar de novo")
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PainelErroIa(
    erro: ErroIa,
    onTentarDeNovo: () -> Unit,
    onSecundaria: (() -> Unit)? = null,
) {
    val texto = textoErro(erro.tipo)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "ⓘ",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(texto.titulo, style = MaterialTheme.typography.titleLarge)
            val descricao =
                when (erro.tipo) {
                    TipoErroIa.SEM_INTERNET ->
                        "Casos e resultados salvos continuam abrindo; gerar, conversar e avaliar precisam de internet." +
                            (erro.message?.let { "\n$it" } ?: "")
                    TipoErroIa.COTA -> "Aguarde um pouco ou troque o modelo do papel em Ajustes."
                    TipoErroIa.AUTENTICACAO ->
                        "A IA recusou o acesso ou falta uma credencial conectada. Confira a chave em Conta ou troque o provedor em Ajustes."
                    TipoErroIa.AVALIACAO_INVALIDA -> "A resposta não passou pela validação. Nenhuma nota foi registrada."
                    TipoErroIa.CASO_INVALIDO -> "A validação dos números falhou após três tentativas."
                    TipoErroIa.OUTRO -> erro.message ?: "Tente novamente."
                }
            Text(descricao, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = onTentarDeNovo) { Text(texto.acao) }
                // Cota leva a Ajustes (trocar modelo); autenticação leva à Conta e a Ajustes. Os outros erros só repetem.
                val abrirConta = LocalAbrirConta.current
                when (erro.tipo) {
                    TipoErroIa.COTA ->
                        onSecundaria?.let {
                            OutlinedButton(onClick = it) { Text("Ajustes") }
                        }
                    TipoErroIa.AUTENTICACAO -> {
                        abrirConta?.let {
                            OutlinedButton(onClick = it) { Text("Abrir Conta") }
                        }
                        onSecundaria?.let {
                            OutlinedButton(onClick = it) { Text("Ajustes") }
                        }
                    }
                    else -> Unit
                }
            }
        }
    }
}
