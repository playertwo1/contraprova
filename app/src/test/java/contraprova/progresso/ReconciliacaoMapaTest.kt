package contraprova.progresso

import contraprova.analise.ArquivoSessoes
import contraprova.analise.Avaliacao
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.SessaoConversa
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** Mapa salvo sem a agenda: reabrir o mapa completa só o que falta. */
class ReconciliacaoMapaTest {
    private val arquivo = ArquivoEmMemoria()
    private val servico =
        ServicoProgressoPadrao(arquivo, Casos, Sessoes, Conversas, Mapeador, { 1_000L })

    private fun mapa(vararg esquecidos: String) =
        MapaPontosCegos(
            "c",
            "s",
            esquecidos.toList(),
            emptyList(),
            emptyList(),
            geradoEm = 1,
            sessaoAtualizadaEm = 5,
        )

    @Test fun abrirMapaOrfaoDuasVezesAgendaUmaSequenciaPorPonto() =
        runBlocking {
            arquivo.salvarMapa(mapa("ciclo_caixa", "sazonalidade"))
            servico.mapaDaSessao("s", 5)
            servico.mapaDaSessao("s", 5)
            assertEquals(
                listOf("s:ciclo_caixa", "s:sazonalidade"),
                arquivo.itens.values.map {
                    it.referencia
                },
            )
            assertEquals(1, arquivo.escritas)
        }

    @Test fun itemConcluidoEReferenciaLegadaNaoSaoRefeitos() =
        runBlocking {
            val concluido =
                ItemRevisao(
                    "a",
                    OrigemRevisao.PONTO_CEGO,
                    "s:ciclo_caixa",
                    "texto",
                    etapa = 3,
                    proximaEm = 1,
                    concluido = true,
                )
            val legado =
                ItemRevisao(
                    "b",
                    OrigemRevisao.PONTO_CEGO,
                    "sazonalidade",
                    "texto",
                    etapa = 1,
                    proximaEm = 2,
                )
            arquivo.itens["a"] = concluido
            arquivo.itens["b"] = legado
            arquivo.salvarMapa(mapa("ciclo_caixa", "sazonalidade"))
            servico.mapaDaSessao("s", 5)
            assertEquals(listOf(concluido, legado), arquivo.itens.values.toList())
            assertEquals(0, arquivo.escritas)
        }

    @Test fun mapaDesatualizadoNaoAgenda() =
        runBlocking {
            arquivo.salvarMapa(mapa("ciclo_caixa"))
            servico.mapaDaSessao("s", 6)
            assertEquals(0, arquivo.itens.size)
        }

    @Test fun mapaDaSessaoConcluidaDepoisDaNotaAbreSemRefazer() =
        runBlocking {
            arquivo.salvarMapa(mapa("ciclo_caixa"))
            val avaliacao = Avaliacao(emptyList(), 70, emptyList(), emptyList(), emptyList(), emptyList(), avaliadaEm = 4)
            val concluida = SessaoAnalise("s", "c", criadaEm = 1, atualizadaEm = 9, avaliacao = avaliacao)

            assertEquals(mapa("ciclo_caixa"), servico.mapaDaSessao(concluida))
            assertEquals(null, servico.mapaDaSessao(concluida.copy(avaliacao = avaliacao.copy(avaliadaEm = 8))))
        }

    private class ArquivoEmMemoria : ArquivoProgresso {
        val mapas = linkedMapOf<String, MapaPontosCegos>()
        val itens = linkedMapOf<String, ItemRevisao>()
        var escritas = 0

        override suspend fun salvarMapa(mapa: MapaPontosCegos) {
            mapas[mapa.sessaoId] = mapa
        }

        override suspend fun mapas() = mapas.values.toList()

        override suspend fun revisoes() = itens.values.toList()

        override suspend fun salvarRevisoes(itens: List<ItemRevisao>) {
            escritas++
            itens.forEach {
                this.itens[it.id] =
                    it
            }
        }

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

    private object Mapeador : MapeadorPontosCegos {
        override val catalogo = CATALOGO_PONTOS

        override suspend fun mapear(
            caso: Caso,
            sessao: SessaoAnalise,
        ) = error("não usado")
    }
}
