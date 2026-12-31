package contraprova.config

import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.app.ActivityOptionsCompat
import androidx.test.platform.app.InstrumentationRegistry
import contraprova.analise.ArquivoSessoes
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasos
import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.SessaoConversa
import contraprova.dados.ConfigApp
import contraprova.dados.DadosBackup
import contraprova.dados.ModoTema
import contraprova.dados.RepositorioConfig
import contraprova.dados.exportarBackup
import contraprova.dados.lerBackup
import contraprova.dados.montarBackup
import contraprova.progresso.EntradaDiario
import contraprova.progresso.ItemRevisao
import contraprova.progresso.MapaPontosCegos
import contraprova.progresso.MetricasD9
import contraprova.progresso.RetencaoRevisao
import contraprova.progresso.ServicoProgresso
import contraprova.ui.ContraprovaTema
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

/**
 * Backup pela tela de Configurações. Importar arquivo inválido ou cifrado com senha errada não pode gravar nada nos
 * repositórios nem na configuração; exportar por cima de um arquivo maior precisa gerar um backup que restaura. O seletor de arquivos é substituído por um registro falso que devolve
 * um arquivo temporário do cacheDir. Dados fictícios.
 */
class BackupComposeTest {
    @get:Rule val compose = createComposeRule()
    private val contexto = InstrumentationRegistry.getInstrumentation().targetContext
    private val arquivosTemporarios = mutableListOf<File>()

    private val repo = RepoConfigEmMemoria()
    private val casos = CasosEmMemoria()
    private val sessoes = SessoesEmMemoria()
    private val conversas = ConversasEmMemoria()
    private val progresso = ProgressoEmMemoria()

    @After fun apagarArquivos() {
        arquivosTemporarios.forEach { it.delete() }
    }

    @Test fun backupVazioSemFormatoNaoGravaNada() {
        importarEsperandoRejeicao(
            conteudo = "{}",
            trechoEsperado = "não é um backup Contraprova válido",
        )
    }

    @Test fun jsonDesconhecidoSemVersaoNaoGravaNada() {
        importarEsperandoRejeicao(
            conteudo = """{"qualquer":true}""",
            trechoEsperado = "não é um backup Contraprova válido",
        )
    }

    @Test fun versaoIncompativelNaoGravaNada() {
        val conteudo =
            """
            {"formato":"contraprova-backup","versao":99,"casos":[],"analises":[],"conversas":[],
            "mapas":[],"revisoes":[],"diario":[],"ciclos":[],"trechos":[],"exerciciosRapidos":[],
            "configuracao":{}}
            """.trimIndent()
        importarEsperandoRejeicao(conteudo = conteudo, trechoEsperado = "Versão de backup não suportada: 99")
    }

    @Test fun jsonCortadoNaoGravaNada() {
        val completo = montarBackup(DadosBackup(casos = listOf(casoFicticio())))
        importarEsperandoRejeicao(
            conteudo = completo.substring(0, completo.length / 2),
            trechoEsperado = "não é um backup Contraprova válido",
        )
    }

