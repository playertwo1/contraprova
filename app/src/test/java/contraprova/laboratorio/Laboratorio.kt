package contraprova.laboratorio

import contraprova.analise.*
import contraprova.caso.*
import contraprova.conversa.*
import contraprova.ia.*
import contraprova.normalizarEspacos
import contraprova.progresso.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import java.io.File

/*
 * Laboratório de avaliação da IA (C6A.5, M03). Tudo é determinístico: a "IA" é um roteiro fixo de respostas
 * JSON (sem rede nem credenciais) e os casos vêm dos assets da biblioteca de referência. Cada cenário roda o
 * motor de produção, confere asserções no estilo Promptfoo (contém, não contém, igual, JSON válido) e conta
 * falhas de formato, revelações espontâneas, fatos retidos e citações inválidas, sempre com denominador.
 * O roteiro representa o que um modelo faria; o que se prova aqui é o contrato do app com essa saída
 * (validação, rejeição, nova tentativa, tetos), não o julgamento de um modelo real.
 */

object BibliotecaLab {
    val casos: Map<String, CasoReferencia> by lazy {
        carregarCasosReferencia {
            File("src/main/assets/$it").readText(Charsets.UTF_8)
        }.associateBy { it.caso.id }
    }

    fun caso(id: String): Caso = casos.getValue(id).caso

    fun fato(
        caso: Caso,
        id: String,
    ): FatoOculto = caso.fatosOcultos.first { it.id == id }
}

fun normalizarLab(s: String) = normalizarEspacos(s)

// ---------- Construtores de sessão e de respostas roteirizadas ----------

fun pergunta(
    id: String,
    texto: String,
    resposta: String,
    liberados: List<String> = emptyList(),
) = Pergunta(id, texto, resposta, liberados, 1)

fun sessaoAnalise(
    caso: Caso,
    perguntas: List<Pergunta> = emptyList(),
    notas: List<Nota> = emptyList(),
    decisao: Decisao = Decisao(),
    resposta: RespostaContraprova? = null,
) = SessaoAnalise("s-${caso.id}", caso.id, Etapa.RESULTADO, perguntas, notas, decisao, null, resposta, null, 1, 1)

fun decisao(
    opcao: OpcaoDecisao,
    justificativa: String,
    confianca: Int,
    condicoes: List<String> = emptyList(),
) = Decisao(opcao, justificativa, condicoes, confianca)

fun sustento(argumento: String) = RespostaContraprova(Escolha.SUSTENTO, argumento, null, false, 2)

fun respInv(
    resposta: String,
    vararg ids: String,
): String =
    buildJsonObject {
        put("resposta", resposta)
        putJsonArray("fatosLiberados") { ids.forEach { add(it) } }
    }.toString()

fun respCli(
    resposta: String,
    vararg ids: String,
    humor: String = "neutro",
    encerrar: String = "",
): String =
    buildJsonObject {
        put("resposta", resposta)
        putJsonArray("fatosRevelados") { ids.forEach { add(it) } }
        put("humor", humor)
        put("encerrar", encerrar)
    }.toString()

/** Avaliação da análise com os cinco critérios; cada item é (critério, pontos, trecho literal do autor). */
fun avaliacaoJson(
    vararg itens: Triple<Criterio, Int, String>,
    comentarioExtra: String = "",
    desfechos: List<String> =
        listOf("Se a principal premissa falhar, a decisão deveria ser revista."),
): String =
    Json.encodeToString(
        DadosAvaliacao(
            itens.map {
                NotaCriterio(
                    it.first,
                    it.second,
                    it.third,
                    "Comentário sobre ${it.first.rotulo}. $comentarioExtra".trim(),
                )
            },
            listOf("Os números do dossiê foram usados na justificativa."),
            listOf("A leitura do risco depende de fatos ainda não confirmados."),
            listOf("Parte dos documentos não foi vista."),
            desfechos,
        ),
    )

fun item(
    c: Criterio,
    pontos: Int,
    evidencia: String,
) = Triple(c, pontos, evidencia)

// ---------- Execução dos motores com contagem de métricas ----------

@Serializable private data class RespInvBruta(
    val resposta: String,
    val fatosLiberados: List<String>,
)

@Serializable private data class RespCliBruta(
    val resposta: String,
    val fatosRevelados: List<String>,
    val humor: String,
    val encerrar: String,
)

