package contraprova

import android.content.Context
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FatoOculto
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.conversa.Autor
import contraprova.conversa.AvaliadorConversaIa
import contraprova.conversa.ClienteVirtualIa
import contraprova.conversa.GeradorPersonaIa
import contraprova.conversa.Mensagem
import contraprova.conversa.SessaoConversa
import contraprova.conversa.TipoComentario
import contraprova.conversa.TreinadorConversaIa
import contraprova.dados.abrirBanco
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.progresso.RespostaRevisao
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.lang.reflect.Field
import java.util.UUID

/**
 * Percurso de ponta a ponta do modo Conversa na MainActivity real: persona, pergunta, objeção, fechamento,
 * resultado e replay. Os motores reais rodam sobre um [ProvedorIa] simulado que responde por schema.
 * Dados fictícios.
 */
class PercursoConversaTest {
    // Vazia: a MainActivity só pode abrir depois de o @Before trocar os motores.
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentacao = InstrumentationRegistry.getInstrumentation()
    private val contexto: Context get() = instrumentacao.targetContext
    private val originais = mutableMapOf<String, Any?>()
    private var conteudoOriginalDaConta: Map<String, Any?> = emptyMap()

    @Before fun prepararMotoresSimulados() {
        Dependencias.inicializar(contexto)
        conteudoOriginalDaConta = prefsConta().all.toMap()
        runBlocking { Dependencias.conta.definirChaveApi(CHAVE_FICTICIA) }
        limparDadosDoCaso()
        val provedor = ProvedorSimulado()
        originais["geradorPersona"] = definirCampo("geradorPersona", GeradorPersonaIa(provedor))
        originais["clienteVirtual"] = definirCampo("clienteVirtual", ClienteVirtualIa(provedor))
        originais["treinadorConversa"] = definirCampo("treinadorConversa", TreinadorConversaIa(provedor))
        originais["avaliadorConversa"] =
            definirCampo("avaliadorConversa", AvaliadorConversaIa(provedor, System::currentTimeMillis))
        runBlocking { Dependencias.arquivoCasos.salvar(casoOficinaIpe()) }
    }

    @After fun restaurarEstado() {
        originais.forEach { (nome, valor) -> if (valor != null) definirCampo(nome, valor) }
        restaurarPrefsConta()
        limparDadosDoCaso()
    }

    @Test fun percursoCompletoDePreparacaoPerguntaObjecaoFechamentoEReplay() {
        ActivityScenario.launch(MainActivity::class.java).use {
            clicar("Casos")
            clicar(NOME_NA_LISTA)
            clicar("Conversar")

            achar("$NOME_PERSONA, 46")
            achar("Sócia-proprietária · Oficina Ipê")
            clicar("Começar")

            digitar(FALA_PERGUNTA)
            clicarEnviar()
            achar(RESPOSTA_REVELACAO)

            digitar(FALA_PROPOSTA)
            clicarEnviar()
            achar(OBJECAO)

            digitar(FALA_RESPOSTA_OBJECAO)
            clicarEnviar()
            achar(RESPOSTA_FINAL)

            clicar("Encerrar e avaliar")
            confirmarAvaliacao()
            esperar(hasContentDescription("Pontuação total: 72 de 100"))
            achar("Baseado em")
            achar("Você: “$FALA_PERGUNTA”")
            achar("Você: “$FALA_PROPOSTA”")
            achar("Encerrada por você")
            achar("Ponto forte")
            achar(COMENTARIO_FORTE)
            achar("O que melhorar")
            achar(COMENTARIO_FRACO)
            achar("Reescrita")
            achar(REESCRITA_FRACA)

            clicar("Ver replay")
            achar("Replay")
            clicar("Próxima fala")
            clicar("Próxima fala")
            achar("“$FALA_PROPOSTA”")
            achar("Dava para melhorar")
            achar(REESCRITA_FRACA)
        }

        val sessao = runBlocking { Dependencias.arquivoConversas.doCaso(CASO_ID) }
        assertNotNull("A conversa não foi salva para o caso fictício", sessao)
        val salva = sessao!!
        assertEquals("Rosana Teixeira", salva.persona?.nome)
        assertEquals(listOf(ID_FATO), salva.fatosRevelados)
        assertEquals(listOf(ID_FATO), salva.mensagens.first { it.texto == RESPOSTA_REVELACAO }.fatosRevelados)
        assertEquals(null, salva.encerramento)
        assertEquals(3, salva.mensagens.count { it.autor == Autor.GERENTE })
        assertEquals(3, salva.mensagens.count { it.autor == Autor.CLIENTE })
        val avaliacao = salva.avaliacao
        assertNotNull("A avaliação não foi salva", avaliacao)
        assertEquals(72, avaliacao!!.total)
        val idPergunta = salva.mensagens.first { it.texto == FALA_PERGUNTA }.id
        val idProposta = salva.mensagens.first { it.texto == FALA_PROPOSTA }.id
        assertEquals(listOf(idPergunta, idProposta), avaliacao.resumoMensagens)
        assertTrue(
            avaliacao.comentarios.any {
                it.tipo == TipoComentario.PONTO_FRACO && it.reescrita == REESCRITA_FRACA
            },
        )
    }

