package contraprova.ia

enum class EstadoConta {
    DESCONECTADA,
    CHAVE_API,
}

interface Conta {
    fun estado(): EstadoConta
    suspend fun definirChaveApi(chave: String)
    suspend fun sair()
}
