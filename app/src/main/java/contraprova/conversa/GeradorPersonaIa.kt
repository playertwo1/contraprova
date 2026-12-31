package contraprova.conversa

import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Divida
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FluxoCaixa
import contraprova.caso.Garantia
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.normalizarAlfanumerico
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val TENTATIVAS_PERSONA = 3

/** Recorte do [Caso] enviado ao gerador de persona: nunca inclui [Caso.fatosOcultos]. */
@Serializable
internal data class CasoParaPersona(
    val id: String,
    val empresa: Empresa,
    val nivel: Nivel,
    val incomum: Boolean,
    val pedido: Pedido,
    val dre: Dre,
    val balanco: Balanco,
    val fluxo: FluxoCaixa,
    val dividas: List<Divida>,
    val garantias: List<Garantia>,
    val documentosFaltantes: List<String>,
)

internal fun casoParaPersona(caso: Caso): CasoParaPersona =
    CasoParaPersona(
        id = caso.id,
        empresa = caso.empresa.copy(historia = sanitizarHistoriaEmpresa(caso.empresa.historia, caso.fatosOcultos)),
        nivel = caso.nivel,
        incomum = caso.incomum,
        pedido = caso.pedido,
        dre = caso.dre,
        balanco = caso.balanco,
        fluxo = caso.fluxo,
        dividas = caso.dividas,
        garantias = caso.garantias,
        documentosFaltantes = caso.documentosFaltantes,
    )

/**
 * Confere todos os campos textuais de [candidata] contra [caso.fatosOcultos], rejeitando vazamentos
 * literais, por sobreposição de tokens significativos ou por números distintivos ausentes do dossiê visível.
 */
internal fun problemaVazamentoPersona(
    candidata: PersonaCliente,
    caso: Caso,
    dossieJson: String = Json.encodeToString(casoParaPersona(caso)),
): String? {
    if (caso.fatosOcultos.isEmpty()) return null
    val (numerosPermitidos, tokensPermitidos) = extrairPermitidosDeContexto(dossieJson)
    val campos: List<Pair<String, String>> =
        buildList {
            add("nome" to candidata.nome)
            add("cargo" to candidata.cargo)
            add("temperamento" to candidata.temperamento)
            add("estiloFala" to candidata.estiloFala)
            add("naoAceita" to candidata.naoAceita)
            add("historia" to candidata.historia)
            add("quandoConfia" to candidata.quandoConfia)
            add("quandoDesconfia" to candidata.quandoDesconfia)
            add("aberturaTipica" to candidata.aberturaTipica)
            candidata.prioridades.forEach { add("prioridades" to it) }
            candidata.irritaCom.forEach { add("irritaCom" to it) }
            candidata.objecoes.forEach { add("objecoes" to it) }
            candidata.crencas.forEach { add("crencas" to it) }
            candidata.sabe.forEach { add("sabe" to it) }
            candidata.naoSabe.forEach { add("naoSabe" to it) }
            candidata.pessoasEmVolta.forEach { add("pessoasEmVolta" to it) }
            candidata.exemplosFala.forEach { par ->
                add("exemplosFala.gerente" to par.gerente)
                add("exemplosFala.cliente" to par.cliente)
            }
        }
    for ((campo, texto) in campos) {
        val vazados =
            fatosVazadosNoTexto(
                texto = texto,
                fatosOcultos = caso.fatosOcultos,
                numerosPermitidos = numerosPermitidos,
                tokensPermitidos = tokensPermitidos,
            )
        if (vazados.isNotEmpty()) {
            val ids = vazados.joinToString { it.id }
            return "o campo '$campo' antecipou ou vazou fato oculto ($ids)"
        }
    }
    return null
}

/** Confere se algum campo textual da [persona] contém identificadores pessoais ou bancários reais. */
internal fun problemaDadosReaisPersona(persona: PersonaCliente): String? {
    val campos =
        buildList {
            add(persona.nome)
            add(persona.cargo)
            add(persona.temperamento)
            add(persona.estiloFala)
            addAll(persona.prioridades)
            addAll(persona.irritaCom)
            addAll(persona.objecoes)
            add(persona.naoAceita)
            add(persona.historia)
            addAll(persona.crencas)
            addAll(persona.sabe)
            addAll(persona.naoSabe)
            addAll(persona.pessoasEmVolta)
            add(persona.quandoConfia)
            add(persona.quandoDesconfia)
            add(persona.aberturaTipica)
            persona.exemplosFala.forEach {
                add(it.gerente)
                add(it.cliente)
            }
        }
    val categorias = campos.flatMap(::detectarDadosBancariosReais).distinct()
    if (categorias.isEmpty()) return null
    return "incluiu dados pessoais ou bancários reais (${categorias.joinToString { it.rotulo }})"
}

