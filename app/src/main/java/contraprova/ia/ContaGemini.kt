package contraprova.ia

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Chave de API do Google AI Studio (Gemini), separada da conta OpenAI. */
interface ContaGemini {
    fun conectada(): Boolean

    suspend fun definirChaveApi(chave: String)

    suspend fun removerChave()

    suspend fun chaveParaUso(): String
}

class ContaGeminiKeystore internal constructor(
    private val cofre: CofreKeystore,
) : ContaGemini {
    constructor(context: Context) : this(
        CofreKeystore(
            context.applicationContext.getSharedPreferences(
                "contraprova_conta_gemini",
                Context.MODE_PRIVATE,
            ),
            ALIAS,
        ),
    )

    override fun conectada(): Boolean = cofre.contem(CIPHER_PREF)

    override suspend fun definirChaveApi(chave: String) =
        withContext(Dispatchers.IO) {
            if (chave.isBlank()) throw ErroIa("Informe uma chave de API do Google AI Studio")
            try {
                cofre.gravar(mapOf(CIPHER_PREF to chave.trim()), "Não foi possível salvar a chave")
            } catch (e: ErroIa) {
                throw e
            } catch (_: Exception) {
                throw ErroIa("Não foi possível salvar a chave com segurança")
            }
        }

    override suspend fun removerChave() =
        withContext(Dispatchers.IO) {
            cofre.limpar(listOf(CIPHER_PREF))
        }

    override suspend fun chaveParaUso(): String =
        withContext(Dispatchers.IO) {
            try {
                cofre
                    .ler(CIPHER_PREF, "Não foi possível ler a chave salva")
                    ?.takeIf(String::isNotBlank)
                    ?: throw ErroIa("Configure uma chave de API do Google AI Studio", TipoErroIa.AUTENTICACAO)
            } catch (e: ErroIa) {
                throw e
            } catch (_: Exception) {
                throw ErroIa("Não foi possível ler a chave salva com segurança")
            }
        }

    internal companion object {
        const val ALIAS = "contraprova_gemini_api_aes_gcm"
        const val CIPHER_PREF = "gemini_api_key_ciphertext"
    }
}
