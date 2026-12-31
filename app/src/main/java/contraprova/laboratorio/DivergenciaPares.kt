package contraprova.laboratorio

import contraprova.caso.Caso
import contraprova.conversa.*

/*
 * Verificação antes de julgar (C21.3): valida sessão e avaliação de forma determinística e, depois, mostra por critério
 * o esperado, o obtido e o turno que explica a diferença. Dados fictícios; a "IA" é roteirizada.
 */

/** Problemas que a produção não cobre, somados aos dela. Cada item cita o id culpado. */
fun problemasAntesDeJulgar(
    caso: Caso,
    sessao: SessaoConversa,
    dados: DadosAvaliacaoConversa,
    criterios: List<CriterioConversa>,
): List<String> {
    val problemas = problemasAvaliacaoConversa(dados, criterios, sessao.mensagens).toMutableList()
    val mensagens = sessao.mensagens
    val existentes = mensagens.map { it.id }
    val gerente = mensagens.filter { it.autor == Autor.GERENTE }.map { it.id }.toSet()
    val fatosCaso = caso.fatosOcultos.map { it.id }.toSet()
    val limite = sessao.limiteDeFalas(ClienteVirtualIa(ProvedorRoteirizado(emptyList())).limiteFalas)

    existentes.groupBy { it }.filterValues { it.size > 1 }.keys.forEach {
        problemas += "Id de mensagem repetido: $it."
    }
    mensagens.filter { it.id.isBlank() }.forEach {
        problemas += "Mensagem sem id (texto: «${it.texto.take(40)}»)."
    }
    mensagens.filter { it.texto.isBlank() }.forEach { problemas += "Texto em branco na mensagem ${it.id}." }
    if (sessao.casoId != caso.id) {
        problemas += "sessao.casoId '${sessao.casoId}' diferente de caso.id '${caso.id}'."
    }

    dados.criterios.forEach { nota ->
        nota.mensagens.filter { it !in gerente }.forEach {
            problemas += "Citação $it em ${nota.criterioId} não é fala do gerente."
        }
    }
    dados.resumoMensagens.filter { it !in existentes }.forEach {
        problemas += "resumoMensagens cita $it, que não existe na sessão."
    }

    sessao.fatosRevelados.filter { it !in fatosCaso }.forEach {
        problemas += "Fato $it em sessao.fatosRevelados não existe no caso."
    }
    mensagens.forEach { m ->
        m.fatosRevelados.filter { it !in fatosCaso }.forEach {
            problemas += "Fato $it declarado na fala ${m.id} não existe no caso."
        }
        m.fatosRevelados.filter { it !in sessao.fatosRevelados }.forEach {
            problemas += "Fato $it declarado na fala ${m.id} não está em sessao.fatosRevelados."
        }
    }
    mensagens.filter { it.autor == Autor.GERENTE && it.fatosRevelados.isNotEmpty() }.forEach {
        problemas += "Fala do gerente ${it.id} não pode trazer fatosRevelados."
    }

    val falasDoGerente = mensagens.count { it.autor == Autor.GERENTE }
    if (falasDoGerente > limite) {
        problemas += "A sessão tem $falasDoGerente falas do gerente; o limite é $limite."
    }
    return problemas
}

const val ESPERADO_BOA_SUPERA = "boa > fraca"

class DivergenciaPar(
    val situacao: SituacaoPar,
    val criterio: String,
    val esperado: String,
    val obtido: String,
    val turno: Mensagem?,
    val explicacao: String,
)

/** Mostra a nota da IA quando o app a cortou no teto: sem isso, duas notas diferentes parecem iguais. */
private fun descreverNota(nota: NotaCriterioConversa?): String =
    when {
        nota == null -> "ausente"
        nota.notaOriginal != null -> "${nota.nota} (teto do app; IA deu ${nota.notaOriginal})"
        else -> "${nota.nota}"
    }

/** Falas que diferem entre o par: (versão fraca, versão boa). */
private fun falasQueMudam(par: ParNegociacao): List<Pair<Mensagem, Mensagem>> =
    par.sessao(par.falaFraca).mensagens.zip(par.sessao(par.falaBoa).mensagens).filter { (fraca, boa) ->
        fraca.texto != boa.texto
    }

/**
 * Compara as notas de cada critério. Declarado: diverge se a boa não supera a fraca. Não declarado: diverge se as notas
 * forem diferentes. Turno só se uma avaliação citou a fala que muda (prefere a citação da fraca).
 */
fun divergencias(
    par: ParNegociacao,
    boa: AvaliacaoConversa,
    fraca: AvaliacaoConversa,
): List<DivergenciaPar> {
    val mudancas = falasQueMudam(par)
    val mudou = mudancas.joinToString { it.first.id }.ifEmpty { "nenhuma" }
    val criterios = (boa.criterios + fraca.criterios).map { it.criterioId }.distinct()
    return criterios.mapNotNull { criterio ->
        val nb = boa.criterios.firstOrNull { it.criterioId == criterio }
        val nf = fraca.criterios.firstOrNull { it.criterioId == criterio }
        val declarado = criterio in par.criteriosDeclarados
        val divergente =
            when {
                nb == null || nf == null -> true
                declarado -> nb.nota <= nf.nota
                else -> nb.nota != nf.nota
            }
        if (!divergente) return@mapNotNull null

        val citouBoa = nb?.mensagens.orEmpty()
        val citouFraca = nf?.mensagens.orEmpty()
        val turno =
            mudancas.firstOrNull { (fraca, _) -> fraca.id in citouFraca }?.first
                ?: mudancas.firstOrNull { (_, boaMsg) -> boaMsg.id in citouBoa }?.second
        val explicacao =
            if (turno != null) {
                "a avaliação citou a fala que muda (${turno.id})."
            } else {
                "nenhuma avaliação citou a fala que mudou ($mudou); citações: boa=$citouBoa fraca=$citouFraca."
            }
        DivergenciaPar(
            situacao = par.situacao,
            criterio = criterio,
            esperado = if (declarado) ESPERADO_BOA_SUPERA else "notas iguais",
            obtido = "boa=${descreverNota(nb)} fraca=${descreverNota(nf)}",
            turno = turno,
            explicacao = explicacao,
        )
    }
}

fun relatorioDivergencias(lista: List<DivergenciaPar>): String {
    if (lista.isEmpty()) return "Sem divergências."
    return lista.joinToString("\n") { d ->
        val fim = d.turno?.let { "turno ${it.id}: «${it.texto}»" } ?: "sem turno: ${d.explicacao}"
        "${d.situacao} / ${d.criterio}: esperado ${d.esperado}; obtido ${d.obtido}; $fim"
    }
}
