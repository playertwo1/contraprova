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

data class PerfilCaso(val setor: String, val incomum: Boolean)

enum class SituacaoCredito(val coberturaMinima: Double, val coberturaMaxima: Double) {
    SAUDAVEL(1.30, 2.00), LIMITROFE(1.00, 1.30), FRAGIL(0.70, 1.00)
}

fun sortearSituacaoCredito(random: Random): SituacaoCredito = when (random.nextInt(100)) {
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

private val setoresDiaADia = listOf(
    "mercado de bairro", "oficina mecânica", "loja de materiais de construção", "clínica odontológica",
    "transportadora regional", "cooperativa agrícola", "beneficiadora de café", "confecção de uniformes",
    "fábrica de móveis", "laticínio artesanal"
)
private val setoresIncomuns = listOf(
    "criação de abelhas sem ferrão", "cultivo de cogumelos exóticos", "restauro de instrumentos musicais",
    "produção de biojoias com sementes", "observação turística de aves", "fabricação de pipas acrobáticas",
    "cultivo de flores comestíveis", "aluguel de figurinos históricos", "extração de óleo de plantas nativas",
    "manutenção de relógios mecânicos antigos"
)

/** Sorteio puro: a raridade é determinada pelo app, nunca pela resposta do modelo. */
fun sortearPerfil(random: Random): PerfilCaso {
    val incomum = random.nextInt(100) < 30
    val lista = if (incomum) setoresIncomuns else setoresDiaADia
    return PerfilCaso(lista[random.nextInt(lista.size)], incomum)
}

class GeradorCasoIa(
    private val provedor: ProvedorIa,
    private val sorteio: Random = Random.Default,
    private val agora: () -> Long = System::currentTimeMillis
) : GeradorCaso {
    override suspend fun gerar(nivel: Nivel): Caso = gerarComFoco(nivel, null)

    /** [focoCompetencia] é opcional. Nulo mantém o sorteio de setor de sempre (treino livre). */
    suspend fun gerarComFoco(nivel: Nivel, focoCompetencia: String?): Caso {
        var feedback = ""
        val perfil = sortearPerfil(sorteio) // um sorteio por caso, mantido nas novas tentativas
        val situacao = sortearSituacaoCredito(sorteio)
        repeat(3) {
            val resposta = provedor.gerarJson(Papel.GERADOR, montarPrompt(nivel, perfil, situacao, feedback, focoCompetencia), SCHEMA)
            val dados = try {
                Json.decodeFromString<DadosCasoIa>(resposta)
            } catch (e: Exception) {
                feedback = "A resposta anterior não pôde ser decodificada como o formato exigido: ${e.message ?: "JSON inválido"}."
                return@repeat
            }
            // Setor e nível são decisões do app e do usuário; a IA não pode trocá-los.
            val divergencias = buildList {
                if (!dados.empresa.setor.trim().equals(perfil.setor, ignoreCase = true))
                    add("empresa.setor deve ser exatamente '${perfil.setor}', mas veio '${dados.empresa.setor}'")
                if (dados.nivel != nivel) add("nivel deve ser $nivel, mas veio ${dados.nivel}")
            }
            if (divergencias.isNotEmpty()) {
                feedback = "A resposta anterior divergiu do que o app definiu: " + divergencias.joinToString("; ") + "."
                return@repeat
            }
            val caso = dados.comoCaso(UUID.randomUUID().toString(), agora(), perfil.incomum)
            val falhas = validarCaso(caso)
            val cobertura = coberturaDivida(caso)
            val dentroFaixa = situacao.contem(cobertura)
            if (falhas.isEmpty() && dentroFaixa) return caso
            val erros = falhas.map { "${it.regra}: ${it.detalhe}" }.toMutableList()
            if (!dentroFaixa) erros += "coberturaDivida recebido $cobertura fora da faixa ${textoFaixa(situacao)} (${situacao})"
            feedback = "A validação determinística reprovou a resposta anterior: " + erros.joinToString("; ")
        }
        throw ErroIa("Não foi possível gerar um caso consistente. Tente de novo.", TipoErroIa.CASO_INVALIDO)
    }

    private fun montarPrompt(nivel: Nivel, perfil: PerfilCaso, situacao: SituacaoCredito, feedback: String, focoCompetencia: String? = null): String = """
        Gere um dossiê de análise de crédito empresarial em português do Brasil. Todo conteúdo deve ser
        100% fictício, incluindo empresa, pessoas, credores e documentos; situe a empresa em uma cidade
        brasileira do interior. Nível: $nivel. Setor sugerido pelo app: ${perfil.setor}. Trate o setor
        sugerido como o setor da empresa. Não determine se o caso é incomum: isso é definido pelo app.
        Situação de crédito sorteada pelo app: $situacao. A cobertura (fluxo.geracaoOperacional /
        fluxo.servicoDividaComPedido) deve satisfazer ${textoFaixa(situacao)}.
        Margem EBITDA (ebitda / receitaLiquida) deve ficar entre -50% e +60%, inclusive.
        PMR, PMP e PME devem estar entre 0 e 365 dias, inclusive. pedido.prazoMeses deve estar entre 1 e 120 meses, inclusive.
        Faça a dificuldade vir dos fatos ocultos e de pontos a investigar, não de números obviamente ruins.
        Todos os valores monetários são números inteiros em reais, sem centavos. Responda somente o JSON
        correspondente ao schema, sem propriedades extras.

        Coerência obrigatória: receitaLiquida = receitaBruta - deducoes;
        ebitda = receitaLiquida - cmv - despesasOperacionais;
        lucroLiquido = ebitda - depreciacao + resultadoFinanceiro;
        ativoTotal = ativoCirculante + ativoNaoCirculante;
        passivoTotalMaisPl = passivoCirculante + passivoNaoCirculante + patrimonioLiquido;
        ativoTotal = passivoTotalMaisPl. Use exatamente a mesma string em dre.periodo e fluxo.periodo.
        fluxo.servicoDividaAtual deve ser exatamente a soma de dividas.parcelaMensal multiplicada por 12.
        fluxo.servicoDividaComPedido deve ser igual ou maior que o serviço atual. Garanta prazos plausíveis
        para a atividade e datas coerentes. Inclua de 2 a 4 fatos ocultos; cada fato precisa ter um gatilho
        concreto, isto é, a pergunta certa do gerente que faria a informação ser revelada. Informe documentos
        faltantes plausíveis para uma análise de crédito.
        ${if (focoCompetencia.isNullOrBlank()) "" else "Foco de competência definido pelo app: $focoCompetencia O setor continua sendo o sorteado acima; não troque o setor por causa do foco e não escreva a conclusão desse foco no dossiê visível."}
        $feedback
    """.trimIndent()

    companion object {
        /** Schema estrito do payload; id, criadoEm, incomum e fraco são controlados pelo aplicativo. */
        const val SCHEMA = """{"type":"object","properties":{"empresa":{"type":"object","properties":{"nomeFantasia":{"type":"string"},"razaoSocial":{"type":"string"},"setor":{"type":"string"},"cidadeUf":{"type":"string"},"fundadaEm":{"type":"integer"},"funcionarios":{"type":"integer"},"historia":{"type":"string"}},"required":["nomeFantasia","razaoSocial","setor","cidadeUf","fundadaEm","funcionarios","historia"],"additionalProperties":false},"nivel":{"type":"string","enum":["INICIANTE","INTERMEDIARIO","AVANCADO"]},"pedido":{"type":"object","properties":{"linha":{"type":"string"},"valor":{"type":"integer"},"prazoMeses":{"type":"integer"},"finalidade":{"type":"string"},"carenciaMeses":{"type":"integer"}},"required":["linha","valor","prazoMeses","finalidade","carenciaMeses"],"additionalProperties":false},"dre":{"type":"object","properties":{"periodo":{"type":"string"},"receitaBruta":{"type":"integer"},"deducoes":{"type":"integer"},"receitaLiquida":{"type":"integer"},"cmv":{"type":"integer"},"despesasOperacionais":{"type":"integer"},"ebitda":{"type":"integer"},"depreciacao":{"type":"integer"},"resultadoFinanceiro":{"type":"integer"},"lucroLiquido":{"type":"integer"}},"required":["periodo","receitaBruta","deducoes","receitaLiquida","cmv","despesasOperacionais","ebitda","depreciacao","resultadoFinanceiro","lucroLiquido"],"additionalProperties":false},"balanco":{"type":"object","properties":{"dataBase":{"type":"string"},"ativoCirculante":{"type":"integer"},"ativoNaoCirculante":{"type":"integer"},"ativoTotal":{"type":"integer"},"passivoCirculante":{"type":"integer"},"passivoNaoCirculante":{"type":"integer"},"patrimonioLiquido":{"type":"integer"},"passivoTotalMaisPl":{"type":"integer"},"prazoMedioRecebimentoDias":{"type":"integer"},"prazoMedioPagamentoDias":{"type":"integer"},"prazoMedioEstoqueDias":{"type":"integer"}},"required":["dataBase","ativoCirculante","ativoNaoCirculante","ativoTotal","passivoCirculante","passivoNaoCirculante","patrimonioLiquido","passivoTotalMaisPl","prazoMedioRecebimentoDias","prazoMedioPagamentoDias","prazoMedioEstoqueDias"],"additionalProperties":false},"fluxo":{"type":"object","properties":{"periodo":{"type":"string"},"geracaoOperacional":{"type":"integer"},"servicoDividaAtual":{"type":"integer"},"servicoDividaComPedido":{"type":"integer"}},"required":["periodo","geracaoOperacional","servicoDividaAtual","servicoDividaComPedido"],"additionalProperties":false},"dividas":{"type":"array","items":{"type":"object","properties":{"credor":{"type":"string"},"saldo":{"type":"integer"},"parcelaMensal":{"type":"integer"},"vencimentoFinal":{"type":"string"}},"required":["credor","saldo","parcelaMensal","vencimentoFinal"],"additionalProperties":false}},"garantias":{"type":"array","items":{"type":"object","properties":{"tipo":{"type":"string"},"descricao":{"type":"string"},"valorAvaliado":{"type":"integer"}},"required":["tipo","descricao","valorAvaliado"],"additionalProperties":false}},"documentosFaltantes":{"type":"array","items":{"type":"string"}},"fatosOcultos":{"type":"array","minItems":2,"maxItems":4,"items":{"type":"object","properties":{"id":{"type":"string"},"descricao":{"type":"string"},"gatilho":{"type":"string"},"impacto":{"type":"string"}},"required":["id","descricao","gatilho","impacto"],"additionalProperties":false}}},"required":["empresa","nivel","pedido","dre","balanco","fluxo","dividas","garantias","documentosFaltantes","fatosOcultos"],"additionalProperties":false}"""
    }
}

@Serializable
private data class DadosCasoIa(
    val empresa: Empresa, val nivel: Nivel, val pedido: Pedido, val dre: Dre, val balanco: Balanco,
    val fluxo: FluxoCaixa, val dividas: List<Divida>, val garantias: List<Garantia>,
    val documentosFaltantes: List<String>, val fatosOcultos: List<FatoOculto>
) {
    fun comoCaso(id: String, criadoEm: Long, incomum: Boolean) = Caso(
        id, empresa, nivel, incomum, pedido, dre, balanco, fluxo, dividas, garantias,
        documentosFaltantes, fatosOcultos, criadoEm
    )
}
