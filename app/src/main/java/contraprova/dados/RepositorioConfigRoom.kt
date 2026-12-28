package contraprova.dados

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

const val CHAVE_CONFIG = "config_app"

private val jsonConfig = Json { ignoreUnknownKeys = true }

fun codificarConfig(config: ConfigApp): String = jsonConfig.encodeToString(ConfigApp.serializer(), config)

/**
 * Lê a configuração do JSON guardado. Texto ausente ou corrompido devolve `ConfigApp()`;
 * papel ausente nos mapas recebe o padrão de [MODELOS_PADRAO], [ESFORCOS_PADRAO] e [PROVEDORES_PADRAO].
 */
fun decodificarConfig(texto: String?): ConfigApp {
    if (texto == null) return ConfigApp()
    val lida =
        try {
            jsonConfig.decodeFromString(ConfigApp.serializer(), texto)
        } catch (e: SerializationException) {
            return ConfigApp()
        }
    return lida.copy(
        modelos = MODELOS_PADRAO + lida.modelos,
        esforcos = ESFORCOS_PADRAO + lida.esforcos,
        provedores = PROVEDORES_PADRAO + lida.provedores,
        lembreteHora = lida.lembreteHora.coerceIn(0, 23),
        lembreteMinuto = lida.lembreteMinuto.coerceIn(0, 59),
        lembreteMinimoRevisoes = lida.lembreteMinimoRevisoes.coerceAtLeast(1),
        velocidadeLeitura = normalizarVelocidadeLeitura(lida.velocidadeLeitura),
        diasProtegidosSequencia = normalizarDiasProtegidos(lida.diasProtegidosSequencia),
    )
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
