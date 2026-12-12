package contraprova.dados

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream

class BackupTest {
    private fun recusa(texto: String): String {
        try { lerBackup(texto); fail("deveria rejeitar: $texto") } catch (e: IllegalArgumentException) { return e.message!! }
        throw AssertionError()
    }

    @Test fun rejeitaVersaoIncompativel() {
        assertTrue(recusa("""{"versao":9}""").contains("não suportada"))
    }
    @Test fun rejeitaVersaoFuturaMesmoComFormatoECabecalhoCompleto() {
        val futuro = montarBackup(DadosBackup()).replace("\"versao\": $VERSAO_BACKUP", "\"versao\": ${VERSAO_BACKUP + 1}")
        assertTrue(recusa(futuro).contains("não suportada"))
    }
    @Test fun rejeitaJsonVazioEJsonEstranho() {
        listOf("{}", """{"qualquer":true}""", "[]", "123", "texto solto", "", """{"versao":"1"}""", """{"versao":1}""", """{"versao":2}""")
            .forEach { assertTrue(it, recusa(it).contains("não é um backup")) }
    }
    @Test fun rejeitaVersaoDoisSemIdentificadorDeFormato() {
        val semFormato = montarBackup(DadosBackup()).replace("\"formato\": \"$FORMATO_BACKUP\"", "\"formato\": \"outro\"")
        assertTrue(recusa(semFormato).contains("não é um backup"))
    }
    @Test fun rejeitaSecaoComTipoErrado() {
        assertTrue(recusa(montarBackup(DadosBackup()).replace("\"casos\": []", "\"casos\": 5")).contains("não é um backup"))
    }
    @Test fun aceitaBackupDaV020SemIdentificadorDeFormato() {
        val v020 = """{
            "versao": 1,
            "casos": [], "analises": [], "conversas": [], "mapas": [], "revisoes": [], "diario": [],
            "configuracao": {"modelos": {"GERADOR": "gpt-6.2-astra", "PERSONA": "gpt-6.2-astra", "CONTRAPROVA": "gpt-6.2-astra", "AVALIADOR": "gpt-6-luna"}, "modoTema": "ESCURO"}
        }"""
        val lido = lerBackup(v020)
        assertEquals(ModoTema.ESCURO, lido.configuracao.modoTema)
        assertEquals("gpt-6-luna", lido.configuracao.modelos[contraprova.ia.Papel.AVALIADOR])
    }
    @Test fun backupDaV020SemSecaoEhRecusado() {
        assertTrue(recusa("""{"versao":1,"casos":[],"configuracao":{}}""").contains("não é um backup"))
    }
    @Test fun formatoNaoDefineCamposDeContaOuChave() {
        val json = montarBackup(DadosBackup(configuracao=ConfigApp()))
        listOf("conta", "apiKey", "api_key", "token", "client_id", "keystore", "senha").forEach { assertFalse("campo proibido: $it", json.contains(it, ignoreCase=true)) }
        assertEquals(DadosBackup(), lerBackup(json))
        assertTrue(json.contains(FORMATO_BACKUP))
    }
    @Test fun configuracoesVaoEVoltamNoBackup() {
        val cfg = ConfigApp(modelos = MODELOS_PADRAO + (contraprova.ia.Papel.AVALIADOR to "gpt-6.1-terra"), modoTema = ModoTema.ESCURO)
        assertEquals(cfg, lerBackup(montarBackup(DadosBackup(configuracao = cfg))).configuracao)
    }
    @Test fun todosOsTiposIdaEVolta() {
        val dados = DadosBackup(
            casos = listOf(casoFicticio("c1")), analises = listOf(analiseFicticia("a1", "c1")),
            conversas = listOf(conversaFicticia("v1", "c1", mensagens = listOf("m1"))), mapas = listOf(mapaFicticio("c1", "a1")),
            revisoes = listOf(revisaoFicticia("r1")), diario = listOf(diarioFicticio("d1")),
        )
        assertEquals(dados, lerBackup(montarBackup(dados)))
    }
    @Test fun leituraLimitadaAceitaDentroDoLimiteERecusaAcima() {
        assertEquals("abc", lerTextoLimitado(ByteArrayInputStream("abc".toByteArray()), limite = 3))
        try { lerTextoLimitado(ByteArrayInputStream("abcd".toByteArray()), limite = 3); fail("deveria recusar") } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("grande demais"))
        }
    }
    @Test fun leituraLimitadaParaAntesDeConsumirTudo() {
        var lidos = 0L
        val infinito = object : java.io.InputStream() { override fun read(): Int { lidos++; return 'x'.code } override fun read(b: ByteArray): Int { lidos += b.size; b.fill('x'.code.toByte()); return b.size } }
        try { lerTextoLimitado(infinito, limite = 100_000); fail("deveria recusar") } catch (_: IllegalArgumentException) { }
        assertTrue(lidos < 200_000)
    }
}
