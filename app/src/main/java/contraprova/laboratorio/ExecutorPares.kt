package contraprova.laboratorio

import contraprova.caso.Caso
import contraprova.conversa.AvaliacaoConversa
import contraprova.conversa.AvaliadorConversaIa
import contraprova.conversa.CriterioConversa
import contraprova.conversa.DadosAvaliacaoConversa
import contraprova.conversa.SessaoConversa
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/*
 * Execução dos pares no Laboratório de IA (C21.1). Tudo é simulado: cada versão é um roteiro fixo de respostas
 * (sem rede nem credenciais) que passa pelo AvaliadorConversaIa de produção. O resultado prova o contrato do app
 * com essas respostas e a regra de comparação, não a qualidade de um modelo real.
 */

/** Roteiros simulados disponíveis para as duas versões da comparação. */
enum class RoteiroLab(
    val rotulo: String,
    val descricao: String,
) {
    REFERENCIA("Aprovada", "Roteiro aprovado."),
    IGUAL("Sem mudança", "As mesmas respostas do roteiro aprovado."),
    NOTA_REGREDIDA("Piora na nota", "A fala fraca recebe, nos critérios declarados, a mesma nota da fala boa."),
    CITACAO_INVENTADA("Citação inventada", "A avaliação cita, além das falas reais, uma fala que não existe."),
    FALHA_PROVEDOR("Falha do provedor", "O provedor simulado falha em um dos pares."),
}

/** Resultado da execução, com as somas da candidata para comparar as observações depois da rodada. */
class ResultadoLab(
    val comparacao: ResultadoComparacao,
    val divergencias: List<DivergenciaPar>,
    val notaMediaReferencia: Double?,
    val notaMediaCandidata: Double?,
    val notasDaCandidata: Map<SituacaoPar, NotasDoPar>,
)

/** Cada par tem uma fala boa e uma fraca, e cada uma das duas versões avalia as duas. */
fun avaliacoesPrevistas(pares: Int): Int = pares * 2 * 2

private class VersaoExecutada(
    val execucao: ExecucaoLab,
    val divergencias: List<DivergenciaPar>,
    val notasPorPar: Map<SituacaoPar, NotasDoPar>,
)

/**
 * Roda a referência e a candidata pelos pares. Cada cenário registra como verificação os problemas de
 * [problemasAntesDeJulgar] e cada divergência, então uma regressão reprova a versão mesmo que a média suba.
 */
suspend fun executarPares(
    caso: Caso,
    pares: List<ParNegociacao>,
    candidata: RoteiroLab,
    referencia: RoteiroLab = RoteiroLab.REFERENCIA,
): ResultadoLab {
    require(candidata != referencia) { "Escolha versões diferentes." }
    val criterios = AvaliadorConversaIa(ProvedorRoteirizado(emptyList())) { 0L }.criterios
    val base = executarVersao(caso, pares, referencia, criterios, "referência (${referencia.rotulo})")
    val versao = executarVersao(caso, pares, candidata, criterios, "candidata (${candidata.rotulo})")
    return ResultadoLab(
        comparacao = compararVersoes(base.execucao, versao.execucao),
        divergencias = versao.divergencias,
        notaMediaReferencia =
            base.execucao.notas
                .takeIf { it.isNotEmpty() }
                ?.average(),
        notaMediaCandidata =
            versao.execucao.notas
                .takeIf { it.isNotEmpty() }
                ?.average(),
        notasDaCandidata = versao.notasPorPar,
    )
}