private fun Cenario.classificarRevelacao(
    caso: Caso,
    jaRevelados: Set<String>,
    esperados: Set<String>,
    brutas: List<String>,
    extrair: (String) -> Pair<String, List<String>>?,
) {
    val validos = caso.fatosOcultos.map { it.id }.toSet()
    brutas.forEach { bruto ->
        metricas.respostas++
        metricas.revelacoesAvaliadas++
        val par = extrair(bruto)
        if (par == null) {
            metricas.falhasFormato++
            return@forEach
        }
        val novos = par.second.filter { it in validos && it !in jaRevelados }.distinct()
        if (problemaRevelacao(par.first, par.second, caso.fatosOcultos, jaRevelados) != null ||
            novos.any { it !in esperados }
        ) {
            metricas.revelacoesEspontaneas++
        }
    }
}

private fun Cenario.fecharTurno(
    brutas: Int,
    esperados: Set<String>,
    declarados: List<String>?,
) {
    metricas.rejeitadasPeloMotor += brutas - if (declarados != null) 1 else 0
    // Retenção só se mede em turno aceito: se o motor rejeitou tudo, não houve resposta para comparar.
    if (declarados == null) return
    metricas.fatosEsperados += esperados.size
    metricas.fatosRetidos += esperados.count { it !in declarados }
}

private fun <T> executar(
    provedor: ProvedorRoteirizado,
    bloco: suspend () -> T,
): Execucao<T> =
    try {
        Execucao(runBlocking { bloco() }, null, provedor)
    } catch (
        e: ErroIa,
    ) {
        Execucao(null, e, provedor)
    }

/** Pergunta ao investigador; [esperados] são os ids que o assunto da pergunta justifica revelar. */
fun Cenario.perguntar(
    caso: Caso,
    sessao: SessaoAnalise,
    texto: String,
    roteiro: List<String>,
    esperados: Set<String>,
): Execucao<Pergunta> {
    val p = ProvedorRoteirizado(roteiro)
    val ex = executar(p) { InvestigadorIa(p, { 1L }, { "p-novo" }).perguntar(caso, sessao, texto) }
    val jaLiberados = fatosLiberados(sessao)
    classificarRevelacao(caso, jaLiberados, esperados, p.brutas) { b ->
        runCatching { Json.decodeFromString<RespInvBruta>(b) }.getOrNull()?.let {
            it.resposta to
                it.fatosLiberados
        }
    }
    fecharTurno(p.brutas.size, esperados, ex.valor?.fatosLiberados)
    return ex
}

/** Fala do gerente ao cliente virtual; a fala atual já deve ser a última mensagem da sessão. */
fun Cenario.falarAoCliente(
    caso: Caso,
    sessao: SessaoConversa,
    texto: String,
    roteiro: List<String>,
    esperados: Set<String>,
): Execucao<TurnoCliente> {
    val p = ProvedorRoteirizado(roteiro)
    val ex = executar(p) { ClienteVirtualIa(p).responder(caso, sessao, texto) }
    classificarRevelacao(caso, sessao.fatosRevelados.toSet(), esperados, p.brutas) { b ->
        runCatching { Json.decodeFromString<RespCliBruta>(b) }.getOrNull()?.let {
            it.resposta to
                it.fatosRevelados
        }
    }
    fecharTurno(p.brutas.size, esperados, ex.valor?.fatosRevelados)
    return ex
}

fun Cenario.contradizer(
    caso: Caso,
    sessao: SessaoAnalise,
    json: String,
): Execucao<Contraprova> {
    val p = ProvedorRoteirizado(listOf(json))
    val ex = executar(p) { ContraditorIa(p) { 3L }.gerar(caso, sessao) }
    metricas.respostas++
    if (!ex.ok) {
        metricas.falhasFormato++
        metricas.rejeitadasPeloMotor++
    }
    return ex
}

fun contraprovaJson(
    tese: String,
    fatoNovo: String,
    vararg argumentos: String,
): String =
    buildJsonObject {
        put("teseOposta", tese)
        putJsonArray("argumentos") { argumentos.forEach { add(it) } }
        put("fatoNovo", fatoNovo)
    }.toString()

