package contraprova.ia

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class CofreKeystore(
    private val prefs: SharedPreferences,
    private val alias: String,
    private val obterChave: () -> SecretKey = { chaveAndroidKeystore(alias) },
    private val apagarChave: () -> Unit = { apagarChaveAndroidKeystore(alias) },
    private val codificarBase64: (
        ByteArray,
    ) -> String = { Base64.encodeToString(it, Base64.NO_WRAP) },
    private val decodificarBase64: (String) -> ByteArray = { Base64.decode(it, Base64.NO_WRAP) },
) {
    fun contem(vararg chaves: String): Boolean = chaves.all(prefs::contains)

    fun gravar(
        valores: Map<String, String>,
        erroCommit: String,
    ) {
        val chave = if (valores.isNotEmpty()) obterChave() else null
        val edit = prefs.edit()
        valores.forEach { (k, v) ->
            edit.putString(k, codificarBase64(cifrarEnvelope(v, chave!!)))
        }
        if (!edit.commit()) throw ErroIa(erroCommit)
    }

    fun ler(
        chave: String,
        erroFormato: String,
    ): String? =
        prefs.getString(chave, null)?.let { encoded ->
            val envelope = decodificarBase64(encoded)
            if (envelope.size <= IV_SIZE) throw ErroIa(erroFormato)
            decifrarEnvelope(envelope, obterChave(), erroFormato)
        }

    fun limpar(chaves: Collection<String>) {
        val edit = prefs.edit()
        chaves.forEach(edit::remove)
        edit.commit()
        runCatching { apagarChave() }
    }

    internal companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        internal const val IV_SIZE = 12
        private const val GCM_TAG_BITS = 128

        internal fun cifrarEnvelope(
            texto: String,
            chave: SecretKey,
        ): ByteArray {
            val cipher =
                Cipher.getInstance(TRANSFORMATION).apply {
                    init(Cipher.ENCRYPT_MODE, chave)
                }
            return cipher.iv + cipher.doFinal(texto.toByteArray(Charsets.UTF_8))
        }

        internal fun decifrarEnvelope(
            envelope: ByteArray,
            chave: SecretKey,
            erroFormato: String,
        ): String {
            if (envelope.size <= IV_SIZE) throw ErroIa(erroFormato)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                chave,
                GCMParameterSpec(GCM_TAG_BITS, envelope.copyOfRange(0, IV_SIZE)),
            )
            return String(
                cipher.doFinal(envelope.copyOfRange(IV_SIZE, envelope.size)),
                Charsets.UTF_8,
            )
        }

        private fun chaveAndroidKeystore(alias: String): SecretKey {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            (ks.getKey(alias, null) as? SecretKey)?.let { return it }
            return KeyGenerator
                .getInstance(
                    KeyProperties.KEY_ALGORITHM_AES,
                    ANDROID_KEYSTORE,
                ).apply {
                    init(
                        KeyGenParameterSpec
                            .Builder(
                                alias,
                                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                            .build(),
                    )
                }.generateKey()
        }

        private fun apagarChaveAndroidKeystore(alias: String) {
            KeyStore.getInstance(ANDROID_KEYSTORE).apply {
                load(null)
                deleteEntry(alias)
            }
        }
    }
}
