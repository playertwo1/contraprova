package contraprova.laboratorio

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardOpenOption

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
    val falhaProvedor: String? = null,
    val repeticaoDe: String? = null,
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
        val arquivo = File(pasta, "${t.id}.json")
        require(!arquivo.exists()) { "já existe uma tentativa com o id «${t.id}»" }
        val existentes = listar()
        if (t.repeticaoDe == null) {
            val original = existentes.firstOrNull { it.repeticaoDe == null && mesmaChave(it, t) }
            require(original == null) {
                "já existe tentativa original do cenário ${t.cenario.id} para ${t.versao}/${t.modelo} (simulada=${t.simulada})"
            }
        } else {
            val citada = existentes.firstOrNull { it.id == t.repeticaoDe }
            require(citada != null) { "a tentativa repetida «${t.repeticaoDe}» não existe" }
            require(mesmaChave(citada, t)) {
                "a repetição precisa ser do mesmo cenário, versão, modelo e modo (simulada ou real)"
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
    ): ExecucaoLab {
        val todas = listar()
        val repetidas = todas.mapNotNullTo(mutableSetOf()) { it.repeticaoDe }
        val finais =
            todas
                .filter { it.versao == versao && it.modelo == modelo && it.simulada == simulada }
                .filterNot { it.id in repetidas }
                .sortedBy { it.cenario.id }
        val falhas = finais.mapNotNull { t -> t.falhaProvedor?.let { "cenário ${t.cenario.id}: $it" } }
        return ExecucaoLab(
            versao = versao,
            cenarios = finais.map { it.cenario },
            notas = finais.flatMap { it.notas },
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
            a.simulada == b.simulada

    private companion object {
        val identificador = Regex("[A-Za-z0-9_-]+")
    }
}
