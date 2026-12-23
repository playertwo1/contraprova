package contraprova.caso

import kotlinx.serialization.Serializable

@Serializable
data class Caso(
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
    val fatosOcultos: List<FatoOculto>,
    val criadoEm: Long,
    val fraco: MotivoFraco? = null,
)

@Serializable
data class Empresa(
    val nomeFantasia: String,
    val razaoSocial: String,
    val setor: String,
    val cidadeUf: String,
    val fundadaEm: Int,
    val funcionarios: Int,
    val historia: String,
)

@Serializable
enum class Nivel { INICIANTE, INTERMEDIARIO, AVANCADO }

@Serializable
data class Pedido(
    val linha: String,
    val valor: Long,
    val prazoMeses: Int,
    val finalidade: String,
    val carenciaMeses: Int,
)

/** Valores monetários são reais inteiros, sem centavos; cada demonstrativo declara seu período. */
@Serializable
data class Dre(
    val periodo: String,
    val receitaBruta: Long,
    val deducoes: Long,
    val receitaLiquida: Long,
    val cmv: Long,
    val despesasOperacionais: Long,
    val ebitda: Long,
    val depreciacao: Long,
    val resultadoFinanceiro: Long,
    val lucroLiquido: Long,
)

@Serializable
data class Balanco(
    val dataBase: String,
    val ativoCirculante: Long,
    val ativoNaoCirculante: Long,
    val ativoTotal: Long,
    val passivoCirculante: Long,
    val passivoNaoCirculante: Long,
    val patrimonioLiquido: Long,
    val passivoTotalMaisPl: Long,
    val prazoMedioRecebimentoDias: Int,
    val prazoMedioPagamentoDias: Int,
    val prazoMedioEstoqueDias: Int,
)

@Serializable
data class FluxoCaixa(
    val periodo: String,
    val geracaoOperacional: Long,
    val servicoDividaAtual: Long,
    val servicoDividaComPedido: Long,
)

@Serializable
data class Divida(
    val credor: String,
    val saldo: Long,
    val parcelaMensal: Long,
    val vencimentoFinal: String,
)

@Serializable
data class Garantia(
    val tipo: String,
    val descricao: String,
    val valorAvaliado: Long,
)

@Serializable
data class FatoOculto(
    val id: String,
    val descricao: String,
    val gatilho: String,
    val impacto: String,
)

@Serializable
data class MotivoFraco(
    val motivo: String,
    val registradoEm: Long,
)
