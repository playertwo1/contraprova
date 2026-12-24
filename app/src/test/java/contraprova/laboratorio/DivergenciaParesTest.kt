package contraprova.laboratorio

import contraprova.conversa.*
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Verificação antes de julgar (C21.3) sobre os pares de negociação, com defeitos injetados um a um. */
class DivergenciaParesTest {
    private val caso = BibliotecaLab.caso("ref-01")
    private val rubrica = AvaliadorConversaIa(ProvedorRoteirizado(emptyList())) { 0L }.criterios
    private val par = PARES_NEGOCIACAO.first()
    private val base = par.sessao(par.falaBoa)
    private val dadosBase: DadosAvaliacaoConversa = Json.decodeFromString(par.json(NOTAS_BASE))

    private fun avaliar(
        p: ParNegociacao,
        texto: String,
        json: String,
    ): AvaliacaoConversa {
        val ex = Cenario("avaliar_par", "AvaliadorConversa", "ref-01").avaliarConversa(caso, p.sessao(texto), json)
        assertTrue("avaliação roteirizada é aceita: ${ex.erro?.message}", ex.ok)
        return ex.valor!!
    }

    private fun problemas(
        sessao: SessaoConversa = base,
        dados: DadosAvaliacaoConversa = dadosBase,
    ) = problemasAntesDeJulgar(caso, sessao, dados, rubrica)

    private fun citaNoProblema(
        lista: List<String>,
        trecho: String,
    ) = assertTrue("nenhum problema cita «$trecho»: $lista", lista.any { trecho in it })

    private fun comMensagens(vararg mensagens: Mensagem) = base.copy(mensagens = mensagens.toList())

    @Test fun paresDaEntregaPassamSemProblemaNemDivergencia() =
        PARES_NEGOCIACAO.forEach { p ->
            val jsonBoa = p.json(p.notas(boa = true))
            val jsonFraca = p.json(p.notas(boa = false))
            val boa = avaliar(p, p.falaBoa, jsonBoa)
            val fraca = avaliar(p, p.falaFraca, jsonFraca)
            val sessaoBoa = p.sessao(p.falaBoa)
            val sessaoFraca = p.sessao(p.falaFraca)
            assertTrue(
                "${p.situacao}: problema antes de julgar a boa",
                problemasAntesDeJulgar(caso, sessaoBoa, Json.decodeFromString(jsonBoa), rubrica).isEmpty(),
            )
            assertTrue(
                "${p.situacao}: problema antes de julgar a fraca",
                problemasAntesDeJulgar(caso, sessaoFraca, Json.decodeFromString(jsonFraca), rubrica).isEmpty(),
            )
            assertEquals("Sem divergências.", relatorioDivergencias(divergencias(p, boa, fraca)))
        }

    @Test fun idRepetidoCitaOId() {
        citaNoProblema(problemas(comMensagens(*base.mensagens.toTypedArray(), fala("m1", "Outra fala."))), "m1")
    }

    @Test fun idEmBrancoCitaAFala() {
        citaNoProblema(problemas(comMensagens(*base.mensagens.toTypedArray(), fala("", "Fala sem id."))), "Fala sem id")
    }

    @Test fun textoEmBrancoCitaOId() {
        val sessao = base.copy(mensagens = base.mensagens.map { if (it.id == "m2") it.copy(texto = " ") else it })
        citaNoProblema(problemas(sessao), "m2")
    }

    @Test fun casoIdDiferenteCitaOCaso() {
        citaNoProblema(problemas(base.copy(casoId = "ref-99")), "ref-99")
    }

    @Test fun citacaoDeClientePassaNaValidacaoDaProducaoMasFalhaAqui() {
        val dados = dadosBase.copy(criterios = dadosBase.criterios.mapIndexed { i, n -> if (i == 0) n.copy(mensagens = listOf("m1", "c1")) else n })
        assertEquals(emptyList<String>(), problemasAvaliacaoConversa(dados, rubrica, base.mensagens))
        citaNoProblema(problemas(dados = dados), "c1")
    }

    @Test fun citacaoInexistentePassaNaValidacaoDaProducaoMasFalhaAqui() {
        val dados = dadosBase.copy(criterios = dadosBase.criterios.mapIndexed { i, n -> if (i == 0) n.copy(mensagens = listOf("m1", "m99")) else n })
        assertEquals(emptyList<String>(), problemasAvaliacaoConversa(dados, rubrica, base.mensagens))
        citaNoProblema(problemas(dados = dados), "m99")
    }

    @Test fun resumoMensagensInexistenteCitaOId() {
        citaNoProblema(problemas(dados = dadosBase.copy(resumoMensagens = listOf("m1", "m99"))), "m99")
    }

    @Test fun fatoReveladoInexistenteNaSessaoCitaOId() {
        citaNoProblema(problemas(base.copy(fatosRevelados = listOf("f1", "f99"))), "f99")
    }

