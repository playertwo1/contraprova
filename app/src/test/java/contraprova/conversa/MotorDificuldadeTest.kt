package contraprova.conversa

import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FatoOculto
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MotorDificuldadeTest {
    private val dispatcher = StandardTestDispatcher()
    private val caso =
        Caso(
            "c",
            Empresa("Fictícia", "Fictícia Ltda.", "Serviços", "Cidade/BR", 2010, 5, "Negócio fictício"),
            Nivel.INICIANTE,
            false,
            Pedido("capital", 1000, 12, "caixa", 0),
            Dre("2025", 10000, 0, 10000, 5000, 2000, 3000, 0, 0, 3000),
            Balanco("2025", 1, 1, 2, 1, 0, 1, 2, 30, 20, 0),
            FluxoCaixa("2025", 3000, 0, 0),
            emptyList(),
            emptyList(),
            emptyList(),
            listOf(FatoOculto("f1", "Reinvestiu os dividendos", "destinação do lucro", "alto")),
            1,
        )

    @Before
    fun configurarMain() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun restaurarMain() {
        Dispatchers.resetMain()
    }

    @Test
    fun perguntaAbertaLiberaFatoNoNivelUmEExigeRetentativaNoCinco() =
        runTest {
            val revelacao = resposta("\"tipoPergunta\":\"ABERTA\"", fato = true)
            val pergunta = "Como vai a operação?"
            val provedorNivelUm = ProvedorFalso(revelacao)
            assertEquals(listOf("f1"), ClienteVirtualIa(provedorNivelUm).responder(caso, sessao(1), pergunta).fatosRevelados)
            assertEquals(1, provedorNivelUm.prompts.size)
            assertTrue(provedorNivelUm.prompts.single().contains("o mais próximo do assunto"))
            assertTrue(provedorNivelUm.prompts.single().contains("objecao-um"))
            assertFalse(provedorNivelUm.prompts.single().contains("objecao-dois"))

            val provedorNivelCinco = ProvedorFalso(revelacao, resposta("\"tipoPergunta\":\"ABERTA\""))
            assertTrue(ClienteVirtualIa(provedorNivelCinco).responder(caso, sessao(5), pergunta).fatosRevelados.isEmpty())
            assertEquals(2, provedorNivelCinco.prompts.size)
            assertTrue(provedorNivelCinco.prompts.last().contains("insuficiente para revelar fato neste nível"))
            assertTrue(provedorNivelCinco.prompts.first().contains("ligada ao impacto no negócio"))
        }

    @Test
    fun fatoNovoExigeClassificacaoConhecidaMesmoNoNivelUm() =
        runTest {
            for (campo in listOf("", "\"tipoPergunta\":\"DESCONHECIDA\"")) {
                val provedor = ProvedorFalso(resposta(campo, fato = true))
                val erro = runCatching { ClienteVirtualIa(provedor).responder(caso, sessao(1), "Como vai a operação?") }
                assertTrue(erro.exceptionOrNull() is ErroIa)
                assertEquals(TENTATIVAS_REVELACAO, provedor.prompts.size)
                assertTrue(provedor.prompts.last().contains("deixe fatosRevelados vazio"))
            }
        }

    @Test
    fun pacienciaEncerraNaFalaExataDosCincoNiveis() =
        runTest {
            listOf(12, 10, 8, 6, 5).forEachIndexed { indice, limite ->
                val arquivo = ArquivoFalso()
                val respostas =
                    listOf(
                        "Preciso pensar.",
                        "A gente pode conversar amanhã.",
                        "Ainda estou esperando uma definição.",
                        "Esse prazo é apertado.",
                        "Tenho uma reunião daqui a pouco.",
                        "Vou checar com calma.",
                        "Por enquanto sigo com o combinado.",
                        "Me deixe ver a agenda.",
                        "Entendo sua dúvida.",
                        "Eu prefiro esperar.",
                        "Hoje o assunto é outro.",
                        "Temos pouco tempo.",
                    ).map { resposta().replace("Preciso pensar.", it) }
                val cliente = ClienteVirtualIa(ProvedorFalso(*respostas.toTypedArray()))
                val modelo = ConversaViewModel(caso, sessao(indice + 1), cliente, arquivo)
                repeat(limite) { fala ->
                    modelo.editar("Pergunta ${fala + 1}")
                    modelo.enviar()
                    advanceUntilIdle()
                    val gravada = requireNotNull(arquivo.gravada)
                    assertEquals(fala + 1, falasDoGerente(gravada))
                    assertEquals(2 * (fala + 1), gravada.mensagens.size)
                    if (fala + 1 < limite) {
                        assertNull(gravada.encerramento)
                        assertNull(gravada.tipoEncerramento)
                    }
                }
                val encerrada = requireNotNull(arquivo.gravada)
                assertEquals("O cliente se cansou e encerrou a conversa.", encerrada.encerramento)
                assertEquals(TipoEncerramento.CANSACO, encerrada.tipoEncerramento)
                assertNull(encerrada.encerramentoMensagemId)
                modelo.editar("Mais uma pergunta?")
                modelo.enviar()
                advanceUntilIdle()
                assertEquals(encerrada, arquivo.gravada)
            }
        }

    @Test
    fun desistirNosNiveisTresACincoCalibradoEGravaFalaCausadora() =
        runTest {
            val fala = "Assine agora, sem fazer perguntas."
            for (nivel in 1..5) {
                val arquivo = ArquivoFalso()
                val provedor =
                    ProvedorFalso(
                        resposta(
                            "\"tipoEncerramento\":\"DESISTENCIA\",\"confianca\":0",
                            motivo = "O gerente pressionou.",
                        ),
                    )
                val sessaoBaixa = sessao(nivel).copy(estadoMental = EstadoMentalCliente(confianca = CONFIANCA_MINIMA))
                val modelo = ConversaViewModel(caso, sessaoBaixa, ClienteVirtualIa(provedor), arquivo)
                modelo.editar(fala)
                modelo.enviar()
                advanceUntilIdle()
                val gravada = requireNotNull(arquivo.gravada)
                if (nivel >= 3) {
                    val causa = gravada.mensagens.first { it.autor == Autor.GERENTE }
                    assertEquals(fala, causa.texto)
                    assertEquals(causa.id, gravada.encerramentoMensagemId)
                    assertEquals(TipoEncerramento.DESISTENCIA, gravada.tipoEncerramento)
                    assertEquals("O gerente pressionou.", gravada.encerramento)
                    assertTrue(provedor.prompts.single().contains("Pode usar tipoEncerramento=DESISTENCIA"))
                } else {
                    assertNull(gravada.encerramento)
                    assertNull(gravada.tipoEncerramento)
                    assertNull(gravada.encerramentoMensagemId)
                    assertFalse(provedor.prompts.single().contains("Pode usar tipoEncerramento=DESISTENCIA"))
                }
            }

            // Níveis 3 e 4 não desistem enquanto a confiança ainda está acima de CONFIANCA_MINIMA.
            for (nivel in listOf(3, 4)) {
                val arquivo = ArquivoFalso()
                val provedor =
                    ProvedorFalso(
                        resposta(
                            "\"tipoEncerramento\":\"DESISTENCIA\",\"confianca\":1",
                            motivo = "O gerente pressionou.",
                        ),
                    )
                val sessaoMedia = sessao(nivel).copy(estadoMental = EstadoMentalCliente(confianca = 2))
                val modelo = ConversaViewModel(caso, sessaoMedia, ClienteVirtualIa(provedor), arquivo)
                modelo.editar(fala)
                modelo.enviar()
                advanceUntilIdle()
                val gravada = requireNotNull(arquivo.gravada)
                assertNull(gravada.encerramento)
                assertNull(gravada.tipoEncerramento)
                assertNull(gravada.encerramentoMensagemId)
            }
        }

    @Test
    fun desistenciaSemMotivoTambemEncerraNoCinco() =
        runTest {
            val arquivo = ArquivoFalso()
            val provedor = ProvedorFalso(resposta("\"tipoEncerramento\":\"DESISTENCIA\"", motivo = "não"))
            val modelo = ConversaViewModel(caso, sessao(5), ClienteVirtualIa(provedor), arquivo)
            modelo.editar("Assine agora, sem fazer perguntas.")
            modelo.enviar()
            advanceUntilIdle()
            val gravada = requireNotNull(arquivo.gravada)
            assertEquals(TipoEncerramento.DESISTENCIA, gravada.tipoEncerramento)
            assertEquals("Desistiu da conversa.", gravada.encerramento)
        }

    @Test
    fun acordoNaUltimaFalaPrevaleceSobreCansaco() =
        runTest {
            val inicial =
                sessao(5).copy(
                    mensagens = List(4) { Mensagem("g$it", Autor.GERENTE, "Pergunta $it", it.toLong()) },
                    estadoMental = EstadoMentalCliente(confianca = regrasNivel(5).confiancaMinimaAcordo),
                )
            val arquivo = ArquivoFalso()
            val provedor = ProvedorFalso(resposta("\"tipoEncerramento\":\"ACORDO\"", motivo = "Combinamos o retorno."))
            val modelo = ConversaViewModel(caso, inicial, ClienteVirtualIa(provedor), arquivo)
            modelo.editar("Falamos de novo amanhã?")
            modelo.enviar()
            advanceUntilIdle()
            val gravada = requireNotNull(arquivo.gravada)
            assertEquals(TipoEncerramento.ACORDO, gravada.tipoEncerramento)
            assertEquals("Combinamos o retorno.", gravada.encerramento)
            assertNull(gravada.encerramentoMensagemId)
        }

    @Test
    fun acordoBloqueadoComConfiancaBaixaOuLimiteNaoAceitaAtivo() =
        runTest {
            // Validação direta em RegrasNivel.validarEncerramento
            val regras3 = regrasNivel(3)
            assertNull(regras3.validarEncerramento(TipoEncerramento.ACORDO, confianca = 2, naoAceitaViolado = false))
            assertNull(regras3.validarEncerramento(TipoEncerramento.ACORDO, confianca = 3, naoAceitaViolado = true))
            assertEquals(
                TipoEncerramento.ACORDO,
                regras3.validarEncerramento(TipoEncerramento.ACORDO, confianca = 3, naoAceitaViolado = false),
            )

            // No nível 3, confiança 2 não permite ACORDO (nem via ClienteVirtualIa nem via ConversaViewModel).
            val arquivoBaixa = ArquivoFalso()
            val provedorBaixa =
                ProvedorFalso(
                    resposta("\"tipoEncerramento\":\"ACORDO\",\"confianca\":2", motivo = "Fechamos então."),
                )
            val modeloBaixa = ConversaViewModel(caso, sessao(3), ClienteVirtualIa(provedorBaixa), arquivoBaixa)
            modeloBaixa.editar("Podemos fechar assim mesmo?")
            modeloBaixa.enviar()
            advanceUntilIdle()
            val gravadaBaixa = requireNotNull(arquivoBaixa.gravada)
            assertNull(gravadaBaixa.tipoEncerramento)
            assertNull(gravadaBaixa.encerramento)

            // Mesmo com confiança alta, se persona.naoAceita está ativo em preocupacaoAberta, ACORDO é rejeitado.
            val personaComLimite =
                sessao(3)
                    .persona!!
                    .copy(naoAceita = "garantia real")
            val sessaoConfiante =
                sessao(3).copy(
                    persona = personaComLimite,
                    estadoMental = EstadoMentalCliente(confianca = 3),
                )
            val arquivoLimite = ArquivoFalso()
            val provedorLimite =
                ProvedorFalso(
                    resposta(
                        "\"tipoEncerramento\":\"ACORDO\",\"confianca\":4,\"preocupacaoAberta\":\"exigência de garantia real\"",
                        motivo = "Fechado.",
                    ),
                )
            val modeloLimite = ConversaViewModel(caso, sessaoConfiante, ClienteVirtualIa(provedorLimite), arquivoLimite)
            modeloLimite.editar("Podemos seguir com a proposta?")
            modeloLimite.enviar()
            advanceUntilIdle()
            val gravadaLimite = requireNotNull(arquivoLimite.gravada)
            assertNull(gravadaLimite.tipoEncerramento)
            assertNull(gravadaLimite.encerramento)

            // Quando o gerente afasta explicitamente o naoAceita e a confiança atinge o mínimo, ACORDO é aceito.
            val arquivoAceito = ArquivoFalso()
            val provedorAceito =
                ProvedorFalso(
                    resposta(
                        "\"tipoEncerramento\":\"ACORDO\",\"confianca\":4,\"preocupacaoAberta\":\"\"",
                        motivo = "Combinamos enviar os documentos.",
                    ),
                )
            val modeloAceito = ConversaViewModel(caso, sessaoConfiante, ClienteVirtualIa(provedorAceito), arquivoAceito)
            modeloAceito.editar("Sem garantia real, só aval dos sócios e proposta escrita.")
            modeloAceito.enviar()
            advanceUntilIdle()
            val gravadaAceito = requireNotNull(arquivoAceito.gravada)
            assertEquals(TipoEncerramento.ACORDO, gravadaAceito.tipoEncerramento)
            assertEquals("Combinamos enviar os documentos.", gravadaAceito.encerramento)
        }

    @Test
    fun ultimaFalaIncluiOrientacaoDeDespedidaNaturalAntesDoCansaco() =
        runTest {
            val penultima =
                sessao(5).copy(
                    mensagens = List(3) { Mensagem("g$it", Autor.GERENTE, "Pergunta $it", it.toLong()) },
                )
            val provedorPenultima = ProvedorFalso(resposta())
            ClienteVirtualIa(provedorPenultima).responder(caso, penultima, "Fala 4")
            assertFalse(provedorPenultima.prompts.single().contains("última fala disponível"))

            val ultima =
                sessao(5).copy(
                    mensagens = List(4) { Mensagem("g$it", Autor.GERENTE, "Pergunta $it", it.toLong()) },
                )
            val provedorUltima = ProvedorFalso(resposta())
            ClienteVirtualIa(provedorUltima).responder(caso, ultima, "Fala 5")
            val promptFinal = provedorUltima.prompts.single()
            assertTrue(promptFinal.contains("Esta é a fala 5 de 5"))
            assertTrue(promptFinal.contains("última fala disponível"))
            assertTrue(promptFinal.contains("despedida natural no personagem"))
        }

    @Test
    fun confiancaInicialESubidaEQuedaRespeitamCadaNivel() =
        runTest {
            for ((indice, inicial) in listOf(3, 2, 2, 1, 1).withIndex()) {
                val nivel = indice + 1
                val sessao = sessao(nivel)
                val provedor = ProvedorFalso(resposta("\"confianca\":4"))
                val cliente = ClienteVirtualIa(provedor)
                assertEquals(inicial + 1, cliente.responder(caso, sessao, "Bom dia").confianca)
                assertTrue(provedor.prompts.single().contains("\"confianca\":$inicial"))

                val comConfianca = sessao.copy(estadoMental = EstadoMentalCliente(confianca = 4))
                val quedaEsperada = if (nivel >= 4) 2 else 3
                val parceiro = ClienteVirtualIa(ProvedorFalso(resposta("\"confianca\":0")))
                assertEquals(quedaEsperada, parceiro.responder(caso, comConfianca, "Bom dia").confianca)

                val arquivo = ArquivoFalso()
                val clienteFalso =
                    object : ClienteVirtual {
                        override val limiteFalas = 12

                        override suspend fun responder(
                            caso: Caso,
                            sessao: SessaoConversa,
                            texto: String,
                        ): TurnoCliente = TurnoCliente("Preciso pensar.", emptyList(), "neutro", confianca = 0)
                    }
                val modeloNovo = ConversaViewModel(caso, sessao, clienteFalso, ArquivoFalso())
                assertEquals(
                    inicial,
                    modeloNovo.estado.value.sessao.estadoMental
                        ?.confianca,
                )
                val modelo = ConversaViewModel(caso, comConfianca, clienteFalso, arquivo)
                modelo.editar("Bom dia")
                modelo.enviar()
                advanceUntilIdle()
                assertEquals(quedaEsperada, arquivo.gravada?.estadoMental?.confianca)
            }
        }

    @Test
    fun legadoAceitaJsonAntigoPreservaEncerramentoPromptEConfianca() =
        runTest {
            val provedor = ProvedorFalso(resposta(fato = true, motivo = "O gerente pressionou."))
            val cliente = ClienteVirtualIa(provedor)
            val arquivo = ArquivoFalso()
            val legado = sessao(null).copy(nivelEncontro = 5)
            val modelo = ConversaViewModel(caso, legado, cliente, arquivo)
            modelo.editar("Como vocês usam o lucro?")
            modelo.enviar()
            advanceUntilIdle()
            val gravada = requireNotNull(arquivo.gravada)
            assertEquals(listOf("f1"), gravada.fatosRevelados)
            assertEquals("O gerente pressionou.", gravada.encerramento)
            assertEquals(CONFIANCA_INICIAL, gravada.estadoMental?.confianca)
            assertNull(gravada.tipoEncerramento)
            assertNull(gravada.encerramentoMensagemId)
            assertTrue(provedor.prompts.single().contains("NÃO revela nenhum fato"))
            assertTrue(provedor.prompts.single().contains("objecao-dois"))
            assertFalse(provedor.prompts.single().contains("tipoPergunta"))
            assertFalse(provedor.schemas.single().contains("tipoEncerramento"))
        }

    @Test
    fun editarDepoisDeEncerrarLimpaMetadadosERestauraConfianca() =
        runTest {
            val anterior = Mensagem("g1", Autor.GERENTE, "Assine agora.", 1)
            val encerrada =
                sessao(5).copy(
                    mensagens = listOf(anterior, Mensagem("c1", Autor.CLIENTE, "Não vou assinar.", 2)),
                    estadoMental = EstadoMentalCliente(confianca = 0),
                    encerramento = "O gerente pressionou.",
                    tipoEncerramento = TipoEncerramento.DESISTENCIA,
                    encerramentoMensagemId = anterior.id,
                )
            val tentativa = requireNotNull(trocarFala(encerrada, anterior.id, "nova", 3))
            assertEquals(1, tentativa.estadoMental?.confianca)
            val arquivo = ArquivoFalso()
            val provedor = ProvedorFalso(resposta())
            val modelo = ConversaViewModel(caso, encerrada, ClienteVirtualIa(provedor), arquivo)
            modelo.iniciarEdicao(anterior.id)
            modelo.editar("Podemos avaliar juntos?")
            modelo.enviar()
            advanceUntilIdle()
            val gravada = requireNotNull(arquivo.gravada)
            assertEquals(1, gravada.estadoMental?.confianca)
            assertNull(gravada.encerramento)
            assertNull(gravada.tipoEncerramento)
            assertNull(gravada.encerramentoMensagemId)
        }

    @Test
    fun encontroMesclaObjecoesDaSituacaoEDoElencoNosCincoNiveisComDeduplicacao() =
        runTest {
            val cliente = ELENCO_CLIENTES.first { it.id == "carlos_padaria" }
            val situacao = requireNotNull(situacaoEncontro("relacionamento_inicial"))
            val casoEncontro = casoSinteticoParaEncontro(cliente, situacao, nivelEncontro = 1)

            // Fallback no nível 1 quando a situação não tem objeções.
            val fallbackNivel1 = combinarObjecoesEncontro(emptyList(), cliente.persona.objecoes, limite = 1)
            assertTrue(fallbackNivel1.daSituacao.isEmpty())
            assertEquals(listOf(cliente.persona.objecoes.first()), fallbackNivel1.daPersona)

            // Deduplicação por normalizarAlfanumerico avança para a próxima objeção única da persona.
            val deduplicado =
                combinarObjecoesEncontro(
                    objecoesSituacao = listOf("Já tenho banco há anos!"),
                    objecoesPersona = listOf("ja tenho banco ha anos", "Objeção própria do cliente"),
                    limite = 2,
                )
            assertEquals(listOf("Já tenho banco há anos!"), deduplicado.daSituacao)
            assertEquals(listOf("Objeção própria do cliente"), deduplicado.daPersona)

            // Níveis 1 a 5 no prompt real respeitam regras.objecoesAtivas e preservam objeções do elenco a partir do nível 2.
            val esperadasSituacao = listOf(1, 1, 1, 2, 2)
            val esperadasPersona = listOf(0, 1, 1, 1, 1)
            for (nivel in 1..5) {
                val provedor = ProvedorFalso(resposta("\"tipoPergunta\":\"NENHUMA\""))
                val sessaoEncontro =
                    SessaoConversa(
                        id = "enc-$nivel",
                        casoId = casoEncontro.id,
                        persona = cliente.persona,
                        criadaEm = 1,
                        atualizadaEm = 1,
                        origem = OrigemConversa.ENCONTRO,
                        clienteId = cliente.id,
                        situacaoId = situacao.id,
                        nivelEncontro = nivel,
                        nivelDificuldade = nivel,
                    )
                ClienteVirtualIa(provedor).responder(casoEncontro, sessaoEncontro, "Bom dia!")
                val prompt = provedor.prompts.single()
                val blocoPersona = prompt.substringAfter("PERSONA: ").substringBefore("\nSITUAÇÃO DO ENCONTRO:")
                val blocoSituacao = prompt.substringAfter("SITUAÇÃO DO ENCONTRO: ").substringBefore("\nESTADO ATUAL:")

                val qtdSituacao = situacao.objecoes.count { it.frase in blocoSituacao }
                val qtdPersona = cliente.persona.objecoes.count { it in blocoPersona }
                assertEquals("Objeções da situação no nível $nivel", esperadasSituacao[nivel - 1], qtdSituacao)
                assertEquals("Objeções da persona no nível $nivel", esperadasPersona[nivel - 1], qtdPersona)
                assertEquals("Total combinado no nível $nivel", regrasNivel(nivel).objecoesAtivas, qtdSituacao + qtdPersona)
            }
        }

    private fun sessao(nivel: Int?) =
        SessaoConversa(
            "s",
            caso.id,
            persona = PersonaCliente("Ana", 40, "Sócia", "Prudente", "Direta", emptyList(), emptyList(), listOf("objecao-um", "objecao-dois"), ""),
            criadaEm = 1,
            atualizadaEm = 1,
            nivelDificuldade = nivel,
        )

    private fun resposta(
        campos: String = "",
        fato: Boolean = false,
        motivo: String = "",
    ): String {
        val texto = if (fato) "A empresa reinvestiu os dividendos." else "Preciso pensar."
        val fatos = if (fato) "[\"f1\"]" else "[]"
        val extras = campos.takeIf(String::isNotBlank)?.let { ",$it" }.orEmpty()
        return """{"resposta":"$texto","fatosRevelados":$fatos,"humor":"neutro","encerrar":"$motivo"$extras}"""
    }

    private class ProvedorFalso(
        private vararg val respostas: String,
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
            return respostas.getOrElse(prompts.lastIndex) { respostas.last() }
        }
    }

    private class ArquivoFalso : ArquivoConversas {
        var gravada: SessaoConversa? = null

        override suspend fun salvar(sessao: SessaoConversa) {
            gravada = sessao
        }

        override suspend fun buscar(id: String): SessaoConversa? = gravada?.takeIf { it.id == id }

        override suspend fun listar(): List<SessaoConversa> = listOfNotNull(gravada)

        override suspend fun doCaso(casoId: String): SessaoConversa? = gravada?.takeIf { it.casoId == casoId }
    }
}
