package contraprova.conversa

import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Divida
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FatoOculto
import contraprova.caso.FluxoCaixa
import contraprova.caso.Garantia
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.normalizarAlfanumerico
import kotlinx.serialization.Serializable
import kotlin.math.roundToLong

/** Resumo aproximado entregue ao cliente sem perfil financeiro técnico (C28.2). */
@Serializable
data class ResumoOperacionalCliente(
    val periodo: String,
    val receitaBrutaAproximada: Long,
    val temDividasCadastradas: Boolean,
    val temGarantiasCadastradas: Boolean,
)

/**
 * Recorte do dossiê enviado ao cliente virtual conforme cargo e limites do que não sabe (C28.2).
 * Nunca inclui [Caso.fatosOcultos].
 */
@Serializable
data class DossieVisivelCliente(
    val empresa: Empresa,
    val nivel: Nivel,
    val pedido: Pedido,
    val perfilFinanceiroTecnico: Boolean,
    val dre: Dre? = null,
    val balanco: Balanco? = null,
    val fluxo: FluxoCaixa? = null,
    val resumoOperacional: ResumoOperacionalCliente? = null,
    val dividas: List<Divida>,
    val garantias: List<Garantia>,
    val documentosFaltantes: List<String>,
)

private val PALAVRAS_CARGO_FINANCEIRO =
    listOf(
        "diretor financeiro",
        "diretora financeira",
        "cfo",
        "controller",
        "gerente financeiro",
        "gerente financeira",
        "contador",
        "contadora",
        "analista financeiro",
        "analista financeira",
        "tesoureiro",
        "tesoureira",
        "financeiro",
    )

private val STOPWORDS_CONFLITO =
    setOf(
        "sobre",
        "entre",
        "muito",
        "pouco",
        "empresa",
        "cliente",
        "banco",
        "valor",
        "valores",
        "quanto",
        "passado",
        "atual",
        "meses",
        "reais",
        "dados",
        "numero",
        "numeros",
        "exato",
        "exatos",
        "exata",
        "exatas",
    )

private val REGEX_CARGOS_FINANCEIROS =
    PALAVRAS_CARGO_FINANCEIRO.map { Regex("\\b${Regex.escape(it)}\\b") }

private val REGEX_SEPARADOR_FRASES_HISTORIA = Regex("(?<=[.!?])\\s+")

/** Identifica se o cargo da persona exige leitura técnica completa dos demonstrativos. */
internal fun ehCargoFinanceiroTecnico(cargo: String): Boolean {
    val normalizado = normalizarAlfanumerico(cargo)
    return REGEX_CARGOS_FINANCEIROS.any { it.containsMatchIn(normalizado) }
}

private fun tokensSignificativos(texto: String): Set<String> =
    normalizarAlfanumerico(texto)
        .split(' ')
        .filter { it.length >= 5 && it !in STOPWORDS_CONFLITO }
        .toSet()

/**
 * Garante que nenhum item em [naoSabe] conflite com [fatosOcultos] do caso (C28.2).
 * Itens que mencionam a descrição, o gatilho ou compartilham 2+ termos específicos de um fato oculto são removidos.
 */
fun verificarFatosOcultosForaDeNaoSabe(
    fatosOcultos: List<FatoOculto>,
    naoSabe: List<String>,
): List<String> {
    if (naoSabe.isEmpty() || fatosOcultos.isEmpty()) return naoSabe
    val fatosNormalizados =
        fatosOcultos.map { fato ->
            val desc = normalizarAlfanumerico(fato.descricao)
            val gatilho = normalizarAlfanumerico(fato.gatilho)
            Triple(desc, gatilho, tokensSignificativos(fato.descricao) + tokensSignificativos(fato.gatilho))
        }
    return naoSabe.filter { item ->
        val itemNorm = normalizarAlfanumerico(item)
        if (itemNorm.isBlank()) {
            false
        } else {
            val tokensItem = tokensSignificativos(item)
            fatosNormalizados.none { (desc, gatilho, tokensFato) ->
                val itemNoFato = itemNorm.length >= 4 && (itemNorm in desc || itemNorm in gatilho)
                val descNoItem = desc.length >= 12 && desc in itemNorm
                val gatilhoNoItem = gatilho.length >= 8 && gatilho in itemNorm
                val sobreposicao = tokensItem.intersect(tokensFato).size >= 2
                itemNoFato || descNoItem || gatilhoNoItem || sobreposicao
            }
        }
    }
}