/** Confere se [candidata] repete nome, abertura típica ou todas as crenças de alguma das últimas 5 personas (C28.4). */
internal fun problemaRepeticaoPersona(
    candidata: PersonaCliente,
    recentes: List<PersonaCliente>,
): String? {
    val ultimas = recentes.takeLast(5)
    if (ultimas.isEmpty()) return null
    val nomeCand = normalizarAlfanumerico(candidata.nome)
    if (nomeCand.isNotEmpty() && ultimas.any { normalizarAlfanumerico(it.nome) == nomeCand }) {
        return "repetiu o nome '${candidata.nome}' de uma persona recente"
    }
    val aberturaCand = normalizarAlfanumerico(candidata.aberturaTipica)
    if (aberturaCand.isNotEmpty() && ultimas.any { normalizarAlfanumerico(it.aberturaTipica) == aberturaCand }) {
        return "repetiu a abertura típica de uma persona recente"
    }
    val crencasRecentes =
        ultimas
            .flatMap { it.crencas }
            .map(::normalizarAlfanumerico)
            .filter(String::isNotEmpty)
            .toSet()
    val crencasCand = candidata.crencas.map(::normalizarAlfanumerico).filter(String::isNotEmpty)
    if (crencasCand.isNotEmpty() && crencasCand.all { it in crencasRecentes }) {
        return "repetiu apenas crenças já usadas em personas recentes"
    }
    return null
}

/**
 * Monta instruções de antirrepetição a partir de até as 5 últimas personas da lista (C28.4),
 * evitando repetir nomes, crenças e aberturas típicas em sessões seguidas.
 */
fun extrairRestricoesAntirrepeticao(recentes: List<PersonaCliente>): String {
    val ultimas = recentes.takeLast(5)
    if (ultimas.isEmpty()) return ""
    val nomes = ultimas.map { it.nome.trim() }.filter(String::isNotEmpty).distinct()
    val crencas =
        ultimas
            .flatMap { it.crencas }
            .map(String::trim)
            .filter(String::isNotEmpty)
            .distinct()
    val aberturas = ultimas.map { it.aberturaTipica.trim() }.filter(String::isNotEmpty).distinct()
    if (nomes.isEmpty() && crencas.isEmpty() && aberturas.isEmpty()) return ""
    return buildString {
        append("\n\n[EVITAR REPETIÇÃO DAS ÚLTIMAS PERSONAS]")
        if (nomes.isNotEmpty()) {
            append("\n- NÃO repita estes nomes: ${nomes.joinToString("; ")}.")
        }
        if (crencas.isNotEmpty()) {
            append("\n- NÃO repita estas crenças: ${crencas.joinToString(" | ")}.")
        }
        if (aberturas.isNotEmpty()) {
            append("\n- NÃO repita estas aberturas típicas: ${aberturas.joinToString(" | ")}.")
        }
    }
}

