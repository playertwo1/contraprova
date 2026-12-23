package contraprova.analise

import contraprova.caso.Caso

fun problemasDecisao(d: Decisao): List<String> =
    buildList {
        if (d.opcao == null) add("Escolha uma opção de decisão.")
        if (d.justificativa.trim().length < 30) add("A justificativa deve ter ao menos 30 caracteres.")
        if (d.opcao == OpcaoDecisao.APROVAR_COM_CONDICOES && d.condicoes.none { it.isNotBlank() }) {
            add("Informe ao menos uma condição.")
        }
        if (d.confianca !in 0..100) add("A confiança deve estar entre 0 e 100.")
    }

fun alertaConfianca(
    caso: Caso,
    sessao: SessaoAnalise,
): String? =
    if (sessao.decisao.confianca >= 70 && caso.documentosFaltantes.isNotEmpty()) {
        "Confiança alta com ${caso.documentosFaltantes.size} documentos faltando?"
    } else {
        null
    }

fun voltarEtapa(e: Etapa): Etapa? =
    when (e) {
        Etapa.DECISAO -> Etapa.HIPOTESES
        Etapa.HIPOTESES -> Etapa.INVESTIGACAO
        Etapa.INVESTIGACAO, Etapa.CONTRAPROVA, Etapa.RESULTADO, Etapa.CONCLUIDA -> null
    }

fun fatosLiberados(sessao: SessaoAnalise): Set<String> =
    sessao.perguntas
        .flatMap {
            it.fatosLiberados
        }.toSet()
