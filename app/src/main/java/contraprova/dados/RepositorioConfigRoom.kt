package contraprova.dados

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

const val CHAVE_CONFIG = "config_app"

private val jsonConfig = Json { ignoreUnknownKeys = true }

fun codificarConfig(config: ConfigApp): String = jsonConfig.encodeToString(ConfigApp.serializer(), config)

/**
 * Lê a configuração do JSON guardado. Texto ausente ou corrompido devolve `ConfigApp()`;
 * papel ausente no mapa recebe o padrão de [MODELOS_PADRAO].
 */
fun decodificarConfig(texto: String?): ConfigApp {
    if (texto == null) return ConfigApp()
    val lida =
        try {
            jsonConfig.decodeFromString(ConfigApp.serializer(), texto)
        } catch (e: SerializationException) {
            return ConfigApp()
        }
    return lida.copy(modelos = MODELOS_PADRAO + lida.modelos)
}

class RepositorioConfigRoom(
    private val dao: DocumentoDao,
) : RepositorioConfig {
    // Ler nunca escreve: um JSON corrompido fica na linha até o próximo salvar().
    override suspend fun carregar(): ConfigApp = decodificarConfig(dao.buscar(CHAVE_CONFIG)?.dados)

    override suspend fun salvar(c: ConfigApp) {
        dao.salvar(DocumentoEntidade(CHAVE_CONFIG, codificarConfig(c)))
    }
}
