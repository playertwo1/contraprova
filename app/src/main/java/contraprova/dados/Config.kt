package contraprova.dados

import contraprova.ia.Papel
import kotlinx.serialization.Serializable

@Serializable
enum class ModoTema { SISTEMA, CLARO, ESCURO }

/** Nível de raciocínio pedido ao modelo; [apiValor] é o texto enviado às APIs. */
@Serializable
enum class EsforcoRaciocinio(
    val apiValor: String,
    val rotulo: String,
) {
    BAIXO("low", "Baixo"),
    MEDIO("medium", "Médio"),
    ALTO("high", "Alto"),
    MUITO_ALTO("xhigh", "Muito alto"),
}

@Serializable
enum class TipoProvedorIa(
    val rotulo: String,
) {
    OPENAI("OpenAI"),
    GEMINI("Google AI Studio (Gemini)"),
}

@Serializable
data class ConfigApp(
    val modelos: Map<Papel, String> = MODELOS_PADRAO,
    val esforcos: Map<Papel, EsforcoRaciocinio> = ESFORCOS_PADRAO,
    val provedores: Map<Papel, TipoProvedorIa> = PROVEDORES_PADRAO,
    val modoTema: ModoTema = ModoTema.SISTEMA,
    val lembretesAtivos: Boolean = false,
    val lembreteHora: Int = 19,
    val lembreteMinuto: Int = 0,
    val lembreteMinimoRevisoes: Int = 1,
    val lembreteMetaSemanal: Boolean = true,
)

val MODELOS_PADRAO: Map<Papel, String> = Papel.entries.associateWith { "gpt-6.3-astra" }

val ESFORCOS_PADRAO: Map<Papel, EsforcoRaciocinio> = Papel.entries.associateWith { EsforcoRaciocinio.MEDIO }

val PROVEDORES_PADRAO: Map<Papel, TipoProvedorIa> = Papel.entries.associateWith { TipoProvedorIa.OPENAI }

val MODELOS_SUGERIDOS_OPENAI = listOf("gpt-6.3-astra", "gpt-6.2-astra", "gpt-6.1-terra", "gpt-6-luna")

val MODELOS_SUGERIDOS_GEMINI = listOf("gemini-3.8-flash", "gemini-3.1-pro")

interface RepositorioConfig {
    suspend fun carregar(): ConfigApp

    suspend fun salvar(c: ConfigApp)
}
