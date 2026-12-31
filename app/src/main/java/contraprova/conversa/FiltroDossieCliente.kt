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
import contraprova.normalizarSemAcentos
import kotlinx.serialization.Serializable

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

/** Identifica se o cargo da persona exige leitura técnica completa dos demonstrativos. */
internal fun ehCargoFinanceiroTecnico(cargo: String): Boolean {
    val normalizado = normalizarSemAcentos(cargo).trim()
    return PALAVRAS_CARGO_FINANCEIRO.any { it in normalizado }
}

/**
 * Garante que nenhum item em [naoSabe] conflite com [fatosOcultos] do caso (C28.2).
 * Itens que mencionam a descrição ou o gatilho de um fato oculto são removidos automaticamente.
 */
fun verificarFatosOcultosForaDeNaoSabe(
    fatosOcultos: List<FatoOculto>,
    naoSabe: List<String>,
): List<String> {
    if (naoSabe.isEmpty() || fatosOcultos.isEmpty()) return naoSabe
    val fatosNormalizados =
        fatosOcultos.map { fato ->
            normalizarAlfanumerico(fato.descricao) to normalizarAlfanumerico(fato.gatilho)
        }
    return naoSabe.filter { item ->
        val itemNorm = normalizarAlfanumerico(item)
        if (itemNorm.isBlank()) {
            false
        } else {
            fatosNormalizados.none { (desc, gatilho) ->
                val itemNoFato = itemNorm.length >= 4 && (itemNorm in desc || itemNorm in gatilho)
                val descNoItem = desc.length >= 12 && desc in itemNorm
                val gatilhoNoItem = gatilho.length >= 8 && gatilho in itemNorm
                itemNoFato || descNoItem || gatilhoNoItem
            }
        }
    }
}

/** Filtra o [Caso] para o cliente virtual de acordo com o cargo e os itens em [PersonaCliente.naoSabe]. */
fun filtrarDossieParaCliente(
    caso: Caso,
    persona: PersonaCliente,
): DossieVisivelCliente {
    val naoSabeSeguro = verificarFatosOcultosForaDeNaoSabe(caso.fatosOcultos, persona.naoSabe)
    val naoSabeNorm = naoSabeSeguro.map(::normalizarAlfanumerico)
    val financeiro = ehCargoFinanceiroTecnico(persona.cargo)

    fun naoSabeMenciona(vararg termos: String): Boolean =
        naoSabeNorm.any { item ->
            termos.any { termo -> termo in item }
        }

    return if (financeiro) {
        DossieVisivelCliente(
            empresa = caso.empresa,
            nivel = caso.nivel,
            pedido = caso.pedido,
            perfilFinanceiroTecnico = true,
            dre = if (naoSabeMenciona("dre", "ebitda", "depreciacao")) null else caso.dre,
            balanco = if (naoSabeMenciona("balanco", "ativo", "passivo", "patrimonio")) null else caso.balanco,
            fluxo = if (naoSabeMenciona("fluxo")) null else caso.fluxo,
            resumoOperacional = null,
            dividas = caso.dividas,
            garantias = caso.garantias,
            documentosFaltantes = caso.documentosFaltantes,
        )
    } else {
        DossieVisivelCliente(
            empresa = caso.empresa,
            nivel = caso.nivel,
            pedido = caso.pedido,
            perfilFinanceiroTecnico = false,
            dre = null,
            balanco = null,
            fluxo = null,
            resumoOperacional =
                ResumoOperacionalCliente(
                    periodo = caso.dre.periodo,
                    receitaBrutaAproximada = caso.dre.receitaBruta,
                    temDividasCadastradas = caso.dividas.isNotEmpty(),
                    temGarantiasCadastradas = caso.garantias.isNotEmpty(),
                ),
            dividas = caso.dividas,
            garantias = caso.garantias,
            documentosFaltantes = caso.documentosFaltantes,
        )
    }
}
