package contraprova.dados

import contraprova.analise.SessaoAnalise
import contraprova.caso.*
import contraprova.conversa.Autor
import contraprova.conversa.Mensagem
import contraprova.conversa.SessaoConversa
import contraprova.progresso.*
import contraprova.treino.RegistroExercicioRapido
import contraprova.treino.TipoExercicioRapido

/** Dados fictícios para os testes de backup. */
internal fun casoFicticio(
    id: String,
    criadoEm: Long = 1,
    nome: String = "Padaria Fictícia",
) = Caso(
    id,
    Empresa(
        nome,
        "$nome LTDA",
        "varejo",
        "São Paulo/SP",
        2000,
        5,
        "História fictícia",
    ),
    Nivel.INICIANTE,
    false,
    Pedido(
        "capital de giro",
        1000,
        12,
        "estoque",
        0,
    ),
    Dre("2025", 10000, 0, 10000, 5000, 2000, 3000, 0, 0, 3000),
    Balanco("2025", 100, 100, 200, 50, 50, 100, 200, 30, 30, 30),
    FluxoCaixa(
        "2025",
        3000,
        500,
        700,
    ),
    emptyList(),
    emptyList(),
    emptyList(),
    emptyList(),
    criadoEm,
)

internal fun analiseFicticia(
    id: String,
    casoId: String,
    atualizadaEm: Long = 1,
) = SessaoAnalise(id, casoId, criadaEm = 1, atualizadaEm = atualizadaEm)

internal fun conversaFicticia(
    id: String,
    casoId: String,
    atualizadaEm: Long = 1,
    mensagens: List<String> = emptyList(),
) = SessaoConversa(
    id,
    casoId,
    mensagens =
        mensagens.map {
            Mensagem(it, Autor.GERENTE, "fala fictícia", 1)
        },
    criadaEm = 1,
    atualizadaEm = atualizadaEm,
)

internal fun mapaFicticio(
    casoId: String,
    sessaoId: String,
    geradoEm: Long = 1,
) = MapaPontosCegos(
    casoId,
    sessaoId,
    listOf("ciclo_caixa"),
    emptyList(),
    emptyList(),
    geradoEm,
    geradoEm,
)

internal fun revisaoFicticia(
    id: String,
    origem: OrigemRevisao = OrigemRevisao.PONTO_CEGO,
    referencia: String = "ciclo_caixa",
    etapa: Int = 0,
    proximaEm: Long = 10,
    atualizadoEm: Long = 0L,
) = ItemRevisao(id, origem, referencia, "revisar $id", etapa, proximaEm, atualizadoEm = atualizadoEm)

internal fun diarioFicticio(
    id: String,
    criadaEm: Long = 1,
    texto: String = "anotação fictícia",
) = EntradaDiario(id, texto, null, criadaEm)

internal fun cicloFicticio(
    id: String,
    inicioMs: Long = 1,
    fimMs: Long = 100,
) = CicloBackup(id, inicioMs, fimMs)

internal fun exercicioFicticio(
    id: String,
    respondidoEm: Long = 1,
    tipo: TipoExercicioRapido = TipoExercicioRapido.REESCRITA,
    casoReferenciaId: String = "ref-01",
) = RegistroExercicioRapido(id, tipo, casoReferenciaId, respondidoEm)

internal fun trechoFicticio(
    sessaoId: String,
    inicioMs: Long = 1,
    fimMs: Long = 2,
    id: String = "$sessaoId@$inicioMs",
) = TrechoBackup(id, sessaoId, inicioMs, fimMs)
