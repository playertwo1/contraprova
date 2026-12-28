package contraprova.ia

import android.content.Context

class ContaKeystore internal constructor(
    cofre: CofreKeystore,
) : Conta {
    constructor(context: Context) : this(
        cofreKeystorePrivado(context, "contraprova_conta", ALIAS),
    )

    private val delegate =
        ContaChaveUnicaKeystore(
            cofre = cofre,
            cipherPref = CIPHER_PREF,
            erroChaveEmBranco = "Informe uma chave de API",
            erroChaveAusente = "Configure uma chave de API OpenAI",
        )

    override fun estado(): EstadoConta = if (delegate.contem()) EstadoConta.CHAVE_API else EstadoConta.DESCONECTADA

    override suspend fun definirChaveApi(chave: String) = delegate.definirChaveApi(chave)

    override suspend fun sair(): Boolean {
        delegate.removerChave()
        return true
    }

    override suspend fun entrarComChatGpt(
        aguardarRetorno: suspend () -> Unit,
        abrirNavegador: (android.net.Uri) -> Unit,
    ): Unit = throw ErroIa("Login com ChatGPT indisponível")

    override suspend fun credencialParaUso(): CredencialIa = CredencialIa(chaveParaUso(), false)

    internal suspend fun chaveParaUso(): String = delegate.chaveParaUso()

    internal companion object {
        const val ALIAS = "contraprova_api_aes_gcm"
        const val CIPHER_PREF = "api_key_ciphertext"
    }
}