/** Remove da história da empresa eventuais frases que repitam literalmente um fato oculto do caso. */
private fun sanitizarHistoriaEmpresa(
    historia: String,
    fatosOcultos: List<FatoOculto>,
): String {
    if (historia.isBlank() || fatosOcultos.isEmpty()) return historia
    val descricoes = fatosOcultos.map { normalizarAlfanumerico(it.descricao) }.filter { it.length >= 12 }
    if (descricoes.isEmpty()) return historia
    val filtradas =
        historia
            .split(REGEX_SEPARADOR_FRASES_HISTORIA)
            .filter { frase ->
                val fraseNorm = normalizarAlfanumerico(frase)
                descricoes.none { desc -> desc in fraseNorm || (fraseNorm.length >= 12 && fraseNorm in desc) }
            }
    return filtradas.joinToString(" ").trim()
}

/** Arredonda a receita para ordem de grandeza aproximada (evita entregar o valor contábil exato ao perfil operacional). */
internal fun aproximarValorOperacional(valor: Long): Long {
    if (valor <= 0L) return 0L
    val passo =
        when {
            valor >= 1_000_000L -> 50_000L
            valor >= 100_000L -> 10_000L
            valor >= 10_000L -> 1_000L
            else -> 500L
        }
    return (valor.toDouble() / passo).roundToLong() * passo
}

/** Filtra o [Caso] para o cliente virtual de acordo com o cargo e os itens em [PersonaCliente.naoSabe]. */
fun filtrarDossieParaCliente(
    caso: Caso,
    persona: PersonaCliente,
): DossieVisivelCliente {
    val naoSabeSeguro = verificarFatosOcultosForaDeNaoSabe(caso.fatosOcultos, persona.naoSabe)
    val naoSabeNorm = naoSabeSeguro.map(::normalizarAlfanumerico)
    val financeiro = ehCargoFinanceiroTecnico(persona.cargo)
    val empresaSegura = caso.empresa.copy(historia = sanitizarHistoriaEmpresa(caso.empresa.historia, caso.fatosOcultos))

    fun naoSabeMenciona(vararg termos: String): Boolean =
        naoSabeNorm.any { item ->
            termos.any { termo ->
                Regex("\\b${Regex.escape(termo)}s?\\b").containsMatchIn(item)
            }
        }

    val ocultarDividas = naoSabeMenciona("divida", "saldo", "parcela", "emprestimo", "endividamento")
    val ocultarGarantias = naoSabeMenciona("garantia", "avaliacao", "avaliacoes", "imovel", "imoveis", "alienacao", "alienacoes")
    val dividasVisiveis = if (ocultarDividas) emptyList() else caso.dividas
    val garantiasVisiveis = if (ocultarGarantias) emptyList() else caso.garantias

    return if (financeiro) {
        DossieVisivelCliente(
            empresa = empresaSegura,
            nivel = caso.nivel,
            pedido = caso.pedido,
            perfilFinanceiroTecnico = true,
            dre = if (naoSabeMenciona("dre", "ebitda", "depreciacao")) null else caso.dre,
            balanco = if (naoSabeMenciona("balanco", "ativo", "passivo", "patrimonio")) null else caso.balanco,
            fluxo = if (naoSabeMenciona("fluxo")) null else caso.fluxo,
            resumoOperacional = null,
            dividas = dividasVisiveis,
            garantias = garantiasVisiveis,
            documentosFaltantes = caso.documentosFaltantes,
        )
    } else {
        DossieVisivelCliente(
            empresa = empresaSegura,
            nivel = caso.nivel,
            pedido = caso.pedido,
            perfilFinanceiroTecnico = false,
            dre = null,
            balanco = null,
            fluxo = null,
            resumoOperacional =
                ResumoOperacionalCliente(
                    periodo = caso.dre.periodo,
                    receitaBrutaAproximada =
                        if (naoSabeMenciona("receita", "faturamento")) 0L else aproximarValorOperacional(caso.dre.receitaBruta),
                    temDividasCadastradas = dividasVisiveis.isNotEmpty(),
                    temGarantiasCadastradas = garantiasVisiveis.isNotEmpty(),
                ),
            dividas = emptyList(),
            garantias = emptyList(),
            documentosFaltantes = caso.documentosFaltantes,
        )
    }
}
