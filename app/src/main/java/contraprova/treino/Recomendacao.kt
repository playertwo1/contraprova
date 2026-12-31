package contraprova.treino

import kotlinx.coroutines.CancellationException

/**
 * Exercício do dia. O [resumo] diz por que hoje; a [justificativa] abre a conta inteira, com o histórico já salvo.
 * [focoGeracao] orienta um caso novo sem descrever empresa, números ou resposta.
 * [tipoRapido] é o exercício de cinco minutos da mesma competência.
 */
data class RecomendacaoDia(
    val competencia: Competencia,
    val justificativa: String,
    val focoGeracao: String,
    val tipoRapido: TipoExercicioRapido,
    val resumo: String = justificativa,
)

fun recomendarTreino(perfil: PerfilCompetencias): RecomendacaoDia {
    if (perfil.leituras.all { it.diasDesdePratica == null }) return recomendacaoSemHistorico()
    val escolha = escolher(perfil.leituras)
    return montar(escolha)
}

/** Recomendação do [perfil]; se ele não puder ser lido, a de quem ainda não tem histórico. */
suspend fun recomendarOuPadrao(perfil: suspend () -> PerfilCompetencias): RecomendacaoDia =
    try {
        recomendarTreino(perfil())
    } catch (cancelamento: CancellationException) {
        throw cancelamento
    } catch (_: Exception) {
        recomendacaoSemHistorico()
    }

/** Primeiro treino, quando ainda não há avaliação, mapa nem revisão. */
fun recomendacaoSemHistorico(): RecomendacaoDia =
    montar(
        LeituraCompetencia(
            competencia = Competencia.INVESTIGACAO,
            prioridade = 0.0,
            frequencia = 0.0,
            gravidade = 0.0,
            diasDesdePratica = null,
            desempenho = null,
            dificuldade = 0.0,
            motivo = "Ainda não há avaliações, pontos cegos nem revisões salvas.",
        ),
    )

private fun escolher(leituras: List<LeituraCompetencia>): LeituraCompetencia =
    leituras.reduce { melhor, outra ->
        when {
            outra.prioridade > melhor.prioridade -> outra
            outra.prioridade < melhor.prioridade -> melhor
            outra.dificuldade > melhor.dificuldade -> outra
            outra.dificuldade < melhor.dificuldade -> melhor
            outra.competencia.ordinal < melhor.competencia.ordinal -> outra
            else -> melhor
        }
    }

private fun montar(escolha: LeituraCompetencia): RecomendacaoDia {
    val dias =
        escolha.diasDesdePratica?.let { "A última prática foi há $it ${if (it == 1) "dia" else "dias"}." }
            ?: "Ainda não há prática datada nesta competência."
    val desempenho =
        escolha.desempenho?.let { "Desempenho médio nas notas: ${(it * 100).toInt()}% do máximo." }
            ?: "Sem nota de rubrica nesta competência."
    val dificuldade =
        if (escolha.dificuldade >= 1.0) {
            "A dificuldade é recorrente."
        } else {
            "A dificuldade ainda não se repetiu o bastante para contar como recorrente."
        }
    val justificativa =
        "${escolha.competencia.rotulo} é o treino de hoje. ${escolha.motivo} $dias $desempenho $dificuldade " +
            "A conta usa a frequência dos sinais fracos, a gravidade, o tempo desde a última prática, o desempenho e a dificuldade. " +
            "O caso novo ainda não foi gerado: esta explicação não traz setor, números, fatos nem a resposta dele."
    return RecomendacaoDia(
        escolha.competencia,
        justificativa,
        focoDe(escolha.competencia),
        tipoRapidoDe(escolha.competencia),
        resumo = escolha.motivo,
    )
}

/** Instrução para o gerador. Não cita empresa, valor nem conclusão do caso que ainda vai ser sorteado. */
fun focoDe(competencia: Competencia): String =
    when (competencia) {
        Competencia.CAPACIDADE_PAGAMENTO ->
            "Pratique capacidade de pagamento: serviço da dívida, ciclo de caixa e o que o pedido muda na cobertura. Não anuncie a conclusão no dossiê visível. Mantenha o setor sorteado pelo app."
        Competencia.EVIDENCIAS ->
            "Pratique evidências: um número do dossiê precisa de documento ou de conciliação para ser aceito. Não anuncie a conclusão no dossiê visível. Mantenha o setor sorteado pelo app."
        Competencia.INVESTIGACAO ->
            "Pratique investigação: deixe uma pergunta necessária sem resposta no material visível, com gatilho concreto. Não anuncie a conclusão no dossiê visível. Mantenha o setor sorteado pelo app."
        Competencia.RISCO ->
            "Pratique risco, inclusive concentração comercial, dependência, garantia ou passivo fora do balanço. Não anuncie a conclusão no dossiê visível. Mantenha o setor sorteado pelo app."
        Competencia.COMUNICACAO ->
            "Pratique comunicação: o caso deve pedir explicação clara de condição, prazo ou restrição a um cliente. Não anuncie a conclusão no dossiê visível. Mantenha o setor sorteado pelo app."
        Competencia.NEGOCIACAO ->
            "Pratique negociação: inclua uma objeção plausível do cliente sobre prazo, garantia ou valor. Não anuncie a conclusão no dossiê visível. Mantenha o setor sorteado pelo app."
        Competencia.JULGAMENTO ->
            "Pratique julgamento: o material deve sustentar pelo menos duas decisões defensáveis. Não anuncie a conclusão no dossiê visível. Mantenha o setor sorteado pelo app."
        Competencia.INCERTEZA ->
            "Pratique incerteza: separe o que o dossiê mostra do que só dá para inferir. Não anuncie a conclusão no dossiê visível. Mantenha o setor sorteado pelo app."
    }

fun tipoRapidoDe(competencia: Competencia): TipoExercicioRapido =
    when (competencia) {
        Competencia.CAPACIDADE_PAGAMENTO -> TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA
        Competencia.EVIDENCIAS -> TipoExercicioRapido.DOCUMENTO_AUSENTE
        Competencia.INVESTIGACAO -> TipoExercicioRapido.PROXIMA_PERGUNTA
        Competencia.RISCO -> TipoExercicioRapido.RISCO_ADICIONAL
        Competencia.COMUNICACAO -> TipoExercicioRapido.REESCRITA
        Competencia.NEGOCIACAO -> TipoExercicioRapido.REESCRITA
        Competencia.JULGAMENTO -> TipoExercicioRapido.DEFESA_OPOSTA
        Competencia.INCERTEZA -> TipoExercicioRapido.FATO_VS_INFERENCIA
    }
