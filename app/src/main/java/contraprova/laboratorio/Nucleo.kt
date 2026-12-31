package contraprova.laboratorio

import contraprova.caso.Caso
import contraprova.conversa.*
import contraprova.ia.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*

/*
 * Núcleo do laboratório de IA, compartilhado pelo app (Laboratório de IA) e pelos testes. Tudo é determinístico:
 * a "IA" é um roteiro fixo de respostas JSON (sem rede nem credenciais). O que se prova aqui é o contrato do app
 * com essa saída (validação, rejeição, tetos), não o julgamento de um modelo real.
 */

/** Caso fictício de referência usado pelos pares de negociação (C21.2). */
const val CASO_PARES = "ref-01"

/** Provedor de IA simulado: devolve o roteiro na ordem e falha se o motor pedir mais respostas do que o cenário prevê. */
class ProvedorRoteirizado(
    private val roteiro: List<String>,
    /** Quando não nulo, é lançada na chamada, para simular falha do provedor. */
    private val falha: ErroIa? = null,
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
        falha?.let { throw it }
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

@Serializable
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
    var violacoesCriticasPersonalidade = 0
}

@Serializable
class Verificacao(
    val nome: String,
    val ok: Boolean,
    val detalhe: String,
)

/** Um cenário: contém as verificações (asserções) e as métricas do que o motor processou. */
@Serializable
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

// ---------- Sessões e falas de laboratório ----------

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
    casoId: String,
    mensagens: List<Mensagem>,
    revelados: List<String> = emptyList(),
) = SessaoConversa("c-$casoId", casoId, PERSONA_LAB, mensagens, revelados, "neutro", null, null, 1, 1)

fun fala(
    id: String,
    texto: String,
) = Mensagem(id, Autor.GERENTE, texto, 1)

fun falaCliente(
    id: String,
    texto: String,
) = Mensagem(id, Autor.CLIENTE, texto, 1)

/** Avaliação de conversa no formato do avaliador; cada item é id do critério → (nota, ids das falas citadas). */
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

// ---------- Execução do avaliador de produção com métricas ----------

/**
 * Avalia a conversa com o [AvaliadorConversaIa] de produção, com a resposta roteirizada em [provedor], e registra as
 * métricas do cenário. Falha do provedor e cancelamento seguem para quem chamou; só [ErroIa] vira resultado.
 */
suspend fun Cenario.avaliarConversaIa(
    caso: Caso,
    sessao: SessaoConversa,
    provedor: ProvedorRoteirizado,
): Execucao<AvaliacaoConversa> {
    val ex: Execucao<AvaliacaoConversa> =
        try {
            Execucao(AvaliadorConversaIa(provedor) { 4L }.avaliar(caso, sessao), null, provedor)
        } catch (e: ErroIa) {
            Execucao(null, e, provedor)
        }
    metricas.respostas++
    provedor.brutas.firstOrNull()?.let { bruta ->
        val dados = runCatching { Json.decodeFromString<DadosAvaliacaoConversa>(bruta) }.getOrNull()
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
    }
    if (!ex.ok) metricas.rejeitadasPeloMotor++
    return ex
}
