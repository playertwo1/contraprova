package contraprova.conversa

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** M14 e M10: citações da conversa, lacuna derivada do comentário e tentativa separada. */
class FeedbackTest {
    @Test fun criterioEMensagemCitadaSeEncontramNosDoisSentidos() {
        val avaliacao =
            AvaliacaoConversa(
                listOf(
                    NotaCriterioConversa(
                        "descoberta",
                        8,
                        "Faltou o destino.",
                        listOf("m1", "m1", "m2"),
                    ),
                    NotaCriterioConversa("escuta", 10, "Acolheu o prazo.", listOf("m2")),
                ),
                18,
                "resumo",
                emptyList(),
                1,
            )
        val vinculos = vinculosConversa(avaliacao)
        assertEquals(listOf("m1", "m2"), mensagensDoCriterio(vinculos, "descoberta"))
        assertEquals(listOf("m2"), mensagensDoCriterio(vinculos, "escuta"))
        assertEquals(listOf("descoberta"), criteriosDaMensagem(vinculos, "m1"))
        assertEquals(listOf("descoberta", "escuta"), criteriosDaMensagem(vinculos, "m2"))
    }

    @Test fun lacunaDaConversaSaiDaJustificativa() {
        val nota =
            NotaCriterioConversa(
                "descoberta",
                8,
                "Faltou o destino do crédito. Isso muda o que dá para sustentar. Que destino o cliente daria ao valor? (Nota ajustada pelo app de 16 para 8: teto.)",
                listOf("m1"),
            )
        val lacuna =
            lacunaDoCriterio(
                nota,
                listOf(CriterioConversa("descoberta", "Descoberta e perguntas", "p", 20)),
            )
        assertEquals("Faltou o destino do crédito.", lacuna.incerto)
        assertEquals("Isso muda o que dá para sustentar.", lacuna.porqueImporta)
        assertEquals("Que destino o cliente daria ao valor?", lacuna.perguntaAlternativa)
    }

    @Test fun repetirAPartirDeNaoAlteraAOriginalECopiaSoAteAMensagem() {
        val mensagens =
            listOf(
                Mensagem("m0", Autor.GERENTE, "Qual o prazo?", 10),
                Mensagem("m1", Autor.CLIENTE, "Uns 40 dias.", 11),
                Mensagem("m2", Autor.GERENTE, "E a margem?", 12),
            )
        val persona =
            PersonaCliente(
                "Ana",
                40,
                "sócia",
                "direta",
                "curta",
                listOf(
                    "caixa",
                ),
                listOf("pressão"),
                listOf("juros"),
                "venda casada",
            )
        val original =
            SessaoConversa(
                id = "orig",
                casoId = "caso",
                persona = persona,
                mensagens = mensagens,
                fatosRevelados = listOf("f1"),
                humor = "irritado",
                encerramento = "encerrou",
                avaliacao =
                    AvaliacaoConversa(
                        listOf(NotaCriterioConversa("descoberta", 8, "j", listOf("m0"))),
                        40,
                        "resumo",
                        emptyList(),
                        9,
                    ),
                criadaEm = 1,
                atualizadaEm = 2,
                modelo = "gpt",
                versaoPrompt = "v",
                casoReferenciaId = "ref-01",
                dicasUsadas = 3,
            )
        val foto =
            original.copy(
                mensagens = original.mensagens.toList(),
                fatosRevelados = original.fatosRevelados.toList(),
            )

        val nova = repetirAPartirDe(original, "m1", "novo", 50)
        assertEquals(foto, original)
        assertEquals("novo", nova!!.id)
        assertEquals("orig", nova.tentativaDe)
        assertEquals(0, nova.dicasUsadas)
        assertEquals(3, original.dicasUsadas)
        assertEquals(listOf("Qual o prazo?", "Uns 40 dias."), nova.mensagens.map { it.texto })
        assertEquals(listOf(Autor.GERENTE, Autor.CLIENTE), nova.mensagens.map { it.autor })
        assertEquals(listOf(10L, 11L), nova.mensagens.map { it.enviadaEm })
        assertTrue(nova.mensagens.map { it.id }.none { it in listOf("m0", "m1", "m2") })
        assertEquals(persona, nova.persona)
        assertEquals("caso", nova.casoId)
        assertEquals("ref-01", nova.casoReferenciaId)
        assertTrue(nova.fatosRevelados.isEmpty())
        assertNull(nova.avaliacao)
        assertNull(nova.encerramento)
        assertEquals(50L, nova.criadaEm)

        assertNull(repetirAPartirDe(original, "nao-existe", "x", 50))

        val trocada = trocarFala(original, "m2", "troca", 60)!!
        assertEquals(listOf("Qual o prazo?", "Uns 40 dias."), trocada.mensagens.map { it.texto })
        assertEquals("orig", trocada.tentativaDe)
        assertTrue(trocarFala(original, "m0", "troca", 60)!!.mensagens.isEmpty())
        assertNull(trocarFala(original, "nao-existe", "x", 50))
        assertEquals(foto, original)
    }

