package contraprova.progresso

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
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
import contraprova.conversa.AvaliacaoConversa
import contraprova.conversa.ComentarioReplay
import contraprova.conversa.SessaoConversa
import contraprova.conversa.TipoComentario
import contraprova.dados.BancoContraprova
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Revisões e mapa em Room real, em arquivo: cada teste reabre o banco para conferir o que ficou gravado. */
@RunWith(AndroidJUnit4::class)
class ProgressoRoomTest {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var banco: BancoContraprova
    private val agora = 1_800_000_000_000L
    private val pontos = listOf("ciclo_caixa", "sazonalidade")

    @Before fun abrir() {
        contexto.deleteDatabase(NOME)
        banco = novoBanco()
    }

    @After fun apagar() {
        banco.close()
        contexto.deleteDatabase(NOME)
    }

    private fun novoBanco() = Room.databaseBuilder(contexto, BancoContraprova::class.java, NOME).build()

    private fun reabrir() {
        banco.close()
        banco = novoBanco()
    }

    private fun arquivo() = ArquivoProgressoRoom(banco.progressoDao())

    private fun servico(mapeador: MapeadorPontosCegos = Mapeador()) = ServicoProgressoPadrao(arquivo(), Casos, Sessoes, Conversas, mapeador, { agora })

    private fun item(
        id: String,
        referencia: String = id,
    ) = ItemRevisao(
        id,
        OrigemRevisao.PONTO_CEGO,
        referencia,
        "Explicação fictícia",
        proximaEm =
            agora - 1,
    )

    private suspend fun itens() = arquivo().revisoes().associateBy { it.id }

    /** Larga todas as chamadas no mesmo instante, em threads de fundo. */
    private suspend fun juntas(vararg chamadas: suspend () -> Unit) =
        kotlinx.coroutines.coroutineScope {
            val largada = CompletableDeferred<Unit>()
            val emCurso =
                chamadas.map { chamada ->
                    async(Dispatchers.IO) {
                        largada.await()
                        chamada()
                    }
                }
            largada.complete(Unit)
            withTimeout(30_000) { emCurso.awaitAll() }
            Unit
        }

    @Test fun toqueDuploEmSequenciaAvancaUmaVez() =
        runBlocking {
            arquivo().salvarRevisoes(listOf(item("a"), item("b")))
            val servico = servico()
            servico.responderRevisao("a", RespostaRevisao.ACERTEI, agora)
            servico.responderRevisao("a", RespostaRevisao.ACERTEI, agora + 1)
            servico.responderRevisao("b", RespostaRevisao.ACERTEI, agora)
            servico.responderRevisao("b", RespostaRevisao.ACERTEI, agora + 1)
            reabrir()
            assertEquals(1, itens().getValue("a").etapa)
            assertEquals(listOf(RespostaRevisao.ACERTEI), itens().getValue("a").respostas)
            assertEquals(1, itens().getValue("b").etapa)
        }

    @Test fun toqueDuploConcorrenteAvancaUmaVez() =
        runBlocking {
            val ids = (1..20).map { "r$it" }
            arquivo().salvarRevisoes(ids.map { item(it) })
            val primeiro = servico()
            val segundo = servico()
            ids.forEach { id ->
                juntas(
                    {
                        primeiro.responderRevisao(id, RespostaRevisao.ACERTEI, agora)
                    },
                    { segundo.responderRevisao(id, RespostaRevisao.ACERTEI, agora + 1) },
                    { segundo.responderRevisao(id, RespostaRevisao.ACERTEI, agora + 2) },
                )
            }
            reabrir()
            assertEquals(List(ids.size) { 1 }, ids.map { itens().getValue(it).etapa })
        }

    @Test fun falhaAoGravarAsRevisoesNaoDeixaMapaSemAgenda() =
        runBlocking {
            banco.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER falha_injetada BEFORE INSERT ON progresso_revisao BEGIN SELECT RAISE(ABORT, 'falha injetada'); END",
            )
            val resultado = runCatching { servico().aposAnalise(caso(), sessao("s")) }
            assertTrue(resultado.isFailure)
            reabrir()
            assertEquals(emptyList<MapaPontosCegos>(), arquivo().mapas())
            assertEquals(emptyList<ItemRevisao>(), arquivo().revisoes())

