package contraprova.laboratorio

import java.io.File

/** Ponto de entrada CLI para a tarefa Gradle `:app:pontuarAtribuicaoCega`. */
fun main(args: Array<String>) {
    val mapa =
        args
            .mapNotNull { arg ->
                if (!arg.startsWith("--") || !arg.contains("=")) {
                    null
                } else {
                    val (k, v) = arg.removePrefix("--").split("=", limit = 2)
                    k to v
                }
            }.toMap()
    val caminhoPlanilha =
        mapa["planilha"]?.takeIf(String::isNotBlank)
            ?: throw IllegalArgumentException("Informe --planilha=<caminho> (ou -PlabPlanilha=...).")
    val caminhoGabarito =
        mapa["gabarito"]?.takeIf(String::isNotBlank)
            ?: throw IllegalArgumentException("Informe --gabarito=<caminho> (ou -PlabGabarito=...).")

    val palpites = PacoteAtribuicaoCega.lerPalpites(File(caminhoPlanilha))
    val gabarito = PacoteAtribuicaoCega.lerGabarito(File(caminhoGabarito))
    val resultado = PacoteAtribuicaoCega.pontuar(palpites, gabarito)
    println(PacoteAtribuicaoCega.formatarRelatorioPontuacao(resultado))
}
