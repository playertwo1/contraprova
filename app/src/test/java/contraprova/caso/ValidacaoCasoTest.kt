package contraprova.caso

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidacaoCasoTest {
    @Test fun casoCoerentePassa() {
        val caso = casoQueFecha()
        assertTrue(validarCaso(caso).toString(), validarCaso(caso).isEmpty())
        assertEquals(0.5, coberturaDivida(caso), 0.0001)
        assertEquals(0.2, margemEbitda(caso), 0.0001)
    }

    @Test fun dreIncoerenteFalhaRegraDre() {
        val c = casoQueFecha().copy(dre = casoQueFecha().dre.copy(lucroLiquido = 99_000))
        assertEquals(setOf("dre"), validarCaso(c).map { it.regra }.toSet())
    }

    @Test fun margemForaDaFaixaFalha() {
        val c0 = casoQueFecha()
        val c =
            c0.copy(
                dre =
                    c0.dre.copy(
                        receitaBruta = 200_000,
                        deducoes = 0,
                        receitaLiquida = 200_000,
                        cmv = 0,
                        despesasOperacionais = 0,
                        ebitda = 200_000,
                        lucroLiquido = 185_000,
                    ),
            )
        assertEquals(setOf("margem_ebitda"), validarCaso(c).map { it.regra }.toSet())
    }

    @Test fun balancoQueNaoFechaFalha() {
        val c0 = casoQueFecha()
        val c = c0.copy(balanco = c0.balanco.copy(ativoTotal = 999_000))
        assertEquals(setOf("balanco"), validarCaso(c).map { it.regra }.toSet())
    }

    @Test fun periodoDeCoberturaDiferenteFalha() {
        val c = casoQueFecha().copy(fluxo = casoQueFecha().fluxo.copy(periodo = "6 meses"))
        val falha = validarCaso(c).single()
        assertEquals("cobertura", falha.regra)
        assertTrue(falha.detalhe.contains(casoQueFecha().dre.periodo))
        assertTrue(falha.detalhe.contains("6 meses"))
    }

    @Test fun periodoComEspacoOuCaixaDiferentePassa() {
        val c0 = casoQueFecha()
        val c = c0.copy(fluxo = c0.fluxo.copy(periodo = "  12 meses até 30/09/2026  "))
        assertTrue(validarCaso(c).toString(), validarCaso(c).isEmpty())
    }

    @Test fun margemEbitdaNosLimitesPassaEForaFalha() {
        val c0 = casoQueFecha()
        val noTeto =
            c0.copy(
                dre =
                    c0.dre.copy(
                        cmv = 60_000,
                        despesasOperacionais = 60_000,
                        ebitda = 180_000,
                        lucroLiquido = 165_000,
                    ),
            )
        val noPiso =
            c0.copy(
                dre =
                    c0.dre.copy(
                        cmv = 200_000,
                        despesasOperacionais = 250_000,
                        ebitda = -150_000,
                        lucroLiquido = -165_000,
                    ),
            )
        assertTrue(validarCaso(noTeto).toString(), validarCaso(noTeto).isEmpty())
        assertTrue(validarCaso(noPiso).toString(), validarCaso(noPiso).isEmpty())
        val acima =
            c0.copy(
                dre =
                    c0.dre.copy(
                        cmv = 60_000,
                        despesasOperacionais = 59_999,
                        ebitda = 180_001,
                        lucroLiquido = 165_001,
                    ),
            )
        val abaixo =
            c0.copy(
                dre =
                    c0.dre.copy(
                        cmv = 200_000,
                        despesasOperacionais = 250_001,
                        ebitda = -150_001,
                        lucroLiquido = -165_001,
                    ),
            )
        assertTrue(
            validarCaso(acima).any {
                it.detalhe.contains("-50%") &&
                    it.detalhe.contains("+60%")
            },
        )
        assertTrue(
            validarCaso(abaixo).any {
                it.detalhe.contains("-50%") &&
                    it.detalhe.contains("+60%")
            },
        )
    }

    @Test fun pmrPmpPmeEPrazoRespeitamOsLimitesFechados() {
        val c0 = casoQueFecha()
        assertTrue(
            validarCaso(
                c0.copy(
                    balanco =
                        c0.balanco.copy(
                            prazoMedioRecebimentoDias = 0,
                            prazoMedioPagamentoDias = 365,
                            prazoMedioEstoqueDias = 365,
                        ),
                ),
            ).isEmpty(),
        )
        assertTrue(
            validarCaso(
                c0.copy(pedido = c0.pedido.copy(prazoMeses = 1, carenciaMeses = 0)),
            ).isEmpty(),
        )
        assertTrue(
            validarCaso(
                c0.copy(pedido = c0.pedido.copy(prazoMeses = 120, carenciaMeses = 0)),
            ).isEmpty(),
        )
        assertTrue(
            validarCaso(c0.copy(balanco = c0.balanco.copy(prazoMedioRecebimentoDias = 366))).any {
                it.detalhe.contains("0 e 365")
            },
        )
        assertTrue(
            validarCaso(c0.copy(balanco = c0.balanco.copy(prazoMedioPagamentoDias = -1))).any {
                it.detalhe.contains("0 e 365")
            },
        )
        assertTrue(
            validarCaso(c0.copy(balanco = c0.balanco.copy(prazoMedioEstoqueDias = 366))).any {
                it.detalhe.contains("0 e 365")
            },
        )
        assertTrue(
            validarCaso(c0.copy(pedido = c0.pedido.copy(prazoMeses = 121))).any {
                it.detalhe.contains("1 e 120")
            },
        )
        assertTrue(
            validarCaso(c0.copy(pedido = c0.pedido.copy(prazoMeses = 0, carenciaMeses = 0))).any {
                it.detalhe.contains("1 e 120")
            },
        )
    }

    @Test fun coberturaComServicoMenorQueAtualFalha() {
        val c0 = casoQueFecha()
        val c = c0.copy(fluxo = c0.fluxo.copy(servicoDividaComPedido = 100_000))
        assertTrue(validarCaso(c).any { it.regra == "cobertura" })
    }

    @Test fun servicoAtualDivergenteDaSomaDasParcelasFalha() {
        val c0 = casoQueFecha()
        val c =
            c0.copy(
                fluxo = c0.fluxo.copy(servicoDividaAtual = 250_000, servicoDividaComPedido = 300_000),
            )
        assertEquals(setOf("cobertura"), validarCaso(c).map { it.regra }.toSet())
    }

    @Test fun prazosInvalidosFalham() {
        val c0 = casoQueFecha()
        val c = c0.copy(pedido = c0.pedido.copy(prazoMeses = 12, carenciaMeses = 12))
        assertEquals(setOf("prazos"), validarCaso(c).map { it.regra }.toSet())
    }

    @Test fun carenciaNegativaFalha() {
        val c0 = casoQueFecha()
        val c = c0.copy(pedido = c0.pedido.copy(carenciaMeses = -1))
        assertEquals(setOf("prazos"), validarCaso(c).map { it.regra }.toSet())
    }

    @Test fun carenciaZeroEPermitida() {
        val c0 = casoQueFecha()
        assertTrue(validarCaso(c0.copy(pedido = c0.pedido.copy(carenciaMeses = 0))).isEmpty())
    }

    @Test fun anoDeFundacaoUsaAnoDeReferenciaInjetavel() {
        val c0 = casoQueFecha()
        val c = c0.copy(empresa = c0.empresa.copy(fundadaEm = 2027))
        assertEquals(setOf("prazos"), validarCaso(c, anoReferencia = 2026).map { it.regra }.toSet())
        assertTrue(validarCaso(c, anoReferencia = 2027).isEmpty())
        assertTrue(validarCaso(c, anoReferencia = 2030).isEmpty())
        assertTrue(validarCaso(c, anoReferencia = 2026).single().detalhe.contains("2026"))
    }

    @Test fun anoDeReferenciaPadraoEOAnoAtual() {
        val c0 = casoQueFecha()
        val anoAtual =
            java.util.Calendar
                .getInstance()
                .get(java.util.Calendar.YEAR)
        assertTrue(validarCaso(c0.copy(empresa = c0.empresa.copy(fundadaEm = anoAtual))).isEmpty())
        assertFalse(
            validarCaso(c0.copy(empresa = c0.empresa.copy(fundadaEm = anoAtual + 1))).isEmpty(),
        )
    }

    @Test fun dadosMinimosDeCoerenciaFalham() {
        val c =
            casoQueFecha().copy(
                fatosOcultos = emptyList(),
                pedido = casoQueFecha().pedido.copy(valor = 0),
            )
        assertEquals(setOf("coerencia"), validarCaso(c).map { it.regra }.toSet())
    }

    @Test fun gatilhoVazioEIdDuplicadoFalham() {
        val c0 = casoQueFecha()
        val fato = c0.fatosOcultos.single()
        val c = c0.copy(fatosOcultos = listOf(fato.copy(gatilho = " "), fato))
        assertEquals(setOf("coerencia"), validarCaso(c).map { it.regra }.toSet())
    }

    @Test fun toleranciaRelativaDeUmPorCento() {
        val c0 = casoQueFecha()
        assertTrue(
            validarCaso(c0.copy(dre = c0.dre.copy(receitaBruta = 330_000 + 2_700))).isEmpty(),
        )
        assertFalse(
            validarCaso(c0.copy(dre = c0.dre.copy(receitaBruta = 330_000 + 3_300))).isEmpty(),
        )
    }

    @Test fun serializacaoJsonIdaEVolta() {
        val json = Json { encodeDefaults = true }
        val original = casoQueFecha()
        assertEquals(original, json.decodeFromString<Caso>(json.encodeToString(original)))
    }

    private fun casoQueFecha() =
        Caso(
            id = "caso-001",
            empresa =
                Empresa(
                    "Armazém do Vale",
                    "Armazém do Vale Ltda.",
                    "comércio",
                    "Santa Rita do Passa Quatro/SP",
                    2008,
                    12,
                    "Mercado familiar fictício do interior.",
                ),
            nivel = Nivel.INICIANTE,
            incomum = false,
            pedido = Pedido("Capital de giro", 100_000, 24, "Reforço de estoque", 3),
            dre = Dre("12 meses até 30/09/2026", 330_000, 30_000, 300_000, 150_000, 90_000, 60_000, 10_000, -5_000, 45_000),
            balanco = Balanco("30/09/2026", 200_000, 100_000, 300_000, 80_000, 70_000, 150_000, 300_000, 30, 45, 20),
            fluxo = FluxoCaixa("12 meses até 30/09/2026", 120_000, 120_000, 240_000),
            dividas = listOf(Divida("Cooperativa fictícia", 50_000, 10_000, "30/09/2027")),
            garantias = listOf(Garantia("Recebíveis", "Duplicatas fictícias", 80_000)),
            documentosFaltantes = listOf("Extrato bancário fictício"),
            fatosOcultos =
                listOf(
                    FatoOculto(
                        "fato-1",
                        "Fornecedor principal concentra compras",
                        "Perguntar sobre concentração de fornecedores",
                        "Risco de continuidade",
                    ),
                ),
            criadoEm = 1_797_000_000_000,
        )
}
