package contraprova.conversa

import contraprova.caso.Caso
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.Normalizer

class AvaliadorConversaIa(private val provedor: ProvedorIa, private val agora: () -> Long) : AvaliadorConversa {
    override val criterios = listOf(
        CriterioConversa("descoberta", "Descoberta e perguntas", "Investigou contexto, necessidade, capacidade e destino do crédito?", 20),
        CriterioConversa("escuta", "Escuta ativa", "Acolheu e usou o que o cliente contou para conduzir a conversa?", 20),
        CriterioConversa("clareza", "Clareza", "Explicou condições e conceitos com linguagem clara e transparente?", 15),
        CriterioConversa("objecoes", "Tratamento de objeções", "Compreendeu e respondeu às objeções sem pressão indevida?", 15),
        CriterioConversa("etica_compliance", "Ética e compliance", "Manteve postura ética, sem promessas ou venda casada?", 15),
        CriterioConversa("proximo_passo", "Próximo passo", "Combinou encaminhamento concreto e consentido?", 15),
    )

    override suspend fun avaliar(caso: Caso, sessao: SessaoConversa): AvaliacaoConversa {
        val gerente = sessao.mensagens.filter { it.autor == Autor.GERENTE }
        if (gerente.isEmpty()) throw ErroIa("A avaliação da conversa veio inconsistente e não foi aceita. Tente de novo.", TipoErroIa.AVALIACAO_INVALIDA)
        val prompt = """Avalie a qualidade da conversa com cliente de crédito PJ. Avalie exclusivamente a atuação do gerente,
            |com proporcionalidade e sem presumir resposta certa. Não penalize decisões diferentes que tenham justificativa
            |razoável. Use os seis critérios e respectivos máximos abaixo. Toda nota deve citar ao menos um id de fala do
            |gerente; comentários do replay devem se referir a mensagens existentes. Não invente citações.
            |Fatos ocultos do caso: ${caso.fatosOcultos.size}; fatos revelados na sessão: ${sessao.fatosRevelados.distinct().intersect(caso.fatosOcultos.map { it.id }.toSet()).size} de ${caso.fatosOcultos.size}. IDs ocultos: ${Json.encodeToString(caso.fatosOcultos.map { it.id })}; IDs revelados válidos: ${Json.encodeToString(sessao.fatosRevelados.distinct().intersect(caso.fatosOcultos.map { it.id }.toSet()))}.
            |"Descoberta" mede sobretudo se o gerente fez as perguntas que trazem à tona esses fatos; considere a proporção descoberta na nota.
            |Referências para a nota total: 90+ excepcional e raro; 75–89 bom com lacunas; 60–74 regular; abaixo de 60 fraco. Use a escala inteira, distribuindo notas conforme a qualidade observada.
            |Critérios: ${Json.encodeToString(criterios)}
            |Caso: ${Json.encodeToString(caso)}
            |Sessão: ${Json.encodeToString(sessao)}
            |Fal as do gerente elegíveis: ${Json.encodeToString(gerente)}
            |Retorne resumo conciso e comentários úteis por mensagem quando aplicável. JSON estrito.""".trimMargin().replace("Fal as", "Falas")
        // Falhas do provedor (rede, autenticação, cota) e cancelamento passam direto: só a decodificação vira erro de formato.
        val bruto = provedor.gerarJson(Papel.AVALIADOR, prompt, SCHEMA)
        val dados = try { Json.decodeFromString<DadosAvaliacaoConversa>(bruto) }
        catch (_: IllegalArgumentException) { throw ErroIa("A avaliação da conversa veio em formato inválido.", TipoErroIa.AVALIACAO_INVALIDA) }
        if (problemasAvaliacaoConversa(dados, criterios, sessao.mensagens).isNotEmpty())
            throw ErroIa("A avaliação da conversa veio inconsistente e não foi aceita. Tente de novo.", TipoErroIa.AVALIACAO_INVALIDA)
        val idsGerente = gerente.map { it.id }.toSet()
        val criteriosCitados = dados.criterios.map { it.copy(mensagens = it.mensagens.filter { id -> id in idsGerente }) }
        val totalFatos = caso.fatosOcultos.map { it.id }.toSet().size
        val reveladosValidos = sessao.fatosRevelados.toSet().intersect(caso.fatosOcultos.map { it.id }.toSet()).size
        val criteriosAjustados = if (caso.fatosOcultos.isNotEmpty()) {
            val teto = tetoDescoberta(reveladosValidos, totalFatos)
            criteriosCitados.map { if (it.criterioId == "descoberta" && it.nota > teto) reduzirDescoberta(it, teto, reveladosValidos, totalFatos) else it }
        } else criteriosCitados
        return AvaliacaoConversa(criteriosAjustados, criteriosAjustados.sumOf { it.nota }, dados.resumo, dados.comentarios, agora())
    }

