package contraprova.ia

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Base64
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class ContaGeminiKeystoreTest {
    private fun novaChaveAes(): SecretKey =
        KeyGenerator
            .getInstance("AES")
            .apply {
                init(256)
            }.generateKey()

    private fun novaConta(
        prefs: FakeSharedPreferences = FakeSharedPreferences(),
        chave: () -> SecretKey = { novaChaveAes() },
        apagarChave: () -> Unit = {},
    ): ContaGeminiKeystore =
        ContaGeminiKeystore(
            CofreKeystore(
                prefs = prefs,
                alias = ContaGeminiKeystore.ALIAS,
                obterChave = chave,
                apagarChave = apagarChave,
                codificarBase64 = { Base64.getEncoder().encodeToString(it) },
                decodificarBase64 = { Base64.getDecoder().decode(it) },
            ),
        )

    @Test
    fun aliasEPreferenciaSaoProprios() {
        assertEquals("contraprova_gemini_api_aes_gcm", ContaGeminiKeystore.ALIAS)
        assertEquals("gemini_api_key_ciphertext", ContaGeminiKeystore.CIPHER_PREF)
    }

    @Test
    fun fluxoGravaLeRemoveEDaMensagensEmPortugues() =
        runBlocking {
            val prefs = FakeSharedPreferences()
            val chave = novaChaveAes()
            var apagouAlias = false
            val conta = novaConta(prefs, { chave }, { apagouAlias = true })

            assertFalse(conta.conectada())

            try {
                conta.definirChaveApi("   ")
                fail("Esperava ErroIa para chave em branco")
            } catch (e: ErroIa) {
                assertEquals("Informe uma chave de API do Google AI Studio", e.message)
                assertEquals(TipoErroIa.OUTRO, e.tipo)
            }

            try {
                conta.chaveParaUso()
                fail("Esperava ErroIa quando nenhuma chave foi salva")
            } catch (e: ErroIa) {
                assertEquals("Configure uma chave de API do Google AI Studio", e.message)
                assertEquals(TipoErroIa.AUTENTICACAO, e.tipo)
            }

            conta.definirChaveApi("  AIza-chave-ficticia  ")
            assertTrue(conta.conectada())
            assertEquals("AIza-chave-ficticia", conta.chaveParaUso())
            assertFalse(prefs.dados.getValue(ContaGeminiKeystore.CIPHER_PREF).contains("AIza"))

            conta.removerChave()
            assertFalse(conta.conectada())
            assertTrue(apagouAlias)
            try {
                conta.chaveParaUso()
                fail("Esperava ErroIa após remover a chave")
            } catch (e: ErroIa) {
                assertEquals("Configure uma chave de API do Google AI Studio", e.message)
                assertEquals(TipoErroIa.AUTENTICACAO, e.tipo)
            }
        }

    @Test
    fun payloadTruncadoUsaMensagemDeLeitura() =
        runBlocking {
            val prefs = FakeSharedPreferences()
            val conta = novaConta(prefs)
            prefs.dados[ContaGeminiKeystore.CIPHER_PREF] = Base64.getEncoder().encodeToString(ByteArray(12))
            try {
                conta.chaveParaUso()
                fail("Esperava ErroIa para payload truncado")
            } catch (e: ErroIa) {
                assertEquals("Não foi possível ler a chave salva", e.message)
                assertEquals(TipoErroIa.OUTRO, e.tipo)
            }
        }

    @Test
    fun falhasDeCommitEDeCifraViramMensagensSeguras() =
        runBlocking {
            val semCommit = novaConta(FakeSharedPreferences(permitirCommit = false), { novaChaveAes() })
            try {
                semCommit.definirChaveApi("AIza-123")
                fail("Esperava ErroIa para falha de commit")
            } catch (e: ErroIa) {
                assertEquals("Não foi possível salvar a chave", e.message)
            }

            val prefsSemKeystore = FakeSharedPreferences()
            val semKeystore = novaConta(prefsSemKeystore, { error("keystore indisponível") })
            try {
                semKeystore.definirChaveApi("AIza-123")
                fail("Esperava ErroIa para exceção de cifra ao salvar")
            } catch (e: ErroIa) {
                assertEquals("Não foi possível salvar a chave com segurança", e.message)
                assertEquals(TipoErroIa.OUTRO, e.tipo)
            }

            prefsSemKeystore.dados[ContaGeminiKeystore.CIPHER_PREF] = Base64.getEncoder().encodeToString(ByteArray(32))
            try {
                semKeystore.chaveParaUso()
                fail("Esperava ErroIa para exceção de cifra ao ler")
            } catch (e: ErroIa) {
                assertEquals("Não foi possível ler a chave salva com segurança", e.message)
                assertEquals(TipoErroIa.OUTRO, e.tipo)
            }
        }
}
