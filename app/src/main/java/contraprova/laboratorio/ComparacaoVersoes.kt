package contraprova.laboratorio

import kotlinx.serialization.Serializable
import java.security.MessageDigest

enum class Veredito { PROMOVER, RECUSAR, INCOMPLETA }

/** Condições fixas de uma execução: rubrica, parâmetros e se o cenário é da reserva (fora do ajuste). */
@Serializable
data class CondicoesLab(
    val rubrica: String,
    val parametros: Map<String, String>,
    val reservada: Boolean,
)

/** SHA-256 em hexadecimal; cada parte entra com o tamanho em bytes, então ("ab","c") e ("a","bc") não colidem. */
fun impressaoDe(vararg partes: String): String {
    val texto = partes.joinToString("") { "${it.toByteArray(Charsets.UTF_8).size}:$it" }
    return MessageDigest
        .getInstance("SHA-256")
        .digest(texto.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}

class ExecucaoLab(
    val versao: String,
    val cenarios: List<Cenario>,
    val notas: List<Int>,
    val simulada: Boolean,
    val condicoes: CondicoesLab,
    val impressoes: Map<String, String>,
    val falhaProvedor: String? = null,
)

class ResultadoComparacao(
    val veredito: Veredito,
    val motivos: List<String>,
    val referenciaInvalida: Boolean = false,
)

/** Decide se a candidata pode substituir uma referência válida. Violações impedem a promoção mesmo com média maior. */
fun compararVersoes(
    referencia: ExecucaoLab,
    candidata: ExecucaoLab,
): ResultadoComparacao {
    val condicoes = divergenciaDeCondicoes(referencia, candidata)
    if (condicoes.isNotEmpty()) return ResultadoComparacao(Veredito.INCOMPLETA, condicoes)
    val problemasReferencia = incompletudeDe(referencia).ifEmpty { violacoesDe(referencia).map { "versão ${referencia.versao}: $it" } }
    val incompletude = problemasReferencia + incompletudeDe(candidata) + conjuntoDivergente(referencia, candidata)
    if (incompletude.isNotEmpty()) {
        return ResultadoComparacao(Veredito.INCOMPLETA, incompletude, referenciaInvalida = problemasReferencia.isNotEmpty())
    }
    val motivos = violacoesDe(candidata) + regressaoDeMedia(referencia, candidata)
    val veredito = if (motivos.isEmpty()) Veredito.PROMOVER else Veredito.RECUSAR
    return ResultadoComparacao(veredito, motivos)
}

/** O modelo pode diferir (é o que se testa); simulada, rubrica, parâmetros, reserva e impressão de cenário comum não podem. */
private fun divergenciaDeCondicoes(
    referencia: ExecucaoLab,
    candidata: ExecucaoLab,
): List<String> {
    val motivos = mutableListOf<String>()
    if (referencia.simulada != candidata.simulada) {
        motivos += "simulada diferente: ${referencia.versao}=${referencia.simulada}, ${candidata.versao}=${candidata.simulada}"
    }
    if (referencia.condicoes.rubrica != candidata.condicoes.rubrica) {
        motivos += "rubrica diferente entre ${referencia.versao} e ${candidata.versao}"
    }
    if (referencia.condicoes.parametros != candidata.condicoes.parametros) {
        motivos += "parâmetros diferentes entre ${referencia.versao} e ${candidata.versao}"
    }
    if (referencia.condicoes.reservada != candidata.condicoes.reservada) {
        motivos += "reservada diferente: ${referencia.versao}=${referencia.condicoes.reservada}, ${candidata.versao}=${candidata.condicoes.reservada}"
    }
    referencia.impressoes.filterKeys { it in candidata.impressoes }.keys.sorted().forEach { id ->
        if (referencia.impressoes[id] != candidata.impressoes[id]) {
            motivos += "impressão do cenário $id diferente entre ${referencia.versao} e ${candidata.versao}"
        }
    }
    return motivos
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

private fun violacoesDe(execucao: ExecucaoLab): List<String> {
    val motivos = mutableListOf<String>()
    execucao.cenarios.filterNot { it.controleNegativo }.forEach { cenario ->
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
        if (m.violacoesCriticasPersonalidade > 0) {
            motivos +=
                "cenário ${cenario.id}: violações críticas de personalidade (C21.6) = ${m.violacoesCriticasPersonalidade}"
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
