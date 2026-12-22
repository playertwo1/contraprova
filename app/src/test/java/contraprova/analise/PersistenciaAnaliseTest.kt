package contraprova.analise

import contraprova.ia.AvisoCotaRecente
import contraprova.ia.LeitorRegistroCota
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class PersistenciaAnaliseTest {
    @Test fun sessaoSerializaEVoltaCompleta() {
        val original =
            SessaoAnalise(
                "s",
                "c",
                Etapa.DECISAO,
                listOf(Pergunta("p", "q", "r", listOf("f"), 10)),
                listOf(Nota("n", TipoNota.HIPOTESE, "texto", listOf("p"), 11)),
                Decisao(OpcaoDecisao.APROVAR, "justificativa longa suficiente", emptyList(), 87),
                criadaEm = 1,
                atualizadaEm = 12,
            )
        assertEquals(original, Json.decodeFromString<SessaoAnalise>(Json.encodeToString(original)))
    }

    @Test fun avisoUsaRelogioEExpiraEmSeisHoras() =
        runBlocking {
            val registro =
                object : LeitorRegistroCota {
                    override fun ultimaFalhaCota() = 1_000L
                }
            var agora = 1_000L + 6 * 60 * 60 * 1000L - 1
            val aviso = AvisoCotaRecente(registro, { agora })
            assertEquals(AvisoCotaRecente.MENSAGEM, aviso.aviso())
            agora++
            assertNull(aviso.aviso())
        }
}