            banco.openHelper.writableDatabase.execSQL("DROP TRIGGER falha_injetada")
            servico().aposAnalise(caso(), sessao("s"))
            reabrir()
            assertEquals(listOf("s"), arquivo().mapas().map { it.sessaoId })
            assertEquals(
                listOf("s:ciclo_caixa", "s:sazonalidade"),
                arquivo()
                    .revisoes()
                    .map {
                        it.referencia
                    }.sorted(),
            )
        }

    @Test fun abrirMapaOrfaoDuasVezesCompletaAAgendaUmaVez() =
        runBlocking {
            arquivo().salvarMapa(mapa("s"))
            servico().mapaDaSessao("s", 5)
            servico().mapaDaSessao("s", 5)
            reabrir()
            assertEquals(
                listOf("s:ciclo_caixa", "s:sazonalidade"),
                arquivo()
                    .revisoes()
                    .map {
                        it.referencia
                    }.sorted(),
            )
        }

    @Test fun reconciliacaoNaoReiniciaConcluidaNemDuplicaReferenciaLegada() =
        runBlocking {
            val concluida = item("c", "s:ciclo_caixa").copy(etapa = 3, concluido = true)
            val legada = item("l", "sazonalidade").copy(etapa = 1)
            arquivo().salvarRevisoes(listOf(concluida, legada))
            arquivo().salvarMapa(mapa("s"))
            servico().mapaDaSessao("s", 5)
            reabrir()
            assertEquals(mapOf("c" to concluida, "l" to legada), itens())
        }

    @Test fun duasChamadasSimultaneasDeAposAnaliseCriamUmaSequenciaPorReferencia() =
        runBlocking {
            val sessoes = (1..20).map { "s$it" }
            sessoes.forEach { id ->
                val servico = servico(Mapeador(esperar = 2))
                juntas({
                    servico.aposAnalise(caso(), sessao(id))
                }, { servico.aposAnalise(caso(), sessao(id)) })
            }
            reabrir()
            val esperadas = sessoes.flatMap { id -> pontos.map { "$id:$it" } }.sorted()
            assertEquals(esperadas, arquivo().revisoes().map { it.referencia }.sorted())
        }

    @Test fun duasChamadasSimultaneasDeAposConversaCriamUmaSequenciaPorComentario() =
        runBlocking {
            val conversas = (1..20).map { "m$it" }
            val servico = servico()
            conversas.forEach { id ->
                juntas({ servico.aposConversa(conversa(id)) }, { servico.aposConversa(conversa(id)) })
            }
            reabrir()
            assertEquals(conversas.sorted(), arquivo().revisoes().map { it.referencia }.sorted())
        }

    @Test fun respostasIntercaladasAItensDiferentesPersistemAsDuas() =
        runBlocking {
            arquivo().salvarRevisoes(listOf(item("a"), item("b")))
            intercalar("a") { servico().responderRevisao("b", RespostaRevisao.FACIL, agora) }
            reabrir()
            assertEquals(listOf(RespostaRevisao.ACERTEI), itens().getValue("a").respostas)
            assertEquals(listOf(RespostaRevisao.FACIL), itens().getValue("b").respostas)
        }

    @Test fun segundaRespostaDuranteATransacaoDaPrimeiraNaoAvancaDeNovo() =
        runBlocking {
            arquivo().salvarRevisoes(listOf(item("a")))
            intercalar("a") { servico().responderRevisao("a", RespostaRevisao.FACIL, agora + 1) }
            reabrir()
            assertEquals(listOf(RespostaRevisao.ACERTEI), itens().getValue("a").respostas)
            assertEquals(1, itens().getValue("a").etapa)
        }

    /** Começa a responder [id] e dispara [outra] com a primeira transação ainda aberta, entre a leitura e a gravação. */
    private suspend fun intercalar(
        id: String,
        outra: suspend () -> Unit,
    ) = kotlinx.coroutines.coroutineScope {
        val dentro = CompletableDeferred<Unit>()
        val liberar = CountDownLatch(1)
        val primeira =
            async(Dispatchers.IO) {
                arquivo().atualizarRevisao(id) {
                    dentro.complete(Unit)
                    check(liberar.await(10, TimeUnit.SECONDS))
                    responder(it, RespostaRevisao.ACERTEI, agora)
                }
            }
        withTimeout(10_000) { dentro.await() }
        val segunda = async(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) { outra() }
        liberar.countDown()
        withTimeout(10_000) {
            primeira.await()
            segunda.await()
        }
    }

    @Test fun falhaEntreOMapaEAsRevisoesDesfazOsDois() =
        runBlocking {
            val falho =
                ArquivoProgressoRoom(banco.progressoDao(), aposEtapa = {
                    if (it ==
                        "mapa"
                    ) {
                        error("falha injetada")
                    }
                })
            val resultado =
                runCatching {
                    ServicoProgressoPadrao(falho, Casos, Sessoes, Conversas, Mapeador(), {
                        agora
                    }).aposAnalise(caso(), sessao("s"))
                }
            assertTrue(resultado.isFailure)
            reabrir()
            assertEquals(emptyList<MapaPontosCegos>(), arquivo().mapas())
            assertEquals(emptyList<ItemRevisao>(), arquivo().revisoes())

            servico().aposAnalise(caso(), sessao("s"))
            reabrir()
            assertEquals(listOf("s"), arquivo().mapas().map { it.sessaoId })
            assertEquals(2, arquivo().revisoes().size)
        }

    /** IA fictícia; com [esperar] = 2 as duas chamadas só saem dela quando ambas chegaram. */
    private inner class Mapeador(
        private val esperar: Int = 1,
    ) : MapeadorPontosCegos {
        private val chegadas =
            java.util.concurrent.atomic
                .AtomicInteger()
        private val todas = CompletableDeferred<Unit>()
        override val catalogo = CATALOGO_PONTOS

        override suspend fun mapear(
            caso: Caso,
            sessao: SessaoAnalise,
        ): MapaPontosCegos {
            if (chegadas.incrementAndGet() >= esperar) todas.complete(Unit)
            todas.await()
            return mapa(sessao.id)
        }
    }

    private fun mapa(sessaoId: String) =
        MapaPontosCegos(
            "c",
            sessaoId,
            pontos,
            emptyList(),
            emptyList(),
            geradoEm = agora,
            sessaoAtualizadaEm = 5,
        )

    private fun sessao(id: String) = SessaoAnalise(id, "c", criadaEm = 1, atualizadaEm = 5)

    private fun conversa(mensagem: String) =
        SessaoConversa(
            "v-$mensagem",
            "c",
            avaliacao =
                AvaliacaoConversa(
                    emptyList(),
                    50,
                    "",
                    listOf(
                        ComentarioReplay(
                            mensagem,
                            TipoComentario.PONTO_FRACO,
                            "Faltou prazo",
                            "Qual o prazo?",
                        ),
                    ),
                    agora,
                ),
            criadaEm = 1,
            atualizadaEm = 1,
        )

    private fun caso() =
        Caso(
            "c",
            Empresa(
                "Fictícia",
                "Fictícia LTDA",
                "varejo",
                "São Paulo/SP",
                2000,
                5,
                "História fictícia",
            ),
            Nivel.INICIANTE,
            false,
            Pedido("capital de giro", 1000, 12, "estoque", 0),
            Dre("2025", 10000, 0, 10000, 5000, 2000, 3000, 0, 0, 3000),
            Balanco("2025", 100, 100, 200, 50, 50, 100, 200, 30, 30, 30),
            FluxoCaixa("2025", 3000, 500, 700),
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            1,
        )

    private object Casos : ArquivoCasos {
        override suspend fun salvar(caso: Caso) = error("não usado")

        override suspend fun buscar(id: String) = error("não usado")

        override suspend fun listar() = error("não usado")

        override suspend fun marcarFraco(
            id: String,
            motivo: String,
            agora: Long,
        ) = error("não usado")
    }

    private object Sessoes : ArquivoSessoes {
        override suspend fun salvar(sessao: SessaoAnalise) = error("não usado")

        override suspend fun buscar(id: String) = error("não usado")

        override suspend fun listar() = error("não usado")

        override suspend fun doCaso(casoId: String) = error("não usado")
    }

    private object Conversas : ArquivoConversas {
        override suspend fun salvar(sessao: SessaoConversa) = error("não usado")

        override suspend fun buscar(id: String) = error("não usado")

        override suspend fun listar() = error("não usado")

        override suspend fun doCaso(casoId: String) = error("não usado")
    }

    private companion object {
        const val NOME = "progresso-room-teste.db"
    }
}
