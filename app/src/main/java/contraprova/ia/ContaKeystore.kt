package contraprova.ia

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ContaKeystore internal constructor(
    private val cofre: CofreKeystore,
) : Conta {
    constructor(context: Context) : this(
        CofreKeystore(
            context.applicationContext.getSharedPreferences(
                "contraprova_conta",
                Context.MODE_PRIVATE,
            ),
            ALIAS,
        ),
    )

    override fun estado(): EstadoConta = if (cofre.contem(CIPHER_PREF)) EstadoConta.CHAVE_API else EstadoConta.DESCONECTADA

    override suspend fun definirChaveApi(chave: String) =
        withContext(Dispatchers.IO) {
            if (chave.isBlank()) throw ErroIa("Informe uma chave de API")
            try {
                cofre.gravar(mapOf(CIPHER_PREF to chave.trim()), "Não foi possível salvar a chave")
            } catch (e: ErroIa) {
                throw e
            } catch (_: Exception) {
                throw ErroIa("Não foi possível salvar a chave com segurança")
            }
        }

    override suspend fun sair(): Boolean =
        withContext(Dispatchers.IO) {
            cofre.limpar(listOf(CIPHER_PREF))
            true
        }

    override suspend fun entrarComChatGpt(
        aguardarRetorno: suspend () -> Unit,
        abrirNavegador: (android.net.Uri) -> Unit,
    ): Unit = throw ErroIa("Login com ChatGPT indisponível")

    override suspend fun credencialParaUso(): CredencialIa = CredencialIa(chaveParaUso(), false)

    internal suspend fun chaveParaUso(): String =
        withContext(Dispatchers.IO) {
            try {
                cofre
                    .ler(CIPHER_PREF, "Não foi possível ler a chave salva")
                    ?.takeIf(String::isNotBlank)
                    ?: throw ErroIa("Configure uma chave de API OpenAI", TipoErroIa.AUTENTICACAO)
            } catch (e: ErroIa) {
                throw e
            } catch (_: Exception) {
                throw ErroIa("Não foi possível ler a chave salva com segurança")
            }
        }

    internal companion object {
        const val ALIAS = "contraprova_api_aes_gcm"
        const val CIPHER_PREF = "api_key_ciphertext"
    }
}
