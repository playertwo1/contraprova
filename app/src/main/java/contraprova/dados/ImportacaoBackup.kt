package contraprova.dados

import contraprova.analise.SessaoAnalise
import contraprova.caso.Caso
import contraprova.caso.MarcasCaso
import contraprova.caso.paraDocumento
import contraprova.conversa.SessaoConversa
import contraprova.progresso.EntradaDiario
import contraprova.progresso.ItemRevisao
import contraprova.progresso.MapaPontosCegos
import contraprova.progresso.OrigemRevisao
import contraprova.progresso.diasPraticados
import contraprova.treino.RegistroExercicioRapido
import contraprova.treino.paraEntidade
import kotlinx.serialization.json.Json
import java.time.ZoneId

/** Valores de `SessaoEntidade.modo` usados por ArquivoSessoesRoom e ArquivoConversasRoom. */
internal const val MODO_SESSAO_ANALISE = "analise"
internal const val MODO_SESSAO_CONVERSA = "conversa"

/** Contagem de um tipo de registro na prévia: o que entra, o que troca, o que fica e o que já é igual. */
data class ResumoImportacao(
    val tipo: String,
    val novos: Int,
    val substituidos: Int,
    val mantidos: Int,
    val iguais: Int,
)

/** Mesmo identificador nos dois lados com conteúdo diferente. A decisão é sempre pelo registro mais recente. */
data class ConflitoImportacao(
    val tipo: String,
    val rotulo: String,
    val backupSubstitui: Boolean,
)

/** Resultado da prévia: nada foi gravado. [pacote] é o estado final que a restauração grava. */
data class PlanoImportacao(
    val pacote: DadosBackup,
    val resumos: List<ResumoImportacao>,
    val conflitos: List<ConflitoImportacao>,
) {
    val temMudancas: Boolean get() = resumos.any { it.novos > 0 || it.substituidos > 0 }
}

internal class Mesclagem<T>(
    val valores: List<T>,
    val resumo: ResumoImportacao,
    val conflitos: List<ConflitoImportacao>,
)

/**
 * Junta registros do banco com os do backup por identificador. Em conflito, vence o mais recente
 * segundo [ordem]; em empate, o registro atual fica.
 */
internal fun <T : Any, K : Any> mesclarMaisRecente(
    tipo: String,
    atuais: List<T>,
    recebidos: List<T>,
    chave: (T) -> K,
    ordem: Comparator<T>,
    rotulo: (T) -> String,
): Mesclagem<T> {
    val resultado = LinkedHashMap<K, T>()
    atuais.forEach { resultado[chave(it)] = it }
    var novos = 0
    var substituidos = 0
    var mantidos = 0
    var iguais = 0
    val conflitos = mutableListOf<ConflitoImportacao>()
    recebidos.forEach { recebido ->
        val k = chave(recebido)
        val atual = resultado[k]
        when {
            atual == null -> {
                novos++
                resultado[k] = recebido
            }
            atual == recebido -> iguais++
            ordem.compare(recebido, atual) > 0 -> {
                substituidos++
                resultado[k] = recebido
                conflitos +=
                    ConflitoImportacao(tipo, rotulo(recebido), true)
            }
            else -> {
                mantidos++
                conflitos += ConflitoImportacao(tipo, rotulo(atual), false)
            }
        }
    }
    return Mesclagem(
        resultado.values.toList(),
        ResumoImportacao(tipo, novos, substituidos, mantidos, iguais),
        conflitos,
    )
}

private fun trecho(texto: String) =
    texto.replace('\n', ' ').let {
        if (it.length > 40) {
            it.take(40) + "…"
        } else {
            it
        }
    }

internal val ordemCaso: Comparator<Caso> =
    compareBy {
        maxOf(
            it.criadoEm,
            it.fraco?.registradoEm ?: 0L,
        )
    }
internal val ordemAnalise: Comparator<SessaoAnalise> = compareBy { it.atualizadaEm }
internal val ordemConversa: Comparator<SessaoConversa> = compareBy { it.atualizadaEm }
internal val ordemMapa: Comparator<MapaPontosCegos> = compareBy { it.geradoEm }

/**
 * Em conflito de revisão, vence o registro modificado mais recentemente ([ItemRevisao.atualizadoEm]).
 * Quando ambos são legados (sem carimbo) ou empatam no instante, desempata por histórico de respostas,
 * etapa e próxima data.
 */
internal val ordemRevisao: Comparator<ItemRevisao> =
    compareBy<ItemRevisao> {
        it.atualizadoEm
    }.thenBy { it.respostas.size }
        .thenBy { it.etapa }
        .thenBy { it.proximaEm }
internal val ordemDiario: Comparator<EntradaDiario> = compareBy { it.criadaEm }

/**
 * Mesmo id: fica o ciclo cujo fim é mais tardio. Com o mesmo fim, o iniciado pelo usuário vence o automático;
 * empate nos dois mantém o registro atual.
 */
