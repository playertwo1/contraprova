package contraprova.analise

import contraprova.dados.ArquivoSessaoRoomComum
import contraprova.dados.MODO_SESSAO_ANALISE
import contraprova.dados.RepositorioSessoes
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

class ArquivoSessoesRoom(
    repo: RepositorioSessoes,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ArquivoSessoes {
    private val comum =
        ArquivoSessaoRoomComum(
            repo = repo,
            modo = MODO_SESSAO_ANALISE,
            serializer = SessaoAnalise.serializer(),
            id = SessaoAnalise::id,
            casoId = SessaoAnalise::casoId,
            criadaEm = SessaoAnalise::criadaEm,
            atualizadaEm = SessaoAnalise::atualizadaEm,
            filtrarModoNaBusca = false,
            dispatcher = dispatcher,
        )

    override suspend fun salvar(sessao: SessaoAnalise) = comum.salvar(sessao)

    override suspend fun buscar(id: String): SessaoAnalise? = comum.buscar(id)

    override suspend fun listar(): List<SessaoAnalise> = comum.listar()

    override suspend fun doCaso(casoId: String): SessaoAnalise? = comum.doCaso(casoId)
}