    @Test fun backupCifradoComSenhaErradaMostraErroENaoGravaNada() {
        val cifrado =
            exportarBackup(
                DadosBackup(casos = listOf(casoFicticio())),
                senha = SENHA_CORRETA,
            )
        val uri = arquivoTemporario(cifrado)
        exibirTela(uri)
        val antes = instantaneo()

        compose.onNodeWithText("Importar backup").performClick()
        compose.waitUntil("diálogo de senha do backup", LIMITE_ESPERA_MS) {
            compose.onAllNodesWithText("Backup protegido por senha").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasSetTextAction()).performTextInput(SENHA_ERRADA)
        compose.onNodeWithText("Abrir").performClick()

        compose.waitUntil("erro de senha", LIMITE_DECIFRAGEM_MS) {
            compose.onAllNodesWithText(ERRO_SENHA).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(ERRO_SENHA).assertIsDisplayed()
        compose.onNodeWithText("Backup protegido por senha").assertIsDisplayed()
        compose.onAllNodesWithText("Prévia da importação").assertCountEquals(0)
        assertEquals(antes, instantaneo())
    }

    @Test fun exportarPorCimaDeArquivoMaiorGeraBackupQueRestaura() {
        val uri = arquivoTemporario("x".repeat(TAMANHO_ANTIGO))
        val destino = arquivosTemporarios.last()
        runBlocking { casos.salvar(casoFicticio()) }
        exibirTela(uri)

        compose.onNodeWithText("Exportar backup").performClick()
        compose.waitUntil("diálogo de exportação", LIMITE_ESPERA_MS) {
            compose.onAllNodesWithText("Sem senha").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Exportar").performClick()
        compose.waitUntil("backup exportado", LIMITE_ESPERA_MS) {
            compose.onAllNodesWithText("Backup exportado.").fetchSemanticsNodes().isNotEmpty()
        }

        assertTrue("Sobrou conteúdo antigo: ${destino.length()} bytes", destino.length() < TAMANHO_ANTIGO)
        assertEquals(listOf(casoFicticio()), lerBackup(destino.readText()).casos)
    }

    private fun importarEsperandoRejeicao(
        conteudo: String,
        trechoEsperado: String,
    ) {
        val uri = arquivoTemporario(conteudo)
        exibirTela(uri)
        val antes = instantaneo()

        compose.onNodeWithText("Importar backup").performClick()

        val mensagem = esperarMensagemDeRejeicao()
        assertTrue("Mensagem inesperada: $mensagem", mensagem.startsWith(PREFIXO_REJEICAO))
        assertTrue("Mensagem inesperada: $mensagem", mensagem.contains(trechoEsperado))
        compose.onAllNodesWithText("Prévia da importação").assertCountEquals(0)
        compose.onAllNodesWithText("Backup protegido por senha").assertCountEquals(0)
        assertEquals(antes, instantaneo())
    }

    private fun esperarMensagemDeRejeicao(): String {
        compose.waitUntil("mensagem de backup não importado", LIMITE_ESPERA_MS) {
            compose.onAllNodes(hasText(PREFIXO_REJEICAO, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        return compose
            .onAllNodes(hasText(PREFIXO_REJEICAO, substring = true))
            .fetchSemanticsNodes()
            .first()
            .config[SemanticsProperties.Text]
            .joinToString("") { it.text }
    }

    /** Estado dos repositórios e da configuração: qualquer gravação altera a contagem ou a configuração. */
    private fun instantaneo(): Instantaneo =
        Instantaneo(
            configuracao = repo.atual,
            gravacoesConfig = repo.gravacoes,
            gravacoesCasos = casos.gravacoes,
            gravacoesSessoes = sessoes.gravacoes,
            gravacoesConversas = conversas.gravacoes,
        )

    private fun exibirTela(uri: Uri) {
        val dono = donoDoRegistro(uri)
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides dono) {
                ContraprovaTema(ModoTema.CLARO) {
                    TelaConfiguracoesInterna(
                        repo = repo,
                        onVoltar = {},
                        casos = casos,
                        sessoes = sessoes,
                        conversas = conversas,
                        progresso = progresso,
                    )
                }
            }
        }
        compose.waitUntil("tela de configurações", LIMITE_ESPERA_MS) {
            compose.onAllNodesWithText("Backup").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Backup").performScrollTo().performClick()
        compose.waitUntil("subtela de backup", LIMITE_ESPERA_MS) {
            compose.onAllNodesWithText("Importar backup").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun arquivoTemporario(conteudo: String): Uri {
        val arquivo = File(contexto.cacheDir, "backup-ficticio-${UUID.randomUUID()}.json")
        arquivo.writeText(conteudo, Charsets.UTF_8)
        arquivosTemporarios += arquivo
        return Uri.fromFile(arquivo)
    }

    private data class Instantaneo(
        val configuracao: ConfigApp,
        val gravacoesConfig: Int,
        val gravacoesCasos: Int,
        val gravacoesSessoes: Int,
        val gravacoesConversas: Int,
    )

    private fun casoFicticio(): Caso =
        Caso(
            id = "caso-importacao-ficticio",
            empresa =
                Empresa(
                    "Padaria Aurora",
                    "Padaria Aurora Ltda.",
                    "Alimentação",
                    "SP",
                    2015,
                    6,
                    "Caso totalmente fictício",
                ),
            nivel = Nivel.INICIANTE,
            incomum = false,
            pedido = Pedido("Capital de giro", 40000, 12, "Farinha e energia", 3),
            dre = Dre("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0),
            balanco = Balanco("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            fluxo = FluxoCaixa("2026", 0, 0, 0),
            dividas = emptyList(),
            garantias = emptyList(),
            documentosFaltantes = emptyList(),
            fatosOcultos = emptyList(),
            criadoEm = 1,
        )

    companion object {
        private const val PREFIXO_REJEICAO = "Backup não importado"
        private const val ERRO_SENHA = "Senha incorreta ou arquivo alterado."
        private const val SENHA_CORRETA = "senha-ficticia-correta"
        private const val SENHA_ERRADA = "senha-ficticia-errada"
        private const val TAMANHO_ANTIGO = 1_000_000
        private const val LIMITE_ESPERA_MS = 20_000L

        // A senha passa pelo PBKDF2 (210 mil iterações): no emulator isso pode levar bem mais que a espera padrão.
        private const val LIMITE_DECIFRAGEM_MS = 60_000L
    }
}

/** Registro falso: entrega o arquivo escolhido para o contrato OpenDocument, sem abrir o seletor do sistema. */
private class RegistroComArquivoFalso(
    private val uri: Uri,
) : ActivityResultRegistry() {
    override fun <I, O> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?,
    ) {
        @Suppress("UNCHECKED_CAST")
        dispatchResult(requestCode, uri as O)
    }
}

private fun donoDoRegistro(uri: Uri): ActivityResultRegistryOwner =
    object : ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry = RegistroComArquivoFalso(uri)
    }

private class RepoConfigEmMemoria : RepositorioConfig {
    var atual: ConfigApp = ConfigApp()
        private set
    var gravacoes = 0
        private set

    override suspend fun carregar(): ConfigApp = atual

    override suspend fun salvar(c: ConfigApp) {
        gravacoes++
        atual = c
    }
}

private class CasosEmMemoria : ArquivoCasos {
    private val itens = mutableListOf<Caso>()
    var gravacoes = 0
        private set

    override suspend fun salvar(caso: Caso) {
        gravacoes++
        itens += caso
    }

    override suspend fun buscar(id: String): Caso? = itens.firstOrNull { it.id == id }

    override suspend fun listar(): List<Caso> = itens.toList()

    override suspend fun marcarFraco(
        id: String,
        motivo: String,
        agora: Long,
    ) {
        gravacoes++
    }
}

private class SessoesEmMemoria : ArquivoSessoes {
    var gravacoes = 0
        private set

    override suspend fun salvar(sessao: SessaoAnalise) {
        gravacoes++
    }

    override suspend fun buscar(id: String): SessaoAnalise? = null

    override suspend fun listar(): List<SessaoAnalise> = emptyList()

    override suspend fun doCaso(casoId: String): SessaoAnalise? = null
}

private class ConversasEmMemoria : ArquivoConversas {
    var gravacoes = 0
        private set

    override suspend fun salvar(sessao: SessaoConversa) {
        gravacoes++
    }

    override suspend fun buscar(id: String): SessaoConversa? = null

    override suspend fun listar(): List<SessaoConversa> = emptyList()

    override suspend fun doCaso(casoId: String): SessaoConversa? = null
}

/** Progresso em memória: lê vazio. */
private class ProgressoEmMemoria : ServicoProgresso {
    override suspend fun metricas(agora: Long): MetricasD9 = MetricasD9(0, 3)

    override suspend fun revisoesPendentes(agora: Long): List<ItemRevisao> = emptyList()

    override suspend fun retencaoRevisoes(): RetencaoRevisao = RetencaoRevisao(0)

    override suspend fun registrarDiario(
        texto: String,
        pontoId: String?,
        agora: Long,
    ) = Unit

    override suspend fun diario(): List<EntradaDiario> = emptyList()

    override suspend fun aposAnalise(
        caso: Caso,
        sessao: SessaoAnalise,
    ): MapaPontosCegos = error("não usado")

    override suspend fun mapaDaSessao(
        sessaoId: String,
        sessaoAtualizadaEm: Long?,
    ): MapaPontosCegos? = null

    override suspend fun aposConversa(sessao: SessaoConversa) = Unit
}