    /** A conta conectada depois de o app abrir vale na hora, mesmo sem a tela de Conta avisar a conclusão. */
    @Test fun contaConectadaComOAppAbertoLiberaAConversa() {
        check(prefsConta().edit().clear().commit())
        ActivityScenario.launch(MainActivity::class.java).use {
            clicar("Casos")
            clicar(NOME_NA_LISTA)
            esperar(hasText("Conversar") and hasClickAction() and isEnabled())
            runBlocking { Dependencias.conta.definirChaveApi(CHAVE_FICTICIA) }

            clicar("Conversar")

            achar("$NOME_PERSONA, 46")
        }
    }

    /** C6A.8: achar o erro no replay, praticar outra abordagem, comparar e revisar, sem tocar na original. */
    @Test fun repetirPeloReplayComparaPreservaAOriginalEAgendaARevisao() {
        val original = conversaAvaliada()
        runBlocking { Dependencias.arquivoConversas.salvar(original) }
        val idFraco = original.mensagens.first { it.texto == FALA_PROPOSTA }.id

        ActivityScenario.launch(MainActivity::class.java).use {
            clicar("Casos")
            clicar(NOME_NA_LISTA)
            clicar("Conversar")
            esperar(hasContentDescription("Pontuação total: 72 de 100"))
            clicar("Ver replay")
            achar("Replay")

            // A terceira fala é a proposta fraca: trocá-la recomeça da resposta anterior do cliente.
            clicar("Próxima fala")
            clicar("Próxima fala")
            clicar("Trocar esta fala e seguir")
            digitar(REESCRITA_FRACA)
            compose.onAllNodesWithText(FALA_PROPOSTA).assertCountEquals(0)
            clicarEnviar()
            achar(RESPOSTA_NEUTRA)
            clicar("Encerrar e avaliar")
            confirmarAvaliacao()

            esperar(hasContentDescription("Pontuação total: 80 de 100"))
            achar("Comparação com a tentativa original")
            achar("Original: 72/100 · esta tentativa: 80/100")
        }

        val salvas = runBlocking { Dependencias.arquivoConversas.listar() }.filter { it.casoId == CASO_ID }
        assertEquals(original, salvas.single { it.id == original.id })
        val tentativa = salvas.single { it.id != original.id }
        assertEquals(original.id, tentativa.tentativaDe)
        assertEquals(listOf(ID_FATO), tentativa.fatosRevelados)
        assertEquals(80, tentativa.avaliacao?.total)

        val progresso = Dependencias.progresso
        val revisao = runBlocking { progresso.revisoesPendentes(Long.MAX_VALUE) }.single { it.referencia == idFraco }
        val venceEm = revisao.proximaEm
        runBlocking { progresso.responderRevisao(revisao.id, RespostaRevisao.FACIL, venceEm) }
        val depois = runBlocking { progresso.revisoesPendentes(Long.MAX_VALUE) }.single { it.id == revisao.id }
        assertTrue("A resposta fácil deveria adiar a revisão", depois.proximaEm > venceEm)
    }

    /** Conversa pronta, avaliada pelo motor real sobre a IA simulada. Ids únicos: não há como apagar revisões. */
    private fun conversaAvaliada(): SessaoConversa {
        val prefixo = UUID.randomUUID().toString()
        val falas =
            listOf(
                Autor.GERENTE to FALA_PERGUNTA,
                Autor.CLIENTE to RESPOSTA_REVELACAO,
                Autor.GERENTE to FALA_PROPOSTA,
                Autor.CLIENTE to OBJECAO,
                Autor.GERENTE to FALA_RESPOSTA_OBJECAO,
                Autor.CLIENTE to RESPOSTA_FINAL,
            )
        return runBlocking {
            val caso = casoOficinaIpe()
            val sessao =
                SessaoConversa(
                    id = prefixo,
                    casoId = CASO_ID,
                    persona = Dependencias.geradorPersona.gerar(caso),
                    mensagens =
                        falas.mapIndexed { i, (autor, texto) ->
                            Mensagem(
                                "$prefixo-m$i",
                                autor,
                                texto,
                                i + 1L,
                                fatosRevelados = if (texto == RESPOSTA_REVELACAO) listOf(ID_FATO) else emptyList(),
                            )
                        },
                    fatosRevelados = listOf(ID_FATO),
                    criadaEm = 1,
                    atualizadaEm = 6,
                )
            sessao.copy(avaliacao = Dependencias.avaliadorConversa.avaliar(caso, sessao))
        }
    }

