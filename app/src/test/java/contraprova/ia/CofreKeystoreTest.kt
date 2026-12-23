package contraprova.ia

import android.content.SharedPreferences
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.security.GeneralSecurityException
import java.util.Base64
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class CofreKeystoreTest {
    private fun novaChaveAes(): SecretKey =
        KeyGenerator
            .getInstance("AES")
            .apply {
                init(256)
            }.generateKey()

    private fun novoCofre(
        prefs: SharedPreferences = FakeSharedPreferences(),
        chave: () -> SecretKey = { novaChaveAes() },
        apagarChave: () -> Unit = {},
    ): CofreKeystore =
        CofreKeystore(
            prefs = prefs,
            alias = "alias_teste",
            obterChave = chave,
            apagarChave = apagarChave,
            codificarBase64 = { Base64.getEncoder().encodeToString(it) },
            decodificarBase64 = { Base64.getDecoder().decode(it) },
        )

    @Test
    fun cifrarEDecifrarEnvelopePreservaTextoUtf8() {
        val chave = novaChaveAes()
        val texto = "sk-teste-chave-com-acentuação-éçã-123"
        val envelope = CofreKeystore.cifrarEnvelope(texto, chave)

        assertTrue(envelope.size > CofreKeystore.IV_SIZE)
        assertEquals(texto, CofreKeystore.decifrarEnvelope(envelope, chave, "erro"))
    }

    @Test
    fun cifrarEnvelopeGeraIvUnicoACadaChamada() {
        val chave = novaChaveAes()
        val primeiro = CofreKeystore.cifrarEnvelope("mesmo-segredo", chave)
        val segundo = CofreKeystore.cifrarEnvelope("mesmo-segredo", chave)

        val ivPrimeiro = primeiro.copyOfRange(0, CofreKeystore.IV_SIZE)
        val ivSegundo = segundo.copyOfRange(0, CofreKeystore.IV_SIZE)

        assertFalse(ivPrimeiro.contentEquals(ivSegundo))
        assertFalse(primeiro.contentEquals(segundo))
        assertEquals("mesmo-segredo", CofreKeystore.decifrarEnvelope(primeiro, chave, "erro"))
        assertEquals("mesmo-segredo", CofreKeystore.decifrarEnvelope(segundo, chave, "erro"))
    }

    @Test
    fun rejeitaPayloadsComDozeBytesOuMenosComMensagemDoChamador() {
        val chave = novaChaveAes()
        for (tamanho in listOf(0, 1, 11, 12)) {
            val payloadCurto = ByteArray(tamanho) { it.toByte() }
            try {
                CofreKeystore.decifrarEnvelope(payloadCurto, chave, "Payload truncado ($tamanho)")
                fail("Esperava ErroIa para payload de $tamanho bytes")
            } catch (e: ErroIa) {
                assertEquals("Payload truncado ($tamanho)", e.message)
                assertEquals(TipoErroIa.OUTRO, e.tipo)
            }
        }
    }

    @Test
    fun lerRejeitaPayloadCurtoAntesDeConsultarChave() {
        val prefs = FakeSharedPreferences()
        prefs.dados["sessao"] = Base64.getEncoder().encodeToString(ByteArray(12))
        var consultouChave = false
        val cofre =
            novoCofre(
                prefs = prefs,
                chave = {
                    consultouChave = true
                    novaChaveAes()
                },
            )

        try {
            cofre.ler("sessao", "Sessão ChatGPT inválida")
            fail("Esperava ErroIa para payload de 12 bytes")
        } catch (e: ErroIa) {
            assertEquals("Sessão ChatGPT inválida", e.message)
            assertEquals(TipoErroIa.OUTRO, e.tipo)
            assertFalse(consultouChave)
        }
    }

    @Test
    fun decifrarEnvelopeFalhaComCiphertextAdulteradoOuChaveDiferente() {
        val chave = novaChaveAes()
        val outraChave = novaChaveAes()
        val envelope = CofreKeystore.cifrarEnvelope("segredo", chave)

        val adulterado =
            envelope.copyOf().apply {
                this[lastIndex] =
                    (this[lastIndex].toInt() xor 0xFF).toByte()
            }
        try {
            CofreKeystore.decifrarEnvelope(adulterado, chave, "erro")
            fail("Esperava falha de autenticação GCM para ciphertext adulterado")
        } catch (_: GeneralSecurityException) {
            // Esperado
        }

        try {
            CofreKeystore.decifrarEnvelope(envelope, outraChave, "erro")
            fail("Esperava falha de autenticação GCM para chave diferente")
        } catch (_: GeneralSecurityException) {
            // Esperado
        }
    }

    @Test
    fun gravarEmLotePersisteEmUnicoCommitELeTodosOsValores() {
        val prefs = FakeSharedPreferences()
        val chave = novaChaveAes()
        val cofre = novoCofre(prefs = prefs, chave = { chave })

        cofre.gravar(
            mapOf(
                "client_id" to "cli-123",
                "access" to "tok-access",
                "refresh" to "tok-refresh",
            ),
            "Não foi possível guardar a sessão com segurança",
        )

        assertEquals(1, prefs.commits)
        assertTrue(cofre.contem("access", "client_id"))
        assertFalse(cofre.contem("access", "inexistente"))
        assertEquals("cli-123", cofre.ler("client_id", "erro"))
        assertEquals("tok-access", cofre.ler("access", "erro"))
        assertEquals("tok-refresh", cofre.ler("refresh", "erro"))
        assertNull(cofre.ler("ausente", "erro"))

        val codificado = prefs.dados.getValue("access")
        assertFalse(codificado.contains('\n'))
        assertNotEquals("tok-access", codificado)
        assertArrayEquals(
            "tok-access".toByteArray(Charsets.UTF_8),
            CofreKeystore
                .decifrarEnvelope(
                    Base64.getDecoder().decode(codificado),
                    chave,
                    "erro",
                ).toByteArray(Charsets.UTF_8),
        )
    }

    @Test
    fun gravarLancaErroQuandoCommitFalha() {
        val prefs = FakeSharedPreferences(permitirCommit = false)
        val chave = novaChaveAes()
        val cofre = novoCofre(prefs = prefs, chave = { chave })

        try {
            cofre.gravar(mapOf("access" to "tok"), "Falha ao confirmar gravação")
            fail("Esperava ErroIa quando commit() retorna false")
        } catch (e: ErroIa) {
            assertEquals("Falha ao confirmar gravação", e.message)
            assertEquals(TipoErroIa.OUTRO, e.tipo)
            assertTrue(prefs.dados.isEmpty())
        }
    }

    @Test
    fun limparRemoveApenasChavesInformadasEIgnoraFalhaAoApagarAlias() {
        val prefs = FakeSharedPreferences()
        prefs.dados["host_id"] = "urn:uuid:host-fixo"
        val chave = novaChaveAes()
        var tentouApagarAlias = false
        val cofre =
            novoCofre(
                prefs = prefs,
                chave = { chave },
                apagarChave = {
                    tentouApagarAlias = true
                    error("falha simulada no Keystore")
                },
            )

        cofre.gravar(mapOf("access" to "tok", "client_id" to "cli"), "erro")
        val commitsAntes = prefs.commits

        cofre.limpar(listOf("access", "client_id"))

        assertEquals(commitsAntes + 1, prefs.commits)
        assertTrue(tentouApagarAlias)
        assertFalse(prefs.contains("access"))
        assertFalse(prefs.contains("client_id"))
        assertEquals("urn:uuid:host-fixo", prefs.getString("host_id", null))
    }

    @Test
    fun contaKeystorePreservaFluxoEMensagensDeErro() =
        runBlocking {
            val prefs = FakeSharedPreferences()
            val chave = novaChaveAes()
            var apagouAlias = false
            val conta =
                ContaKeystore(
                    novoCofre(
                        prefs = prefs,
                        chave = { chave },
                        apagarChave = { apagouAlias = true },
                    ),
                )

            assertEquals(EstadoConta.DESCONECTADA, conta.estado())

            try {
                conta.definirChaveApi("   ")
                fail("Esperava ErroIa para chave em branco")
            } catch (e: ErroIa) {
                assertEquals("Informe uma chave de API", e.message)
                assertEquals(TipoErroIa.OUTRO, e.tipo)
            }

            try {
                conta.chaveParaUso()
                fail("Esperava ErroIa quando nenhuma chave foi salva")
            } catch (e: ErroIa) {
                assertEquals("Configure uma chave de API OpenAI", e.message)
                assertEquals(TipoErroIa.OUTRO, e.tipo)
            }

            conta.definirChaveApi("  sk-chave-valida  ")
            assertEquals(EstadoConta.CHAVE_API, conta.estado())
            assertEquals("sk-chave-valida", conta.chaveParaUso())
            assertEquals(CredencialIa("sk-chave-valida", false), conta.credencialParaUso())

            prefs.dados[ContaKeystore.CIPHER_PREF] = Base64.getEncoder().encodeToString(ByteArray(12))
            try {
                conta.chaveParaUso()
                fail("Esperava ErroIa para payload truncado")
            } catch (e: ErroIa) {
                assertEquals("Não foi possível ler a chave salva", e.message)
                assertEquals(TipoErroIa.OUTRO, e.tipo)
            }

            assertTrue(conta.sair())
            assertTrue(apagouAlias)
            assertEquals(EstadoConta.DESCONECTADA, conta.estado())
        }

    @Test
    fun contaKeystorePreservaMensagensParaFalhaDeCommitECifra() =
        runBlocking {
            val prefsSemCommit = FakeSharedPreferences(permitirCommit = false)
            val chave = novaChaveAes()
            val contaSemCommit = ContaKeystore(novoCofre(prefs = prefsSemCommit, chave = { chave }))

            try {
                contaSemCommit.definirChaveApi("sk-123")
                fail("Esperava ErroIa para falha de commit")
            } catch (e: ErroIa) {
                assertEquals("Não foi possível salvar a chave", e.message)
                assertEquals(TipoErroIa.OUTRO, e.tipo)
            }

            val prefs = FakeSharedPreferences()
            val contaComFalhaKeystore =
                ContaKeystore(novoCofre(prefs = prefs, chave = { error("keystore indisponível") }))
            try {
                contaComFalhaKeystore.definirChaveApi("sk-123")
                fail("Esperava ErroIa para exceção de cifra ao salvar")
            } catch (e: ErroIa) {
                assertEquals("Não foi possível salvar a chave com segurança", e.message)
                assertEquals(TipoErroIa.OUTRO, e.tipo)
            }

            prefs.dados[ContaKeystore.CIPHER_PREF] = Base64.getEncoder().encodeToString(ByteArray(32))
            try {
                contaComFalhaKeystore.chaveParaUso()
                fail("Esperava ErroIa para exceção de cifra ao ler")
            } catch (e: ErroIa) {
                assertEquals("Não foi possível ler a chave salva com segurança", e.message)
                assertEquals(TipoErroIa.OUTRO, e.tipo)
            }
        }

    private class FakeSharedPreferences(
        private val permitirCommit: Boolean = true,
    ) : SharedPreferences {
        val dados = linkedMapOf<String, String>()
        var commits = 0

        override fun getAll(): MutableMap<String, *> = dados.toMutableMap()

        override fun getString(
            key: String?,
            defValue: String?,
        ): String? = dados[key] ?: defValue

        override fun getStringSet(
            key: String?,
            defValues: MutableSet<String>?,
        ): MutableSet<String>? = defValues

        override fun getInt(
            key: String?,
            defValue: Int,
        ): Int = defValue

        override fun getLong(
            key: String?,
            defValue: Long,
        ): Long = defValue

        override fun getFloat(
            key: String?,
            defValue: Float,
        ): Float = defValue

        override fun getBoolean(
            key: String?,
            defValue: Boolean,
        ): Boolean = defValue

        override fun contains(key: String?): Boolean = dados.containsKey(key)

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        override fun edit(): SharedPreferences.Editor =
            object : SharedPreferences.Editor {
                private val pendentes = linkedMapOf<String, String?>()
                private var limparTudo = false

                override fun putString(
                    key: String?,
                    value: String?,
                ): SharedPreferences.Editor =
                    apply {
                        if (key != null) pendentes[key] = value
                    }

                override fun putStringSet(
                    key: String?,
                    values: MutableSet<String>?,
                ): SharedPreferences.Editor = this

                override fun putInt(
                    key: String?,
                    value: Int,
                ): SharedPreferences.Editor = this

                override fun putLong(
                    key: String?,
                    value: Long,
                ): SharedPreferences.Editor = this

                override fun putFloat(
                    key: String?,
                    value: Float,
                ): SharedPreferences.Editor = this

                override fun putBoolean(
                    key: String?,
                    value: Boolean,
                ): SharedPreferences.Editor = this

                override fun remove(key: String?): SharedPreferences.Editor =
                    apply {
                        if (key != null) pendentes[key] = null
                    }

                override fun clear(): SharedPreferences.Editor = apply { limparTudo = true }

                override fun commit(): Boolean {
                    commits++
                    if (!permitirCommit) return false
                    if (limparTudo) dados.clear()
                    pendentes.forEach { (k, v) ->
                        if (v == null) dados.remove(k) else dados[k] = v
                    }
                    return true
                }

                override fun apply() {
                    commit()
                }
            }
    }
}
