package contraprova.treino

import contraprova.analise.Etapa
import contraprova.analise.SessaoAnalise
import contraprova.analise.comProcedencia
import contraprova.conversa.SessaoConversa
import contraprova.conversa.comProcedencia
import contraprova.dados.ConfigApp
import contraprova.dados.MODELOS_PADRAO
import contraprova.ia.Papel

/**
 * Ids da biblioteca em `casos-referencia` (ref-01 … ref-12), os mesmos que [contraprova.caso.carregarCasosReferencia] lê.
 * Um caso gerado usa UUID e não começa com este prefixo.
 */
const val PREFIXO_CASO_REFERENCIA = "ref-"

/** Papel cuja nota fecha o exercício de análise. */
fun papelDaAnalise(): Papel = Papel.AVALIADOR

/** Papel que conduz o exercício de conversa. */
fun papelDaConversa(): Papel = Papel.PERSONA

fun modeloDoPapel(
    config: ConfigApp,
    papel: Papel,
): String = config.modelos[papel] ?: MODELOS_PADRAO.getValue(papel)

fun idCasoReferencia(casoId: String): String? = casoId.takeIf { it.startsWith(PREFIXO_CASO_REFERENCIA) }

fun novaSessaoAnalise(
    casoId: String,
    config: ConfigApp,
    agora: Long,
    novoId: () -> String,
): SessaoAnalise =
    SessaoAnalise(novoId(), casoId, Etapa.INVESTIGACAO, criadaEm = agora, atualizadaEm = agora)
        .comProcedencia(modeloDoPapel(config, papelDaAnalise()), idCasoReferencia(casoId))

fun novaSessaoConversa(
    casoId: String,
    config: ConfigApp,
    agora: Long,
    novoId: () -> String,
): SessaoConversa =
    SessaoConversa(novoId(), casoId, criadaEm = agora, atualizadaEm = agora)
        .comProcedencia(modeloDoPapel(config, papelDaConversa()), idCasoReferencia(casoId))