    private fun limparDadosDoCaso() =
        runBlocking {
            val banco = abrirBanco(contexto)
            banco
                .sessaoDao()
                .doCaso(CASO_ID, MODO_CONVERSA_NO_BANCO)
                .forEach { banco.sessaoDao().excluir(it.id) }
            banco.casoDao().excluir(CASO_ID)
        }

    private fun prefsConta() = contexto.getSharedPreferences("contraprova_conta", Context.MODE_PRIVATE)

    /** Restaura o conteúdo bruto das preferências da chave de API, sem chamar ContaUnificada.sair() (que pode revogar o ChatGPT pela rede). */
    private fun restaurarPrefsConta() {
        val editor = prefsConta().edit().clear()
        conteudoOriginalDaConta.forEach { (chave, valor) ->
            when (valor) {
                is String -> editor.putString(chave, valor)
                else -> throw IllegalStateException("Tipo inesperado nas preferências da conta: $chave")
            }
        }
        check(editor.commit()) { "Não foi possível restaurar as preferências da conta" }
    }

    private fun definirCampo(
        nome: String,
        valor: Any,
    ): Any? {
        val campo: Field = Dependencias::class.java.getDeclaredField(nome).apply { isAccessible = true }
        val anterior = campo.get(Dependencias)
        campo.set(Dependencias, valor)
        return anterior
    }

    /** Rola direto até o texto, em vez de adivinhar quantas páginas avançar. */
    private fun achar(texto: String) {
        esperar(hasText(texto))
        val no = compose.onAllNodesWithText(texto).onFirst()
        runCatching { no.performScrollTo() }
        no.assertIsDisplayed()
    }

    private fun clicar(texto: String) {
        val botao = hasText(texto) and hasClickAction() and isEnabled()
        esperar(botao)
        val no = compose.onAllNodes(botao).onFirst()
        runCatching { no.performScrollTo() }
        no.performClick()
    }

    private fun clicarEnviar() {
        val botao = hasContentDescription("Enviar fala") and hasClickAction() and isEnabled()
        esperar(botao)
        compose.onNode(botao).performClick()
    }

    private fun confirmarAvaliacao() {
        val botao = hasText("Encerrar e avaliar") and hasAnyAncestor(isDialog())
        esperar(botao)
        compose.onNode(botao).performClick()
    }

    private fun digitar(texto: String) {
        val campo = hasSetTextAction() and isEnabled()
        esperar(campo)
        compose.onNode(campo).performTextReplacement(texto)
    }

