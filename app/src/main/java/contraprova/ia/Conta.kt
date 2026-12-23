package contraprova.ia

enum class EstadoConta {
    DESCONECTADA,
    CHAVE_API,
    CHATGPT,
}

interface Conta {
    fun estado(): EstadoConta

    suspend fun definirChaveApi(chave: String)

    suspend fun entrarComChatGpt(
        aguardarRetorno: suspend () -> Unit,
        abrirNavegador: (android.net.Uri) -> Unit,
    )

    suspend fun sair(): Boolean

    suspend fun credencialParaUso(): CredencialIa
}

data class CredencialIa(
    val token: String,
    val chatGpt: Boolean,
)