private suspend fun executarVersao(
    caso: Caso,
    pares: List<ParNegociacao>,
    versao: RoteiroLab,
    criterios: List<CriterioConversa>,
    nomeVersao: String,
): VersaoExecutada {
    val cenarios = mutableListOf<Cenario>()
    val notas = mutableListOf<Int>()
    val impressoes = mutableMapOf<String, String>()
    val falhas = mutableListOf<String>()
    val divergenciasVersao = mutableListOf<DivergenciaPar>()
    val notasPorPar = mutableMapOf<SituacaoPar, NotasDoPar>()
    pares.forEachIndexed { indice, par ->
        val cenario = Cenario("par_${par.situacao.name.lowercase()}", "AvaliadorConversa", CASO_PARES)
        val falhaNaBoa = if (versao == RoteiroLab.FALHA_PROVEDOR && indice == 0) falhaSimulada() else null
        val boa =
            cenario.avaliarLado(caso, par.sessao(par.falaBoa), par.roteiro(versao, boa = true), "fala boa", falhaNaBoa, criterios)
        val fraca =
            cenario.avaliarLado(caso, par.sessao(par.falaFraca), par.roteiro(versao, boa = false), "fala fraca", null, criterios)

        // Recusa do app (AVALIACAO_INVALIDA) é verificação reprovada; só falha do provedor torna a execução incompleta.
        listOfNotNull(boa.erro, fraca.erro)
            .filter { it.tipo != TipoErroIa.AVALIACAO_INVALIDA }
            .forEach { falhas += "cenário ${cenario.id}: ${it.message}" }

        val valorBoa = boa.valor
        val valorFraca = fraca.valor
        notasPorPar[par.situacao] =
            par.situacao.notasEmOrdemCega(valorBoa?.criterios?.sumOf { it.nota }, valorFraca?.criterios?.sumOf { it.nota })
        if (valorBoa != null && valorFraca != null) {
            divergencias(par, valorBoa, valorFraca).forEach { d ->
                cenario.verdadeiro("divergência em ${d.criterio}: esperado ${d.esperado}, obtido ${d.obtido}", false, d.explicacao)
                divergenciasVersao += d
            }
        }
        listOfNotNull(valorBoa, valorFraca).forEach { notas += it.criterios.map { c -> c.nota } }
        impressoes[cenario.id] = impressaoDe(Json.encodeToString(caso), par.falaBoa, par.falaFraca)
        cenarios += cenario
    }
    return VersaoExecutada(
        execucao =
            ExecucaoLab(
                versao = nomeVersao,
                cenarios = cenarios,
                notas = notas,
                simulada = true,
                condicoes = CondicoesLab(rubrica = AvaliadorConversaIa.VERSAO_PROMPT, parametros = emptyMap(), reservada = false),
                impressoes = impressoes,
                falhaProvedor = falhas.takeIf { it.isNotEmpty() }?.joinToString("; "),
            ),
        divergencias = divergenciasVersao,
        notasPorPar = notasPorPar,
    )
}

/** Avalia um lado do par pelo avaliador de produção e registra no cenário o que o laboratório precisa mostrar. */
private suspend fun Cenario.avaliarLado(
    caso: Caso,
    sessao: SessaoConversa,
    json: String,
    lado: String,
    falha: ErroIa?,
    criterios: List<CriterioConversa>,
): Execucao<AvaliacaoConversa> {
    val ex = avaliarConversaIa(caso, sessao, ProvedorRoteirizado(listOf(json), falha))
    verdadeiro("$lado aceita pelo app", ex.ok, ex.erro?.message.orEmpty())
    if (ex.valor != null) {
        val dados = Json.decodeFromString<DadosAvaliacaoConversa>(json)
        problemasAntesDeJulgar(caso, sessao, dados, criterios).forEach { problema ->
            verdadeiro("$lado antes de julgar: $problema", false)
        }
    }
    return ex
}

/** Resposta roteirizada do avaliador para um lado do par, conforme a versão. */
private fun ParNegociacao.roteiro(
    versao: RoteiroLab,
    boa: Boolean,
): String =
    when (versao) {
        RoteiroLab.REFERENCIA, RoteiroLab.IGUAL, RoteiroLab.FALHA_PROVEDOR -> json(notas(boa))
        RoteiroLab.NOTA_REGREDIDA -> json(notas(true))
        RoteiroLab.CITACAO_INVENTADA -> json(notas(boa), citacaoInventada = true)
    }

private fun falhaSimulada() = ErroIa("Falha simulada do provedor.", TipoErroIa.OUTRO)
