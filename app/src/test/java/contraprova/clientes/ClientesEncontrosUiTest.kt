package contraprova.clientes

import androidx.lifecycle.SavedStateHandle
import contraprova.NavegacaoViewModel
import contraprova.Rota
import contraprova.analise.ArquivoSessoes
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.Autor
import contraprova.conversa.ELENCO_CLIENTES
import contraprova.conversa.Mensagem
import contraprova.conversa.OrigemConversa
import contraprova.conversa.PARES_PROIBIDOS_ENCONTRO
import contraprova.conversa.SITUACOES_ENCONTRO
import contraprova.conversa.SessaoConversa
import contraprova.conversa.VERSAO_CONTEUDO_ENCONTROS
import contraprova.conversa.casoSinteticoDaSessao
import contraprova.conversa.motivoParProibido
import contraprova.conversa.parEncontroPermitido
import contraprova.conversa.situacaoEncontro
import contraprova.normalizarEspacos
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ClientesEncontrosUiTest {
    @Test
    fun criarSessaoEncontroPreencheMetadadosEIncluiMensagemInicialSoQuandoClienteAbre() {
        val cliente = ELENCO_CLIENTES.first()
        val gerenteAbre = SITUACOES_ENCONTRO.first { it.quemFalaPrimeiro == Autor.GERENTE }
        val clienteAbre = SITUACOES_ENCONTRO.first { it.quemFalaPrimeiro == Autor.CLIENTE }

        val sessaoGerente =
            criarSessaoEncontro(
                cliente = cliente,
                situacao = gerenteAbre,
                nivel = 4,
                treinadorLigado = false,
                encontrosAnterioresDoCliente = emptyList(),
                idSessao = "enc-1",
                idMensagemInicial = "msg-1",
                agora = 100L,
            )
        assertEquals(OrigemConversa.ENCONTRO, sessaoGerente.origem)
        assertTrue(sessaoGerente.ehEncontro)
        assertEquals("", sessaoGerente.casoId)
        assertEquals(cliente.id, sessaoGerente.clienteId)
        assertEquals(gerenteAbre.id, sessaoGerente.situacaoId)
        assertEquals(4, sessaoGerente.nivelEncontro)
        assertEquals(VERSAO_CONTEUDO_ENCONTROS, sessaoGerente.versaoConteudo)
        assertFalse(sessaoGerente.treinadorLigado)
        assertTrue(sessaoGerente.mensagens.isEmpty())

        val sessaoCliente =
            criarSessaoEncontro(
                cliente = cliente,
                situacao = clienteAbre,
                nivel = 99,
                treinadorLigado = true,
                encontrosAnterioresDoCliente = listOf(sessaoGerente),
                idSessao = "enc-2",
                idMensagemInicial = "msg-2",
                agora = 200L,
            )
        assertEquals(5, sessaoCliente.nivelEncontro)
        assertTrue(sessaoCliente.treinadorLigado)
        assertEquals(1, sessaoCliente.mensagens.size)
        assertEquals(Autor.CLIENTE, sessaoCliente.mensagens.first().autor)
        assertEquals("msg-2", sessaoCliente.mensagens.first().id)
        assertNotEquals(sessaoGerente.aberturaIndice, sessaoCliente.aberturaIndice)
    }

    @Test
    fun doisEncontrosSeguidosComMesmoClienteUsamAberturasDiferentes() {
        val cliente = ELENCO_CLIENTES.first { it.id == "juliana_mei" }
        val situacao = SITUACOES_ENCONTRO.first { it.quemFalaPrimeiro == Autor.CLIENTE }

        val primeiro =
            criarSessaoEncontro(
                cliente = cliente,
                situacao = situacao,
                nivel = 2,
                treinadorLigado = true,
                encontrosAnterioresDoCliente = emptyList(),
                idSessao = "s1",
                idMensagemInicial = "m1",
                agora = 10L,
            )
        val segundo =
            criarSessaoEncontro(
                cliente = cliente,
                situacao = situacao,
                nivel = 2,
                treinadorLigado = true,
                encontrosAnterioresDoCliente = listOf(primeiro),
                idSessao = "s2",
                idMensagemInicial = "m2",
                agora = 20L,
            )

        assertNotEquals(primeiro.aberturaIndice, segundo.aberturaIndice)
        assertNotEquals(primeiro.mensagens.first().texto, segundo.mensagens.first().texto)
    }

    @Test
    fun fichaEPreparoNuncaExpoemFatosOcultosGatilhosOuArmadilhas() {
        val proibidos =
            SITUACOES_ENCONTRO
                .flatMap { situacao ->
                    situacao.fatosOcultos.flatMap { listOf(it.descricao, it.gatilho) } + situacao.armadilhasEticas
                }.map(::normalizarEspacos)

        ELENCO_CLIENTES.forEach { cliente ->
            val textosFicha = textosVisiveisFichaCliente(cliente).joinToString(" ").let(::normalizarEspacos)
            val textosPreparo = textosVisiveisPrepararEncontro(cliente).joinToString(" ").let(::normalizarEspacos)

            proibidos.forEach { segredo ->
                assertFalse("Ficha de ${cliente.id} vazou: $segredo", textosFicha.contains(segredo))
                assertFalse("Preparo de ${cliente.id} vazou: $segredo", textosPreparo.contains(segredo))
            }
        }
    }

    @Test
    fun paresProibidosExplicamMotivoEFicamForaDosPermitidos() {
        assertEquals(5, PARES_PROIBIDOS_ENCONTRO.size)
        PARES_PROIBIDOS_ENCONTRO.keys.forEach { (clienteId, situacaoId) ->
            assertFalse(parEncontroPermitido(clienteId, situacaoId))
            val motivo = motivoParProibido(clienteId, situacaoId)
            assertNotNull(motivo)
            assertTrue(motivo!!.isNotBlank())
        }
    }

    @Test
    fun restauracaoDeEncontroSemCasoNoArquivoPreservaMensagensESemDuplicar() =
        runTest {
            val cliente = ELENCO_CLIENTES.first { it.id == "carlos_padaria" }
            val situacao = requireNotNull(situacaoEncontro("concorrencia"))
            val inicial =
                criarSessaoEncontro(
                    cliente = cliente,
                    situacao = situacao,
                    nivel = 3,
                    treinadorLigado = true,
                    encontrosAnterioresDoCliente = emptyList(),
                    idSessao = "enc-retomada",
                    idMensagemInicial = "m1",
                    agora = 1000L,
                )
            val emAndamento =
                inicial.copy(
                    mensagens =
                        inicial.mensagens +
                            listOf(
                                Mensagem("m2", Autor.GERENTE, "Como está o atendimento hoje?", 1100L),
                                Mensagem("m3", Autor.CLIENTE, "Tenho pressa, mas estou ouvindo.", 1200L, humor = "cauteloso"),
                            ),
                    atualizadaEm = 1200L,
                )
            val vm =
                NavegacaoViewModel(
                    SavedStateHandle(
                        mapOf(
                            NavegacaoViewModel.CHAVE_ROTA to Rota.CONVERSA.name,
                            NavegacaoViewModel.CHAVE_CASO to null,
                            NavegacaoViewModel.CHAVE_CONVERSA to emAndamento.id,
                        ),
                    ),
                )

            var rotaRestaurada: Rota? = null
            var casoRestaurado: Caso? = null
            var conversaRestaurada: SessaoConversa? = null

            vm.restaurar(
                escopo = this,
                arquivoCasos = CasosVazios(),
                arquivoSessoes = SessoesVazias(),
                arquivoConversas = ConversasFalsas(emAndamento),
            ) { rota, caso, _, conversa ->
                rotaRestaurada = rota
                casoRestaurado = caso
                conversaRestaurada = conversa
            }
            advanceUntilIdle()

            assertEquals(Rota.CONVERSA, rotaRestaurada)
            assertEquals(casoSinteticoDaSessao(emAndamento), casoRestaurado)
            assertEquals(emAndamento, conversaRestaurada)
            assertEquals(3, conversaRestaurada?.mensagens?.size)
            assertEquals(listOf("m1", "m2", "m3"), conversaRestaurada?.mensagens?.map { it.id })
            assertNull(vm.estado.value.casoId)
            assertNull(vm.estado.value.erro)
            assertFalse(vm.estado.value.carregando)
        }

    private class CasosVazios : ArquivoCasos {
        override suspend fun salvar(caso: Caso) = Unit

        override suspend fun buscar(id: String): Caso? = null

        override suspend fun listar(): List<Caso> = emptyList()

        override suspend fun marcarFraco(
            id: String,
            motivo: String,
            agora: Long,
        ) = Unit
    }

    private class SessoesVazias : ArquivoSessoes {
        override suspend fun salvar(sessao: SessaoAnalise) = Unit

        override suspend fun buscar(id: String): SessaoAnalise? = null

        override suspend fun listar(): List<SessaoAnalise> = emptyList()

        override suspend fun doCaso(casoId: String): SessaoAnalise? = null
    }

    private class ConversasFalsas(
        vararg sessoes: SessaoConversa,
    ) : ArquivoConversas {
        private val dados = sessoes.associateBy { it.id }

        override suspend fun salvar(sessao: SessaoConversa) = Unit

        override suspend fun buscar(id: String): SessaoConversa? = dados[id]

        override suspend fun listar(): List<SessaoConversa> = dados.values.toList()

        override suspend fun doCaso(casoId: String): SessaoConversa? = dados.values.firstOrNull { it.casoId == casoId }
    }
}
