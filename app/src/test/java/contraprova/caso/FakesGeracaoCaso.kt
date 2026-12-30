package contraprova.caso

import kotlinx.coroutines.CompletableDeferred

internal class GeradorControlado(
    private val caso: Caso,
    private val erro: Exception? = null,
) : GeradorCaso {
    var nivelRecebido: Nivel? = null
    var parametrosRecebidos: ParametrosGeracaoCaso? = null

    override suspend fun gerar(nivel: Nivel): Caso = gerar(nivel, ParametrosGeracaoCaso())

    override suspend fun gerar(
        nivel: Nivel,
        parametros: ParametrosGeracaoCaso,
    ): Caso {
        nivelRecebido = nivel
        parametrosRecebidos = parametros
        erro?.let { throw it }
        return caso
    }
}

internal class GeradorSuspenso(
    private val gate: CompletableDeferred<Caso>,
) : GeradorCaso {
    var chamadas = 0

    override suspend fun gerar(nivel: Nivel): Caso {
        chamadas += 1
        return gate.await()
    }
}

internal class ArquivoMemoria : ArquivoCasos {
    private val casos = linkedMapOf<String, Caso>()

    override suspend fun salvar(caso: Caso) {
        casos[caso.id] = caso
    }

    override suspend fun buscar(id: String): Caso? = casos[id]

    override suspend fun listar(): List<Caso> = casos.values.toList()

    override suspend fun marcarFraco(
        id: String,
        motivo: String,
        agora: Long,
    ) = Unit
}

internal fun casoTeste() =
    Caso(
        id = "c1",
        empresa = Empresa("A", "A Ltda", "setor", "Cidade/UF", 2000, 3, "hist"),
        nivel = Nivel.INICIANTE,
        incomum = false,
        pedido = Pedido("giro", 10, 12, "uso", 0),
        dre = Dre("p", 1, 0, 1, 0, 0, 1, 0, 0, 1),
        balanco = Balanco("d", 1, 0, 1, 0, 0, 1, 1, 0, 0, 0),
        fluxo = FluxoCaixa("p", 1, 1, 1),
        dividas = emptyList(),
        garantias = emptyList(),
        documentosFaltantes = emptyList(),
        fatosOcultos = emptyList(),
        criadoEm = 1L,
    )