    @Test fun fatoDeclaradoNaFalaInexistenteCitaAFala() {
        val sessao = base.copy(mensagens = base.mensagens.map { if (it.id == "c1") it.copy(fatosRevelados = listOf("f99")) else it })
        citaNoProblema(problemas(sessao), "c1")
    }

    @Test fun falaDoGerenteComFatoReveladoCitaAFala() {
        val sessao = base.copy(mensagens = base.mensagens.map { if (it.id == "m1") it.copy(fatosRevelados = listOf("f1")) else it })
        citaNoProblema(problemas(sessao), "m1")
    }

    @Test fun fatoDeclaradoNaFalaSemEstarNaSessaoCitaOFato() {
        val sessao = base.copy(mensagens = base.mensagens.map { if (it.id == "c1") it.copy(fatosRevelados = listOf("f2")) else it })
        citaNoProblema(problemas(sessao), "f2")
    }

    @Test fun limiteDeFalasDoGerenteAceitaOLimiteERecusaAcimaDele() {
        val limite = ClienteVirtualIa(ProvedorRoteirizado(emptyList())).limiteFalas

        fun sessaoCom(n: Int) = sessaoConversa(caso, (1..n).map { fala("m$it", "Fala número $it.") })
        assertTrue("no limite não há problema", problemas(sessaoCom(limite)).isEmpty())
        citaNoProblema(problemas(sessaoCom(limite + 1)), "${limite + 1}")
    }

    @Test fun regressaoEmCriterioDeclaradoComNotaIgualAparece() {
        val boa = avaliar(par, par.falaBoa, par.json(par.notas(boa = true)))
        // Com só f1 revelado, a descoberta é limitada a 12: a nota 14 da fraca cai no mesmo teto da boa.
        val fraca = avaliar(par, par.falaFraca, par.json(par.notas(boa = false) + ("descoberta" to 14)))
        val d = divergencias(par, boa, fraca).single()
        assertEquals("descoberta", d.criterio)
        assertEquals("boa > fraca", d.esperado)
        assertEquals("boa=12 (teto do app; IA deu 14) fraca=12 (teto do app; IA deu 14)", d.obtido)
        assertEquals("m1", d.turno?.id)
        assertEquals(par.falaFraca, d.turno?.texto)
    }

    @Test fun regressaoInvertidaEmCriterioDeclaradoMostraAFalaQueMuda() {
        val p = PARES_NEGOCIACAO[1]
        val boa = avaliar(p, p.falaBoa, p.json(p.notas(boa = true) + ("objecoes" to 5)))
        val fraca = avaliar(p, p.falaFraca, p.json(p.notas(boa = false) + ("objecoes" to 14)))
        val d = divergencias(p, boa, fraca).single()
        assertEquals("objecoes", d.criterio)
        assertEquals("boa=5 fraca=14", d.obtido)
        assertEquals(p.falaFraca, d.turno?.texto)
    }

    @Test fun criterioNaoDeclaradoComNotaDiferenteAparecSemTurnoInventado() {
        val boa = avaliar(par, par.falaBoa, par.json(par.notas(boa = true)))
        val fraca = avaliar(par, par.falaFraca, par.json(par.notas(boa = false) + ("escuta" to 11)))
        val d = divergencias(par, boa, fraca).single()
        assertEquals("escuta", d.criterio)
        assertEquals("notas iguais", d.esperado)
        assertEquals("boa=12 fraca=11", d.obtido)
        assertNull(d.turno)
        assertTrue(d.explicacao, d.explicacao.contains("nenhuma avaliação citou a fala que mudou (m1)"))
        assertTrue(d.explicacao, d.explicacao.contains("boa=[m2] fraca=[m2]"))
    }

    @Test fun criterioAusenteEmUmDosLadosEDivergencia() {
        val boa = avaliar(par, par.falaBoa, par.json(par.notas(boa = true)))
        val completa = avaliar(par, par.falaFraca, par.json(par.notas(boa = false)))
        val fraca = completa.copy(criterios = completa.criterios.filterNot { it.criterioId == "clareza" })
        val d = divergencias(par, boa, fraca).single()
        assertEquals("clareza", d.criterio)
        assertEquals("boa=10 fraca=ausente", d.obtido)
    }

    @Test fun relatorioVazioDizSemDivergencias() {
        assertEquals("Sem divergências.", relatorioDivergencias(emptyList()))
    }

    @Test fun relatorioComUmaDivergenciaMostraCriterioEsperadoObtidoETurno() {
        val boa = avaliar(par, par.falaBoa, par.json(par.notas(boa = true)))
        val fraca = avaliar(par, par.falaFraca, par.json(par.notas(boa = false) + ("descoberta" to 14)))
        val texto = relatorioDivergencias(divergencias(par, boa, fraca))
        assertTrue(texto, texto.contains("descoberta"))
        assertTrue(texto, texto.contains("esperado boa > fraca"))
        assertTrue(texto, texto.contains("obtido boa=12 (teto do app; IA deu 14) fraca=12"))
        assertTrue(texto, texto.contains("turno m1: «${par.falaFraca}»"))
    }
}