    private fun esperar(condicao: SemanticsMatcher) =
        try {
            compose.waitUntil("aparecer: ${condicao.description}", LIMITE_ESPERA_MS) {
                compose.onAllNodes(condicao).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (e: ComposeTimeoutException) {
            val arvore = compose.onAllNodes(isRoot()).printToString(maxDepth = Int.MAX_VALUE)
            throw AssertionError("${e.message}\nTela no momento da falha:\n$arvore", e)
        }

    private fun casoOficinaIpe(): Caso =
        Caso(
            id = CASO_ID,
            empresa =
                Empresa(
                    "Oficina Ipê",
                    "Oficina Ipê Serviços Automotivos Ltda.",
                    "Serviços",
                    "SP",
                    2012,
                    9,
                    "Caso totalmente fictício",
                ),
            nivel = Nivel.INICIANTE,
            incomum = false,
            pedido = Pedido("Capital de giro", 80000, 24, "Compra de peças", 6),
            dre = Dre("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0),
            balanco = Balanco("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            fluxo = FluxoCaixa("2026", 0, 0, 0),
            dividas = emptyList(),
            garantias = emptyList(),
            documentosFaltantes = emptyList(),
            fatosOcultos =
                listOf(
                    FatoOculto(
                        ID_FATO,
                        "A oficina atrasou duas faturas do fornecedor de peças",
                        "atraso com fornecedores",
                        "alto",
                    ),
                ),
            criadoEm = 1,
        )

    companion object {
        private const val CASO_ID = "caso-oficina-ipe"
        private const val MODO_CONVERSA_NO_BANCO = "conversa"
        private const val NOME_NA_LISTA = "Oficina Ipê"
        private const val CHAVE_FICTICIA = "chave-ficticia-sem-valor"
        private const val LIMITE_ESPERA_MS = 20_000L
        private const val ID_FATO = "atraso-fornecedor"
        private const val NOME_PERSONA = "Rosana Teixeira"

        private const val FALA_PERGUNTA = "Há algum atraso com fornecedores que eu deva conhecer antes de avançarmos?"
        private const val RESPOSTA_REVELACAO =
            "Tivemos atraso em duas faturas do fornecedor de peças, mas já negociamos o parcelamento."
        private const val FALA_PROPOSTA = "Podemos pensar em 24 meses de prazo com 6 meses de carência."
        private const val OBJECAO = "Essa parcela ainda pesa no caixa e não sei se aguento."
        private const val FALA_RESPOSTA_OBJECAO =
            "Entendo a preocupação com a parcela. Vamos revisar o prazo com os números do fluxo juntos."
        private const val RESPOSTA_FINAL = "Combinado, então vamos ver os números juntos."

        private const val RESPOSTA_NEUTRA = "Entendi."
        private const val COMENTARIO_FORTE = "A pergunta sobre fornecedores trouxe o atraso logo no começo."
        private const val COMENTARIO_FRACO = "A proposta de prazo veio antes de conferir quanto o caixa aguenta."
        private const val REESCRITA_FRACA = "Antes de propor prazo, quanto da parcela cabe no caixa do mês?"
    }
}

/** Resposta do cliente simulada, decidida pela fala atual do gerente (regras fictícias do percurso). */
private class ProvedorSimulado : ProvedorIa {
    override suspend fun gerarJson(
        papel: Papel,
        prompt: String,
        schema: String,
        timeoutSegundos: Long,
    ): String =
        when (schema) {
            GeradorPersonaIa.SCHEMA -> personaSimulada().toString()
            ClienteVirtualIa.SCHEMA, ClienteVirtualIa.SCHEMA_LEGADO -> respostaClienteSimulada(prompt).toString()
            AvaliadorConversaIa.SCHEMA -> avaliacaoSimulada(prompt).toString()
            else -> throw IllegalStateException("Sem resposta simulada para o papel ${papel.name}")
        }
}

private data class Turno(
    val resposta: String,
    val fatos: List<String>,
    val humor: String,
)

private fun linhaComPrefixo(
    prompt: String,
    prefixo: String,
): String =
    prompt
        .lines()
        .firstOrNull { it.startsWith(prefixo) }
        ?.removePrefix(prefixo)
        .orEmpty()

private fun personaSimulada(): JsonObject =
    buildJsonObject {
        put("nome", "Rosana Teixeira")
        put("idade", 46)
        put("cargo", "Sócia-proprietária")
        put("temperamento", "Direta e cautelosa")
        put("estiloFala", "Fala rápido e direto, costuma começar as frases com olha.")
        put("prioridades", JsonArray(listOf(JsonPrimitive("Manter o caixa em dia com os fornecedores"))))
        put("irritaCom", JsonArray(listOf(JsonPrimitive("Promessa de aprovação"))))
        put("objecoes", JsonArray(listOf(JsonPrimitive("A parcela pesa no caixa"))))
        put("naoAceita", "Prazo curto com parcela alta")
    }

private fun respostaClienteSimulada(prompt: String): JsonObject {
    val fala = linhaComPrefixo(prompt, "FALA ATUAL DO GERENTE: ")
    val jaRevelados = linhaComPrefixo(prompt, "IDS JÁ REVELADOS: ")
    val turno =
        when {
            fala.contains("fornecedores") && !jaRevelados.contains("atraso-fornecedor") ->
                Turno(
                    "Tivemos atraso em duas faturas do fornecedor de peças, mas já negociamos o parcelamento.",
                    listOf("atraso-fornecedor"),
                    "cauteloso",
                )
            fala.contains("meses de prazo") ->
                Turno("Essa parcela ainda pesa no caixa e não sei se aguento.", emptyList(), "desconfiado")
            fala.contains("Entendo a preocupação") ->
                Turno("Combinado, então vamos ver os números juntos.", emptyList(), "aliviado")
            else -> Turno("Entendi.", emptyList(), "neutro")
        }
    return buildJsonObject {
        put("resposta", turno.resposta)
        put("fatosRevelados", JsonArray(turno.fatos.map { JsonPrimitive(it) }))
        put("humor", turno.humor)
        put("encerrar", "")
        put("tipoPergunta", if (fala.contains("?")) "DIRECIONADA" else "NENHUMA")
        put("tipoEncerramento", "")
    }
}

private fun avaliacaoSimulada(prompt: String): JsonObject {
    val falas = Json.parseToJsonElement(linhaComPrefixo(prompt, "Falas do gerente elegíveis: ")).jsonArray

    fun idDaFala(trecho: String): String =
        falas
            .map { it.jsonObject }
            .first { it["texto"]!!.jsonPrimitive.content.contains(trecho) }["id"]!!
            .jsonPrimitive.content
    val pergunta = idDaFala("fornecedores")
    if (falas.none {
            it.jsonObject["texto"]!!
                .jsonPrimitive.content
                .contains("meses de prazo")
        }
    ) {
        return avaliacaoDaRepeticao(pergunta, idDaFala("quanto da parcela cabe"))
    }
    val proposta = idDaFala("meses de prazo")
    val resposta = idDaFala("Entendo a preocupação")
    return buildJsonObject {
        put(
            "criterios",
            JsonArray(
                listOf(
                    criterioSimulado("descoberta", 12, "Fez a pergunta certa sobre fornecedores antes da proposta.", listOf(pergunta)),
                    criterioSimulado("escuta", 14, "Respondeu à preocupação do cliente sem ignorar o que ele trouxe.", listOf(resposta)),
                    criterioSimulado("clareza", 12, "Apresentou o prazo sem mostrar antes a conta do caixa.", listOf(proposta)),
                    criterioSimulado("objecoes", 11, "Reconheceu a objeção sobre a parcela e propôs revisar os números.", listOf(proposta, resposta)),
                    criterioSimulado("etica_compliance", 13, "Não prometeu aprovação e não pressionou o cliente.", listOf(resposta)),
                    criterioSimulado("proximo_passo", 10, "Combinou revisar os números juntos, sem data definida.", listOf(resposta)),
                ),
            ),
        )
        put("resumo", "Boa investigação do atraso com fornecedores; a proposta de prazo deveria vir depois dos números.")
        put("resumoMensagens", JsonArray(listOf(JsonPrimitive(pergunta), JsonPrimitive(proposta))))
        put(
            "comentarios",
            JsonArray(
                listOf(
                    comentarioSimulado(
                        pergunta,
                        "PONTO_FORTE",
                        "A pergunta sobre fornecedores trouxe o atraso logo no começo.",
                        "",
                    ),
                    comentarioSimulado(
                        proposta,
                        "PONTO_FRACO",
                        "A proposta de prazo veio antes de conferir quanto o caixa aguenta.",
                        "Antes de propor prazo, quanto da parcela cabe no caixa do mês?",
                    ),
                ),
            ),
        )
    }
}

/** Repetição sem a proposta apressada. A descoberta fica em 12: a repetição herda o fato contado antes do corte. */
private fun avaliacaoDaRepeticao(
    pergunta: String,
    melhor: String,
): JsonObject =
    buildJsonObject {
        put(
            "criterios",
            JsonArray(
                listOf(
                    criterioSimulado("descoberta", 12, "Perguntou sobre fornecedores.", listOf(pergunta)),
                    criterioSimulado("escuta", 17, "Partiu do que o cliente contou.", listOf(melhor)),
                    criterioSimulado("clareza", 15, "Perguntou pela conta do caixa antes do prazo.", listOf(melhor)),
                    criterioSimulado("objecoes", 11, "Evitou a objeção da parcela.", listOf(melhor)),
                    criterioSimulado("etica_compliance", 13, "Não prometeu aprovação.", listOf(melhor)),
                    criterioSimulado("proximo_passo", 12, "Abriu caminho para rever os números.", listOf(melhor)),
                ),
            ),
        )
        put("resumo", "A conta do caixa veio antes do prazo.")
        put("resumoMensagens", JsonArray(listOf(JsonPrimitive(melhor))))
        put(
            "comentarios",
            JsonArray(listOf(comentarioSimulado(melhor, "PONTO_FORTE", "A pergunta trouxe o caixa para a conversa.", ""))),
        )
    }

private fun criterioSimulado(
    id: String,
    nota: Int,
    justificativa: String,
    mensagens: List<String>,
): JsonObject =
    buildJsonObject {
        put("criterioId", id)
        put("nota", nota)
        put("justificativa", justificativa)
        put("mensagens", JsonArray(mensagens.map { JsonPrimitive(it) }))
    }

private fun comentarioSimulado(
    mensagemId: String,
    tipo: String,
    texto: String,
    reescrita: String,
): JsonObject =
    buildJsonObject {
        put("mensagemId", mensagemId)
        put("tipo", tipo)
        put("texto", texto)
        put("reescrita", reescrita)
    }
