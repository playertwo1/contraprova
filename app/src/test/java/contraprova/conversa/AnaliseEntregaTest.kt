package contraprova.conversa

import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnaliseEntregaTest {
    @Test
    fun calculaEquilibrioDeFalaComTotaisEPercentuaisQueSomamCem() {
        val sessao =
            sessaoComMensagens(
                Mensagem("g1", Autor.GERENTE, "Como está o capital de giro da empresa hoje?", 1L), // 9 palavras
                Mensagem("c1", Autor.CLIENTE, "Está apertado neste trimestre.", 2L), // 4 palavras
                Mensagem("g2", Autor.GERENTE, "Qual prazo de recebimento vocês têm com os clientes principais?", 3L), // 10 palavras
                Mensagem("c2", Autor.CLIENTE, "Sessenta dias em média, às vezes setenta.", 4L), // 7 palavras
            )

        val resumo = calcularResumoEntrega(sessao)

        assertEquals(19, resumo.palavrasGerente)
        assertEquals(11, resumo.palavrasCliente)
        assertEquals(63, resumo.percentualGerente)
        assertEquals(37, resumo.percentualCliente)
        assertEquals(100, resumo.percentualGerente + resumo.percentualCliente)
    }

    @Test
    fun sessaoVaziaRetornaZerosESemRitmoNemMaiorTurno() {
        val resumo = calcularResumoEntrega(sessaoComMensagens())

        assertEquals(0, resumo.palavrasGerente)
        assertEquals(0, resumo.palavrasCliente)
        assertEquals(0, resumo.percentualGerente)
        assertEquals(0, resumo.percentualCliente)
        assertNull(resumo.ritmoMedioPpm)
        assertEquals(0, resumo.totalVicios)
        assertTrue(resumo.topVicios.isEmpty())
        assertNull(resumo.maiorTurno)
        assertTrue(resumo.entregasPorTurno.isEmpty())
    }

    @Test
    fun detectaViciosPtBrComFronteirasDePalavraSemFalsosPositivos() {
        val textoComVicios =
            "Então, né, tipo assim: aí tá complicado, é... na verdade, tipo, né? " +
                "Mas a taxa está ótima, a saída de caixa do neto típico é boa e não tem benefício oculto."

        val vicios = detectarViciosLinguagem(textoComVicios)
        val mapa = vicios.associate { it.termo to it.ocorrencias }

        assertEquals(2, mapa["né"])
        assertEquals(2, mapa["tipo"])
        assertEquals(1, mapa["então"])
        assertEquals(1, mapa["assim"])
        assertEquals(1, mapa["aí"])
        assertEquals(1, mapa["tá"])
        assertEquals(1, mapa["é..."])
        assertEquals(1, mapa["na verdade"])
        assertEquals(10, vicios.sumOf { it.ocorrencias })

        // Palavras comuns de crédito não devem disparar falsos positivos
        val textoLimpo =
            "A taxa está competitiva, a saída de caixa é previsível, o contrato é típico e o benefício é claro."
        assertTrue(detectarViciosLinguagem(textoLimpo).isEmpty())
    }

    @Test
    fun agregaRitmoPonderadoApenasNosTurnosDitadosComPeloMenosTresSegundos() {
        val sessao =
            sessaoComMensagens(
                // 30 s, 60 palavras -> 120 ppm
                Mensagem("g1", Autor.GERENTE, "Fala ditada um", 1L, ritmo = RitmoFala(30_000L, 60, 1)),
                // 2 s (< 3 s) -> ignorado na média ponderada, mas pausa contabilizada
                Mensagem("g2", Autor.GERENTE, "Oi", 2L, ritmo = RitmoFala(2_000L, 10, 1)),
                // 60 s, 180 palavras -> 180 ppm; média ponderada com g1: (60+180)*60000 / 90000 = 160 ppm
                Mensagem("g3", Autor.GERENTE, "Fala ditada três", 3L, ritmo = RitmoFala(60_000L, 180, 2)),
                // Digitada -> ritmo null
                Mensagem("g4", Autor.GERENTE, "Fala digitada", 4L, ritmo = null),
                // Cliente com ritmo nunca deveria contar
                Mensagem("c1", Autor.CLIENTE, "Resposta do cliente", 5L),
            )

        val resumo = calcularResumoEntrega(sessao)

        assertEquals(160, resumo.ritmoMedioPpm)
        assertEquals(2, resumo.turnosDitadosComRitmo)
        assertEquals(4, resumo.pausasLongas)
    }

    @Test
    fun sessaoApenasDigitadaDeixaRitmoNulo() {
        val sessao =
            sessaoComMensagens(
                Mensagem("g1", Autor.GERENTE, "Qual é a principal necessidade de caixa hoje?", 1L),
                Mensagem("c1", Autor.CLIENTE, "Precisamos cobrir o descasamento de recebíveis.", 2L),
            )

        val resumo = calcularResumoEntrega(sessao)

        assertNull(resumo.ritmoMedioPpm)
        assertEquals(0, resumo.turnosDitadosComRitmo)
    }

    @Test
    fun detectaAlertaDeMonologoAcimaDe120PalavrasOuAcimaDe60Segundos() {
        val exatamente120 = (1..120).joinToString(" ") { "palavra$it" }
        val com121 = (1..121).joinToString(" ") { "palavra$it" }

        // Limite exato: 120 palavras e 60 s -> sem alerta
        val noLimite =
            calcularResumoEntrega(
                sessaoComMensagens(
                    Mensagem("g1", Autor.GERENTE, exatamente120, 1L, ritmo = RitmoFala(60_000L, 120, 0)),
                ),
            )
        assertNotNull(noLimite.maiorTurno)
        assertFalse(noLimite.maiorTurno!!.alertaMonologo)

        // 121 palavras -> dispara alerta
        val porPalavras =
            calcularResumoEntrega(
                sessaoComMensagens(
                    Mensagem("g1", Autor.GERENTE, "Pergunta curta.", 1L),
                    Mensagem("c1", Autor.CLIENTE, "Resposta curta.", 2L),
                    Mensagem("g2", Autor.GERENTE, com121, 3L),
                ),
            )
        val maiorPorPalavras = requireNotNull(porPalavras.maiorTurno)
        assertTrue(maiorPorPalavras.alertaMonologo)
        assertEquals("g2", maiorPorPalavras.mensagemId)
        assertEquals(2, maiorPorPalavras.indiceTurno)
        assertEquals(121, maiorPorPalavras.palavras)

        // 61 segundos com menos de 120 palavras -> dispara alerta
        val porDuracao =
            calcularResumoEntrega(
                sessaoComMensagens(
                    Mensagem("g1", Autor.GERENTE, "Fala pausada porém muito demorada.", 1L, ritmo = RitmoFala(61_000L, 50, 3)),
                ),
            )
        val maiorPorDuracao = requireNotNull(porDuracao.maiorTurno)
        assertTrue(maiorPorDuracao.alertaMonologo)
        assertEquals(61_000L, maiorPorDuracao.duracaoMs)
    }

    @Test
    fun sessaoLegadaSemResumoEntregaDesserializaLimpaECalculaSobDemanda() {
        val jsonLegado =
            """{"id":"s-antiga","casoId":"c1","mensagens":[{"id":"g1","autor":"GERENTE","texto":"Então, né, como está o caixa?","enviadaEm":1},{"id":"c1","autor":"CLIENTE","texto":"Tudo certo.","enviadaEm":2}],"criadaEm":10,"atualizadaEm":20}"""

        val sessao = Json.decodeFromString<SessaoConversa>(jsonLegado)

        assertNull(sessao.resumoEntrega)
        val efetivo = sessao.resumoEntregaEfetivo()
        assertEquals(6, efetivo.palavrasGerente)
        assertEquals(2, efetivo.palavrasCliente)
        assertEquals(2, efetivo.totalVicios)
    }

    @Test
    fun semRitmoRemoveRitmoDasFalasEResumoEntregaENuncaVazaParaPrompt() =
        runBlocking {
            val base =
                sessaoComMensagens(
                    Mensagem("g1", Autor.GERENTE, "Então, né, como está o caixa?", 1L, ritmo = RitmoFala(10_000L, 20, 1)),
                    Mensagem("c1", Autor.CLIENTE, "Está equilibrado.", 2L),
                )
            val comResumo = base.copy(resumoEntrega = calcularResumoEntrega(base))

            val limpa = comResumo.semRitmo()
            assertNull(limpa.resumoEntrega)
            assertTrue(limpa.mensagens.all { it.ritmo == null })
            assertNotNull(comResumo.resumoEntrega)

            var promptCapturado = ""
            val provedor =
                object : ProvedorIa {
                    override suspend fun gerarJson(
                        papel: Papel,
                        prompt: String,
                        schema: String,
                        timeoutSegundos: Long,
                    ): String {
                        promptCapturado = prompt
                        return """{"criterios":[{"criterioId":"descoberta","nota":15,"justificativa":"Boa pergunta.","mensagens":["g1"]},{"criterioId":"escuta","nota":15,"justificativa":"Boa escuta.","mensagens":["g1"]},{"criterioId":"clareza","nota":12,"justificativa":"Claro.","mensagens":["g1"]},{"criterioId":"objecoes","nota":12,"justificativa":"Sereno.","mensagens":["g1"]},{"criterioId":"etica_compliance","nota":14,"justificativa":"Ético.","mensagens":["g1"]},{"criterioId":"proximo_passo","nota":12,"justificativa":"Combinado.","mensagens":["g1"]}],"resumo":"Resumo.","resumoMensagens":["g1"],"comentarios":[]}"""
                    }
                }
            AvaliadorConversaIa(provedor) { 100L }.avaliar(casoSimples(), comResumo)

            assertFalse(promptCapturado.contains("resumoEntrega"))
            assertFalse(promptCapturado.contains("ritmoMedioPpm"))
            assertFalse(promptCapturado.contains("palavrasGerente"))
            assertFalse(promptCapturado.contains("duracaoMs"))
        }

    @Test
    fun idaEVoltaJsonPreservaResumoEntrega() {
        val sessao =
            sessaoComMensagens(
                Mensagem("g1", Autor.GERENTE, "Então, tipo, podemos revisar o prazo?", 1L, ritmo = RitmoFala(5_000L, 6, 0)),
                Mensagem("c1", Autor.CLIENTE, "Sim, vamos revisar.", 2L),
            )
        val comResumo = sessao.copy(resumoEntrega = calcularResumoEntrega(sessao))

        val codificada = Json.encodeToString(comResumo)
        val decodificada = Json.decodeFromString<SessaoConversa>(codificada)

        assertEquals(comResumo, decodificada)
    }

    @Test
    fun comparaEntregaEntreOriginalETentativaEFormataViciosDoTurno() {
        val original =
            calcularResumoEntrega(
                sessaoComMensagens(
                    Mensagem("g1", Autor.GERENTE, "Então, né, tipo, qual o prazo?", 1L, ritmo = RitmoFala(10_000L, 25, 1)),
                    Mensagem("c1", Autor.CLIENTE, "Trinta dias.", 2L),
                ),
            )
        val tentativa =
            calcularResumoEntrega(
                sessaoComMensagens(
                    Mensagem("g1", Autor.GERENTE, "Qual o prazo?", 1L, ritmo = RitmoFala(10_000L, 20, 0)),
                    Mensagem("c1", Autor.CLIENTE, "Trinta dias para recebimento mensal.", 2L),
                ),
            )

        val comp = compararEntrega(original, tentativa)
        assertNotNull(comp)
        comp!!
        assertEquals(original.percentualGerente, comp.percentualGerenteOriginal)
        assertEquals(tentativa.percentualGerente, comp.percentualGerenteTentativa)
        assertEquals(3, comp.totalViciosOriginal)
        assertEquals(0, comp.totalViciosTentativa)
        assertEquals(150, comp.ritmoOriginalPpm)
        assertEquals(120, comp.ritmoTentativaPpm)

        assertEquals("3 vícios: então ×1 · né ×1 · tipo ×1", textoViciosTurno(original.entregasPorTurno.first()))
        assertNull(textoViciosTurno(tentativa.entregasPorTurno.first()))
    }

    private fun sessaoComMensagens(vararg mensagens: Mensagem): SessaoConversa =
        SessaoConversa(
            id = "s-1",
            casoId = "c-1",
            mensagens = mensagens.toList(),
            criadaEm = 1L,
            atualizadaEm = 1L,
        )

    private fun casoSimples(): Caso =
        Caso(
            "c-1",
            Empresa("Ficticia", "Ficticia LTDA", "servicos", "Cidade/BR", 2000, 5, "Empresa ficticia"),
            Nivel.INICIANTE,
            false,
            Pedido("capital", 1000, 12, "caixa", 0),
            Dre("2025", 10000, 0, 10000, 5000, 2000, 3000, 0, 0, 3000),
            Balanco("2025", 1, 1, 2, 1, 0, 1, 2, 30, 20, 0),
            FluxoCaixa("2025", 3000, 0, 0),
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            1,
        )
}
