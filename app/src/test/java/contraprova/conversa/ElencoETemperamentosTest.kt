package contraprova.conversa

import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.validarSchemaEstritoCompartilhado
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.text.Normalizer

@OptIn(ExperimentalCoroutinesApi::class)
class ElencoETemperamentosTest {
    private class ProvedorFalso(
        var saida: String,
    ) : ProvedorIa {
        var promptCapturado: String = ""
        var schemaCapturado: String = ""

        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ): String {
            promptCapturado = prompt
            schemaCapturado = schema
            return saida
        }
    }

    @Test fun elencoTemSeisClientesComIdsUnicosECamposCompletos() {
        val idsEsperados =
            setOf(
                "carlos_padaria",
                "juliana_mei",
                "renata_clinica",
                "marcos_distribuidora",
                "bruno_ecommerce",
                "fatima_restaurante",
            )
        assertEquals(6, ELENCO_CLIENTES.size)
        assertEquals(idsEsperados, ELENCO_CLIENTES.map { it.id }.toSet())
        assertEquals(6, ELENCO_CLIENTES.map { it.persona.nome }.toSet().size)

        ELENCO_CLIENTES.forEach { item ->
            val p = item.persona
            assertTrue("${item.id}: empresa vazia", item.empresa.isNotBlank())
            assertTrue("${item.id}: setor vazio", item.setor.isNotBlank())
            assertTrue("${item.id}: porte vazio", item.porte.isNotBlank())
            assertTrue("${item.id}: bancoAtual vazio", item.bancoAtual.isNotBlank())
            assertNotNull("${item.id}: clienteElenco falhou", clienteElenco(item.id))

            assertTrue("${item.id}: historia vazia", p.historia.isNotBlank())
            assertTrue("${item.id}: crencas deve ter 2..3", p.crencas.size in 2..3)
            assertTrue("${item.id}: sabe deve ter 3+", p.sabe.size >= 3)
            assertTrue("${item.id}: naoSabe deve ter 2+", p.naoSabe.size >= 2)
            assertTrue("${item.id}: pessoasEmVolta deve ter 1..2", p.pessoasEmVolta.size in 1..2)
            assertTrue("${item.id}: quandoConfia vazia", p.quandoConfia.isNotBlank())
            assertTrue("${item.id}: quandoDesconfia vazia", p.quandoDesconfia.isNotBlank())
            assertTrue("${item.id}: aberturaTipica vazia", p.aberturaTipica.isNotBlank())
            assertTrue("${item.id}: exemplosFala deve ter 3..4", p.exemplosFala.size in 3..4)
            assertTrue("${item.id}: exemplosFala com texto em branco", p.exemplosFala.none { it.gerente.isBlank() || it.cliente.isBlank() })
            assertNotNull("${item.id}: temperamento fora do mapa", fragmentoTemperamento(p.temperamento))
        }

        val carlos = clienteElenco("carlos_padaria")!!.persona
        val carlosNaoSabe = carlos.naoSabe.joinToString(" ").lowercase()
        assertTrue(carlosNaoSabe.contains("ebitda"))
        assertTrue(carlosNaoSabe.contains("cet"))

        val marcos = clienteElenco("marcos_distribuidora")!!.persona
        val marcosSabe = marcos.sabe.joinToString(" ").lowercase()
        val marcosNaoSabe = marcos.naoSabe.joinToString(" ").lowercase()
        assertTrue(marcosSabe.contains("cet"))
        assertTrue(marcosSabe.contains("spread"))
        assertTrue(marcosNaoSabe.contains("varejo"))
    }

    @Test fun elencoEFragmentosSemOfensasNemEstereotipos() {
        val termosProibidos =
            listOf(
                "idiota",
                "burro",
                "imbecil",
                "incompetente",
                "xingar",
                "insultar",
                "ofender",
                "por ser mulher",
                "por ser homem",
                "por ser velho",
                "por ser idoso",
                "por ser jovem",
                "coisa de velho",
                "coisa de mulher",
            )
        val textosElenco =
            ELENCO_CLIENTES.flatMap { item ->
                val p = item.persona
                listOf(
                    p.temperamento,
                    p.estiloFala,
                    p.naoAceita,
                    p.historia,
                    p.quandoConfia,
                    p.quandoDesconfia,
                    p.aberturaTipica,
                ) + p.prioridades + p.irritaCom + p.objecoes + p.crencas + p.sabe + p.naoSabe + p.pessoasEmVolta +
                    p.exemplosFala.flatMap { listOf(it.gerente, it.cliente) }
            }
        val textosFragmentos =
            FRAGMENTOS_TEMPERAMENTO.values.flatMap { f ->
                listOf(f.nome, f.resumo, f.quandoConfia, f.quandoDesconfia, f.comportamento) + f.crencas
            }
        (textosElenco + textosFragmentos).forEach { texto ->
            val normalizado = normalizar(texto)
            termosProibidos.forEach { proibido ->
                assertTrue(
                    "Termo proibido '$proibido' encontrado em: $texto",
                    !normalizado.contains(normalizar(proibido)),
                )
            }
        }
    }

    @Test fun exemplosFalaNaoContemFatosOcultosDosCasosReferencia() {
        val dir =
            listOf(
                File("app/src/main/assets/casos-referencia"),
                File("src/main/assets/casos-referencia"),
            ).firstOrNull { it.isDirectory }
        assertNotNull("Diretório casos-referencia não encontrado", dir)
        val json = Json { ignoreUnknownKeys = true }
        val arquivos = dir!!.listFiles { f -> f.name.endsWith(".caso.json") }.orEmpty()
        assertTrue("Nenhum caso de referência encontrado", arquivos.isNotEmpty())
        val descricoesFatos =
            arquivos.flatMap { arquivo ->
                val caso = json.decodeFromString<Caso>(arquivo.readText(Charsets.UTF_8))
                caso.fatosOcultos.map { normalizar(it.descricao) }.filter { it.length >= 16 }
            }
        assertTrue(descricoesFatos.isNotEmpty())

        ELENCO_CLIENTES.forEach { item ->
            item.persona.exemplosFala.forEach { par ->
                val falaCliente = normalizar(par.cliente)
                val falaGerente = normalizar(par.gerente)
                descricoesFatos.forEach { fato ->
                    assertTrue(
                        "Fato oculto vazado na fala de ${item.id}: $fato",
                        !falaCliente.contains(fato) && !falaGerente.contains(fato),
                    )
                }
            }
        }
    }

    @Test fun fragmentosCobremTodosOsTemperamentos() {
        assertEquals(TEMPERAMENTOS_PERSONA.toSet(), FRAGMENTOS_TEMPERAMENTO.keys)
        TEMPERAMENTOS_PERSONA.forEach { nome ->
            val frag = fragmentoTemperamento(nome)
            assertNotNull("Fragmento ausente para $nome", frag)
            assertTrue(frag!!.resumo.isNotBlank())
            assertTrue(frag.crencas.isNotEmpty())
            assertTrue(frag.crencas.none(String::isBlank))
            assertTrue(frag.quandoConfia.isNotBlank())
            assertTrue(frag.quandoDesconfia.isNotBlank())
            assertTrue(frag.comportamento.isNotBlank())
        }
        assertEquals("Cético", fragmentoTemperamento("  cético ")?.nome)
        assertNull(fragmentoTemperamento("Inexistente"))
        assertNull(fragmentoTemperamento("   "))
    }

    @Test fun geradorInjetaFragmentoEAntirrepeticaoEAceitaJsonAntigoDe9Campos() =
        runBlocking {
            val jsonAntigo9Campos =
                """{"nome":"João Fictício","idade":40,"cargo":"Sócio","temperamento":"Cético","estiloFala":"Objetivo e direto. \"Me mostra a conta.\"","prioridades":["Caixa"],"irritaCom":["Rodeio"],"objecoes":["Taxa alta","Prazo curto"],"naoAceita":"Pacote casado"}"""
            val provedor = ProvedorFalso(jsonAntigo9Campos)
            val recentes =
                (1..6).map { idx ->
                    personaBase(
                        nome = "Persona Antiga $idx",
                        crenca = "Crença antiga $idx",
                        abertura = "Abertura antiga $idx",
                    )
                }
            val gerada =
                GeradorPersonaIa(provedor).gerar(
                    caso(),
                    ParametrosPersona(
                        temperamento = "Cético",
                        objecaoPersonalizada = "garantia real",
                        personasRecentes = recentes,
                    ),
                )
            assertEquals("João Fictício", gerada.nome)
            assertTrue(gerada.crencas.isEmpty())
            validarSchemaEstritoCompartilhado(Json.parseToJsonElement(provedor.schemaCapturado))

            val fragCetico = fragmentoTemperamento("Cético")!!
            assertTrue(provedor.promptCapturado.contains(fragCetico.resumo))
            assertTrue(provedor.promptCapturado.contains(fragCetico.comportamento))
            assertTrue(provedor.promptCapturado.contains(fragCetico.quandoConfia))
            assertTrue(provedor.promptCapturado.contains(fragCetico.quandoDesconfia))
            assertTrue(provedor.promptCapturado.contains("garantia real"))

            // Apenas as 5 últimas devem entrar na antirrepetição.
            assertTrue(!provedor.promptCapturado.contains("Persona Antiga 1"))
            (2..6).forEach { idx ->
                assertTrue(provedor.promptCapturado.contains("Persona Antiga $idx"))
                assertTrue(provedor.promptCapturado.contains("Crença antiga $idx"))
                assertTrue(provedor.promptCapturado.contains("Abertura antiga $idx"))
            }
        }

    @Test fun geradorRejeitaCampoNovoComStringEmBranco() =
        runBlocking {
            val jsonInvalido =
                """{"nome":"João Fictício","idade":40,"cargo":"Sócio","temperamento":"Cético","estiloFala":"Objetivo.","prioridades":["Caixa"],"irritaCom":["Rodeio"],"objecoes":["Taxa alta"],"naoAceita":"Pacote casado","crencas":[""]}"""
            val falhou =
                try {
                    GeradorPersonaIa(ProvedorFalso(jsonInvalido)).gerar(caso())
                    false
                } catch (_: ErroIa) {
                    true
                }
            assertTrue(falhou)
        }

    @Test fun personaViewModelEnviaCincoPersonasMaisRecentesDoArquivo() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            Dispatchers.setMain(dispatcher)
            try {
                val sessoesAntigas =
                    (1..6).map { idx ->
                        SessaoConversa(
                            id = "s-$idx",
                            casoId = "caso-$idx",
                            persona = personaBase("Antiga $idx", "Crença $idx", "Abertura $idx"),
                            criadaEm = idx.toLong(),
                            atualizadaEm = idx.toLong() * 10L,
                        )
                    }
                val inicial =
                    SessaoConversa(
                        id = "s-atual",
                        casoId = "caso-atual",
                        persona = null,
                        criadaEm = 1L,
                        atualizadaEm = 1L,
                    )
                val arquivo = ArquivoEmMemoria(sessoesAntigas + inicial)
                var recebido: ParametrosPersona? = null
                val gerador =
                    object : GeradorPersona {
                        override suspend fun gerar(caso: Caso): PersonaCliente = personaBase("Nova", "C", "A")

                        override suspend fun gerar(
                            caso: Caso,
                            parametros: ParametrosPersona,
                        ): PersonaCliente {
                            recebido = parametros
                            return personaBase("Nova", "C", "A")
                        }
                    }
                val vm = PersonaViewModel(caso(), inicial, gerador, arquivo)
                vm.gerar()
                advanceUntilIdle()
                assertNotNull(recebido)
                assertEquals(
                    listOf("Antiga 6", "Antiga 5", "Antiga 4", "Antiga 3", "Antiga 2"),
                    recebido!!.personasRecentes.map { it.nome },
                )
            } finally {
                Dispatchers.resetMain()
            }
        }

    @Test fun geradorAutomaticoIncluiFragmentosERejeitaPersonaRepetida() =
        runBlocking {
            val prompts = mutableListOf<String>()
            var chamada = 0
            val provedor =
                object : ProvedorIa {
                    override suspend fun gerarJson(
                        papel: Papel,
                        prompt: String,
                        schema: String,
                        timeoutSegundos: Long,
                    ): String {
                        prompts += prompt
                        chamada++
                        return if (chamada == 1) {
                            """{"nome":"Repetida 1","idade":45,"cargo":"Sócia","temperamento":"Cético","estiloFala":"Direto.","prioridades":["Caixa"],"irritaCom":["Pressa"],"objecoes":["Taxa"],"naoAceita":"Pacote"}"""
                        } else {
                            """{"nome":"Inédita Nova","idade":39,"cargo":"Sócia","temperamento":"Cauteloso","estiloFala":"Calma.","prioridades":["Prazo"],"irritaCom":["Rodeio"],"objecoes":["Garantia"],"naoAceita":"Promessa vaga"}"""
                        }
                    }
                }
            val gerada =
                GeradorPersonaIa(provedor).gerar(
                    caso(),
                    ParametrosPersona(personasRecentes = listOf(personaBase("Repetida 1", "Crença X", "Oi"))),
                )
            assertEquals("Inédita Nova", gerada.nome)
            assertEquals(2, prompts.size)
            assertTrue(prompts[0].contains("JEITOS-BASE DISPONÍVEIS"))
            assertTrue(prompts[1].contains("A TENTATIVA ANTERIOR FOI REJEITADA"))
        }

    private class ArquivoEmMemoria(
        sessoes: List<SessaoConversa>,
    ) : ArquivoConversas {
        private val mapa = sessoes.associateByTo(linkedMapOf()) { it.id }

        override suspend fun salvar(sessao: SessaoConversa) {
            mapa[sessao.id] = sessao
        }

        override suspend fun buscar(id: String): SessaoConversa? = mapa[id]

        override suspend fun listar(): List<SessaoConversa> = mapa.values.toList()

        override suspend fun doCaso(casoId: String): SessaoConversa? = mapa.values.lastOrNull { it.casoId == casoId }
    }

    private fun normalizar(texto: String): String =
        Normalizer
            .normalize(texto.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun personaBase(
        nome: String,
        crenca: String,
        abertura: String,
    ) = PersonaCliente(
        nome = nome,
        idade = 40,
        cargo = "Sócio",
        temperamento = "Cético",
        estiloFala = "Objetivo.",
        prioridades = listOf("Caixa"),
        irritaCom = listOf("Rodeio"),
        objecoes = listOf("Taxa alta"),
        naoAceita = "Pacote casado",
        crencas = listOf(crenca),
        aberturaTipica = abertura,
    )

    private fun caso() =
        Caso(
            "caso-1",
            Empresa("Fictícia", "Fictícia LTDA", "comércio", "Cidade/BR", 2010, 8, "Empresa fictícia"),
            Nivel.INICIANTE,
            false,
            Pedido("capital", 50000, 12, "giro", 0),
            Dre("2025", 100000, 0, 100000, 60000, 20000, 20000, 0, 0, 20000),
            Balanco("2025", 10, 10, 20, 10, 0, 10, 20, 30, 20, 0),
            FluxoCaixa("2025", 15000, 0, 0),
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            1,
        )
}
