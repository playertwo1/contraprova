package contraprova.ia

import contraprova.dados.TipoProvedorIa

/** Escolhe OpenAI ou Gemini por papel, conforme a configuração de cada papel. */
class ProvedorIaRoteado(
    private val provedorDe: suspend (Papel) -> TipoProvedorIa,
    private val openAi: ProvedorIa,
    private val gemini: ProvedorIa,
) : ProvedorIa {
    override suspend fun gerarJson(
        papel: Papel,
        prompt: String,
        schema: String,
        timeoutSegundos: Long,
    ): String =
        when (provedorDe(papel)) {
            TipoProvedorIa.OPENAI -> openAi.gerarJson(papel, prompt, schema, timeoutSegundos)
            TipoProvedorIa.GEMINI -> gemini.gerarJson(papel, prompt, schema, timeoutSegundos)
        }
}
