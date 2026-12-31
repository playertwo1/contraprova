package contraprova.conversa

import contraprova.dados.ArquivoSessaoRoomComum
import contraprova.dados.MODO_SESSAO_CONVERSA
import contraprova.dados.RepositorioSessoes
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

class ArquivoConversasRoom(
    repo: RepositorioSessoes,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ArquivoConversas {
    private val comum =
        ArquivoSessaoRoomComum(
            repo = repo,
            modo = MODO_SESSAO_CONVERSA,
            serializer = SessaoConversa.serializer(),
            id = SessaoConversa::id,
            casoId = SessaoConversa::casoId,
            criadaEm = SessaoConversa::criadaEm,
            atualizadaEm = SessaoConversa::atualizadaEm,
            filtrarModoNaBusca = true,
            origem = { it.origem.name },
            clienteId = SessaoConversa::clienteId,
            situacaoId = SessaoConversa::situacaoId,
            dispatcher = dispatcher,
        )

    override suspend fun salvar(sessao: SessaoConversa) = comum.salvar(sessao)

    override suspend fun buscar(id: String): SessaoConversa? = comum.buscar(id)

    override suspend fun listar(): List<SessaoConversa> = comum.listar()

    override suspend fun doCaso(casoId: String): SessaoConversa? = comum.doCaso(casoId)
}
