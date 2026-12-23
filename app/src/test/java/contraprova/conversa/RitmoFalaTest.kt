package contraprova.conversa

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class RitmoFalaTest {
    @Test fun palavrasPorMinutoFicaNuloEmDitadoDeMenosDeTresSegundos() {
        assertNull(RitmoFala(2_999, 5, 0).palavrasPorMinuto)
        assertEquals(100, RitmoFala(3_000, 5, 0).palavrasPorMinuto)
        assertEquals(133, RitmoFala(45_000, 100, 0).palavrasPorMinuto)
    }

    @Test fun palavrasPorMinutoNaoVaiParaOJson() {
        assertEquals(
            """{"duracaoMs":42000,"palavras":90,"pausas":2}""",
            Json.encodeToString(RitmoFala(42_000, 90, 2)),
        )
    }

    @Test fun falaAntigaSemRitmoContinuaLendo() {
        val antiga = """{"id":"m1","autor":"GERENTE","texto":"Bom dia","enviadaEm":10}"""

        val lida = Json.decodeFromString<Mensagem>(antiga)

        assertNull(lida.ritmo)
        assertEquals("Bom dia", lida.texto)
    }

    @Test fun ritmoIdaEVoltaNoJsonDaFala() {
        val fala = Mensagem("m1", Autor.GERENTE, "Bom dia", 10, ritmo = RitmoFala(4_000, 2, 0))

        assertEquals(fala, Json.decodeFromString<Mensagem>(Json.encodeToString(fala)))
    }

    @Test fun semRitmoTiraODadoDeCadaFalaSemMexerNoResto() {
        val sessao =
            SessaoConversa(
                "s",
                "c",
                mensagens =
                    listOf(
                        Mensagem("g", Autor.GERENTE, "Oi", 1, ritmo = RitmoFala(4_000, 1, 0)),
                        Mensagem("c1", Autor.CLIENTE, "Olá", 2),
                    ),
                criadaEm = 1,
                atualizadaEm = 1,
            )

        assertEquals(
            sessao.copy(mensagens = sessao.mensagens.map { it.copy(ritmo = null) }),
            sessao.semRitmo(),
        )
        assertEquals(RitmoFala(4_000, 1, 0), sessao.mensagens.first().ritmo)
    }

    @Test fun jsonDoPromptOmiteORitmoNuloDaFala() {
        val json = Json.encodeToString(listOf(Mensagem("g", Autor.GERENTE, "Oi", 1)))

        assertFalse(json.contains("ritmo"))
    }

    @Test fun textoRitmoMostraDuracaoPalavrasEPausas() {
        assertEquals(
            "Ritmo: 45 s · 128 palavras por minuto · 2 pausas",
            textoRitmo(RitmoFala(45_000, 96, 2)),
        )
        assertEquals(
            "Ritmo: 45 s · 128 palavras por minuto · 1 pausa",
            textoRitmo(RitmoFala(45_000, 96, 1)),
        )
        assertEquals(
            "Ritmo: 45 s · 128 palavras por minuto · sem pausas",
            textoRitmo(RitmoFala(45_000, 96, 0)),
        )
    }

    @Test fun textoRitmoOmiteAsPalavrasPorMinutoQuandoNaoHaMedia() {
        assertEquals("Ritmo: 2 s · sem pausas", textoRitmo(RitmoFala(2_000, 5, 0)))
    }
}