internal val ordemCiclo: Comparator<CicloBackup> =
    compareBy<CicloBackup> {
        it.fimMs
    }.thenBy { it.iniciadoPeloUsuario }
internal val ordemMarcas: Comparator<MarcasCaso> = compareBy { it.atualizadaEm }
internal val ordemExercicio: Comparator<RegistroExercicioRapido> = compareBy { it.respondidoEm }

/**
 * Mesmo id e mesmo conteúdo contam como iguais e o registro fica.
 * Se o fim diferir, fica o fim mais tardio; empate de fim mantém o atual.
 */
internal val ordemTrecho: Comparator<TrechoBackup> = compareBy { it.fimMs }

internal fun mesclarRevisoes(
    atuais: List<ItemRevisao>,
    recebidas: List<ItemRevisao>,
) = mesclarMaisRecente("Revisão", atuais, recebidas, { it.id }, ordemRevisao, { trecho(it.texto) })

internal fun mesclarDiario(
    atuais: List<EntradaDiario>,
    recebidas: List<EntradaDiario>,
) = mesclarMaisRecente("Diário", atuais, recebidas, { it.id }, ordemDiario, { trecho(it.texto) })

/**
 * Monta a prévia de uma restauração sem gravar nada.
 * Recusa o backup inteiro (IllegalArgumentException) se sessões, mapas, revisões ou trechos apontarem para casos,
 * mensagens ou sessões que não existem nem no backup nem no banco atual, ou se um exercício rápido for inválido.
 * [idsDeReferencia] são os casos da biblioteca embutida; sem eles, nenhum exercício é aceito.
 */
fun planejarImportacao(
    recebido: DadosBackup,
    atual: DadosBackup,
    idsDeReferencia: Set<String> = emptySet(),
    zona: ZoneId = ZoneId.systemDefault(),
): PlanoImportacao {
    val casos = mesclarMaisRecente("Caso", atual.casos, recebido.casos, { it.id }, ordemCaso, { it.empresa.nomeFantasia })
    val analises =
        mesclarMaisRecente("Análise", atual.analises, recebido.analises, {
            it.id
        }, ordemAnalise, { "Análise de ${trecho(it.casoId)}" })
    val conversas =
        mesclarMaisRecente("Conversa", atual.conversas, recebido.conversas, {
            it.id
        }, ordemConversa, {
            if (it.ehEncontro) {
                "Encontro (${trecho(it.clienteId ?: it.persona?.nome ?: it.id)})"
            } else {
                "Conversa de ${trecho(it.casoId)}"
            }
        })
    val mapas =
        mesclarMaisRecente("Mapa", atual.mapas, recebido.mapas, {
            it.sessaoId
        }, ordemMapa, { "Mapa da sessão ${trecho(it.sessaoId)}" })
    val revisoes = mesclarRevisoes(atual.revisoes, recebido.revisoes)
    val diario = mesclarDiario(atual.diario, recebido.diario)
    val ciclos = mesclarMaisRecente("Ciclo", atual.ciclos, recebido.ciclos, { it.id }, ordemCiclo, { "Ciclo ${it.inicioMs}" })
    val trechosAtivos =
        mesclarMaisRecente("Trecho", atual.trechos, recebido.trechos, {
            it.id
        }, ordemTrecho, { "Trecho de ${trecho(it.sessaoId)}" })
    val exercicios =
        mesclarMaisRecente("Exercício rápido", atual.exerciciosRapidos, recebido.exerciciosRapidos, {
            it.id
        }, ordemExercicio, { it.tipo.rotulo })

    val idsCasos = casos.valores.mapTo(HashSet()) { it.id }
    val nomesCasos = casos.valores.associate { it.id to it.empresa.nomeFantasia }
    val marcas =
        mesclarMaisRecente("Marcas", atual.marcas, recebido.marcas, {
            it.casoId
        }, ordemMarcas, { "Marcas de ${trecho(nomesCasos[it.casoId] ?: it.casoId)}" })
    val idsMensagens = conversas.valores.flatMapTo(HashSet()) { s -> s.mensagens.map { it.id } }
    val idsSessoes = HashSet<String>(analises.valores.size + conversas.valores.size)
    analises.valores.forEach { idsSessoes += it.id }
    conversas.valores.forEach { idsSessoes += it.id }

    fun exigir(
        quantidade: Int,
        descricao: String,
    ) = require(quantidade == 0) {
        "Backup inconsistente: $quantidade $descricao. Nada foi importado."
    }
    exigir(
        recebido.analises.count {
            it.casoId !in idsCasos
        },
        "análise(s) apontam para casos que não existem",
    )
    exigir(
        recebido.conversas.count {
            !it.ehEncontro && it.casoId !in idsCasos
        },
        "conversa(s) apontam para casos que não existem",
    )
    exigir(
        recebido.mapas.count {
            it.casoId !in idsCasos
        },
        "mapa(s) apontam para casos que não existem",
    )
    exigir(
        recebido.marcas.count {
            it.casoId !in idsCasos
        },
        "marca(s) apontam para casos que não existem",
    )
    exigir(
        recebido.revisoes.count {
            it.origem == OrigemRevisao.CONVERSA && it.referencia !in idsMensagens
        },
        "revisão(ões) apontam para mensagens de conversa que não existem",
    )
    exigir(
        recebido.trechos.count {
            it.sessaoId !in idsSessoes
        },
        "trecho(s) apontam para sessões que não existem",
    )
    exigir(
        recebido.exerciciosRapidos.count {
            it.id.isBlank() || it.respondidoEm <= 0 || it.casoReferenciaId !in idsDeReferencia
        },
        "exercício(s) rápido(s) com identificador, data ou caso de referência inválido",
    )

    val diasPraticadosNaImportacao = diasPraticados(analises.valores, conversas.valores, zona)
    val configuracao =
        recebido.configuracao.copy(
            diasProtegidosSequencia =
                normalizarDiasProtegidos(
                    atual.configuracao.diasProtegidosSequencia + recebido.configuracao.diasProtegidosSequencia,
                    diasExcluidos = diasPraticadosNaImportacao,
                ),
        )
    val pacote =
        DadosBackup(
            casos = casos.valores,
            analises = analises.valores,
            conversas = conversas.valores,
            mapas = mapas.valores,
            revisoes = revisoes.valores,
            diario = diario.valores,
            ciclos = ciclos.valores,
            trechos = trechosAtivos.valores,
            exerciciosRapidos = exercicios.valores,
            configuracao = configuracao,
            marcas = marcas.valores,
        )
    val todos =
        listOf(
            casos.resumo to casos.conflitos,
            analises.resumo to analises.conflitos,
            conversas.resumo to conversas.conflitos,
            mapas.resumo to mapas.conflitos,
            revisoes.resumo to revisoes.conflitos,
            diario.resumo to diario.conflitos,
            ciclos.resumo to ciclos.conflitos,
            trechosAtivos.resumo to trechosAtivos.conflitos,
            exercicios.resumo to exercicios.conflitos,
            marcas.resumo to marcas.conflitos,
        )
    return PlanoImportacao(pacote, todos.map { it.first }, todos.flatMap { it.second })
}