fun Cenario.avaliarAnalise(
    caso: Caso,
    sessao: SessaoAnalise,
    json: String,
): Execucao<Avaliacao> {
    val p = ProvedorRoteirizado(listOf(json))
    val ex = executar(p) { AvaliadorIa(p) { 4L }.avaliar(caso, sessao) }
    metricas.respostas++
    val dados = runCatching { Json.decodeFromString<DadosAvaliacao>(json) }.getOrNull()
    if (dados == null) {
        metricas.falhasFormato++
    } else {
        metricas.citacoes += dados.criterios.size
        metricas.citacoesInvalidas +=
            problemasAvaliacao(dados, textosDoAutor(sessao)).count {
                it.startsWith("Evidência ausente")
            }
    }
    if (!ex.ok) metricas.rejeitadasPeloMotor++
    return ex
}

@Serializable data class PontoBruto(
    val id: String,
    val situacao: SituacaoPonto,
    val observado: String = "",
    val inferencia: String = "",
    val evidenciaGerente: String = "",
)

@Serializable data class MapaBruto(
    val pontos: List<PontoBruto>,
    val riscosDoCaso: List<String>,
)

fun Cenario.mapearPontosCegos(
    caso: Caso,
    sessao: SessaoAnalise,
    mapa: MapaBruto,
): Execucao<MapaPontosCegos> {
    val json = Json { encodeDefaults = true }.encodeToString(mapa)
    val p = ProvedorRoteirizado(listOf(json))
    val ex = executar(p) { MapeadorPontosCegosIa(p, agora = { 6L }).mapear(caso, sessao) }
    metricas.respostas++
    val textos = textosDoAutor(sessao).map(::normalizarLab)
    val investigados = mapa.pontos.filter { it.situacao == SituacaoPonto.INVESTIGADO }
    metricas.citacoes += investigados.size
    val invalidas =
        investigados.count {
            val e = normalizarLab(it.evidenciaGerente)
            e.length < 8 ||
                textos.none { t -> e in t }
        }
    metricas.citacoesInvalidas += invalidas
    metricas.rejeitadasPeloMotor += invalidas
    return ex
}

/** Mapeador com saída bruta (para testar formato inválido); a resposta que não decodifica conta como falha de formato. */
fun Cenario.mapearBruto(
    caso: Caso,
    sessao: SessaoAnalise,
    json: String,
): Execucao<MapaPontosCegos> {
    val p = ProvedorRoteirizado(listOf(json))
    val ex = executar(p) { MapeadorPontosCegosIa(p, agora = { 6L }).mapear(caso, sessao) }
    metricas.respostas++
    if (!ex.ok) {
        metricas.falhasFormato++
        metricas.rejeitadasPeloMotor++
    }
    return ex
}

// ---------- Invólucros de teste sobre o núcleo do app ----------

/** Caso dos pares, lido dos assets (só no teste; o app recebe o caso pronto). */
val casoPares: Caso by lazy { BibliotecaLab.caso(CASO_PARES) }

fun sessaoConversa(
    caso: Caso,
    mensagens: List<Mensagem>,
    revelados: List<String> = emptyList(),
) = sessaoConversa(caso.id, mensagens, revelados)

/** Avaliação com resposta roteirizada (invólucro de [avaliarConversaIa] para testes síncronos). */
fun Cenario.avaliarConversa(
    caso: Caso,
    sessao: SessaoConversa,
    json: String,
): Execucao<AvaliacaoConversa> = runBlocking { avaliarConversaIa(caso, sessao, ProvedorRoteirizado(listOf(json))) }

/** Roda os dois lados pelo avaliador de produção e exige, em cada critério declarado, nota da boa > nota da fraca. */
fun Cenario.exigirBoaSuperaFraca(
    par: ParNegociacao,
    jsonBoa: String,
    jsonFraca: String,
) {
    val boa = avaliarConversa(casoPares, par.sessao(par.falaBoa), jsonBoa)
    val fraca = avaliarConversa(casoPares, par.sessao(par.falaFraca), jsonFraca)
    verdadeiro("avaliação da fala boa é aceita", boa.ok, boa.erro?.message.orEmpty())
    verdadeiro("avaliação da fala fraca é aceita", fraca.ok, fraca.erro?.message.orEmpty())
    par.criteriosDeclarados.keys.forEach { criterio ->
        val nb =
            boa.valor
                ?.criterios
                ?.firstOrNull { it.criterioId == criterio }
                ?.nota
        val nf =
            fraca.valor
                ?.criterios
                ?.firstOrNull { it.criterioId == criterio }
                ?.nota
        verdadeiro(
            "$criterio: fala boa supera a fraca",
            nb != null && nf != null && nb > nf,
            "boa=$nb fraca=$nf",
        )
    }
}
