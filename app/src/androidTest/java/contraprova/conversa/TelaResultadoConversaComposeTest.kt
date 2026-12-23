package contraprova.conversa

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FatoOculto
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.dados.ModoTema
import contraprova.ui.ContraprovaTema
import org.junit.Rule
import org.junit.Test

/** Seções de desfecho, ponto forte e o que melhorar na tela de resultado. Dados fictícios. */
class TelaResultadoConversaComposeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun mostraDesfechoPontoFortePorFalaEOQueMelhorarComFalaMotivoEReescrita() {
        val sessao = sessaoComComentarios(encerramento = "Cliente pediu para encerrar.")
        exibir(sessao)

        exibido("Desfecho")
        exibido("Cliente pediu para encerrar.")
        exibido("Ponto forte")
        exibidoPrimeiro("“Qual o prazo que precisa?”")
        exibido("Pergunta objetiva.")
        exibido("O que melhorar")
        exibidoPrimeiro("“Vamos enviar os documentos amanhã.”")
        exibido("Faltou data para o envio.")
        exibido("Reescrita")
        exibido("Combinamos o envio até sexta?")
        compose.onNodeWithText("Elogio ao cliente.").assertDoesNotExist()
    }

    @Test
    fun semDesfechoExplicitoMostraEncerradaPorVoce() {
        exibir(sessaoComComentarios(encerramento = null))

        compose.onNodeWithText("Desfecho").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Encerrada por você").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun semComentariosDoTipoNaoMostraASecao() {
        val mensagens = mensagensFicticias()
        val avaliacao =
            AvaliacaoConversa(
                criterios = listOf(NotaCriterioConversa("clareza", 10, "Justificativa", listOf("g1"))),
                total = 10,
                resumo = "Resumo fictício",
                comentarios = listOf(ComentarioReplay("c1", TipoComentario.NEUTRO, "Cliente concordou.", null)),
                avaliadaEm = 1,
            )
        exibir(sessao(mensagens, encerramento = null, avaliacao = avaliacao))

        compose.onNodeWithText("Desfecho").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Ponto forte").assertDoesNotExist()
        compose.onNodeWithText("O que melhorar").assertDoesNotExist()
    }

    private fun exibido(texto: String) {
        compose.onNodeWithText(texto).performScrollTo().assertIsDisplayed()
    }

    private fun exibidoPrimeiro(texto: String) {
        val primeiro = compose.onAllNodesWithText(texto).onFirst()
        primeiro.performScrollTo()
        primeiro.assertIsDisplayed()
    }

    private fun exibir(sessao: SessaoConversa) {
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaResultadoConversa(
                    caso = caso(),
                    inicial = sessao,
                    avaliador = AvaliadorFixo(sessao.avaliacao!!),
                    arquivo = ArquivoEmMemoria(),
                    onSessao = {},
                    onReplay = {},
                    onVoltar = {},
                )
            }
        }
    }

    private fun sessaoComComentarios(encerramento: String?): SessaoConversa {
        val avaliacao =
            AvaliacaoConversa(
                criterios =
                    listOf(
                        NotaCriterioConversa("clareza", 10, "Justificativa fictícia", listOf("g1", "g2")),
                    ),
                total = 10,
                resumo = "Resumo fictício",
                comentarios =
                    listOf(
                        ComentarioReplay("g1", TipoComentario.PONTO_FORTE, "Pergunta objetiva.", ""),
                        ComentarioReplay("c1", TipoComentario.PONTO_FORTE, "Elogio ao cliente.", ""),
                        ComentarioReplay("g2", TipoComentario.PONTO_FRACO, "Faltou data para o envio.", "Combinamos o envio até sexta?"),
                        ComentarioReplay("c1", TipoComentario.NEUTRO, "Cliente respondeu.", ""),
                    ),
                avaliadaEm = 1,
            )
        return sessao(mensagensFicticias(), encerramento, avaliacao)
    }

    private fun mensagensFicticias() =
        listOf(
            Mensagem("g1", Autor.GERENTE, "Qual o prazo que precisa?", 1),
            Mensagem("c1", Autor.CLIENTE, "Uns 40 dias.", 2),
            Mensagem("g2", Autor.GERENTE, "Vamos enviar os documentos amanhã.", 3),
        )

    private fun sessao(
        mensagens: List<Mensagem>,
        encerramento: String?,
        avaliacao: AvaliacaoConversa? = null,
    ) = SessaoConversa(
        id = "s",
        casoId = "c",
        mensagens = mensagens,
        encerramento = encerramento,
        avaliacao = avaliacao,
        criadaEm = 1,
        atualizadaEm = 1,
    )

    private class AvaliadorFixo(
        private val avaliacao: AvaliacaoConversa,
    ) : AvaliadorConversa {
        override val criterios =
            listOf(CriterioConversa("clareza", "Clareza", "Explicou condições com clareza?", 15))

        override suspend fun avaliar(
            caso: Caso,
            sessao: SessaoConversa,
        ): AvaliacaoConversa = avaliacao
    }

    private class ArquivoEmMemoria : ArquivoConversas {
        override suspend fun salvar(sessao: SessaoConversa) {}

        override suspend fun buscar(id: String): SessaoConversa? = null

        override suspend fun listar(): List<SessaoConversa> = emptyList()

        override suspend fun doCaso(casoId: String): SessaoConversa? = null
    }

    private fun caso() =
        Caso(
            "c",
            Empresa("Fictícia", "Fictícia LTDA", "serviços", "Cidade/BR", 2000, 5, "Negócio fictício"),
            Nivel.INICIANTE,
            false,
            Pedido("capital", 1000, 12, "caixa", 0),
            Dre("2025", 10000, 0, 10000, 5000, 2000, 3000, 0, 0, 3000),
            Balanco("2025", 1, 1, 2, 1, 0, 1, 2, 30, 20, 0),
            FluxoCaixa("2025", 3000, 0, 0),
            emptyList(),
            emptyList(),
            emptyList(),
            listOf(FatoOculto("f1", "Reinvestiu dividendos", "destinação do lucro", "alto")),
            1,
        )
}
