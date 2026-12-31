package contraprova

import android.content.Context
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.conversa.Autor
import contraprova.conversa.AvaliacaoConversa
import contraprova.conversa.AvaliadorConversaIa
import contraprova.conversa.ClienteVirtualIa
import contraprova.conversa.ComentarioReplay
import contraprova.conversa.GeradorPersonaIa
import contraprova.conversa.Mensagem
import contraprova.conversa.NotaCriterioConversa
import contraprova.conversa.PersonaCliente
import contraprova.conversa.SessaoConversa
import contraprova.conversa.TipoComentario
import contraprova.conversa.TreinadorConversaIa
import contraprova.dados.abrirBanco
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import contraprova.progresso.ItemRevisao
import contraprova.progresso.OrigemRevisao
import contraprova.progresso.RespostaRevisao
import contraprova.progresso.ServicoProgresso
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.lang.reflect.Field
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/**
 * Retomada na MainActivity real com dois casos fictícios e conversas próprias (B03), e resultado já avaliado
 * que não reagenda nem duplica a revisão quando reaberto, mesmo depois de concluída (B12).
 * A IA não é chamada: as conversas são gravadas direto no banco e os motores recusam qualquer chamada.
 */
class RetomadaDoisCasosTest {
    // Vazia: a MainActivity só pode abrir depois de o @Before trocar os motores.
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentacao = InstrumentationRegistry.getInstrumentation()
    private val contexto: Context get() = instrumentacao.targetContext
    private val originais = mutableMapOf<String, Any>()
    private var conteudoOriginalDaConta: Map<String, Any?> = emptyMap()

    @Before fun prepararAmbiente() {
        Dependencias.inicializar(contexto)
        conteudoOriginalDaConta = prefsConta().all.toMap()
        runBlocking { Dependencias.conta.definirChaveApi(CHAVE_FICTICIA) }
        limparDados()
        val provedor = ProvedorIndisponivel()
        trocarCampo("provedorIa", provedor)
        trocarCampo("geradorPersona", GeradorPersonaIa(provedor))
        trocarCampo("clienteVirtual", ClienteVirtualIa(provedor))
        trocarCampo("treinadorConversa", TreinadorConversaIa(provedor))
        trocarCampo("avaliadorConversa", AvaliadorConversaIa(provedor, System::currentTimeMillis))
    }

    @After fun restaurarEstado() {
        originais.forEach { (nome, valor) -> definirCampo(nome, valor) }
        restaurarPrefsConta()
        limparDados()
    }

    @Test fun abrirCadaCasoMostraSomenteASuaConversa() {
        val conversaA = conversa(ID_SESSAO_A, CASO_A, "Marta Lima", FALA_A, RESPOSTA_A)
        val conversaB = conversa(ID_SESSAO_B, CASO_B, "Bruno Alves", FALA_B, RESPOSTA_B)
        runBlocking {
            Dependencias.arquivoCasos.salvar(casoFicticio(CASO_A, "Padaria Aurora", "Alimentação"))
            Dependencias.arquivoCasos.salvar(casoFicticio(CASO_B, "Clínica Sol", "Saúde"))
            Dependencias.arquivoConversas.salvar(conversaA)
            Dependencias.arquivoConversas.salvar(conversaB)
        }

        ActivityScenario.launch(MainActivity::class.java).use {
            abrirConversaDoCaso("Padaria Aurora")
            achar(FALA_A)
            achar(RESPOSTA_A)
            naoExiste(FALA_B)
            naoExiste(RESPOSTA_B)

            clicarPorDescricao("Voltar")
            abrirConversaDoCaso("Clínica Sol")
            achar(FALA_B)
            achar(RESPOSTA_B)
            naoExiste(FALA_A)
            naoExiste(RESPOSTA_A)
        }

        val salvaA = runBlocking { Dependencias.arquivoConversas.buscar(ID_SESSAO_A) }
        val salvaB = runBlocking { Dependencias.arquivoConversas.buscar(ID_SESSAO_B) }
        assertEquals(conversaA, salvaA)
        assertEquals(conversaB, salvaB)
        assertEquals(CASO_A, salvaA?.casoId)
        assertEquals(CASO_B, salvaB?.casoId)
    }

