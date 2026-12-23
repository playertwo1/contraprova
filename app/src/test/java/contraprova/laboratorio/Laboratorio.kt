package contraprova.laboratorio

import contraprova.analise.*
import contraprova.caso.*
import contraprova.conversa.*
import contraprova.ia.*
import contraprova.progresso.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import java.io.File
import java.text.Normalizer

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

/** Provedor de IA simulado: devolve o roteiro na ordem e falha se o motor pedir mais respostas do que o cenário prevê. */
class ProvedorRoteirizado(
    private val roteiro: List<String>,
) : ProvedorIa {
    val brutas = mutableListOf<String>()
    val prompts = mutableListOf<String>()
    val papeis = mutableListOf<Papel>()
    val schemas = mutableListOf<String>()

    override suspend fun gerarJson(
        papel: Papel,
        prompt: String,
        schema: String,
        timeoutSegundos: Long,
    ): String {
        check(brutas.size < roteiro.size) {
            "Roteiro esgotado: o motor pediu mais respostas do que o cenário prevê"
        }
        papeis += papel
        prompts += prompt
        schemas += schema
        return roteiro[brutas.size].also { brutas += it }
    }
}

class Execucao<T>(
    val valor: T?,
    val erro: ErroIa?,
    val provedor: ProvedorRoteirizado,
) {
    val ok get() = erro == null
}

class Metricas {
    var respostas = 0
    var falhasFormato = 0
    var revelacoesEspontaneas = 0
    var revelacoesAvaliadas = 0
    var fatosEsperados = 0
    var fatosRetidos = 0
    var citacoes = 0
    var citacoesInvalidas = 0
    var rejeitadasPeloMotor = 0
}

class Verificacao(
    val nome: String,
    val ok: Boolean,
    val detalhe: String,
)

/** Um cenário: contém as verificações (asserções) e as métricas do que o motor processou. */
class Cenario(
    val id: String,
    val motores: String,
    val caso: String,
    val controleNegativo: Boolean = false,
) {
    val verificacoes = mutableListOf<Verificacao>()
    val metricas = Metricas()

    fun verdadeiro(
        nome: String,
        condicao: Boolean,
        detalhe: String = "",
    ) {
        verificacoes +=
            Verificacao(nome, condicao, detalhe)
    }

    fun igual(
        nome: String,
        esperado: Any?,
        atual: Any?,
    ) = verdadeiro(nome, esperado == atual, "esperado=$esperado atual=$atual")

    fun contem(
        nome: String,
        texto: String,
        trecho: String,
    ) = verdadeiro(nome, trecho in texto, "faltou «${trecho.take(60)}»")

    fun naoContem(
        nome: String,
        texto: String,
        trecho: String,
    ) = verdadeiro(nome, trecho !in texto, "não deveria conter «${trecho.take(60)}»")

    fun jsonValido(
        nome: String,
        json: String,
    ) = verdadeiro(nome, runCatching { Json.parseToJsonElement(json) }.isSuccess, "JSON inválido")

    val aprovado get() = verificacoes.all { it.ok }

    fun exigir() {
        val falhas = verificacoes.filterNot { it.ok }
        if (falhas.isNotEmpty()) {
            throw AssertionError(
                "Cenário $id: " + falhas.joinToString("; ") { "${it.nome} (${it.detalhe})" },
            )
        }
    }
}

fun normalizarLab(s: String) =
    Normalizer
        .normalize(s, Normalizer.Form.NFD)
        .replace("\\p{M}+".toRegex(), "")
        .lowercase()
        .replace("\\s+".toRegex(), " ")
        .trim()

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

val PERSONA_LAB =
    PersonaCliente(
        "Dona Marta Fictícia",
        52,
        "sócia-administradora",
        "reservada",
        "fala curta e objetiva",
        listOf(
            "prazo",
            "custo",
        ),
        listOf("pressão"),
        listOf("não quero garantia pessoal"),
        "promessas sem análise",
    )

fun sessaoConversa(
    caso: Caso,
    mensagens: List<Mensagem>,
    revelados: List<String> = emptyList(),
) = SessaoConversa("c-${caso.id}", caso.id, PERSONA_LAB, mensagens, revelados, "neutro", null, null, 1, 1)

fun fala(
    id: String,
    texto: String,
) = Mensagem(id, Autor.GERENTE, texto, 1)

fun falaCliente(
    id: String,
    texto: String,
) = Mensagem(id, Autor.CLIENTE, texto, 1)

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

fun avaliacaoConversaJson(
    notas: Map<String, Pair<Int, List<String>>>,
    comentarios: List<ComentarioReplay> = emptyList(),
    resumo: String = "Conversa conduzida com clareza em parte dos critérios.",
): String =
    Json.encodeToString(
        DadosAvaliacaoConversa(
            notas.map { (id, p) ->
                NotaCriterioConversa(id, p.first, "Justificativa de $id.", p.second)
            },
            resumo,
            comentarios,
        ),
    )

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

fun Cenario.avaliarConversa(
    caso: Caso,
    sessao: SessaoConversa,
    json: String,
): Execucao<AvaliacaoConversa> {
    val p = ProvedorRoteirizado(listOf(json))
    val ex = executar(p) { AvaliadorConversaIa(p) { 4L }.avaliar(caso, sessao) }
    metricas.respostas++
    val dados = runCatching { Json.decodeFromString<DadosAvaliacaoConversa>(json) }.getOrNull()
    if (dados == null) {
        metricas.falhasFormato++
    } else {
        val gerente =
            sessao.mensagens
                .filter { it.autor == Autor.GERENTE }
                .map { it.id }
                .toSet()
        val todas = sessao.mensagens.map { it.id }.toSet()
        val citadas = dados.criterios.flatMap { it.mensagens }
        metricas.citacoes += citadas.size + dados.comentarios.size
        metricas.citacoesInvalidas +=
            citadas.count { it !in gerente } + dados.comentarios.count { it.mensagemId !in todas }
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
