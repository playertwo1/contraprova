package contraprova.progresso

import contraprova.dados.ChaveRevisaoEntidade
import contraprova.dados.CicloEntidade
import contraprova.dados.DiarioEntidade
import contraprova.dados.MapaEntidade
import contraprova.dados.ProgressoDao
import contraprova.dados.RegistroFalhas
import contraprova.dados.RevisaoEntidade
import contraprova.dados.TrechoEntidade
import contraprova.dados.revisaoParaEntidade
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * Progresso em registros individuais (um por mapa, revisão e entrada de diário).
 * Salvar só insere ou substitui por identificador e nunca apaga: um registro ilegível é ignorado na leitura,
 * mas continua no banco para recuperação, em vez de ser sobrescrito por uma lista parcial.
 */
class ArquivoProgressoRoom(
    private val dao: ProgressoDao,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    /** Só para injetar falhas em testes: etapas de [salvarMapaERevisoes]. */
    private val aposEtapa: (String) -> Unit = {},
) : ArquivoProgresso {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun salvarMapa(mapa: MapaPontosCegos) {
        val entidade = withContext(dispatcher) { entidade(mapa) }
        dao.salvarMapas(listOf(entidade))
    }

    override suspend fun mapas(): List<MapaPontosCegos> {
        val entidades = dao.mapas()
        return withContext(dispatcher) {
            entidades.mapNotNull { decodificar("mapa", MapaPontosCegos.serializer(), it.dados) }
        }
    }

    override suspend fun mapaPorSessao(sessaoId: String): MapaPontosCegos? {
        val entidade = dao.mapaPorSessao(sessaoId) ?: return null
        return withContext(dispatcher) {
            decodificar("mapa", MapaPontosCegos.serializer(), entidade.dados)
        }
    }

    override suspend fun salvarRevisao(item: ItemRevisao) {
        val entidade = withContext(dispatcher) { entidade(item) }
        dao.salvarRevisao(entidade)
    }

    override suspend fun salvarRevisoes(itens: List<ItemRevisao>) {
        if (itens.isEmpty()) return
        val entidades = withContext(dispatcher) { itens.map(::entidade) }
        dao.salvarRevisoes(entidades)
    }

    override suspend fun retencaoRevisoes(): RetencaoRevisao {
        val contagem = dao.retencaoRevisoes()
        return RetencaoRevisao(
            total = contagem.naoLembrei + contagem.parcial + contagem.acertei + contagem.facil,
            naoLembrei = contagem.naoLembrei,
            parcial = contagem.parcial,
            acertei = contagem.acertei,
            facil = contagem.facil,
        )
    }

    override suspend fun chavesExistentes(
        origem: OrigemRevisao,
        referencias: Collection<String>,
    ): Set<ChaveRevisao> {
        if (referencias.isEmpty()) return emptySet()
        val unicas = referencias.distinct()
        val encontradas = HashSet<ChaveRevisao>()
        for (bloco in unicas.chunked(500)) {
            dao.chavesExistentes(origem.name, bloco).mapNotNullTo(encontradas, ::paraChave)
        }
        return encontradas
    }

    // As transformações abaixo rodam dentro da transação, já fora da thread principal.
    override suspend fun atualizarRevisao(
        id: String,
        transformar: (ItemRevisao) -> ItemRevisao?,
    ) = dao.atualizarRevisao(id) { atual -> decodificar(atual)?.let(transformar)?.let(::entidade) }

    override suspend fun salvarMapaERevisoes(
        mapa: MapaPontosCegos?,
        origem: OrigemRevisao,
        referenciasCandidatas: Collection<String>,
        novas: (Set<ChaveRevisao>) -> List<ItemRevisao>,
    ) {
        val entidadeDoMapa = mapa?.let { withContext(dispatcher) { entidade(it) } }
        dao.salvarMapaERevisoes(
            mapa = entidadeDoMapa,
            origem = origem.name,
            referenciasCandidatas = referenciasCandidatas.toList(),
            novas = { atuais ->
                novas(atuais.mapNotNullTo(HashSet(), ::paraChave)).map(::entidade)
            },
            aposEtapa = aposEtapa,
        )
    }

    override suspend fun revisoes(): List<ItemRevisao> {
        val entidades = dao.revisoes()
        return withContext(dispatcher) {
            entidades.mapNotNull { decodificar("revisão", ItemRevisao.serializer(), it.dados) }
        }
    }

    override suspend fun revisaoPorId(id: String): ItemRevisao? {
        val entidade = dao.revisaoPorId(id) ?: return null
        return withContext(dispatcher) {
            decodificar("revisão", ItemRevisao.serializer(), entidade.dados)
        }
    }

    override suspend fun revisoesPendentes(agora: Long): List<ItemRevisao> {
        val entidades = dao.revisoesPendentes(agora)
        return withContext(dispatcher) {
            entidades.mapNotNull { decodificar("revisão", ItemRevisao.serializer(), it.dados) }
        }
    }

    override suspend fun revisoesProximas(
        agora: Long,
        ate: Long?,
    ): List<ItemRevisao> {
        val entidades = dao.revisoesProximas(agora, ate)
        return withContext(dispatcher) {
            entidades.mapNotNull { decodificar("revisão", ItemRevisao.serializer(), it.dados) }
        }
    }

    override suspend fun revisoesSuspensas(): List<ItemRevisao> {
        val entidades = dao.revisoesSuspensas()
        return withContext(dispatcher) {
            entidades.mapNotNull { decodificar("revisão", ItemRevisao.serializer(), it.dados) }
        }
    }

    override suspend fun excluirRevisao(id: String) = dao.excluirRevisao(id)

    override suspend fun contarRevisoesPendentes(agora: Long): Int = dao.contarRevisoesPendentes(agora)

    override suspend fun salvarEntradaDiario(entrada: EntradaDiario) {
        val entidade =
            withContext(dispatcher) {
                DiarioEntidade(
                    entrada.id,
                    entrada.criadaEm,
                    json.encodeToString(EntradaDiario.serializer(), entrada),
                )
            }
        dao.salvarEntradaDiario(entidade)
    }

    override suspend fun salvarDiario(entradas: List<EntradaDiario>) {
        if (entradas.isEmpty()) return
        val entidades =
            withContext(dispatcher) {
                entradas.map {
                    DiarioEntidade(
                        it.id,
                        it.criadaEm,
                        json.encodeToString(EntradaDiario.serializer(), it),
                    )
                }
            }
        dao.salvarDiario(entidades)
    }

    override suspend fun diario(): List<EntradaDiario> {
        val entidades = dao.diario()
        return withContext(dispatcher) {
            entidades.mapNotNull { decodificar("diário", EntradaDiario.serializer(), it.dados) }
        }
    }

    override suspend fun diarioOrdenado(): List<EntradaDiario> {
        val entidades = dao.diarioOrdenado()
        return withContext(dispatcher) {
            entidades.mapNotNull { decodificar("diário", EntradaDiario.serializer(), it.dados) }
        }
    }

    override suspend fun ciclos(): List<CicloProgresso> =
        dao.ciclos().map {
            CicloProgresso(it.inicioMs, it.fimMs, it.iniciadoPeloUsuario)
        }

    override suspend fun salvarCiclos(itens: List<CicloProgresso>) =
        dao.salvarCiclos(
            itens.map {
                CicloEntidade(it.inicioMs.toString(), it.inicioMs, it.fimMs, it.iniciadoPeloUsuario)
            },
        )

    override suspend fun trechos(): Map<String, List<TrechoAtivo>> = dao.trechos().groupBy({ it.sessaoId }, { TrechoAtivo(it.inicioMs, it.fimMs) })

    override suspend fun salvarTrecho(
        sessaoId: String,
        trecho: TrechoAtivo,
    ) = dao.salvarTrechos(
        listOf(
            TrechoEntidade(
                "$sessaoId@${trecho.inicioMs}",
                sessaoId,
                trecho.inicioMs,
                trecho.fimMs,
            ),
        ),
    )

    private fun entidade(mapa: MapaPontosCegos) =
        MapaEntidade(
            mapa.sessaoId,
            mapa.casoId,
            mapa.geradoEm,
            json.encodeToString(MapaPontosCegos.serializer(), mapa),
        )

    private fun entidade(item: ItemRevisao) =
        revisaoParaEntidade(
            item,
            json.encodeToString(ItemRevisao.serializer(), item),
        )

    private fun paraChave(chave: ChaveRevisaoEntidade): ChaveRevisao? =
        OrigemRevisao.entries
            .firstOrNull { it.name == chave.origem }
            ?.let { ChaveRevisao(it, chave.referencia) }

    private fun decodificar(entidade: RevisaoEntidade): ItemRevisao? = decodificar("revisão", ItemRevisao.serializer(), entidade.dados)

    private fun <T> decodificar(
        tipo: String,
        serializador: KSerializer<T>,
        texto: String,
    ): T? =
        try {
            json.decodeFromString(serializador, texto)
        } catch (
            e: Exception,
        ) {
            RegistroFalhas.registrar("ler registro de $tipo", e)
            null
        }
}