    @Test fun reabrirResultadoNaoDuplicaNemReabreRevisaoConcluida() {
        val prefixo = UUID.randomUUID().toString()
        val idPontoFraco = "$prefixo-g2"
        val sessao =
            SessaoConversa(
                id = "$prefixo-sessao",
                casoId = CASO_C,
                persona = persona("Helena Duarte"),
                mensagens =
                    listOf(
                        Mensagem("$prefixo-g1", Autor.GERENTE, "Quanto o caixa aguenta de parcela por mês?", 1),
                        Mensagem("$prefixo-c1", Autor.CLIENTE, "Uns oito mil, sem apertar a folha.", 2),
                        Mensagem(idPontoFraco, Autor.GERENTE, FALA_PONTO_FRACO, 3),
                    ),
                criadaEm = 1,
                atualizadaEm = 3,
                avaliacao =
                    AvaliacaoConversa(
                        criterios =
                            listOf(
                                NotaCriterioConversa("clareza", 8, "Fez a proposta antes da conta.", listOf(idPontoFraco)),
                            ),
                        total = 60,
                        resumo = "Boa escuta; a proposta veio cedo.",
                        comentarios =
                            listOf(
                                ComentarioReplay(
                                    idPontoFraco,
                                    TipoComentario.PONTO_FRACO,
                                    "A proposta veio antes da conta do caixa.",
                                    "Quanto o caixa aguenta por mês?",
                                ),
                            ),
                        avaliadaEm = 3,
                        resumoMensagens = listOf(idPontoFraco),
                    ),
            )
        runBlocking {
            Dependencias.arquivoCasos.salvar(casoFicticio(CASO_C, "Ateliê Vento", "Confecção"))
            Dependencias.arquivoConversas.salvar(sessao)
        }
        // Conta as chamadas de aposConversa concluídas: a tela não expõe esse fim, então o espião o marca.
        val progressoContado = ProgressoContando(Dependencias.progresso)
        trocarCampo("progresso", progressoContado)
        assertEquals(0, revisoesDaConversa(setOf(idPontoFraco)).size)

        ActivityScenario.launch(MainActivity::class.java).use {
            abrirConversaDoCaso(NOME_CASO_C)
            esperar(hasContentDescription("Pontuação total: 60 de 100"))
            esperarAposConversa(progressoContado, 1)
            val primeira = revisoesDaConversa(setOf(idPontoFraco))
            assertEquals(1, primeira.size)

            clicarPorDescricao("Voltar")
            abrirConversaDoCaso(NOME_CASO_C)
            esperar(hasContentDescription("Pontuação total: 60 de 100"))
            esperarAposConversa(progressoContado, 2)
            val reaberta = revisoesDaConversa(setOf(idPontoFraco))
            assertEquals(primeira.map { it.id }, reaberta.map { it.id })
            assertFalse(reaberta.single().concluido)

            // Conclui a sequência inteira pelo serviço: cada chamada usa o horário em que a revisão venceu.
            var item = reaberta.single()
            repeat(3) {
                runBlocking { Dependencias.progresso.responderRevisao(item.id, RespostaRevisao.ACERTEI, item.proximaEm) }
                item = revisoesDaConversa(setOf(idPontoFraco)).single { it.id == item.id }
            }
            assertTrue("A sequência deveria ter sido concluída", item.concluido)

            clicarPorDescricao("Voltar")
            abrirConversaDoCaso(NOME_CASO_C)
            esperar(hasContentDescription("Pontuação total: 60 de 100"))
            esperarAposConversa(progressoContado, 3)

            val depois = revisoesDaConversa(setOf(idPontoFraco))
            assertEquals(1, depois.size)
            assertEquals(item.id, depois.single().id)
            assertTrue("A revisão concluída não pode voltar como aberta", depois.single().concluido)
            val pendentes = runBlocking { Dependencias.progresso.revisoesPendentes(Long.MAX_VALUE) }
            assertFalse(pendentes.any { it.id == item.id })
        }
    }

