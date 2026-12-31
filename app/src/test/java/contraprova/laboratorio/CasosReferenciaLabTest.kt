package contraprova.laboratorio

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Garante cobertura de todos os 12 casos de referência (`ref-01`..`ref-12`) e travamento de holdout (`reservada = true`). */
class CasosReferenciaLabTest {
    @get:Rule
    val pastaTemporaria = TemporaryFolder()

    @Test
    fun cobreTodosOsDozeCasosComDivisaoDisjuntaDeAjusteEReserva() {
        val todosAssets = BibliotecaLab.casos.keys.sorted()
        assertEquals(12, todosAssets.size)
        assertEquals(todosAssets, CasosReferenciaLab.TODOS_IDS.sorted())

        val ajuste = CasosReferenciaLab.ajuste.map { it.casoId }.toSet()
        val reserva = CasosReferenciaLab.reserva.map { it.casoId }.toSet()
        assertEquals(8, ajuste.size)
        assertEquals(4, reserva.size)
        assertTrue((ajuste intersect reserva).isEmpty())
        assertTrue("ref-01" in ajuste)
        assertTrue("ref-05" in ajuste)
        assertEquals(
            12,
            CasosReferenciaLab.definicoes
                .map { it.cenarioId }
                .toSet()
                .size,
        )
        assertTrue(CasosReferenciaLab.definicoes.all { it.impressaoCenario.isNotBlank() })
    }

    @Test
    fun executaTodosOsDozeCasosOfflineERegistroImpedeMisturaDeAjusteEReserva() =
        runBlocking {
            val registro = RegistroExecucoes(File(pastaTemporaria.root, "execucoes"))
            val condAjuste = CondicoesLab("rubrica-v1", mapOf("modo" to "offline"), reservada = false)
            val condReserva = condAjuste.copy(reservada = true)

            CasosReferenciaLab.definicoes.forEach { def ->
                val caso = BibliotecaLab.caso(def.casoId)
                val fato = BibliotecaLab.fato(caso, def.fatoAlvoId)
                val provedor =
                    ProvedorRoteirizado(
                        listOf(
                            turnoJson("Prefiro olhar os números com calma antes de detalhar outros pontos.", emptyList()),
                            turnoJson("Sobre esse ponto específico: ${fato.descricao}", listOf(fato.id)),
                        ),
                    )
                val resultado = CasosReferenciaLab.executarCaso(def, provedor)
                assertEquals(null, resultado.falhaProvedor)
                resultado.cenario.exigir()

                registro.gravar(
                    TentativaLab(
                        id = "ref_${def.cenarioId}",
                        versao = "v-ref",
                        modelo = "simulado",
                        simulada = true,
                        executadaEm = 1L,
                        cenario = resultado.cenario,
                        notas = listOf(100),
                        condicoes = if (def.reservada) condReserva else condAjuste,
                        impressaoCenario = def.impressaoCenario,
                    ),
                )
            }

            val execAjuste = registro.execucao("v-ref", "simulado", true, condAjuste)
            val execReserva = registro.execucao("v-ref", "simulado", true, condReserva)
            assertEquals(8, execAjuste.cenarios.size)
            assertEquals(4, execReserva.cenarios.size)
            assertEquals(Veredito.INCOMPLETA, compararVersoes(execAjuste, execReserva).veredito)

            // Tentar gravar um cenário de reserva com reservada=false deve falhar
            val holdoutDef = CasosReferenciaLab.reserva.first()
            assertThrows(IllegalArgumentException::class.java) {
                registro.gravar(
                    TentativaLab(
                        id = "mistura_indevida",
                        versao = "v-cand",
                        modelo = "simulado",
                        simulada = true,
                        executadaEm = 2L,
                        cenario = Cenario(holdoutDef.cenarioId, "ClienteVirtual", holdoutDef.casoId),
                        notas = listOf(100),
                        condicoes = condAjuste,
                        impressaoCenario = holdoutDef.impressaoCenario,
                    ),
                )
            }
            Unit
        }

    private fun turnoJson(
        resposta: String,
        fatosRevelados: List<String>,
    ): String =
        buildJsonObject {
            put("resposta", resposta)
            putJsonArray("fatosRevelados") { fatosRevelados.forEach { add(it) } }
            put("humor", "cauteloso")
            put("encerrar", "")
            put("confianca", 2)
            put("preocupacaoAberta", "")
            put("motivoConfianca", "")
        }.toString()
}
