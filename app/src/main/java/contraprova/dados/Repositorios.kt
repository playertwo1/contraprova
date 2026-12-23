package contraprova.dados

/** Guarda e devolve o JSON do caso em texto; o formato vem na fase C1. */
class RepositorioCasos(
    private val dao: CasoDao,
) {
    suspend fun salvar(caso: CasoEntidade) = dao.salvar(caso)

    suspend fun buscar(id: String): CasoEntidade? = dao.buscar(id)

    /** Mais recentes primeiro. */
    suspend fun listar(): List<CasoEntidade> = dao.listar()

    suspend fun excluir(id: String) = dao.excluir(id)
}

/** Guarda e devolve o JSON da sessão em texto; o formato vem na fase C1. */
class RepositorioSessoes(
    private val dao: SessaoDao,
) {
    suspend fun salvar(sessao: SessaoEntidade) = dao.salvar(sessao)

    suspend fun buscar(id: String): SessaoEntidade? = dao.buscar(id)

    /** Mais recentes primeiro. */
    suspend fun listar(): List<SessaoEntidade> = dao.listar()

    suspend fun listarPorModo(modo: String): List<SessaoEntidade> = dao.listarPorModo(modo)

    suspend fun doCaso(
        casoId: String,
        modo: String,
    ): List<SessaoEntidade> = dao.doCaso(casoId, modo)

    suspend fun excluir(id: String) = dao.excluir(id)
}
