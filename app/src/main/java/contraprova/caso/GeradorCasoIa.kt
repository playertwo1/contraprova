package contraprova.caso

import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.util.UUID
import kotlin.random.Random

data class PerfilCaso(
    val setor: String,
    val incomum: Boolean,
)

enum class SituacaoCredito(
    val coberturaMinima: Double,
    val coberturaMaxima: Double,
) {
    SAUDAVEL(1.30, 2.00),
    LIMITROFE(1.00, 1.30),
    FRAGIL(0.70, 1.00),
}

fun sortearSituacaoCredito(random: Random): SituacaoCredito =
    when (random.nextInt(100)) {
        in 0..39 -> SituacaoCredito.SAUDAVEL
        in 40..79 -> SituacaoCredito.LIMITROFE
        else -> SituacaoCredito.FRAGIL
    }

/** SAUDAVEL inclui o teto; as outras faixas são semiabertas para não sobrepor o limite. */
private fun SituacaoCredito.tetoInclusivo() = this == SituacaoCredito.SAUDAVEL

private fun SituacaoCredito.contem(c: Double): Boolean {
    if (c < coberturaMinima) return false
    return if (tetoInclusivo()) c <= coberturaMaxima else c < coberturaMaxima
}

private fun textoFaixa(situacao: SituacaoCredito): String {
    val teto = if (situacao.tetoInclusivo()) "<=" else "<"
    return ">= ${situacao.coberturaMinima} e $teto ${situacao.coberturaMaxima}"
}

val SETORES_DIA_A_DIA =
    listOf(
        "mercado de bairro",
        "oficina mecânica",
        "loja de materiais de construção",
        "clínica odontológica",
        "transportadora regional",
        "cooperativa agrícola",
        "beneficiadora de café",
        "confecção de uniformes",
        "fábrica de móveis",
        "laticínio artesanal",
    )
val SETORES_INCOMUNS =
    listOf(
        "criação de abelhas sem ferrão",
        "cultivo de cogumelos exóticos",
        "restauro de instrumentos musicais",
        "produção de biojoias com sementes",
        "observação turística de aves",
        "fabricação de pipas acrobáticas",
        "cultivo de flores comestíveis",
        "aluguel de figurinos históricos",
        "extração de óleo de plantas nativas",
        "manutenção de relógios mecânicos antigos",
    )

/** Sorteio puro: a raridade é determinada pelo app, nunca pela resposta do modelo. */
fun sortearPerfil(
    random: Random,
    incluirSetoresIncomuns: Boolean = true,
): PerfilCaso {
    val incomum = incluirSetoresIncomuns && random.nextInt(100) < 30
    val lista = if (incomum) SETORES_INCOMUNS else SETORES_DIA_A_DIA
    return PerfilCaso(lista[random.nextInt(lista.size)], incomum)
}

