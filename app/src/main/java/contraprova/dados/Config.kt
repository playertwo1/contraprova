package contraprova.dados

import contraprova.ia.Papel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs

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

const val VELOCIDADE_LEITURA_PADRAO: Float = 1.0f

val VELOCIDADES_LEITURA: List<Float> = listOf(0.75f, 1.0f, 1.25f, 1.5f)

fun normalizarVelocidadeLeitura(velocidade: Float): Float =
    VELOCIDADES_LEITURA.firstOrNull { abs(it - velocidade) < 0.001f }
        ?: VELOCIDADE_LEITURA_PADRAO

fun proximaVelocidadeLeitura(atual: Float): Float {
    val normalizada = normalizarVelocidadeLeitura(atual)
    val indice = VELOCIDADES_LEITURA.indexOf(normalizada)
    return VELOCIDADES_LEITURA[(indice + 1) % VELOCIDADES_LEITURA.size]
}

fun formatarVelocidadeLeitura(velocidade: Float): String =
    when (normalizarVelocidadeLeitura(velocidade)) {
        0.75f -> "0,75x"
        1.25f -> "1,25x"
        1.5f -> "1,5x"
        else -> "1x"
    }

/**
 * Normaliza datas ISO (YYYY-MM-DD) de dias protegidos na sequência: remove entradas inválidas e datas
 * presentes em [diasExcluidos], mantém no máximo uma proteção por semana civil (segunda a domingo)
 * e ordena da mais antiga à mais recente.
 */
fun normalizarDiasProtegidos(
    dias: List<String>,
    diasExcluidos: Set<LocalDate> = emptySet(),
): List<String> =
    dias
        .asSequence()
        .mapNotNull { texto -> runCatching { LocalDate.parse(texto.trim()) }.getOrNull() }
        .filterNot { it in diasExcluidos }
        .sorted()
        .distinctBy { it.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
        .map(LocalDate::toString)
        .toList()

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
    val velocidadeLeitura: Float = VELOCIDADE_LEITURA_PADRAO,
    val diasProtegidosSequencia: List<String> = emptyList(),
    val primeiraDecisaoVista: Boolean = false,
    /** Id do encontro aberto em andamento para retomada automática ao reabrir o app (C24.9). */
    val encontroAtivoId: String? = null,
    /** Pede a nota do gerente antes de mostrar a da IA (C6.1). */
    val notaAntesDaIa: Boolean = false,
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

    fun observar(): Flow<ConfigApp> = flow { emit(carregar()) }

    suspend fun atualizar(transformar: (ConfigApp) -> ConfigApp): ConfigApp {
        val nova = transformar(carregar())
        salvar(nova)
        return nova
    }
}