    @Test fun semContaOResultadoAbreEAConversaEmAndamentoPedeLogin() {
        val avaliada =
            conversa(ID_SESSAO_A, CASO_A, "Marta Lima", FALA_A, RESPOSTA_A).copy(
                avaliacao =
                    AvaliacaoConversa(
                        criterios = listOf(NotaCriterioConversa("clareza", 8, "Foi direto.", emptyList())),
                        total = 60,
                        resumo = "Boa escuta.",
                        comentarios = emptyList(),
                        avaliadaEm = 3,
                    ),
            )
        runBlocking {
            Dependencias.arquivoCasos.salvar(casoFicticio(CASO_A, "Padaria Aurora", "Alimentação"))
            Dependencias.arquivoCasos.salvar(casoFicticio(CASO_B, "Clínica Sol", "Saúde"))
            Dependencias.arquivoConversas.salvar(avaliada)
            Dependencias.arquivoConversas.salvar(conversa(ID_SESSAO_B, CASO_B, "Bruno Alves", FALA_B, RESPOSTA_B))
            check(prefsConta().edit().clear().commit())
        }

        ActivityScenario.launch(MainActivity::class.java).use {
            abrirConversaDoCaso("Padaria Aurora")
            esperar(hasContentDescription("Pontuação total: 60 de 100"))

            clicarPorDescricao("Voltar")
            abrirConversaDoCaso("Clínica Sol")
            esperar(hasText("Conectar conta"))
            naoExiste(FALA_B)
        }
    }

    private fun esperarAposConversa(
        espiao: ProgressoContando,
        quantidade: Int,
    ) {
        compose.waitUntil("aposConversa concluído $quantidade vez(es)", LIMITE_ESPERA_MS) {
            espiao.concluidos.get() >= quantidade
        }
    }

    /** Revisões gravadas no banco para as referências dadas; sem DAO de exclusão, as de testes anteriores ficam. */
    private fun revisoesDaConversa(referencias: Set<String>): List<ItemRevisao> =
        runBlocking {
            abrirBanco(contexto)
                .progressoDao()
                .revisoes()
                .map { JSON.decodeFromString(ItemRevisao.serializer(), it.dados) }
                .filter { it.origem == OrigemRevisao.CONVERSA && it.referencia in referencias }
        }

    private fun abrirConversaDoCaso(nomeNaLista: String) {
        clicar("Casos")
        clicar(nomeNaLista)
        clicar("Conversar")
    }

    private fun achar(texto: String) {
        esperar(hasText(texto))
        compose.onAllNodesWithText(texto).onFirst().assertIsDisplayed()
    }

    private fun naoExiste(texto: String) {
        compose.onAllNodesWithText(texto).assertCountEquals(0)
    }

    private fun clicar(texto: String) {
        val botao = hasText(texto) and hasClickAction() and isEnabled()
        esperar(botao)
        compose.onAllNodes(botao).onFirst().performClick()
    }

    private fun clicarPorDescricao(descricao: String) {
        val botao = hasContentDescription(descricao) and hasClickAction() and isEnabled()
        esperar(botao)
        compose.onAllNodes(botao).onFirst().performClick()
    }

    private fun esperar(condicao: SemanticsMatcher) =
        compose.waitUntil("aparecer: ${condicao.description}", LIMITE_ESPERA_MS) {
            compose.onAllNodes(condicao).fetchSemanticsNodes().isNotEmpty()
        }

    private fun limparDados() =
        runBlocking {
            val banco = abrirBanco(contexto)
            CASOS_DO_TESTE.forEach { casoId ->
                banco
                    .sessaoDao()
                    // "conversa" é o modo gravado por ArquivoConversasRoom (MODO_CONVERSA é privado).
                    .doCaso(casoId, MODO_CONVERSA_NO_BANCO)
                    .forEach { banco.sessaoDao().excluir(it.id) }
                banco.casoDao().excluir(casoId)
            }
        }

