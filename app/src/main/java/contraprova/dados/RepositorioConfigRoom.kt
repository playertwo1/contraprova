package contraprova.dados

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private val mutex = Mutex()

    // Ler nunca escreve: um JSON corrompido fica na linha até o próximo salvar().
    override suspend fun carregar(): ConfigApp = decodificarConfig(dao.buscar(CHAVE_CONFIG)?.dados)

    override suspend fun salvar(c: ConfigApp) {
        mutex.withLock {
            dao.salvar(DocumentoEntidade(CHAVE_CONFIG, codificarConfig(c)))
        }
    }

    override fun observar(): Flow<ConfigApp> =
        dao
            .observar(CHAVE_CONFIG)
            .map { decodificarConfig(it?.dados) }
            .distinctUntilChanged()

    override suspend fun atualizar(transformar: (ConfigApp) -> ConfigApp): ConfigApp =
        mutex.withLock {
            val atual = decodificarConfig(dao.buscar(CHAVE_CONFIG)?.dados)
            val nova = transformar(atual)
            dao.salvar(DocumentoEntidade(CHAVE_CONFIG, codificarConfig(nova)))
            nova
        }
}