    companion object {
        /** Versão do prompt (M07); incremente ao mudar o texto do prompt de avaliador de conversa. */
        const val VERSAO_PROMPT = "avaliador-conversa-v2"
        const val SCHEMA = """{"type":"object","properties":{"criterios":{"type":"array","items":{"type":"object","properties":{"criterioId":{"type":"string"},"nota":{"type":"integer"},"justificativa":{"type":"string"},"mensagens":{"type":"array","items":{"type":"string"}}},"required":["criterioId","nota","justificativa","mensagens"],"additionalProperties":false}},"resumo":{"type":"string"},"comentarios":{"type":"array","items":{"type":"object","properties":{"mensagemId":{"type":"string"},"tipo":{"type":"string","enum":["PONTO_FORTE","PONTO_FRACO","NEUTRO"]},"texto":{"type":"string"},"reescrita":{"type":"string"}},"required":["mensagemId","tipo","texto","reescrita"],"additionalProperties":false}}},"required":["criterios","resumo","comentarios"],"additionalProperties":false}"""
    }
}

fun tetoDescoberta(revelados: Int, total: Int): Int =
    if (total <= 0) 20 else 8 + (12L * revelados.coerceIn(0, total) / total).toInt()

/** Reduz a descoberta ao teto guardando nota original, teto e razão, e acrescenta à justificativa a frase do ajuste. */
internal fun reduzirDescoberta(nota: NotaCriterioConversa, teto: Int, revelados: Int, total: Int): NotaCriterioConversa {
    val razao = "$revelados de $total fatos ocultos foram revelados na conversa, e a descoberta fica limitada a $teto pontos"
    return nota.copy(
        nota = teto, notaOriginal = nota.nota, teto = teto, razaoAjuste = razao,
        justificativa = "${nota.justificativa.trimEnd()} (Nota ajustada pelo app de ${nota.nota} para $teto: $razao.)",
    )
}

@Serializable data class DadosAvaliacaoConversa(val criterios: List<NotaCriterioConversa>, val resumo: String, val comentarios: List<ComentarioReplay>)

fun problemasAvaliacaoConversa(dados: DadosAvaliacaoConversa, criterios: List<CriterioConversa>, mensagens: List<Mensagem>): List<String> {
    val problemas = mutableListOf<String>()
    val ids = mensagens.filter { it.autor == Autor.GERENTE }.map { it.id }.toSet()
    if (ids.isEmpty()) problemas += "A sessão não tem falas do gerente."
    val esperados = criterios.map { it.id }
    if (dados.criterios.size != esperados.size || dados.criterios.map { it.criterioId }.toSet() != esperados.toSet()) problemas += "Critérios ausentes, repetidos ou inesperados."
    dados.criterios.forEach { nota ->
        val criterio = criterios.find { it.id == nota.criterioId }
        if (criterio == null || nota.nota !in 0..criterio.maximo) problemas += "Nota fora da faixa em ${nota.criterioId}."
        if (nota.justificativa.isBlank()) problemas += "Justificativa vazia em ${nota.criterioId}."
        if (nota.mensagens.none { it in ids }) problemas += "Citação inválida em ${nota.criterioId}."
    }
    val existentes = mensagens.map { it.id }.toSet()
    if (dados.comentarios.any { it.mensagemId !in existentes || it.texto.isBlank() }) problemas += "Comentário cita mensagem inexistente ou é vazio."
    if ((listOf(dados.resumo) + dados.criterios.map { it.justificativa } + dados.comentarios.map { it.texto }).any(::declaraRespostaCerta))
        problemas += "A avaliação não pode declarar resposta certa."
    return problemas
}

/** Recusa só a afirmação. "não/nao", "sem" ou "nenhuma" nas cinco palavras anteriores mantém a avaliação. */
internal fun declaraRespostaCerta(texto: String): Boolean {
    val normalizado = Normalizer.normalize(texto, Normalizer.Form.NFD).replace("\\p{M}+".toRegex(), "").lowercase()
    return FRASES_RESPOSTA_CERTA.any { ocorreSemNegacao(normalizado, it) }
}

private val FRASES_RESPOSTA_CERTA = listOf("resposta certa", "decisao certa", "resposta correta", "decisao correta")
private val NEGACOES_RESPOSTA = setOf("nao", "sem", "nenhuma")

private fun ocorreSemNegacao(texto: String, frase: String): Boolean {
    var de = 0
    while (true) {
        val i = texto.indexOf(frase, de)
        if (i < 0) return false
        if (!negacaoImediata(texto.substring(0, i))) return true
        de = i + frase.length
    }
}

private fun negacaoImediata(antes: String): Boolean {
    val corte = listOf('.', '!', '?', '\n', ';').maxOf { antes.lastIndexOf(it) }
    val clausula = if (corte >= 0) antes.substring(corte + 1) else antes
    val palavras = clausula.replace("[^a-z0-9]+".toRegex(), " ").trim().split(' ').filter { it.isNotEmpty() }
    return palavras.takeLast(5).any { it in NEGACOES_RESPOSTA }
}
