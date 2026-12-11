package contraprova.dados

import contraprova.ia.Papel
import kotlinx.serialization.Serializable

@Serializable
data class ConfigApp(
    val modelos: Map<Papel, String> = MODELOS_PADRAO,
)

val MODELOS_PADRAO: Map<Papel, String> = Papel.entries.associateWith { "gpt-6.2-astra" }

interface RepositorioConfig {
    suspend fun carregar(): ConfigApp
    suspend fun salvar(c: ConfigApp)
}
