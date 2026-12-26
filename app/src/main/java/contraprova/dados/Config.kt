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

fun modelosSugeridos(provedor: TipoProvedorIa): List<String> =
    when (provedor) {
        TipoProvedorIa.OPENAI -> MODELOS_SUGERIDOS_OPENAI
        TipoProvedorIa.GEMINI -> MODELOS_SUGERIDOS_GEMINI
    }

fun esforcosDisponiveis(provedor: TipoProvedorIa): List<EsforcoRaciocinio> =
    when (provedor) {
        TipoProvedorIa.OPENAI -> EsforcoRaciocinio.entries
        TipoProvedorIa.GEMINI -> listOf(EsforcoRaciocinio.BAIXO, EsforcoRaciocinio.MEDIO, EsforcoRaciocinio.ALTO)
    }

fun ConfigApp.aplicarProvedorEmTodos(
    provedor: TipoProvedorIa,
    esforcoPadrao: EsforcoRaciocinio? = null,
): ConfigApp {
    val disponiveis = esforcosDisponiveis(provedor)
    val modeloPadrao = modelosSugeridos(provedor).first()
    val novosEsforcos =
        Papel.entries.associateWith { papel ->
            val desejado = esforcoPadrao ?: (esforcos[papel] ?: ESFORCOS_PADRAO.getValue(papel))
            if (desejado in disponiveis) {
                desejado
            } else if (EsforcoRaciocinio.ALTO in disponiveis) {
                EsforcoRaciocinio.ALTO
            } else {
                disponiveis.first()
            }
        }
    return copy(
        provedores = Papel.entries.associateWith { provedor },
        modelos = Papel.entries.associateWith { modeloPadrao },
        esforcos = novosEsforcos,
    )
}

fun alinharPapeisAoConectar(
    atual: ConfigApp,
    provedorConectado: TipoProvedorIa,
    outroProvedorConectado: Boolean,
): ConfigApp {
    if (outroProvedorConectado) return atual
    val outroProvedor =
        when (provedorConectado) {
            TipoProvedorIa.OPENAI -> TipoProvedorIa.GEMINI
            TipoProvedorIa.GEMINI -> TipoProvedorIa.OPENAI
        }
    val todosNoOutroProvedor =
        Papel.entries.all { papel ->
            (atual.provedores[papel] ?: PROVEDORES_PADRAO.getValue(papel)) == outroProvedor
        }
    return if (todosNoOutroProvedor) {
        atual.aplicarProvedorEmTodos(provedorConectado, EsforcoRaciocinio.MEDIO)
    } else {
        atual
    }
}

interface RepositorioConfig {
    suspend fun carregar(): ConfigApp

    suspend fun salvar(c: ConfigApp)
}
