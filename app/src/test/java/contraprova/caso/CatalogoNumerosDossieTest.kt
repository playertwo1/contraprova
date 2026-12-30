package contraprova.caso

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogoNumerosDossieTest {
    @Test fun todosOsIdsSaoUnicosEResolvidosParaCasoFicticio() {
        val caso = casoFicticio()
        val numeros = CatalogoNumerosDossie.todos(caso)

        assertTrue(numeros.isNotEmpty())
        val ids = numeros.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
        numeros.forEach { item ->
            assertTrue("ID vazio", item.id.isNotBlank())
            assertTrue("Rótulo vazio em ${item.id}", item.rotulo.isNotBlank())
            assertTrue("Valor vazio em ${item.id}", item.valor.isNotBlank())
            assertTrue("Descrição inválida em ${item.id}", item.descricaoMarcar.startsWith("Marcar "))
        }

        val porId = numeros.associateBy { it.id }
        assertEquals("Marcar 45 dias, estoque parado", porId.getValue("balanco.prazoMedioEstoqueDias").descricaoMarcar)
        assertEquals("31/12/2025", porId.getValue("balanco.prazoMedioEstoqueDias").periodo)
        assertEquals("2025", porId.getValue("dre.ebitda").periodo)
        assertEquals("2025", porId.getValue("fluxo.geracaoOperacional").periodo)
        assertEquals("31/12/2025", porId.getValue("divida.0.saldo").periodo)
        assertEquals("31/12/2025", porId.getValue("divida.1.parcelaMensal").periodo)
        assertEquals("31/12/2025", porId.getValue("garantia.0.valorAvaliado").periodo)
        assertEquals("31/12/2025", porId.getValue("garantia.1.valorAvaliado").periodo)
    }

    private fun casoFicticio() =
        Caso(
            id = "caso-teste-1",
            empresa =
                Empresa(
                    nomeFantasia = "Caixa Certa Embalagens",
                    razaoSocial = "Caixa Certa Embalagens Ltda.",
                    setor = "distribuidora de embalagens",
                    cidadeUf = "Ituverava/SP",
                    fundadaEm = 2011,
                    funcionarios = 22,
                    historia = "Empresa fictícia de embalagens.",
                ),
            nivel = Nivel.INTERMEDIARIO,
            incomum = false,
            pedido = Pedido("Capital de giro", 200_000, 24, "Compra de papel kraft", 3),
            dre = Dre("2025", 4_100_000, 567_200, 3_532_800, 2_200_000, 838_208, 494_592, 60_000, -57_408, 377_184),
            balanco = Balanco("31/12/2025", 920_000, 680_000, 1_600_000, 480_000, 420_000, 700_000, 1_600_000, 38, 52, 45),
            fluxo = FluxoCaixa("2025", 420_774, 156_000, 259_737),
            dividas =
                listOf(
                    Divida("Banco Alfa", 320_000, 8_500, "12/2027"),
                    Divida("Cooperativa Beta", 140_000, 4_500, "06/2028"),
                ),
            garantias =
                listOf(
                    Garantia("Recebíveis", "Duplicatas performadas", 250_000),
                    Garantia("Equipamento", "Máquina corte e vinco", 180_000),
                ),
            documentosFaltantes = listOf("Duplicatas por vencimento", "Posição de estoque"),
            fatosOcultos = listOf(FatoOculto("f1", "Estoque antigo", "Perguntar giro", "Reduz liquidez")),
            criadoEm = 1L,
        )
}
