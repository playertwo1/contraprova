package contraprova.ia

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class ContaKeystore(context: Context) : Conta {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("contraprova_conta", Context.MODE_PRIVATE)
    override fun estado(): EstadoConta = if (prefs.contains(CIPHER_PREF)) EstadoConta.CHAVE_API else EstadoConta.DESCONECTADA

    override suspend fun definirChaveApi(chave: String) = withContext(Dispatchers.IO) {
        if (chave.isBlank()) throw ErroIa("Informe uma chave de API")
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, chaveAes()) }
            val envelope = cipher.iv + cipher.doFinal(chave.trim().toByteArray(Charsets.UTF_8))
            if (!prefs.edit().putString(CIPHER_PREF, Base64.encodeToString(envelope, Base64.NO_WRAP)).commit()) throw ErroIa("Não foi possível salvar a chave")
        } catch (e: ErroIa) { throw e } catch (_: Exception) { throw ErroIa("Não foi possível salvar a chave com segurança") }
    }

    override suspend fun sair(): Boolean = withContext(Dispatchers.IO) {
        prefs.edit().remove(CIPHER_PREF).commit()
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(ALIAS) } }
        true
    }

    override suspend fun entrarComChatGpt(aguardarRetorno: suspend () -> Unit, abrirNavegador: (android.net.Uri) -> Unit) {
        throw ErroIa("Login com ChatGPT indisponível")
    }

    override suspend fun credencialParaUso(): CredencialIa = CredencialIa(chaveParaUso(), false)

    internal suspend fun chaveParaUso(): String = withContext(Dispatchers.IO) {
        try {
            val bytes = Base64.decode(prefs.getString(CIPHER_PREF, null) ?: throw ErroIa("Configure uma chave de API OpenAI"), Base64.NO_WRAP)
            if (bytes.size <= IV_SIZE) throw ErroIa("Não foi possível ler a chave salva")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, chaveAes(), GCMParameterSpec(128, bytes.copyOfRange(0, IV_SIZE)))
            cipher.doFinal(bytes.copyOfRange(IV_SIZE, bytes.size)).toString(Charsets.UTF_8).takeIf(String::isNotBlank)
                ?: throw ErroIa("Configure uma chave de API OpenAI")
        } catch (e: ErroIa) { throw e } catch (_: Exception) { throw ErroIa("Não foi possível ler a chave salva com segurança") }
    }

    private fun chaveAes(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }

    private companion object { const val ALIAS = "contraprova_api_aes_gcm"; const val CIPHER_PREF = "api_key_ciphertext"; const val IV_SIZE = 12 }
}