class GeradorPersonaIa(
    private val provedor: ProvedorIa,
) : GeradorPersona {
    override suspend fun gerar(caso: Caso): PersonaCliente = gerar(caso, ParametrosPersona())

    override suspend fun gerar(
        caso: Caso,
        parametros: ParametrosPersona,
    ): PersonaCliente {
        val temperamento = parametros.temperamento?.trim()?.takeIf(String::isNotEmpty)
        val fragmento = temperamento?.let(::fragmentoTemperamento)
        val objecao = parametros.objecaoPersonalizada?.trim()?.takeIf(String::isNotEmpty)
        val blocoFragmentosAutomaticos =
            if (temperamento == null) {
                buildString {
                    append("\n\n[JEITOS-BASE DISPONÍVEIS — ESCOLHA UM COERENTE COM O CASO]")
                    FRAGMENTOS_TEMPERAMENTO.values.forEach { frag ->
                        append("\n- ${frag.nome}: ${frag.resumo} Crenças: ${frag.crencas.joinToString("; ")}. Comportamento: ${frag.comportamento}")
                    }
                }
            } else {
                ""
            }
        val blocoPersonalizacao =
            buildString {
                if (temperamento != null || objecao != null) {
                    append("\n\n[AJUSTES SOLICITADOS PELO USUÁRIO]")
                    if (fragmento != null) {
                        append("\n- Temperamento obrigatório: '${fragmento.nome}' — ${fragmento.resumo}")
                        append("\n  - Crenças-base: ${fragmento.crencas.joinToString(" | ")}")
                        append("\n  - Comportamento: ${fragmento.comportamento}")
                        append("\n  - Quando confia: ${fragmento.quandoConfia}")
                        append("\n  - Quando desconfia: ${fragmento.quandoDesconfia}")
                    } else if (temperamento != null) {
                        append("\n- Temperamento obrigatório: construa a persona com temperamento '$temperamento' coerente com o dossiê.")
                    }
                    if (objecao != null) {
                        append("\n- Objeção obrigatória: inclua entre as objecoes uma preocupação realista ligada a '$objecao', sem revelar fatos ocultos.")
                    }
                }
            }
        val blocoAntirrepeticao = extrairRestricoesAntirrepeticao(parametros.personasRecentes)
        val casoVisivelJson = Json.encodeToString(casoParaPersona(caso))
        val prompt =
            """
            |[PAPEL E OBJETIVO]
            |Crie uma persona fictícia e realista de sócio(a) ou gestor(a) financeiro(a) desta empresa para uma conversa de crédito PJ com um gerente de relacionamento, em português do Brasil (pt-BR).
            |
            |[REGRAS DE FIDELIDADE E REALISMO]
            |- Baseie-se exclusivamente no caso fictício abaixo; não invente fatos empresariais ou números incompatíveis com o dossiê.
            |- Defina idade plausível (entre 18 e 90 anos) e cargo coerente com o porte e o tempo de fundação da empresa.
            |- Construa temperamento e estiloFala naturais de um empreendedor ou gestor brasileiro, evitando caricaturas, estereótipos ou linguagem robótica. Todo traço deve nascer da história.
            |- Em estiloFala, descreva ritmo, vocabulário e uma mania de fala, e termine com uma frase curta de exemplo entre aspas, dita por essa pessoa sobre a rotina, sem número, pedido de crédito nem pista de fato oculto.
            |- Ancore prioridades, irritaCom, objecoes e naoAceita na realidade concreta do pedido (prazo, carência, valor, garantias, fluxo de caixa, documentação faltante ou urgência operacional).
            |- Preencha os campos de personalidade: historia (resumo curto da trajetória), crencas (2 a 3), sabe (3 ou mais itens concretos do cargo), naoSabe (2 ou mais pontos fora do domínio do cargo), pessoasEmVolta (1 a 2), quandoConfia, quandoDesconfia, aberturaTipica e exemplosFala (3 a 4 pares curtos {gerente, cliente} mostrando a voz da pessoa).
            |- Mantenha coerência com o dossiê, mas NUNCA revele nem antecipe o conteúdo dos fatos ocultos em nenhum campo da persona nem em exemplosFala. Nenhum fato oculto pode aparecer em naoSabe.
            |- Use SOMENTE conteúdo fictício: NUNCA inclua CPF, CNPJ, agência ou conta bancária, chave Pix (e-mail, telefone ou chave aleatória) nem nomes de bancos reais brasileiros em nenhum campo da persona.
            |- Preencha todos os campos com texto específico e não vazio, incluindo ao menos 2 objeções realistas em objecoes.$blocoFragmentosAutomaticos$blocoPersonalizacao$blocoAntirrepeticao
            |
            |[FORMATO DE SAÍDA]
            |Responda somente JSON estrito conforme o schema, sem texto adicional e sem propriedades extras.
            |
            |Caso: $casoVisivelJson
            """.trimMargin()
        // Falhas do provedor (rede, autenticação, cota) e cancelamento passam direto: só o parse vira erro de formato.
        var correcao = ""
        var ultimoErroFinal = "Não foi possível gerar uma persona diferente das últimas sessões. Tente de novo."
        repeat(TENTATIVAS_PERSONA) {
            val bruto = provedor.gerarJson(Papel.PERSONA, prompt + correcao, SCHEMA)
            val dados =
                try {
                    Json.decodeFromString<PersonaCliente>(bruto)
                } catch (erro: ErroIa) {
                    throw erro
                } catch (cancelamento: CancellationException) {
                    throw cancelamento
                } catch (_: SerializationException) {
                    throw ErroIa("Não foi possível gerar uma persona válida para este caso.")
                } catch (_: IllegalArgumentException) {
                    throw ErroIa("Não foi possível gerar uma persona válida para este caso.")
                }
            val camposExtrasInvalidos =
                dados.crencas.any(String::isBlank) ||
                    dados.sabe.any(String::isBlank) ||
                    dados.naoSabe.any(String::isBlank) ||
                    dados.pessoasEmVolta.any(String::isBlank) ||
                    dados.exemplosFala.any { it.gerente.isBlank() || it.cliente.isBlank() }
            if (dados.nome.isBlank() ||
                dados.cargo.isBlank() ||
                dados.temperamento.isBlank() ||
                dados.estiloFala.isBlank() ||
                dados.naoAceita.isBlank() ||
                dados.prioridades.any(String::isBlank) ||
                dados.irritaCom.any(String::isBlank) ||
                dados.objecoes.isEmpty() ||
                dados.objecoes.any(String::isBlank) ||
                dados.idade !in 18..90 ||
                camposExtrasInvalidos
            ) {
                throw ErroIa("Não foi possível gerar uma persona válida para este caso.")
            }
            val dadosReais = problemaDadosReaisPersona(dados)
            if (dadosReais != null) {
                ultimoErroFinal = "Não foi possível gerar uma persona com dados somente fictícios. Tente de novo."
                correcao =
                    "\nA TENTATIVA ANTERIOR FOI REJEITADA: $dadosReais. Gere novamente usando somente dados e bancos fictícios, sem CPF, CNPJ, conta bancária, chave Pix ou nomes de bancos reais."
                return@repeat
            }
            val vazamento = problemaVazamentoPersona(dados, caso, casoVisivelJson)
            if (vazamento != null) {
                ultimoErroFinal = "Não foi possível gerar uma persona sem antecipar fatos ocultos do caso. Tente de novo."
                correcao =
                    "\nA TENTATIVA ANTERIOR FOI REJEITADA: $vazamento. Gere novamente a persona usando somente o dossiê público, sem mencionar nem antecipar fatos ocultos em nenhum campo."
                return@repeat
            }
            val repeticao = problemaRepeticaoPersona(dados, parametros.personasRecentes)
            if (repeticao == null) return dados
            ultimoErroFinal = "Não foi possível gerar uma persona diferente das últimas sessões. Tente de novo."
            correcao = "\nA TENTATIVA ANTERIOR FOI REJEITADA: $repeticao. Crie outra pessoa com nome, crenças e abertura diferentes."
        }
        throw ErroIa(ultimoErroFinal)
    }

    companion object {
        const val SCHEMA =
            """{"type":"object","properties":{"nome":{"type":"string"},"idade":{"type":"integer"},"cargo":{"type":"string"},"temperamento":{"type":"string"},"estiloFala":{"type":"string"},"prioridades":{"type":"array","items":{"type":"string"}},"irritaCom":{"type":"array","items":{"type":"string"}},"objecoes":{"type":"array","items":{"type":"string"}},"naoAceita":{"type":"string"},"historia":{"type":"string"},"crencas":{"type":"array","items":{"type":"string"}},"sabe":{"type":"array","items":{"type":"string"}},"naoSabe":{"type":"array","items":{"type":"string"}},"pessoasEmVolta":{"type":"array","items":{"type":"string"}},"quandoConfia":{"type":"string"},"quandoDesconfia":{"type":"string"},"aberturaTipica":{"type":"string"},"exemplosFala":{"type":"array","items":{"type":"object","properties":{"gerente":{"type":"string"},"cliente":{"type":"string"}},"required":["gerente","cliente"],"additionalProperties":false}}},"required":["nome","idade","cargo","temperamento","estiloFala","prioridades","irritaCom","objecoes","naoAceita","historia","crencas","sabe","naoSabe","pessoasEmVolta","quandoConfia","quandoDesconfia","aberturaTipica","exemplosFala"],"additionalProperties":false}"""
    }
}