    private fun trocarCampo(
        nome: String,
        valor: Any,
    ) {
        val anterior = definirCampo(nome, valor)
        if (!originais.containsKey(nome)) originais[nome] = anterior
    }

    private fun definirCampo(
        nome: String,
        valor: Any,
    ): Any {
        val campo: Field = Dependencias::class.java.getDeclaredField(nome).apply { isAccessible = true }
        val anterior = campo.get(Dependencias)
        campo.set(Dependencias, valor)
        return anterior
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

    private fun casoFicticio(
        id: String,
        nome: String,
        setor: String,
    ): Caso =
        Caso(
            id = id,
            empresa = Empresa(nome, "$nome Ltda.", setor, "SP", 2014, 7, "Caso totalmente fictício"),
            nivel = Nivel.INICIANTE,
            incomum = false,
            pedido = Pedido("Capital de giro", 50000, 12, "Estoque", 2),
            dre = Dre("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0),
            balanco = Balanco("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            fluxo = FluxoCaixa("2026", 0, 0, 0),
            dividas = emptyList(),
            garantias = emptyList(),
            documentosFaltantes = emptyList(),
            fatosOcultos = emptyList(),
            criadoEm = 1,
        )

    private fun persona(nome: String) =
        PersonaCliente(
            nome = nome,
            idade = 50,
            cargo = "Sócio-proprietário",
            temperamento = "Direto",
            estiloFala = "Fala curto e vai direto ao ponto.",
            prioridades = listOf("Manter o caixa em dia"),
            irritaCom = listOf("Pressa"),
            objecoes = listOf("A parcela pesa"),
            naoAceita = "Prazo curto com parcela alta",
        )

    private fun conversa(
        id: String,
        casoId: String,
        nomeCliente: String,
        falaGerente: String,
        respostaCliente: String,
    ) = SessaoConversa(
        id = id,
        casoId = casoId,
        persona = persona(nomeCliente),
        mensagens =
            listOf(
                Mensagem("$id-g1", Autor.GERENTE, falaGerente, 1),
                Mensagem("$id-c1", Autor.CLIENTE, respostaCliente, 2),
            ),
        criadaEm = 1,
        atualizadaEm = 2,
    )

    /** Motores de IA que falham se alguém os chamar: a retomada não deve precisar de rede. */
    private class ProvedorIndisponivel : ProvedorIa {
        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ): String = throw ErroIa("IA simulada indisponível nesta retomada.", TipoErroIa.OUTRO)
    }

    /** Observa o serviço real: conta quando cada chamada de aposConversa termina. */
    private class ProgressoContando(
        private val real: ServicoProgresso,
    ) : ServicoProgresso by real {
        val concluidos = AtomicInteger(0)

        override suspend fun aposConversa(sessao: SessaoConversa) {
            real.aposConversa(sessao)
            concluidos.incrementAndGet()
        }
    }

    companion object {
        private val JSON = Json { ignoreUnknownKeys = true }
        private const val CASO_A = "caso-retomada-padaria"
        private const val CASO_B = "caso-retomada-clinica"
        private const val CASO_C = "caso-retomada-atelie"
        private val CASOS_DO_TESTE = listOf(CASO_A, CASO_B, CASO_C)
        private const val ID_SESSAO_A = "sessao-retomada-padaria"
        private const val ID_SESSAO_B = "sessao-retomada-clinica"
        private const val NOME_CASO_C = "Ateliê Vento"
        private const val MODO_CONVERSA_NO_BANCO = "conversa"
        private const val CHAVE_FICTICIA = "chave-ficticia-sem-valor"
        private const val LIMITE_ESPERA_MS = 20_000L
        private const val FALA_A = "Como está o caixa da padaria neste mês?"
        private const val RESPOSTA_A = "Apertado, mas os fornecedores seguem em dia."
        private const val FALA_B = "Quanto a clínica fatura por mês com as consultas?"
        private const val RESPOSTA_B = "Perto de noventa mil, sem contar os convênios."
        private const val FALA_PONTO_FRACO = "Podemos fechar em vinte e quatro parcelas já nesta semana."
    }
}
