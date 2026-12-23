package contraprova.laboratorio

import contraprova.analise.*
import contraprova.conversa.*
import contraprova.progresso.MapeadorPontosCegosIa
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

/** M07: modelo, versão do prompt e caso de referência por exercício, sem quebrar a leitura de sessões antigas. */
class ProcedenciaExercicioTest {
    private val analiseAntiga = """{"id":"s1","casoId":"ref-01","etapa":"RESULTADO","criadaEm":1,"atualizadaEm":2}"""
    private val conversaAntiga = """{"id":"c1","casoId":"ref-01","criadaEm":1,"atualizadaEm":2}"""

    @Test fun sessaoAntigaDeAnaliseSeguePodendoSerLida() {
        val s = Json.decodeFromString<SessaoAnalise>(analiseAntiga)
        assertNull(s.modelo)
        assertNull(s.versaoPrompt)
        assertNull(s.casoReferenciaId)
        assertEquals("s1", s.id)
    }

    @Test fun sessaoAntigaDeConversaSeguePodendoSerLida() {
        val s = Json.decodeFromString<SessaoConversa>(conversaAntiga)
        assertNull(s.modelo)
        assertNull(s.versaoPrompt)
        assertNull(s.casoReferenciaId)
    }

    @Test fun falaAntigaSemFatosReveladosSeguePodendoSerLida() {
        val s =
            Json.decodeFromString<SessaoConversa>(
                """{"id":"c1","casoId":"ref-01","mensagens":[{"id":"m1","autor":"CLIENTE","texto":"Oi.","enviadaEm":1}],"criadaEm":1,"atualizadaEm":2}""",
            )
        assertEquals(emptyList<String>(), s.mensagens.single().fatosRevelados)
    }

    @Test fun procedenciaDaAnaliseViajaNoJson() {
        val s =
            Json
                .decodeFromString<SessaoAnalise>(
                    analiseAntiga,
                ).comProcedencia("gpt-6-luna", "ref-05")
        val volta = Json.decodeFromString<SessaoAnalise>(Json.encodeToString(s))
        assertEquals("gpt-6-luna", volta.modelo)
        assertEquals("ref-05", volta.casoReferenciaId)
        assertEquals(VERSAO_PROMPT_ANALISE, volta.versaoPrompt)
        assertTrue(VERSAO_PROMPT_ANALISE.contains(InvestigadorIa.VERSAO_PROMPT))
        assertTrue(VERSAO_PROMPT_ANALISE.contains(ContraditorIa.VERSAO_PROMPT))
        assertTrue(VERSAO_PROMPT_ANALISE.contains(AvaliadorIa.VERSAO_PROMPT))
    }

    @Test fun procedenciaDaConversaViajaNoJson() {
        val s = Json.decodeFromString<SessaoConversa>(conversaAntiga).comProcedencia("gpt-6-luna")
        val volta = Json.decodeFromString<SessaoConversa>(Json.encodeToString(s))
        assertEquals("gpt-6-luna", volta.modelo)
        assertNull(volta.casoReferenciaId)
        assertEquals(VERSAO_PROMPT_CONVERSA, volta.versaoPrompt)
        assertTrue(VERSAO_PROMPT_CONVERSA.contains(ClienteVirtualIa.VERSAO_PROMPT))
        assertTrue(VERSAO_PROMPT_CONVERSA.contains(AvaliadorConversaIa.VERSAO_PROMPT))
    }

    @Test fun semProcedenciaOJsonNaoGanhaCampos() {
        val json = Json.encodeToString(Json.decodeFromString<SessaoAnalise>(analiseAntiga))
        assertFalse(json.contains("modelo"))
        assertFalse(json.contains("versaoPrompt"))
        assertFalse(json.contains("casoReferenciaId"))
    }

    @Test fun cadaMotorTemVersaoDePromptPropria() {
        val versoes = CenariosLab.versoesDePrompt.map { it.second }
        assertEquals(versoes.size, versoes.toSet().size)
        assertTrue(versoes.all { it.isNotBlank() && it.contains("-v") })
        assertTrue(versoes.contains(MapeadorPontosCegosIa.VERSAO_PROMPT))
    }
}
