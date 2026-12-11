package contraprova.ia

import kotlinx.serialization.Serializable

@Serializable
enum class Papel {
    GERADOR,
    PERSONA,
    CONTRAPROVA,
    AVALIADOR,
}

class ErroIa(msg: String) : Exception(msg)

interface ProvedorIa {
    suspend fun gerarJson(
        papel: Papel,
        prompt: String,
        schema: String,
        timeoutSegundos: Long = 120,
    ): String
}