    @Test fun repetirAPartirDeLevaSoOsFatosContadosAteOCorte() {
        val original =
            SessaoConversa(
                id = "orig",
                casoId = "caso",
                mensagens =
                    listOf(
                        Mensagem("m0", Autor.GERENTE, "Qual o prazo?", 10),
                        Mensagem("m1", Autor.CLIENTE, "Uns 40 dias.", 11, listOf("f1")),
                        Mensagem("m2", Autor.GERENTE, "E a margem?", 12),
                        Mensagem("m3", Autor.CLIENTE, "Tenho um galpão.", 13, listOf("f2")),
                    ),
                fatosRevelados = listOf("f1", "f2"),
                criadaEm = 1,
                atualizadaEm = 2,
            )
        val foto = original.copy(mensagens = original.mensagens.toList())

        assertEquals(emptyList<String>(), repetirAPartirDe(original, "m0", "n0", 50)!!.fatosRevelados)
        assertEquals(listOf("f1"), repetirAPartirDe(original, "m1", "n1", 50)!!.fatosRevelados)
        assertEquals(listOf("f1"), repetirAPartirDe(original, "m2", "n2", 50)!!.fatosRevelados)
        assertEquals(listOf("f1", "f2"), repetirAPartirDe(original, "m3", "n3", 50)!!.fatosRevelados)
        assertEquals(foto, original)
    }

    @Test fun repetirUmaRepeticaoMantemOsFatos() {
        val original =
            SessaoConversa(
                id = "orig",
                casoId = "caso",
                mensagens =
                    listOf(
                        Mensagem("m0", Autor.GERENTE, "Qual o prazo?", 10),
                        Mensagem("m1", Autor.CLIENTE, "Uns 40 dias.", 11, listOf("f1")),
                        Mensagem("m2", Autor.GERENTE, "E a margem?", 12),
                        Mensagem("m3", Autor.CLIENTE, "Tenho um galpão.", 13, listOf("f2")),
                    ),
                criadaEm = 1,
                atualizadaEm = 2,
            )
        val primeira = repetirAPartirDe(original, "m3", "n1", 50)!!
        val segunda = repetirAPartirDe(primeira, primeira.mensagens.last().id, "n2", 60)!!
        assertEquals(listOf("f1", "f2"), segunda.fatosRevelados)
    }

    @Test fun conversaSemMarcaPorFalaComecaSemFatos() {
        val original =
            SessaoConversa(
                id = "orig",
                casoId = "caso",
                mensagens =
                    listOf(
                        Mensagem("m0", Autor.GERENTE, "Qual o prazo?", 10),
                        Mensagem("m1", Autor.CLIENTE, "Uns 40 dias.", 11),
                    ),
                fatosRevelados = listOf("f1"),
                criadaEm = 1,
                atualizadaEm = 2,
            )
        assertEquals(emptyList<String>(), repetirAPartirDe(original, "m1", "n1", 50)!!.fatosRevelados)
        assertEquals(listOf("f1"), original.fatosRevelados)
    }

    @Test fun compararNotasMostraOriginalETentativa() {
        val cmp =
            compararNotas(
                AvaliacaoConversa(
                    listOf(NotaCriterioConversa("descoberta", 8, "j", listOf("a"))),
                    40,
                    "",
                    emptyList(),
                    1,
                ),
                AvaliacaoConversa(
                    listOf(
                        NotaCriterioConversa("descoberta", 14, "j", listOf("b")),
                        NotaCriterioConversa("escuta", 9, "j", listOf("b")),
                    ),
                    55,
                    "",
                    emptyList(),
                    2,
                ),
                listOf("descoberta", "escuta"),
            )
        assertEquals(40, cmp.originalTotal)
        assertEquals(55, cmp.tentativaTotal)
        assertEquals(8, cmp.criterios.first { it.criterioId == "descoberta" }.original)
        assertEquals(14, cmp.criterios.first { it.criterioId == "descoberta" }.tentativa)
        assertNull(cmp.criterios.first { it.criterioId == "escuta" }.original)
        assertEquals(9, cmp.criterios.first { it.criterioId == "escuta" }.tentativa)
    }

    @Test fun conversaAntigaNaoTemMarcaDeRepeticao() {
        val sessao =
            Json.decodeFromString<SessaoConversa>(
                """{"id":"c1","casoId":"ref-01","criadaEm":1,"atualizadaEm":2}""",
            )
        assertNull(sessao.tentativaDe)
        assertEquals(0, sessao.dicasUsadas)
    }
}
