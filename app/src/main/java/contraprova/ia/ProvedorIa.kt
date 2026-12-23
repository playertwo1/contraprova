package contraprova.ia

import kotlinx.serialization.Serializable

@Serializable
enum class Papel {
    GERADOR,
    PERSONA,
    CONTRAPROVA,
    AVALIADOR,
}

enum class TipoErroIa { SEM_INTERNET, COTA, AUTENTICACAO, AVALIACAO_INVALIDA, CASO_INVALIDO, OUTRO }

class ErroIa(
    msg: String,
    val tipo: TipoErroIa = TipoErroIa.OUTRO,
) : Exception(msg)

fun erroRedeIa(msg: String): ErroIa = ErroIa(msg, TipoErroIa.SEM_INTERNET)

interface ProvedorIa {
    suspend fun gerarJson(
        papel: Papel,
        prompt: String,
        schema: String,
        timeoutSegundos: Long = 120,
    ): String
}
