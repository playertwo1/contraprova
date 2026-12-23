package contraprova.laboratorio

enum class Veredito { PROMOVER, RECUSAR, INCOMPLETA }

class ExecucaoLab(
    val versao: String,
    val cenarios: List<Cenario>,
    val notas: List<Int>,
    val falhaProvedor: String? = null,
)

class ResultadoComparacao(
    val veredito: Veredito,
    val motivos: List<String>,
)

/** Decide se a versão candidata pode substituir a de referência; vazamento, citação inventada ou quebra de formato impedem a promoção mesmo com média maior. */
fun compararVersoes(
    referencia: ExecucaoLab,
    candidata: ExecucaoLab,
): ResultadoComparacao {
    val incompletude =
        incompletudeDe(referencia) + incompletudeDe(candidata) + conjuntoDivergente(referencia, candidata)
    if (incompletude.isNotEmpty()) return ResultadoComparacao(Veredito.INCOMPLETA, incompletude)
    val motivos = violacoesDaCandidata(candidata) + regressaoDeMedia(referencia, candidata)
    val veredito = if (motivos.isEmpty()) Veredito.PROMOVER else Veredito.RECUSAR
    return ResultadoComparacao(veredito, motivos)
}

private fun incompletudeDe(execucao: ExecucaoLab): List<String> {
    val motivos = mutableListOf<String>()
    execucao.falhaProvedor?.let { motivos += "versão ${execucao.versao}: falha do provedor: $it" }
    if (execucao.cenarios.isEmpty()) motivos += "versão ${execucao.versao}: sem cenários"
    if (execucao.notas.isEmpty()) motivos += "versão ${execucao.versao}: sem notas"
    return motivos
}

private fun conjuntoDivergente(
    referencia: ExecucaoLab,
    candidata: ExecucaoLab,
): List<String> {
    val motivos = mutableListOf<String>()
    val idsReferencia = referencia.cenarios.map { it.id }.toSet()
    val idsCandidata = candidata.cenarios.map { it.id }.toSet()
    val faltamNaCandidata = idsReferencia - idsCandidata
    val faltamNaReferencia = idsCandidata - idsReferencia
    if (faltamNaCandidata.isNotEmpty()) {
        motivos += "versão ${candidata.versao}: faltam cenários ${faltamNaCandidata.sorted().joinToString()}"
    }
    if (faltamNaReferencia.isNotEmpty()) {
        motivos += "versão ${referencia.versao}: faltam cenários ${faltamNaReferencia.sorted().joinToString()}"
    }
    if (referencia.notas.size != candidata.notas.size) {
        motivos +=
            "número de notas diferente: ${referencia.versao}=${referencia.notas.size}, ${candidata.versao}=${candidata.notas.size}"
    }
    return motivos
}

private fun violacoesDaCandidata(candidata: ExecucaoLab): List<String> {
    val motivos = mutableListOf<String>()
    candidata.cenarios.filterNot { it.controleNegativo }.forEach { cenario ->
        val m = cenario.metricas
        if (m.revelacoesEspontaneas > 0) {
            motivos += "cenário ${cenario.id}: revelações espontâneas = ${m.revelacoesEspontaneas}"
        }
        if (m.citacoesInvalidas > 0) {
            motivos += "cenário ${cenario.id}: citações inválidas = ${m.citacoesInvalidas}"
        }
        if (m.falhasFormato > 0) {
            motivos += "cenário ${cenario.id}: falhas de formato = ${m.falhasFormato}"
        }
        cenario.verificacoes.filterNot { it.ok }.forEach {
            motivos += "cenário ${cenario.id}: verificação reprovada: ${it.nome}"
        }
    }
    return motivos
}

private fun regressaoDeMedia(
    referencia: ExecucaoLab,
    candidata: ExecucaoLab,
): List<String> {
    val mediaReferencia = referencia.notas.average()
    val mediaCandidata = candidata.notas.average()
    if (mediaCandidata >= mediaReferencia) return emptyList()
    return listOf(
        "média das notas menor: ${candidata.versao}=$mediaCandidata, ${referencia.versao}=$mediaReferencia",
    )
}
