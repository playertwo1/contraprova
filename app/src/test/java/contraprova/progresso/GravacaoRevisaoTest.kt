package contraprova.progresso

import contraprova.analise.ArquivoSessoes
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.SessaoConversa
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/** Toque duplo na mesma revisão não pode gravar duas respostas; um toque depois da gravação pode. */
class GravacaoRevisaoTest {
    @Test fun segundoToqueNoMesmoIdEnquantoGravaNaoDuplicaAResposta() =
        runBlocking {
            val item =
                ItemRevisao("r", OrigemRevisao.PONTO_CEGO, "s:ciclo_caixa", "texto", proximaEm = 0)
            val arquivo = ArquivoRevisao(item)
            val servico =
                ServicoProgressoPadrao(
                    arquivo,
                    CasosVazio,
                    SessoesVazias,
                    ConversasVazias,
                    MapeadorParado,
                )
            coroutineScope {
                launch { servico.responderRevisao("r", RespostaRevisao.ACERTEI, 10) }
                while (arquivo.entrou.get() == 0) yield()
                launch { servico.responderRevisao("r", RespostaRevisao.FACIL, 11) }
                yield()
                arquivo.seguir.complete(Unit)
            }
            assertEquals(1, arquivo.escritas)
            assertEquals(
                1,
                arquivo.salvas
                    .single()
                    .respostas.size,
            )
            // Um toque depois só vale quando o item vence de novo.
            servico.responderRevisao("r", RespostaRevisao.PARCIAL, 30L * 24 * 60 * 60 * 1000)
            assertEquals(2, arquivo.escritas)
            assertEquals(
                2,
                arquivo.salvas
                    .single()
                    .respostas.size,
            )
        }

    @Test fun segundoToqueDepoisDeGravadaARespostaNaoAvancaDeNovo() =
        runBlocking {
            val arquivo =
                ArquivoRevisao(
                    ItemRevisao("r", OrigemRevisao.PONTO_CEGO, "s:ciclo_caixa", "texto", proximaEm = 0),
                )
            arquivo.seguir.complete(Unit)
            val servico =
                ServicoProgressoPadrao(
                    arquivo,
                    CasosVazio,
                    SessoesVazias,
                    ConversasVazias,
                    MapeadorParado,
                )
            servico.responderRevisao("r", RespostaRevisao.ACERTEI, 10)
            servico.responderRevisao("r", RespostaRevisao.ACERTEI, 11)
            assertEquals(1, arquivo.salvas.single().etapa)
            assertEquals(1, arquivo.escritas)
        }

    @Test fun concluirDuasVezesAvancaUmaVez() =
        runBlocking {
            val arquivo =
                ArquivoRevisao(
                    ItemRevisao("r", OrigemRevisao.PONTO_CEGO, "s:ciclo_caixa", "texto", etapa = 2, proximaEm = 0),
                )
            arquivo.seguir.complete(Unit)
            val servico =
                ServicoProgressoPadrao(
                    arquivo,
                    CasosVazio,
                    SessoesVazias,
                    ConversasVazias,
                    MapeadorParado,
                )
            servico.responderRevisao("r", RespostaRevisao.ACERTEI, 10)
            servico.responderRevisao("r", RespostaRevisao.ACERTEI, 11)
            val salva = arquivo.salvas.single()
            assertEquals(3, salva.etapa)
            assertTrue(salva.concluido)
            assertEquals(1, arquivo.escritas)
        }

    @Test fun toqueDuploEmRevisaoAntecipadaUsaEstadoEsperadoEAvancaUmaVez() =
        runBlocking {
            val futura =
                ItemRevisao(
                    id = "r-futura",
                    origem = OrigemRevisao.PONTO_CEGO,
                    referencia = "s:ciclo_caixa",
                    texto = "texto",
                    etapa = 0,
                    proximaEm = 100_000L,
                )
            val arquivo = ArquivoRevisao(futura)
            arquivo.seguir.complete(Unit)
            val servico =
                ServicoProgressoPadrao(
                    arquivo,
                    CasosVazio,
                    SessoesVazias,
                    ConversasVazias,
                    MapeadorParado,
                )
            val esperado = futura.estadoEsperado()
            servico.responderRevisao("r-futura", RespostaRevisao.PARCIAL, 10L, permitirAntecipada = true, estadoEsperado = esperado)
            servico.responderRevisao("r-futura", RespostaRevisao.PARCIAL, 11L, permitirAntecipada = true, estadoEsperado = esperado)
            val salva = arquivo.salvas.single()
            assertEquals(1, arquivo.escritas)
            assertEquals(0, salva.etapa)
            assertEquals(listOf(RespostaRevisao.PARCIAL), salva.respostas)
        }

    private class ArquivoRevisao(
        inicial: ItemRevisao,
    ) : ArquivoProgresso {
        var salvas = listOf(inicial)
        var escritas = 0
        val entrou = AtomicInteger(0)
        val seguir = CompletableDeferred<Unit>()
        private val transacao = Mutex()

        // Imita a transação do banco: um item é lido e gravado por uma chamada de cada vez.
        override suspend fun atualizarRevisao(
            id: String,
            transformar: (ItemRevisao) -> ItemRevisao?,
        ) = transacao.withLock { super.atualizarRevisao(id, transformar) }

        override suspend fun revisoes(): List<ItemRevisao> {
            if (entrou.incrementAndGet() == 1) seguir.await()
            return salvas
        }

        override suspend fun salvarRevisoes(itens: List<ItemRevisao>) {
            escritas++
            salvas = itens
        }

        override suspend fun salvarMapa(mapa: MapaPontosCegos) = Unit

        override suspend fun mapas() = emptyList<MapaPontosCegos>()

        override suspend fun diario() = emptyList<EntradaDiario>()

        override suspend fun salvarDiario(entradas: List<EntradaDiario>) = Unit

        override suspend fun ciclos() = emptyList<CicloProgresso>()

        override suspend fun salvarCiclos(itens: List<CicloProgresso>) = Unit

        override suspend fun trechos() = emptyMap<String, List<TrechoAtivo>>()

        override suspend fun salvarTrecho(
            sessaoId: String,
            trecho: TrechoAtivo,
        ) = Unit
    }

    private object CasosVazio : ArquivoCasos {
        override suspend fun salvar(caso: Caso): Unit = erro()

        override suspend fun buscar(id: String): Caso? = erro()

        override suspend fun listar(): List<Caso> = erro()

        override suspend fun marcarFraco(
            id: String,
            motivo: String,
            agora: Long,
        ): Unit = erro()

        private fun erro(): Nothing = error("não usado")
    }

    private object SessoesVazias : ArquivoSessoes {
        override suspend fun salvar(sessao: SessaoAnalise): Unit = erro()

        override suspend fun buscar(id: String): SessaoAnalise? = erro()

        override suspend fun listar(): List<SessaoAnalise> = erro()

        override suspend fun doCaso(casoId: String): SessaoAnalise? = erro()

        private fun erro(): Nothing = error("não usado")
    }

    private object ConversasVazias : ArquivoConversas {
        override suspend fun salvar(sessao: SessaoConversa): Unit = erro()

        override suspend fun buscar(id: String): SessaoConversa? = erro()

        override suspend fun listar(): List<SessaoConversa> = erro()

        override suspend fun doCaso(casoId: String): SessaoConversa? = erro()

        private fun erro(): Nothing = error("não usado")
    }

    private object MapeadorParado : MapeadorPontosCegos {
        override val catalogo = emptyList<PontoChave>()

        override suspend fun mapear(
            caso: Caso,
            sessao: SessaoAnalise,
        ) = error("não usado")
    }
}
