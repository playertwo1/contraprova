package contraprova.ia

import android.content.Context

/** Chave de API do Google AI Studio (Gemini), separada da conta OpenAI. */
interface ContaGemini {
    fun conectada(): Boolean

    suspend fun definirChaveApi(chave: String)

    suspend fun removerChave()

    suspend fun chaveParaUso(): String
}

class ContaGeminiKeystore internal constructor(
    cofre: CofreKeystore,
) : ContaGemini {
    constructor(context: Context) : this(
        cofreKeystorePrivado(context, "contraprova_conta_gemini", ALIAS),
    )

    private val delegate =
        ContaChaveUnicaKeystore(
            cofre = cofre,
            cipherPref = CIPHER_PREF,
            erroChaveEmBranco = "Informe uma chave de API do Google AI Studio",
            erroChaveAusente = "Configure uma chave de API do Google AI Studio",
        )

    override fun conectada(): Boolean = delegate.contem()

    override suspend fun definirChaveApi(chave: String) = delegate.definirChaveApi(chave)

    override suspend fun removerChave() = delegate.removerChave()

    override suspend fun chaveParaUso(): String = delegate.chaveParaUso()

    internal companion object {
        const val ALIAS = "contraprova_gemini_api_aes_gcm"
        const val CIPHER_PREF = "gemini_api_key_ciphertext"
    }
}
