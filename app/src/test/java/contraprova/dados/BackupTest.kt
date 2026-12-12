package contraprova.dados

import org.junit.Assert.*
import org.junit.Test

class BackupTest {
    @Test fun rejeitaVersaoIncompativel() {
        try { lerBackup("""{"versao":9}"""); fail("deveria rejeitar") } catch (e: IllegalArgumentException) { assertTrue(e.message!!.contains("não suportada")) }
    }
    @Test fun formatoNaoDefineCamposDeContaOuChave() {
        val json = montarBackup(DadosBackup(configuracao=ConfigApp()))
        listOf("conta", "apiKey", "api_key", "token", "client_id", "keystore").forEach { assertFalse("campo proibido: $it", json.contains(it, ignoreCase=true)) }
        assertEquals(DadosBackup(), lerBackup(json))
    }
    @Test fun configuracoesVaoEVoltamNoBackup() {
        val cfg = ConfigApp(modelos = MODELOS_PADRAO + (contraprova.ia.Papel.AVALIADOR to "gpt-6.1-terra"), modoTema = ModoTema.ESCURO)
        assertEquals(cfg, lerBackup(montarBackup(DadosBackup(configuracao = cfg))).configuracao)
    }
}
