package contraprova.conversa

import contraprova.calibracao.NotaAutor
import contraprova.calibracao.OpiniaoIa
import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Divida
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FatoOculto
import contraprova.caso.FluxoCaixa
import contraprova.caso.Garantia
import contraprova.caso.MotivoFraco
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AvaliadorConversaAllowlistEVazamentoTest {
    private class ProvedorFalso(
        private val saida: String,
    ) : ProvedorIa {
        var prompt: String = ""

        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ): String {
            this.prompt = prompt
            return saida
        }
    }

    private val criteriosConsultiva = RUBRICA_CONSULTIVA.criterios

    private val fatoRevelado =
        FatoOculto(
            id = "f1",
            descricao = "Reinvestiu dividendos recentes na compra de forno industrial",
            gatilho = "perguntar sobre destino do lucro recente",
            impacto = "positivo para capacidade produtiva",
        )

    private val fatoNaoRevelado =
        FatoOculto(
            id = "f2",
            descricao = "Atrasou pagamento do fornecedor principal nos ultimos dois meses",
            gatilho = "investigar contas a pagar em aberto",
            impacto = "risco alto de interrupcao operacional",
        )

    private fun casoCompleto(): Caso =
        Caso(
            id = "caso-sigiloso-1",
            empresa =
                Empresa(
                    nomeFantasia = "Padaria Horizonte",
                    razaoSocial = "Padaria Horizonte Ltda",
                    setor = "alimentacao",
                    cidadeUf = "Campinas/SP",
                    fundadaEm = 2014,
                    funcionarios = 12,
                    historia = "Negocio familiar ficticio.",
                ),
            nivel = Nivel.AVANCADO,
            incomum = true,
            pedido = Pedido("Capital de giro", 150_000, 24, "Reposicao de estoque", 2),
            dre = Dre("2025", 900_000, 40_000, 860_000, 420_000, 250_000, 190_000, 20_000, 30_000, 120_000),
            balanco = Balanco("2025", 120_000, 200_000, 320_000, 90_000, 80_000, 150_000, 320_000, 35, 25, 20),
            fluxo = FluxoCaixa("2025", 160_000, 40_000, 75_000),
            dividas = listOf(Divida("Banco Alfa", 80_000, 4_000, "2027-06")),
            garantias = listOf(Garantia("Equipamento", "Forno industrial ficticio", 90_000)),
            documentosFaltantes = listOf("Balancete recente"),
            fatosOcultos = listOf(fatoRevelado, fatoNaoRevelado),
            criadoEm = 1_000L,
            fraco = MotivoFraco("caso marcado como fraco pelo usuario", 2_000L),
        )

    private fun personaCompleta(): PersonaCliente =
        PersonaCliente(
            nome = "Marcos Silva",
            idade = 47,
            cargo = "Socio-administrador",
            temperamento = "Cauteloso",
            estiloFala = "Direto e pratico",
            prioridades = listOf("fluxo de caixa previsivel"),
            irritaCom = listOf("GATILHO_IRRITA_SECRETO"),
            objecoes = listOf("garantia real"),
            naoAceita = "GATILHO_NAO_ACEITA_SECRETO",
            historia = "HISTORIA_INTERNA_SECRETA",
            crencas = listOf("CRENCA_INTERNA_SECRETA"),
            sabe = listOf("SABE_INTERNO_SECRETO"),
            naoSabe = listOf("NAO_SABE_SECRETO"),
            pessoasEmVolta = listOf("PESSOA_INTERNA_SECRETA"),
            quandoConfia = "GATILHO_CONFIA_SECRETO",
            quandoDesconfia = "GATILHO_DESCONFIA_SECRETO",
            exemplosFala = listOf(ExemploFalaCliente("Pergunta exemplo", "FALA_EXEMPLO_SECRETA")),
            aberturaTipica = "ABERTURA_TIPICA_SECRETA",
        )

    private fun sessaoComMetadadosEnviesantes(): SessaoConversa =
        SessaoConversa(
            id = "sessao-allowlist-1",
            casoId = "caso-sigiloso-1",
            persona = personaCompleta(),
            mensagens =
                listOf(
                    Mensagem(
                        id = "g1",
                        autor = Autor.GERENTE,
                        texto = "Como voce aplicou o resultado do ultimo trimestre?",
                        enviadaEm = 10L,
                        ritmo = RitmoFala(12_000, 30, 1),
                    ),
                    Mensagem(
                        id = "c1",
                        autor = Autor.CLIENTE,
                        texto = "Reinvestimos o lucro na compra de um forno novo.",
                        enviadaEm = 20L,
                        fatosRevelados = listOf("f1"),
                        humor = "HUMOR_MENSAGEM_SECRETO",
                        confiancaApos = 3,
                        preocupacaoApos = "PREOCUPACAO_MENSAGEM_SECRETA",
                    ),
                ),
            fatosRevelados = listOf("f1"),
            humor = "HUMOR_SESSAO_SECRETO",
            encerramento = "Cliente encerrou pedindo tempo para revisar a proposta.",
            avaliacao =
                AvaliacaoConversa(
                    criterios = criteriosConsultiva.map { NotaCriterioConversa(it.id, 5, "AVALIACAO_ANTERIOR_SECRETA", listOf("g1")) },
                    total = 30,
                    resumo = "RESUMO_ANTERIOR_SECRETO",
                    comentarios = emptyList(),
                    avaliadaEm = 50L,
                ),
            criadaEm = 1L,
            atualizadaEm = 20L,
            modelo = "modelo-secreto-xyz",
            versaoPrompt = "versao-prompt-secreta",
            casoReferenciaId = "ref-secreta-99",
            tentativaDe = "sessao-original-secreta",
            dicasUsadas = 4,
            resumoEntrega = ResumoEntrega(30, 20, 60, 40),
            estadoMental = EstadoMentalCliente(1, "irritado", "ESTADO_MENTAL_SECRETO"),
            mudancasConfianca = listOf(MudancaConfianca("g1", "c1", 2, 1, "MOTIVO_CONFIANCA_SECRETO")),
            nivelEncontro = 4,
            treinadorLigado = false,
            nivelDificuldade = 5,
            tipoEncerramento = TipoEncerramento.DESISTENCIA,
            encerramentoMensagemId = "g1",
            calibracao = NotaAutor(mapOf("descoberta" to 10), "CALIBRACAO_SECRETA", 30L),
            fichaPendente = true,
            opiniaoIa = OpiniaoIa(mapOf("cliente_real" to 2), "OPINIAO_IA_SECRETA", 40L),
        )

    private fun respostaValidaCaso(
        resumo: String = "Boa conducao inicial.",
        justificativa: String = "Pergunta pertinente sobre o caixa.",
        comentarioTexto: String = "Boa pergunta de abertura.",
        reescrita: String = "",
    ): String {
        val notas =
            criteriosConsultiva.joinToString(",") {
                """{"criterioId":"${it.id}","nota":10,"justificativa":"$justificativa","mensagens":["g1"]}"""
            }
        val comentarios =
            """[{"mensagemId":"g1","tipo":"PONTO_FRACO","texto":"$comentarioTexto","reescrita":"$reescrita"}]"""
        return """{"criterios":[$notas],"resumo":"$resumo","resumoMensagens":["g1"],"comentarios":$comentarios}"""
    }

    private fun respostaValidaEncontro(
        rubrica: RubricaConversa,
        resumo: String = "Conversa clara.",
        justificativa: String = "Boa escuta durante o encontro.",
        comentarioTexto: String = "Pergunta adequada.",
        reescrita: String = "",
        justificativaMissao: String = "Conduziu o proximo passo com clareza.",
    ): String {
        val notas =
            rubrica.criterios.joinToString(",") {
                """{"criterioId":"${it.id}","nota":10,"justificativa":"$justificativa","mensagens":["g1"]}"""
            }
        val comentarios =
            """[{"mensagemId":"g1","tipo":"PONTO_FRACO","texto":"$comentarioTexto","reescrita":"$reescrita"}]"""
        return """{
            "criterios":[$notas],
            "resumo":"$resumo",
            "resumoMensagens":["g1"],
            "comentarios":$comentarios,
            "missaoCumprida":true,
            "justificativaMissao":"$justificativaMissao",
            "armadilhas":[]
        }"""
    }

    @Test
    fun promptDoAvaliadorOmiteMetadadosEnviesantesEGatilhosInternosMasMantemEncerramentoEPersonaPublica() =
        runBlocking {
            val provedor = ProvedorFalso(respostaValidaCaso())
            AvaliadorConversaIa(provedor) { 100L }.avaliar(casoCompleto(), sessaoComMetadadosEnviesantes())
            val prompt = provedor.prompt

            // Campos permitidos presentes
            assertTrue(prompt.contains("sessao-allowlist-1"))
            assertTrue(prompt.contains("Marcos Silva"))
            assertTrue(prompt.contains("Socio-administrador"))
            assertTrue(prompt.contains("Cauteloso"))
            assertTrue(prompt.contains("Direto e pratico"))
            assertTrue(prompt.contains("fluxo de caixa previsivel"))
            assertTrue(prompt.contains("garantia real"))
            assertTrue(prompt.contains("Cliente encerrou pedindo tempo para revisar a proposta."))

            // Metadados enviesantes e estado interno da sessao ausentes
            listOf(
                "dicasUsadas",
                "treinadorLigado",
                "tentativaDe",
                "sessao-original-secreta",
                "nivelDificuldade",
                "nivelEncontro",
                "tipoEncerramento",
                "DESISTENCIA",
                "encerramentoMensagemId",
                "AVALIACAO_ANTERIOR_SECRETA",
                "RESUMO_ANTERIOR_SECRETO",
                "HUMOR_SESSAO_SECRETO",
                "HUMOR_MENSAGEM_SECRETO",
                "ESTADO_MENTAL_SECRETO",
                "mudancasConfianca",
                "MOTIVO_CONFIANCA_SECRETO",
                "resumoEntrega",
                "confiancaApos",
                "PREOCUPACAO_MENSAGEM_SECRETA",
                "modelo-secreto-xyz",
                "versao-prompt-secreta",
                "ref-secreta-99",
                "CALIBRACAO_SECRETA",
                "OPINIAO_IA_SECRETA",
                "fichaPendente",
            ).forEach { proibido ->
                assertFalse("Prompt nao deveria conter '$proibido'", prompt.contains(proibido))
            }

            // Gatilhos internos da persona ausentes
            listOf(
                "irritaCom",
                "GATILHO_IRRITA_SECRETO",
                "naoAceita",
                "GATILHO_NAO_ACEITA_SECRETO",
                "quandoConfia",
                "GATILHO_CONFIA_SECRETO",
                "quandoDesconfia",
                "GATILHO_DESCONFIA_SECRETO",
                "exemplosFala",
                "FALA_EXEMPLO_SECRETA",
                "aberturaTipica",
                "ABERTURA_TIPICA_SECRETA",
                "naoSabe",
                "NAO_SABE_SECRETO",
                "HISTORIA_INTERNA_SECRETA",
                "CRENCA_INTERNA_SECRETA",
                "SABE_INTERNO_SECRETO",
                "PESSOA_INTERNA_SECRETA",
            ).forEach { proibido ->
                assertFalse("Prompt nao deveria conter gatilho interno '$proibido'", prompt.contains(proibido))
            }
        }

    @Test
    fun promptDeCasoIncluiFatosReveladosEOmiteFatosNaoReveladosEMetadadosDoCaso() =
        runBlocking {
            val provedor = ProvedorFalso(respostaValidaCaso())
            AvaliadorConversaIa(provedor) { 100L }.avaliar(casoCompleto(), sessaoComMetadadosEnviesantes())
            val prompt = provedor.prompt

            // Dossie publico e fato revelado presentes
            assertTrue(prompt.contains("Padaria Horizonte"))
            assertTrue(prompt.contains("Reposicao de estoque"))
            assertTrue(prompt.contains("Balancete recente"))
            assertTrue(prompt.contains(fatoRevelado.descricao))

            // Fato nao revelado (descricao, gatilho, impacto) e metadados do caso ausentes
            listOf(
                fatoNaoRevelado.descricao,
                fatoNaoRevelado.gatilho,
                fatoNaoRevelado.impacto,
                "\"fatosOcultos\"",
                "\"fraco\"",
                "caso marcado como fraco pelo usuario",
                "\"nivel\"",
                "AVANCADO",
                "\"incomum\"",
            ).forEach { proibido ->
                assertFalse("Prompt de caso nao deveria conter '$proibido'", prompt.contains(proibido))
            }
        }

    @Test
    fun avaliadorRejeitaVazamentoDeFatoNaoReveladoEmQualquerCampoDeCaso() =
        runBlocking {
            val caso = casoCompleto()
            val sessao = sessaoComMetadadosEnviesantes()
            val vazamento = "Faltou perguntar que o cliente ${fatoNaoRevelado.descricao}."

            val respostasComVazamento =
                listOf(
                    "resumo" to respostaValidaCaso(resumo = vazamento),
                    "justificativa" to respostaValidaCaso(justificativa = vazamento),
                    "comentario.texto" to respostaValidaCaso(comentarioTexto = vazamento),
                    "comentario.reescrita" to respostaValidaCaso(reescrita = vazamento),
                )

            respostasComVazamento.forEach { (campo, resposta) ->
                try {
                    AvaliadorConversaIa(ProvedorFalso(resposta)) { 100L }.avaliar(caso, sessao)
                    fail("Esperava AVALIACAO_INVALIDA para vazamento em $campo")
                } catch (e: ErroIa) {
                    assertEquals("Campo $campo deveria falhar com AVALIACAO_INVALIDA", TipoErroIa.AVALIACAO_INVALIDA, e.tipo)
                }
            }

            // Mencionar fato ja revelado e permitido em todos os campos
            val respostaComFatoRevelado =
                respostaValidaCaso(
                    resumo = "Explorou bem que ${fatoRevelado.descricao}.",
                    justificativa = "Descobriu que ${fatoRevelado.descricao}.",
                    comentarioTexto = "Aproveitou a informacao de que ${fatoRevelado.descricao}.",
                    reescrita = "Ja que ${fatoRevelado.descricao}, qual foi o impacto no caixa?",
                )
            val avaliacao = AvaliadorConversaIa(ProvedorFalso(respostaComFatoRevelado)) { 100L }.avaliar(caso, sessao)
            assertEquals(60, avaliacao.total)
        }

    @Test
    fun avaliadorRejeitaVazamentoDeFatoNaoReveladoEmQualquerCampoDeEncontro() =
        runBlocking {
            val cliente = clienteElenco("carlos_padaria")!!
            val situacao = situacaoEncontro("cobranca_atraso")!!
            val fatoOculto = situacao.fatosOcultos.first { it.descricao.length >= 12 }
            val sessao =
                SessaoConversa(
                    id = "s-enc-vazamento",
                    casoId = "encontro:${cliente.id}:${situacao.id}",
                    persona = cliente.persona,
                    mensagens =
                        listOf(
                            Mensagem("g1", Autor.GERENTE, "Como esta o andamento das parcelas em atraso?", 1L),
                            Mensagem("c1", Autor.CLIENTE, "Esta apertado este mes.", 2L),
                        ),
                    fatosRevelados = emptyList(),
                    criadaEm = 1L,
                    atualizadaEm = 2L,
                    origem = OrigemConversa.ENCONTRO,
                    clienteId = cliente.id,
                    situacaoId = situacao.id,
                    versaoConteudo = VERSAO_CONTEUDO_ENCONTROS,
                )
            val casoEncontro = casoSinteticoParaEncontro(cliente, situacao)
            val rubrica = sessao.rubrica()
            val vazamento = "O gerente nao descobriu que ${fatoOculto.descricao}."

            val respostasComVazamento =
                listOf(
                    "resumo" to respostaValidaEncontro(rubrica, resumo = vazamento),
                    "justificativa" to respostaValidaEncontro(rubrica, justificativa = vazamento),
                    "comentario.texto" to respostaValidaEncontro(rubrica, comentarioTexto = vazamento),
                    "comentario.reescrita" to respostaValidaEncontro(rubrica, reescrita = vazamento),
                    "justificativaMissao" to respostaValidaEncontro(rubrica, justificativaMissao = vazamento),
                )

            respostasComVazamento.forEach { (campo, resposta) ->
                try {
                    AvaliadorConversaIa(ProvedorFalso(resposta)) { 100L }.avaliar(casoEncontro, sessao)
                    fail("Esperava AVALIACAO_INVALIDA para vazamento de encontro em $campo")
                } catch (e: ErroIa) {
                    assertEquals("Campo $campo deveria falhar com AVALIACAO_INVALIDA", TipoErroIa.AVALIACAO_INVALIDA, e.tipo)
                }
            }
        }
}
