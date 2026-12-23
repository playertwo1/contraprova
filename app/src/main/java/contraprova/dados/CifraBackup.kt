package contraprova.dados

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Cabeçalho do envelope de um backup cifrado com senha (AES-256-GCM, chave derivada por PBKDF2-HMAC-SHA256). */
const val FORMATO_BACKUP_CIFRADO = "contraprova-backup-cifrado"
const val TAMANHO_MINIMO_SENHA = 8

private const val VERSAO_CIFRA = 1
private const val ITERACOES_PBKDF2 = 210_000
private const val BITS_CHAVE = 256
private const val BYTES_SAL = 16
private const val BYTES_IV = 12
private const val BITS_TAG = 128
private const val KDF = "PBKDF2WithHmacSHA256"

/** Senha incorreta ou arquivo cifrado alterado: o GCM não distingue os dois casos. */
class SenhaBackupInvalida : Exception("Senha incorreta ou arquivo alterado.")

@Serializable
private data class EnvelopeCifrado(
    val formato: String,
    val versao: Int,
    val kdf: String,
    val iteracoes: Int,
    val sal: String,
    val iv: String,
    val dados: String,
)

private val jsonEnvelope =
    Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }
private val aleatorio = SecureRandom()

private fun cabecalho(iteracoes: Int) = "$FORMATO_BACKUP_CIFRADO|$VERSAO_CIFRA|$KDF|$iteracoes".toByteArray(Charsets.UTF_8)

private fun derivarChave(
    senha: String,
    sal: ByteArray,
    iteracoes: Int,
): SecretKeySpec {
    val especificacao = PBEKeySpec(senha.toCharArray(), sal, iteracoes, BITS_CHAVE)
    try {
        val bytes = SecretKeyFactory.getInstance(KDF).generateSecret(especificacao).encoded
        return SecretKeySpec(bytes, "AES").also { bytes.fill(0) }
    } finally {
        especificacao.clearPassword()
    }
}

/** Cifra [texto] com a [senha]. A senha não é guardada em lugar nenhum; só o sal e o IV vão no envelope. */
fun cifrarBackup(
    texto: String,
    senha: String,
): String {
    require(senha.length >= TAMANHO_MINIMO_SENHA) {
        "A senha precisa ter pelo menos $TAMANHO_MINIMO_SENHA caracteres."
    }
    val sal = ByteArray(BYTES_SAL).also(aleatorio::nextBytes)
    val iv = ByteArray(BYTES_IV).also(aleatorio::nextBytes)
    val cifrador = Cipher.getInstance("AES/GCM/NoPadding")
    cifrador.init(
        Cipher.ENCRYPT_MODE,
        derivarChave(senha, sal, ITERACOES_PBKDF2),
        GCMParameterSpec(BITS_TAG, iv),
    )
    cifrador.updateAAD(cabecalho(ITERACOES_PBKDF2))
    val cifrado = cifrador.doFinal(texto.toByteArray(Charsets.UTF_8))
    val base64 = Base64.getEncoder()
    return jsonEnvelope.encodeToString(
        EnvelopeCifrado.serializer(),
        EnvelopeCifrado(
            FORMATO_BACKUP_CIFRADO,
            VERSAO_CIFRA,
            KDF,
            ITERACOES_PBKDF2,
            base64.encodeToString(sal),
            base64.encodeToString(iv),
            base64.encodeToString(cifrado),
        ),
    )
}

/** Indica se o texto é um envelope cifrado deste app, sem tentar decifrar. */
fun ehBackupCifrado(texto: String): Boolean =
    try {
        val raiz = Json.parseToJsonElement(texto) as? JsonObject
        (raiz?.get("formato") as? JsonPrimitive)?.takeIf { it.isString }?.content ==
            FORMATO_BACKUP_CIFRADO
    } catch (e: Exception) {
        false
    }

/** @throws SenhaBackupInvalida se a senha estiver errada ou o envelope tiver sido alterado. */
fun decifrarBackup(
    envelope: String,
    senha: String,
): String {
    val e =
        try {
            jsonEnvelope.decodeFromString(EnvelopeCifrado.serializer(), envelope)
        } catch (
            ex: Exception,
        ) {
            throw IllegalArgumentException("O arquivo cifrado está corrompido.")
        }
    require(e.formato == FORMATO_BACKUP_CIFRADO && e.versao == VERSAO_CIFRA && e.kdf == KDF) {
        "Formato de arquivo cifrado não suportado."
    }
    // Limita o custo do PBKDF2 contra arquivos montados para travar o aparelho.
    require(e.iteracoes in 1..1_000_000) { "O arquivo cifrado está corrompido." }
    val base64 = Base64.getDecoder()
    val (sal, iv, cifrado) =
        try {
            Triple(base64.decode(e.sal), base64.decode(e.iv), base64.decode(e.dados))
        } catch (
            ex: IllegalArgumentException,
        ) {
            throw IllegalArgumentException("O arquivo cifrado está corrompido.")
        }
    require(iv.size == BYTES_IV) { "O arquivo cifrado está corrompido." }
    return try {
        val cifrador = Cipher.getInstance("AES/GCM/NoPadding")
        cifrador.init(
            Cipher.DECRYPT_MODE,
            derivarChave(senha, sal, e.iteracoes),
            GCMParameterSpec(BITS_TAG, iv),
        )
        cifrador.updateAAD(cabecalho(e.iteracoes))
        String(cifrador.doFinal(cifrado), Charsets.UTF_8)
    } catch (ex: GeneralSecurityException) {
        throw SenhaBackupInvalida()
    }
}

/** Texto final do arquivo exportado: puro quando [senha] é nula, envelope cifrado caso contrário. */
fun exportarBackup(
    dados: DadosBackup,
    senha: String? = null,
): String = montarBackup(dados).let { if (senha == null) it else cifrarBackup(it, senha) }
