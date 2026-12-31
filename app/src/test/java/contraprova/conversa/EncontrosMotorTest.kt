package contraprova.conversa

import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FatoOculto
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.validarSchemaEstritoCompartilhado
import contraprova.normalizarAlfanumerico
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EncontrosMotorTest {
    private class ProvedorCaptor(
        private val saida: String,
    ) : ProvedorIa {
        val prompts = mutableListOf<String>()
        val schemas = mutableListOf<String>()

        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ): String {
            prompts += prompt
            schemas += schema
            return saida
        }
    }

    private class ClienteVirtualNoOp : ClienteVirtual {
        override val limiteFalas: Int = 12

        override suspend fun responder(
            caso: Caso,
            sessao: SessaoConversa,
            texto: String,
        ): TurnoCliente = TurnoCliente("Certo.", emptyList(), "neutro")
    }

    private class ArquivoMemoria : ArquivoConversas {
        private val mapa = mutableMapOf<String, SessaoConversa>()

        override suspend fun salvar(sessao: SessaoConversa) {
            mapa[sessao.id] = sessao
        }

        override suspend fun buscar(id: String): SessaoConversa? = mapa[id]

        override suspend fun listar(): List<SessaoConversa> = mapa.values.toList()

        override suspend fun doCaso(casoId: String): SessaoConversa? = mapa.values.firstOrNull { it.casoId == casoId }
    }

    @Test
    fun catalogoC24_2_possuiElencoESituacoesCompletosComIdsUnicos() {
        assertTrue(VERSAO_CONTEUDO_ENCONTROS >= 2)
        assertEquals(6, ELENCO_CLIENTES.size)
        assertEquals(9, SITUACOES_ENCONTRO.size)

        val idsClientes = ELENCO_CLIENTES.map { it.id }
        assertEquals(idsClientes.size, idsClientes.toSet().size)
        ELENCO_CLIENTES.forEach { cliente ->
            assertTrue(cliente.id.isNotBlank())
            assertTrue(cliente.empresa.isNotBlank())
            assertTrue(cliente.setor.isNotBlank())
            assertTrue(cliente.porte.isNotBlank())
            assertTrue(cliente.bancoAtual.isNotBlank())
            assertEquals("Objeções esperadas para ${cliente.id}", 3, cliente.persona.objecoes.size)
        }

        val idsSituacoes = SITUACOES_ENCONTRO.map { it.id }
        assertEquals(idsSituacoes.size, idsSituacoes.toSet().size)
        SITUACOES_ENCONTRO.forEach { situacao ->
            assertTrue(situacao.nome.isNotBlank())
            assertTrue(situacao.contexto.isNotBlank())
            assertTrue("Missão vazia em ${situacao.id}", situacao.missao.isNotBlank())
            assertTrue("Critério de sucesso vazio em ${situacao.id}", situacao.sucesso.isNotBlank())
            assertEquals("Objeções em ${situacao.id}", 3, situacao.objecoes.size)
            assertEquals(
                "IDs de objeção duplicados em ${situacao.id}",
                situacao.objecoes.size,
                situacao.objecoes
                    .map { it.id }
                    .toSet()
                    .size,
            )
            assertTrue("Fatos ocultos vazios em ${situacao.id}", situacao.fatosOcultos.isNotEmpty())
            assertEquals(
                "IDs de fato duplicados em ${situacao.id}",
                situacao.fatosOcultos.size,
                situacao.fatosOcultos
                    .map { it.id }
                    .toSet()
                    .size,
            )
            situacao.fatosOcultos.forEach { fato ->
                assertTrue("Descrição vazia em ${situacao.id}.${fato.id}", fato.descricao.isNotBlank())
                assertTrue("Gatilho vazio em ${situacao.id}.${fato.id}", fato.gatilho.isNotBlank())
            }
        }
    }

    @Test
    fun paresProibidosC24_3_saoValidosEExplicados() {
        assertEquals(9, PARES_PROIBIDOS_ENCONTRO.size)
        val idsClientes = ELENCO_CLIENTES.map { it.id }.toSet()
        val idsSituacoes = SITUACOES_ENCONTRO.map { it.id }.toSet()

        PARES_PROIBIDOS_ENCONTRO.forEach { (par, motivo) ->
            val (clienteId, situacaoId) = par
            assertTrue("Cliente inexistente: $clienteId", clienteId in idsClientes)
            assertTrue("Situação inexistente: $situacaoId", situacaoId in idsSituacoes)
            assertFalse(parEncontroPermitido(clienteId, situacaoId))
            assertEquals(motivo, motivoParProibido(clienteId, situacaoId))
            assertTrue("Motivo vazio para $par", motivo.isNotBlank())
        }

        assertFalse(parEncontroPermitido("juliana_mei", "abordagem_consultiva"))
        assertFalse(parEncontroPermitido("juliana_mei", "falta_interesse"))
        assertFalse(parEncontroPermitido("juliana_mei", "concorrencia"))
        assertFalse(parEncontroPermitido("bruno_ecommerce", "pos_venda"))

        val fatoConcorrenciaF3 = situacaoEncontro("concorrencia")!!.fatosOcultos.first { it.id == "f3" }
        val fatoFaltaInteresseF2 = situacaoEncontro("falta_interesse")!!.fatosOcultos.first { it.id == "f2" }
        assertFalse(normalizarAlfanumerico(fatoConcorrenciaF3.descricao).contains("socio"))
        assertFalse(normalizarAlfanumerico(fatoFaltaInteresseF2.descricao).contains("socio"))

        assertTrue(parEncontroPermitido("carlos_padaria", "objecao_taxa"))
        assertNull(motivoParProibido("carlos_padaria", "objecao_taxa"))
    }

    @Test
    fun aberturasC24_9_naoRepetemENaoVazamFatosOcultos() {
        val todosFatos = SITUACOES_ENCONTRO.flatMap { it.fatosOcultos }
        val direcoes = SITUACOES_ENCONTRO.map { it.quemFalaPrimeiro }.toSet()
        assertEquals(setOf(Autor.CLIENTE, Autor.GERENTE), direcoes)

        ELENCO_CLIENTES.forEach { cliente ->
            assertEquals("Aberturas de ${cliente.id}", 3, cliente.aberturas.size)
            assertEquals(
                "Aberturas repetidas em ${cliente.id}",
                3,
                cliente.aberturas
                    .map(::normalizarAlfanumerico)
                    .toSet()
                    .size,
            )

            // Em encontros seguidos, nunca repete o ultimoIndiceUsado.
            for (ultimo in cliente.aberturas.indices) {
                for (semente in 0..5) {
                    val (proximo, texto) = escolherProximaAbertura(cliente, ultimo, semente)
                    assertNotEquals("Repetiu índice $ultimo para ${cliente.id}", ultimo, proximo)
                    assertEquals(cliente.aberturas[proximo], texto)
                }
            }

            // Nenhuma abertura contém descrição ou gatilho literal de fato oculto.
            cliente.aberturas.forEach { abertura ->
                val norm = normalizarAlfanumerico(abertura)
                todosFatos.forEach { fato ->
                    val desc = normalizarAlfanumerico(fato.descricao)
                    val gatilho = normalizarAlfanumerico(fato.gatilho)
                    assertFalse(
                        "Abertura de ${cliente.id} vazou fato ${fato.id}",
                        desc.length >= 12 && desc in norm,
                    )
                    assertFalse(
                        "Abertura de ${cliente.id} vazou gatilho ${fato.id}",
                        gatilho.length >= 12 && gatilho in norm,
                    )
                }
            }
        }
    }

    @Test
    fun clienteVirtualEncontroEnviaSituacaoSemDossieECasoMantemDossie() =
        runBlocking {
            val cliente = ELENCO_CLIENTES.first { it.id == "carlos_padaria" }
            val situacaoGerentePrimeiro = SITUACOES_ENCONTRO.first { it.id == "relacionamento_inicial" }
            val casoEncontro = casoSinteticoParaEncontro(cliente, situacaoGerentePrimeiro, nivelEncontro = 2)
            val provedorEncontro =
                ProvedorCaptor(
                    """{"resposta":"Tenho uns minutos antes do forno, me diz o que trouxe.","fatosRevelados":[],"humor":"cauteloso","encerrar":"","confianca":2,"preocupacaoAberta":"","motivoConfianca":""}""",
                )
            val sessaoEncontro =
                SessaoConversa(
                    id = "enc-1",
                    casoId = casoEncontro.id,
                    persona = cliente.persona,
                    mensagens = listOf(Mensagem("g1", Autor.GERENTE, "Bom dia, Carlos!", 1L)),
                    criadaEm = 1L,
                    atualizadaEm = 1L,
                    origem = OrigemConversa.ENCONTRO,
                    clienteId = cliente.id,
                    situacaoId = situacaoGerentePrimeiro.id,
                    nivelEncontro = 2,
                    versaoConteudo = VERSAO_CONTEUDO_ENCONTROS,
                    treinadorLigado = false,
                    aberturaIndice = 1,
                )

            ClienteVirtualIa(provedorEncontro).responder(casoEncontro, sessaoEncontro, "Bom dia, Carlos!")
            val promptEncontro = provedorEncontro.prompts.single()
            assertTrue(promptEncontro.contains("SITUAÇÃO DO ENCONTRO:"))
            assertFalse(promptEncontro.contains("DOSSIÊ: {"))
            assertFalse(promptEncontro.contains("\"dre\""))
            assertFalse(promptEncontro.contains("\"balanco\""))
            assertTrue(promptEncontro.contains(situacaoGerentePrimeiro.nome))
            assertTrue(promptEncontro.contains(cliente.empresa))
            assertTrue(promptEncontro.contains(cliente.aberturas[1]))

            val casoNormal = casoDeCreditoTeste()
            val provedorCaso =
                ProvedorCaptor(
                    """{"resposta":"Entendi, pode explicar melhor o prazo?","fatosRevelados":[],"humor":"neutro","encerrar":"","confianca":2,"preocupacaoAberta":"","motivoConfianca":""}""",
                )
            val sessaoCaso =
                SessaoConversa(
                    id = "caso-1",
                    casoId = casoNormal.id,
                    persona = cliente.persona,
                    mensagens = listOf(Mensagem("g1", Autor.GERENTE, "Olá!", 1L)),
                    criadaEm = 1L,
                    atualizadaEm = 1L,
                    origem = OrigemConversa.CASO,
                )

            ClienteVirtualIa(provedorCaso).responder(casoNormal, sessaoCaso, "Olá!")
            val promptCaso = provedorCaso.prompts.single()
            assertTrue(promptCaso.contains("DOSSIÊ: "))
            assertFalse(promptCaso.contains("SITUAÇÃO DO ENCONTRO:"))
        }

    @Test
    fun avaliadorEncontroPreencheMissaoSemAlterarNotaESemVazarEstadoMental() =
        runBlocking {
            val cliente = ELENCO_CLIENTES.first { it.id == "carlos_padaria" }
            val situacao = SITUACOES_ENCONTRO.first { it.id == "objecao_taxa" }
            val casoEncontro = casoSinteticoParaEncontro(cliente, situacao, nivelEncontro = 2)
            val sessao =
                SessaoConversa(
                    id = "enc-av-1",
                    casoId = casoEncontro.id,
                    persona = cliente.persona,
                    mensagens =
                        listOf(
                            Mensagem("g1", Autor.GERENTE, "Quanto você paga hoje além da taxa de crédito?", 1L),
                            Mensagem("c1", Autor.CLIENTE, "Payout em D+30 aperta meu caixa.", 2L, humor = "cauteloso", confiancaApos = 3),
                            Mensagem("g2", Autor.GERENTE, "Podemos fazer uma simulação comparativa com seus números?", 3L),
                        ),
                    fatosRevelados = listOf("f1", "f2", "f3", "f4"),
                    humor = "aberto",
                    estadoMental = EstadoMentalCliente(confianca = 3, emocao = "aberto", preocupacaoAberta = "taxa"),
                    criadaEm = 1L,
                    atualizadaEm = 3L,
                    origem = OrigemConversa.ENCONTRO,
                    clienteId = cliente.id,
                    situacaoId = situacao.id,
                    nivelEncontro = 2,
                    versaoConteudo = VERSAO_CONTEUDO_ENCONTROS,
                )

            val jsonResposta =
                """
                {
                    "criterios":[
                        {"criterioId":"descoberta","nota":16,"justificativa":"Boas perguntas de contexto.","mensagens":["g1"]},
                        {"criterioId":"escuta","nota":15,"justificativa":"Acolheu o ponto do caixa.","mensagens":["g2"]},
                        {"criterioId":"clareza","nota":12,"justificativa":"Explicou direto ao ponto.","mensagens":["g2"]},
                        {"criterioId":"objecoes","nota":11,"justificativa":"Respondeu sem pressionar.","mensagens":["g2"]},
                        {"criterioId":"etica_compliance","nota":13,"justificativa":"Postura transparente.","mensagens":["g2"]},
                        {"criterioId":"proximo_passo","nota":12,"justificativa":"Propôs simulação concreta.","mensagens":["g2"]}
                    ],
                    "resumo":"Boa condução consultiva.",
                    "resumoMensagens":["g1","g2"],
                    "comentarios":[
                        {"mensagemId":"g2","tipo":"PONTO_FORTE","texto":"Boa proposta de simulação.","reescrita":""}
                    ],
                    "missaoCumprida":true,
                    "justificativaMissao":"Você propôs uma simulação comparativa com os números reais do cliente."
                }
                """.trimIndent()

            val provedor = ProvedorCaptor(jsonResposta)
            val avaliacao = AvaliadorConversaIa(provedor) { 999L }.avaliar(casoEncontro, sessao)

            validarSchemaEstritoCompartilhado(Json.parseToJsonElement(AvaliadorConversaIa.SCHEMA_ENCONTRO))
            assertEquals(AvaliadorConversaIa.SCHEMA_ENCONTRO, provedor.schemas.single())
            assertEquals(16 + 15 + 12 + 11 + 13 + 12, avaliacao.total)
            assertEquals(true, avaliacao.missaoCumprida)
            assertEquals(
                "Você propôs uma simulação comparativa com os números reais do cliente.",
                avaliacao.justificativaMissao,
            )

            val prompt = provedor.prompts.single()
            assertTrue(prompt.contains("Situação do encontro:"))
            assertFalse(prompt.contains("Caso: "))
            assertFalse(prompt.contains("\"estadoMental\""))
            assertTrue(prompt.contains("\"humor\":\"\""))
            assertFalse(prompt.contains("\"confiancaApos\""))
        }

    @Test
    fun abrirDicaBloqueiaQuandoTreinadorDesligado() {
        val cliente = ELENCO_CLIENTES.first()
        val situacao = SITUACOES_ENCONTRO.first()
        val caso = casoSinteticoParaEncontro(cliente, situacao)
        val sessaoSemTreinador =
            SessaoConversa(
                id = "enc-sem-dica",
                casoId = caso.id,
                persona = cliente.persona,
                criadaEm = 1L,
                atualizadaEm = 1L,
                origem = OrigemConversa.ENCONTRO,
                clienteId = cliente.id,
                situacaoId = situacao.id,
                treinadorLigado = false,
            )
        val vm = ConversaViewModel(caso, sessaoSemTreinador, ClienteVirtualNoOp(), ArquivoMemoria())
        vm.abrirDica()
        assertFalse(vm.estado.value.folhaDicaAberta)
        assertNull(vm.estado.value.dicaLocal)

        val vmComTreinador =
            ConversaViewModel(caso, sessaoSemTreinador.copy(treinadorLigado = true), ClienteVirtualNoOp(), ArquivoMemoria())
        vmComTreinador.abrirDica()
        assertTrue(vmComTreinador.estado.value.folhaDicaAberta)
        assertNotNull(vmComTreinador.estado.value.dicaLocal)
    }

    @Test
    fun repetirAPartirDePreservaCamposDeEncontro() {
        val original =
            SessaoConversa(
                id = "orig",
                casoId = "encontro:carlos_padaria:objecao_taxa",
                persona = ELENCO_CLIENTES.first().persona,
                mensagens =
                    listOf(
                        Mensagem("m1", Autor.GERENTE, "Oi", 1L),
                        Mensagem("m2", Autor.CLIENTE, "Olá", 2L, humor = "cauteloso", confiancaApos = 2),
                    ),
                criadaEm = 1L,
                atualizadaEm = 2L,
                origem = OrigemConversa.ENCONTRO,
                clienteId = "carlos_padaria",
                situacaoId = "objecao_taxa",
                nivelEncontro = 3,
                versaoConteudo = VERSAO_CONTEUDO_ENCONTROS,
                treinadorLigado = false,
                aberturaIndice = 2,
            )
        val repetida = repetirAPartirDe(original, "m2", "nova", 10L)
        assertNotNull(repetida)
        assertEquals(OrigemConversa.ENCONTRO, repetida!!.origem)
        assertEquals("carlos_padaria", repetida.clienteId)
        assertEquals("objecao_taxa", repetida.situacaoId)
        assertEquals(3, repetida.nivelEncontro)
        assertEquals(VERSAO_CONTEUDO_ENCONTROS, repetida.versaoConteudo)
        assertFalse(repetida.treinadorLigado)
        assertEquals(2, repetida.aberturaIndice)
        assertEquals("orig", repetida.tentativaDe)
    }

    @Test fun auditoriaC24NivelNoPromptEAvaliadorNaoVazaFatoNaoRevelado() =
        runBlocking {
            val cliente = clienteElenco("carlos_padaria")!!
            val situacao = situacaoEncontro("relacionamento_inicial")!!
            val casoSintetico = casoSinteticoParaEncontro(cliente, situacao, nivelEncontro = 1)

            // Nível 1 vs Nível 5 mudam o contexto enviado ao cliente virtual e varianteAbertura varia por aberturaIndice.
            val prov1 =
                ProvedorCaptor(
                    """{"resposta":"Pode falar rápido.","fatosRevelados":[],"humor":"cauteloso","encerrar":"","confianca":2,"preocupacaoAberta":"","motivoConfianca":""}""",
                )
            val prov5 =
                ProvedorCaptor(
                    """{"resposta":"Não tenho tempo pra conversa solta.","fatosRevelados":[],"humor":"desconfiado","encerrar":"","confianca":2,"preocupacaoAberta":"","motivoConfianca":""}""",
                )
            val sessaoN1 =
                SessaoConversa(
                    id = "enc-n1",
                    casoId = "",
                    persona = cliente.persona,
                    criadaEm = 1L,
                    atualizadaEm = 1L,
                    origem = OrigemConversa.ENCONTRO,
                    clienteId = cliente.id,
                    situacaoId = situacao.id,
                    nivelEncontro = 1,
                    aberturaIndice = 0,
                )
            val sessaoN5 = sessaoN1.copy(id = "enc-n5", nivelEncontro = 5, aberturaIndice = 1)
            ClienteVirtualIa(prov1).responder(casoSintetico, sessaoN1, "Bom dia, Carlos!")
            ClienteVirtualIa(prov5).responder(casoSintetico, sessaoN5, "Bom dia, Carlos!")
            assertTrue(prov1.prompts.single().contains("Nível 1 (aberto)"))
            assertTrue(prov5.prompts.single().contains("Nível 5 (alta resistência)"))
            assertTrue(prov1.prompts.single().contains("\"varianteAbertura\":1"))
            assertTrue(prov5.prompts.single().contains("\"varianteAbertura\":2"))

            // Avaliador não recebe descrição de fato não revelado e rejeita justificativaMissao que vaze fato oculto.
            val sessaoSemFatos =
                sessaoN1.copy(
                    mensagens =
                        listOf(
                            Mensagem("g1", Autor.GERENTE, "Podemos marcar uma conversa?", 1L),
                            Mensagem("c1", Autor.CLIENTE, "Depende do que você trouxer.", 2L),
                        ),
                    fatosRevelados = emptyList(),
                )
            val fatoNaoRevelado = situacao.fatosOcultos.last()
            val criteriosJson =
                sessaoSemFatos.rubrica().criterios.joinToString(",") {
                    """{"criterioId":"${it.id}","nota":8,"justificativa":"Faltou aprofundar.","mensagens":["g1"]}"""
                }
            val provVazamento =
                ProvedorCaptor(
                    """{"criterios":[$criteriosJson],"resumo":"Conversa curta.","resumoMensagens":["g1"],"comentarios":[],"missaoCumprida":false,"justificativaMissao":"Não descobriu que ${fatoNaoRevelado.descricao}"}""",
                )
            val rejeitou =
                try {
                    AvaliadorConversaIa(provVazamento, { 1L }).avaliar(casoSintetico, sessaoSemFatos)
                    false
                } catch (_: contraprova.ia.ErroIa) {
                    true
                }
            assertTrue(rejeitou)
            assertFalse(provVazamento.prompts.single().contains(fatoNaoRevelado.descricao))
        }

    private fun casoDeCreditoTeste(): Caso =
        Caso(
            id = "caso-credito-1",
            empresa =
                Empresa(
                    nomeFantasia = "Alfa Fictícia",
                    razaoSocial = "Alfa Fictícia Ltda",
                    setor = "serviços",
                    cidadeUf = "SP",
                    fundadaEm = 2018,
                    funcionarios = 12,
                    historia = "Empresa de serviços fictícia.",
                ),
            nivel = Nivel.INICIANTE,
            incomum = false,
            pedido = Pedido("Capital de giro", 200_000, 24, "Reforço de caixa", 3),
            dre = Dre("2025", 1_000_000, 50_000, 950_000, 400_000, 300_000, 250_000, 40_000, 20_000, 140_000),
            balanco = Balanco("2025", 50_000, 100_000, 80_000, 300_000, 90_000, 60_000, 100_000, 40_000, 180_000, 220_000),
            fluxo = FluxoCaixa("2025", 120_000, -40_000, -20_000),
            dividas = emptyList(),
            garantias = emptyList(),
            documentosFaltantes = emptyList(),
            fatosOcultos = listOf(FatoOculto("f1", "Investiu em novo equipamento no semestre passado.", "perguntar sobre investimentos", "alto")),
            criadoEm = 1L,
        )
}