class GeradorCasoIa(
    private val provedor: ProvedorIa,
    private val sorteio: Random = Random.Default,
    private val agora: () -> Long = System::currentTimeMillis,
) : GeradorCaso {
    override suspend fun gerar(nivel: Nivel): Caso = gerarComFoco(nivel, null)

    override suspend fun gerar(
        nivel: Nivel,
        parametros: ParametrosGeracaoCaso,
    ): Caso {
        val setorEscolhido = parametros.setorPersonalizado?.trim()?.takeIf(String::isNotEmpty)
        val perfil =
            if (setorEscolhido != null) {
                val incomum = SETORES_INCOMUNS.any { it.equals(setorEscolhido, ignoreCase = true) }
                PerfilCaso(setorEscolhido, incomum)
            } else {
                sortearPerfil(sorteio, parametros.incluirSetoresIncomuns)
            }
        val situacao = parametros.situacaoCredito ?: sortearSituacaoCredito(sorteio)
        val foco = parametros.focoConversa?.trim()?.takeIf(String::isNotEmpty)
        return gerarInterno(nivel, perfil, situacao, foco)
    }

    /** [focoCompetencia] é opcional. Nulo mantém o sorteio de setor de sempre (treino livre). */
    suspend fun gerarComFoco(
        nivel: Nivel,
        focoCompetencia: String?,
    ): Caso {
        val perfil = sortearPerfil(sorteio) // um sorteio por caso, mantido nas novas tentativas
        val situacao = sortearSituacaoCredito(sorteio)
        return gerarInterno(nivel, perfil, situacao, focoCompetencia)
    }

    private suspend fun gerarInterno(
        nivel: Nivel,
        perfil: PerfilCaso,
        situacao: SituacaoCredito,
        focoCompetencia: String?,
    ): Caso {
        var feedback = ""
        repeat(3) {
            val resposta =
                provedor.gerarJson(
                    Papel.GERADOR,
                    montarPrompt(nivel, perfil, situacao, feedback, focoCompetencia),
                    SCHEMA,
                )
            val dados =
                try {
                    Json.decodeFromString<DadosCasoIa>(resposta)
                } catch (e: Exception) {
                    feedback =
                        "A resposta anterior não pôde ser decodificada como o formato exigido: ${e.message ?: "JSON inválido"}."
                    return@repeat
                }
            // Setor e nível são decisões do app e do usuário; a IA não pode trocá-los.
            val divergencias =
                buildList {
                    if (!dados.empresa.setor
                            .trim()
                            .equals(perfil.setor, ignoreCase = true)
                    ) {
                        add(
                            "empresa.setor deve ser exatamente '${perfil.setor}', mas veio '${dados.empresa.setor}'",
                        )
                    }
                    if (dados.nivel != nivel) add("nivel deve ser $nivel, mas veio ${dados.nivel}")
                }
            if (divergencias.isNotEmpty()) {
                feedback =
                    "A resposta anterior divergiu do que o app definiu: " +
                    divergencias.joinToString("; ") +
                    "."
                return@repeat
            }
            val caso = dados.comoCaso(UUID.randomUUID().toString(), agora(), perfil.incomum)
            val falhas = validarCaso(caso)
            val cobertura = coberturaDivida(caso)
            val dentroFaixa = situacao.contem(cobertura)
            if (falhas.isEmpty() && dentroFaixa) return caso
            val erros = falhas.map { "${it.regra}: ${it.detalhe}" }.toMutableList()
            if (!dentroFaixa) {
                erros +=
                    "coberturaDivida recebido $cobertura fora da faixa ${textoFaixa(
                        situacao,
                    )} ($situacao)"
            }
            feedback =
                "A validação determinística reprovou a resposta anterior: " +
                erros.joinToString("; ")
        }
        throw ErroIa(
            "Não foi possível gerar um caso consistente. Tente de novo.",
            TipoErroIa.CASO_INVALIDO,
        )
    }

    private fun montarPrompt(
        nivel: Nivel,
        perfil: PerfilCaso,
        situacao: SituacaoCredito,
        feedback: String,
        focoCompetencia: String? = null,
    ): String {
        val orientacaoNivel =
            when (nivel) {
                Nivel.INICIANTE -> "INICIANTE: operação direta, histórico limpo, 2 fatos ocultos com gatilhos claros e tensão principal fácil de identificar ao cruzar DRE, fluxo e pedido."
                Nivel.INTERMEDIARIO -> "INTERMEDIARIO: operação com sazonalidade, prazo ou concentração relevantes, 3 fatos ocultos de nuance comercial/operacional e necessidade de cruzar balanço, dívidas e garantias."
                Nivel.AVANCADO -> "AVANCADO: números visíveis aparentemente plausíveis com tensões sutis (ex.: descasamento de prazos, dependência operacional, passivo contingente ou garantia de liquidez difícil), 3 a 4 fatos ocultos interdependentes e documentos faltantes críticos."
            }
        val blocoFoco =
            if (focoCompetencia.isNullOrBlank()) {
                ""
            } else {
                """
            |
            |[FOCO DO TREINO]
            |Foco de competência definido pelo app: $focoCompetencia
            |O setor continua sendo exatamente '${perfil.setor}'; não troque o setor por causa do foco e não anuncie a conclusão desse foco no dossiê visível.
                """.trimMargin()
            }
        val blocoFeedback =
            if (feedback.isBlank()) {
                ""
            } else {
                """
            |
            |[CORREÇÃO OBRIGATÓRIA DA TENTATIVA ANTERIOR]
            |$feedback
                """.trimMargin()
            }
        return """
            |[PAPEL E OBJETIVO]
            |Você é um especialista em crédito empresarial PJ no Brasil criando um dossiê fictício para treino de análise de crédito e atendimento a clientes, em português do Brasil (pt-BR).
            |Todo o conteúdo deve ser 100% fictício (empresa, sócios, clientes, fornecedores, credores, garantias e documentos). Situe a empresa em uma cidade brasileira do interior coerente com o setor.
            |
            |[PARÂMETROS FIXOS DEFINIDOS PELO APP]
            |- Nível: $nivel
            |- Setor sugerido pelo app: ${perfil.setor} (use exatamente esse texto em empresa.setor; não altere nem generalize o setor).
            |- Não determine nem mencione se o caso é incomum: isso é controlado pelo app.
            |- Situação de crédito sorteada pelo app: $situacao.
            |- Cobertura da dívida com o pedido (fluxo.geracaoOperacional / fluxo.servicoDividaComPedido) deve satisfazer ${textoFaixa(
            situacao,
        )}.
            |
            |[CALIBRAÇÃO DE DIFICULDADE E REALISMO]
            |- $orientacaoNivel
            |- Faça a dificuldade vir dos fatos ocultos, das nuances operacionais e dos pontos a investigar, nunca de números obviamente absurdos ou erros aritméticos.
            |- Em empresa.historia, explique de forma clara, concreta e sem jargão excessivo o que a empresa faz, como gera receita na prática, qual é seu perfil de clientes/fornecedores e como o ciclo financeiro/operacional impacta o caixa.
            |- Garanta coerência entre porte (funcionarios, receitaBruta, ativoTotal), finalidade do pedido, garantias e prazos típicos do setor (ex.: serviços tendem a ter PME baixo ou zero; indústria/comércio têm estoque e prazos compatíveis com a operação).
            |
            |[REGRAS FINANCEIRAS E CONSISTÊNCIA DETERMINÍSTICA]
            |- Todos os valores monetários devem ser números inteiros em reais, sem centavos.
            |- receitaLiquida = receitaBruta - deducoes (com receitaLiquida > 0).
            |- ebitda = receitaLiquida - cmv - despesasOperacionais.
            |- lucroLiquido = ebitda - depreciacao + resultadoFinanceiro (resultadoFinanceiro já com sinal, normalmente negativo se há despesa financeira líquida).
            |- Margem EBITDA (ebitda / receitaLiquida) deve ficar entre -50% e +60%, inclusive.
            |- ativoTotal = ativoCirculante + ativoNaoCirculante.
            |- passivoTotalMaisPl = passivoCirculante + passivoNaoCirculante + patrimonioLiquido.
            |- ativoTotal = passivoTotalMaisPl.
            |- Use exatamente a mesma string em dre.periodo e fluxo.periodo, e dataBase coerente com esse período.
            |- fluxo.geracaoOperacional > 0, fluxo.servicoDividaAtual > 0 e fluxo.servicoDividaComPedido >= fluxo.servicoDividaAtual.
            |- fluxo.servicoDividaAtual deve ser exatamente a soma de dividas.parcelaMensal multiplicada por 12 (mantenha ao menos uma dívida ativa coerente com o saldo e o vencimentoFinal).
            |- PMR, PMP e PME devem estar entre 0 e 365 dias, inclusive.
            |- pedido.valor > 0; pedido.prazoMeses deve estar entre 1 e 120 meses, inclusive; pedido.carenciaMeses deve ser >= 0 e estritamente menor que pedido.prazoMeses.
            |- empresa.fundadaEm deve ser um ano plausível e nunca posterior ao ano atual.
            |
            |[FATOS OCULTOS E DOCUMENTOS FALTANTES]
            |- Inclua de 2 a 4 fatos ocultos com ids únicos (ex.: "f1", "f2", "f3").
            |- Cada fato oculto deve ter: descricao objetiva e não mencionada no dossiê visível; gatilho concreto (a pergunta ou linha de investigação específica do gerente que revela o fato); impacto claro sobre capacidade de pagamento, risco ou estrutura da operação.
            |- Liste documentosFaltantes plausíveis e relevantes para validar premissas críticas do dossiê (ex.: relação de clientes/faturamento, extratos, contratos, certidões, avaliação de garantia).$blocoFoco$blocoFeedback
            |
            |[FORMATO DE SAÍDA]
            |Responda somente o JSON correspondente ao schema estrito, sem texto adicional e sem propriedades extras.
            """.trimMargin()
    }

    companion object {
        /** Schema estrito do payload; id, criadoEm, incomum e fraco são controlados pelo aplicativo. */
        const val SCHEMA = """{"type":"object","properties":{"empresa":{"type":"object","properties":{"nomeFantasia":{"type":"string"},"razaoSocial":{"type":"string"},"setor":{"type":"string"},"cidadeUf":{"type":"string"},"fundadaEm":{"type":"integer"},"funcionarios":{"type":"integer"},"historia":{"type":"string"}},"required":["nomeFantasia","razaoSocial","setor","cidadeUf","fundadaEm","funcionarios","historia"],"additionalProperties":false},"nivel":{"type":"string","enum":["INICIANTE","INTERMEDIARIO","AVANCADO"]},"pedido":{"type":"object","properties":{"linha":{"type":"string"},"valor":{"type":"integer"},"prazoMeses":{"type":"integer"},"finalidade":{"type":"string"},"carenciaMeses":{"type":"integer"}},"required":["linha","valor","prazoMeses","finalidade","carenciaMeses"],"additionalProperties":false},"dre":{"type":"object","properties":{"periodo":{"type":"string"},"receitaBruta":{"type":"integer"},"deducoes":{"type":"integer"},"receitaLiquida":{"type":"integer"},"cmv":{"type":"integer"},"despesasOperacionais":{"type":"integer"},"ebitda":{"type":"integer"},"depreciacao":{"type":"integer"},"resultadoFinanceiro":{"type":"integer"},"lucroLiquido":{"type":"integer"}},"required":["periodo","receitaBruta","deducoes","receitaLiquida","cmv","despesasOperacionais","ebitda","depreciacao","resultadoFinanceiro","lucroLiquido"],"additionalProperties":false},"balanco":{"type":"object","properties":{"dataBase":{"type":"string"},"ativoCirculante":{"type":"integer"},"ativoNaoCirculante":{"type":"integer"},"ativoTotal":{"type":"integer"},"passivoCirculante":{"type":"integer"},"passivoNaoCirculante":{"type":"integer"},"patrimonioLiquido":{"type":"integer"},"passivoTotalMaisPl":{"type":"integer"},"prazoMedioRecebimentoDias":{"type":"integer"},"prazoMedioPagamentoDias":{"type":"integer"},"prazoMedioEstoqueDias":{"type":"integer"}},"required":["dataBase","ativoCirculante","ativoNaoCirculante","ativoTotal","passivoCirculante","passivoNaoCirculante","patrimonioLiquido","passivoTotalMaisPl","prazoMedioRecebimentoDias","prazoMedioPagamentoDias","prazoMedioEstoqueDias"],"additionalProperties":false},"fluxo":{"type":"object","properties":{"periodo":{"type":"string"},"geracaoOperacional":{"type":"integer"},"servicoDividaAtual":{"type":"integer"},"servicoDividaComPedido":{"type":"integer"}},"required":["periodo","geracaoOperacional","servicoDividaAtual","servicoDividaComPedido"],"additionalProperties":false},"dividas":{"type":"array","items":{"type":"object","properties":{"credor":{"type":"string"},"saldo":{"type":"integer"},"parcelaMensal":{"type":"integer"},"vencimentoFinal":{"type":"string"}},"required":["credor","saldo","parcelaMensal","vencimentoFinal"],"additionalProperties":false}},"garantias":{"type":"array","items":{"type":"object","properties":{"tipo":{"type":"string"},"descricao":{"type":"string"},"valorAvaliado":{"type":"integer"}},"required":["tipo","descricao","valorAvaliado"],"additionalProperties":false}},"documentosFaltantes":{"type":"array","items":{"type":"string"}},"fatosOcultos":{"type":"array","minItems":2,"maxItems":4,"items":{"type":"object","properties":{"id":{"type":"string"},"descricao":{"type":"string"},"gatilho":{"type":"string"},"impacto":{"type":"string"}},"required":["id","descricao","gatilho","impacto"],"additionalProperties":false}}},"required":["empresa","nivel","pedido","dre","balanco","fluxo","dividas","garantias","documentosFaltantes","fatosOcultos"],"additionalProperties":false}"""
    }
}

@Serializable
private data class DadosCasoIa(
    val empresa: Empresa,
    val nivel: Nivel,
    val pedido: Pedido,
    val dre: Dre,
    val balanco: Balanco,
    val fluxo: FluxoCaixa,
    val dividas: List<Divida>,
    val garantias: List<Garantia>,
    val documentosFaltantes: List<String>,
    val fatosOcultos: List<FatoOculto>,
) {
    fun comoCaso(
        id: String,
        criadoEm: Long,
        incomum: Boolean,
    ) = Caso(
        id,
        empresa,
        nivel,
        incomum,
        pedido,
        dre,
        balanco,
        fluxo,
        dividas,
        garantias,
        documentosFaltantes,
        fatosOcultos,
        criadoEm,
    )
}