private val jsonImportacao = Json { ignoreUnknownKeys = true }

/** Grava o resultado de [planejarImportacao] numa única transação Room. */
class ImportadorBackup(
    private val dao: RestauracaoDao,
) {
    /** [aposEtapa] é chamado dentro da transação depois de cada etapa; uma exceção dele desfaz tudo (usado em testes). */
    suspend fun aplicar(
        plano: PlanoImportacao,
        aposEtapa: (String) -> Unit = {},
    ) {
        val p = plano.pacote
        dao.restaurar(
            casos =
                p.casos.map {
                    CasoEntidade(
                        it.id,
                        it.criadoEm,
                        jsonImportacao.encodeToString(Caso.serializer(), it),
                    )
                },
            sessoes =
                p.analises.map {
                    SessaoEntidade(
                        id = it.id,
                        casoId = it.casoId.takeIf(String::isNotBlank),
                        modo = MODO_SESSAO_ANALISE,
                        criadaEm = it.criadaEm,
                        dados = jsonImportacao.encodeToString(SessaoAnalise.serializer(), it),
                        origem = "CASO",
                        clienteId = null,
                        situacaoId = null,
                    )
                } +
                    p.conversas.map {
                        SessaoEntidade(
                            id = it.id,
                            casoId = it.casoId.takeIf(String::isNotBlank),
                            modo = MODO_SESSAO_CONVERSA,
                            criadaEm = it.criadaEm,
                            dados = jsonImportacao.encodeToString(SessaoConversa.serializer(), it),
                            origem = it.origem.name,
                            clienteId = it.clienteId,
                            situacaoId = it.situacaoId,
                        )
                    },
            mapas =
                p.mapas.map {
                    MapaEntidade(
                        it.sessaoId,
                        it.casoId,
                        it.geradoEm,
                        jsonImportacao.encodeToString(MapaPontosCegos.serializer(), it),
                    )
                },
            revisoes =
                p.revisoes.map {
                    revisaoParaEntidade(
                        it,
                        jsonImportacao.encodeToString(ItemRevisao.serializer(), it),
                    )
                },
            diario =
                p.diario.map {
                    DiarioEntidade(
                        it.id,
                        it.criadaEm,
                        jsonImportacao.encodeToString(EntradaDiario.serializer(), it),
                    )
                },
            ciclos =
                p.ciclos.map {
                    CicloEntidade(it.id, it.inicioMs, it.fimMs, it.iniciadoPeloUsuario)
                },
            trechos = p.trechos.map { TrechoEntidade(it.id, it.sessaoId, it.inicioMs, it.fimMs) },
            exercicios = p.exerciciosRapidos.map { it.paraEntidade() },
            documentos = p.marcas.map { it.paraDocumento() } + DocumentoEntidade(CHAVE_CONFIG, codificarConfig(p.configuracao)),
            aposEtapa = aposEtapa,
        )
    }
}
