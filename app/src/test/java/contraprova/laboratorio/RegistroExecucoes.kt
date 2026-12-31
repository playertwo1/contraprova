package contraprova.laboratorio

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardOpenOption

/** Dispersão observada em execuções repetidas com IA real (ex.: 5 de 5 da CP28). */
@Serializable
data class DispersaoRepeticoes(
    val totalExecucoes: Int,
    val aprovadas: Int,
    val minNota: Int? = null,
    val maxNota: Int? = null,
    val desvioPadraoNotas: Double = 0.0,
    val mediaLatenciaMs: Double = 0.0,
    val desvioPadraoLatenciaMs: Double = 0.0,
    val aprovadoCincoDeCinco: Boolean = false,
)

/** Telemetria por fala e comparação contra `cliente-virtual-v5` gravada junto à tentativa. */
@Serializable
data class TelemetriaTentativaLab(
    val latenciasMs: List<Long> = emptyList(),
    val charsPrompt: List<Int> = emptyList(),
    val charsResposta: List<Int> = emptyList(),
    val tokensEstimadosPrompt: List<Int> = emptyList(),
    val tokensEstimadosResposta: List<Int> = emptyList(),
    val deltaPercentualPromptVsV5: Double? = null,
    val deltaPercentualLatenciaVsV5: Double? = null,
    val dispersaoRepeticoes: DispersaoRepeticoes? = null,
)

/** Uma execução de um cenário; `repeticaoDe` aponta para a tentativa que falhou no provedor e está sendo refeita. */
@Serializable
class TentativaLab(
    val id: String,
    val versao: String,
    val modelo: String,
    val simulada: Boolean,
    val executadaEm: Long,
    val cenario: Cenario,
    val notas: List<Int>,
    val condicoes: CondicoesLab,
    val impressaoCenario: String,
    val autorizacao: String? = null,
    val falhaProvedor: String? = null,
    val repeticaoDe: String? = null,
    val telemetria: TelemetriaTentativaLab? = null,
)

/** Guarda cada tentativa em `<id>.json`, sem alterar as já gravadas, e monta a execução usando só a última de cada cadeia. */
class RegistroExecucoes(
    private val pasta: File,
) {
    private val json = Json { prettyPrint = true }

    fun gravar(t: TentativaLab) {
        require(identificador.matches(t.id)) {
            "id inválido «${t.id}»: use só letras, números, '-' e '_'"
        }
        require(t.condicoes.rubrica.isNotBlank()) { "tentativa «${t.id}»: a rubrica não pode ficar em branco" }
        require(t.impressaoCenario.isNotBlank()) { "tentativa «${t.id}»: a impressão do cenário não pode ficar em branco" }
        require(t.simulada || !t.autorizacao.isNullOrBlank()) {
            "tentativa real «${t.id}» exige autorização de quem chamou a IA"
        }
        require(!t.simulada || t.autorizacao == null) {
            "tentativa simulada «${t.id}» não pode ter autorização"
        }
        val arquivo = File(pasta, "${t.id}.json")
        require(!arquivo.exists()) { "já existe uma tentativa com o id «${t.id}»" }
        val existentes = listar()
        val conflito = existentes.firstOrNull { it.cenario.id == t.cenario.id && it.condicoes.reservada != t.condicoes.reservada }
        if (conflito != null) {
            throw IllegalArgumentException(
                "o cenário ${t.cenario.id} já está ${if (conflito.condicoes.reservada) "na reserva" else "no ajuste"} " +
                    "na tentativa «${conflito.id}»: ajuste e reserva não se misturam",
            )
        }
        val outroConteudo = existentes.firstOrNull { it.cenario.id == t.cenario.id && it.impressaoCenario != t.impressaoCenario }
        require(outroConteudo == null) {
            "o cenário ${t.cenario.id} mudou desde a tentativa «${outroConteudo?.id}»: use outro id de cenário"
        }
        if (t.repeticaoDe == null) {
            val original = existentes.firstOrNull { it.repeticaoDe == null && mesmaChave(it, t) }
            require(original == null) {
                "já existe tentativa original do cenário ${t.cenario.id} para ${t.versao}/${t.modelo} (simulada=${t.simulada})"
            }
        } else {
            val citada = existentes.firstOrNull { it.id == t.repeticaoDe }
            require(citada != null) { "a tentativa repetida «${t.repeticaoDe}» não existe" }
            require(mesmaChave(citada, t)) {
                "a repetição «${t.id}» precisa ser do mesmo cenário, versão, modelo, modo (simulada ou real) " +
                    "e condições da tentativa «${citada.id}»"
            }
            require(citada.falhaProvedor != null) {
                "só se repete tentativa que falhou no provedor; «${citada.id}» não falhou"
            }
            require(existentes.none { it.repeticaoDe == citada.id }) {
                "«${citada.id}» já foi repetida"
            }
        }
        pasta.mkdirs()
        Files.write(
            arquivo.toPath(),
            json.encodeToString(t).toByteArray(Charsets.UTF_8),
            StandardOpenOption.CREATE_NEW,
            StandardOpenOption.WRITE,
        )
    }

    fun listar(): List<TentativaLab> {
        val arquivos = pasta.listFiles { f -> f.isFile && f.extension == "json" } ?: return emptyList()
        return arquivos
            .map { lerTentativa(it) }
            .sortedWith(compareBy<TentativaLab>({ it.executadaEm }, { it.id }))
    }

    fun execucao(
        versao: String,
        modelo: String,
        simulada: Boolean,
        condicoes: CondicoesLab,
    ): ExecucaoLab {
        val todas = listar()
        val repetidas = todas.mapNotNullTo(mutableSetOf()) { it.repeticaoDe }
        val finais =
            todas
                .filter {
                    it.versao == versao && it.modelo == modelo && it.simulada == simulada && it.condicoes == condicoes
                }.filterNot { it.id in repetidas }
                .sortedBy { it.cenario.id }
        val falhas = finais.mapNotNull { t -> t.falhaProvedor?.let { "cenário ${t.cenario.id}: $it" } }
        return ExecucaoLab(
            versao = versao,
            cenarios = finais.map { it.cenario },
            notas = finais.flatMap { it.notas },
            simulada = simulada,
            condicoes = condicoes,
            impressoes = finais.associate { it.cenario.id to it.impressaoCenario },
            falhaProvedor = falhas.takeIf { it.isNotEmpty() }?.joinToString("; "),
        )
    }

    private fun lerTentativa(arquivo: File): TentativaLab =
        try {
            json.decodeFromString<TentativaLab>(arquivo.readText(Charsets.UTF_8))
        } catch (e: Exception) {
            throw IllegalStateException("arquivo de tentativa ilegível: ${arquivo.name}", e)
        }

    private fun mesmaChave(
        a: TentativaLab,
        b: TentativaLab,
    ): Boolean =
        a.cenario.id == b.cenario.id &&
            a.versao == b.versao &&
            a.modelo == b.modelo &&
            a.simulada == b.simulada &&
            a.condicoes == b.condicoes

    private companion object {
        val identificador = Regex("[A-Za-z0-9_-]+")
    }
}
