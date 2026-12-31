package contraprova.registro

import contraprova.dados.ConfigApp
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import kotlinx.coroutines.CancellationException

/** Anota papel, modelo, duração e desfecho de cada chamada. O texto enviado e o recebido não entram no registro. */
class ProvedorIaRegistrado(
    private val base: ProvedorIa,
    private val registro: RegistroUso,
    private val config: suspend () -> ConfigApp,
    private val relogio: () -> Long = System::nanoTime,
) : ProvedorIa {
    override suspend fun gerarJson(
        papel: Papel,
        prompt: String,
        schema: String,
        timeoutSegundos: Long,
    ): String {
        val usada = config()
        val inicio = relogio()

        fun anotar(desfecho: String) =
            registro.registrar(
                TipoEventoUso.CHAMADA_IA,
                mapOf(
                    "papel" to papel.name,
                    "provedor" to usada.provedores[papel]?.name.orEmpty(),
                    "modelo" to usada.modelos[papel].orEmpty(),
                    "esforco" to usada.esforcos[papel]?.name.orEmpty(),
                    "ms" to ((relogio() - inicio) / 1_000_000).toString(),
                    "caracteresEnviados" to prompt.length.toString(),
                    "desfecho" to desfecho,
                ),
            )
        return try {
            base.gerarJson(papel, prompt, schema, timeoutSegundos).also { anotar("OK") }
        } catch (e: CancellationException) {
            anotar("CANCELADA")
            throw e
        } catch (e: ErroIa) {
            anotar(e.tipo.name)
            throw e
        } catch (e: Exception) {
            anotar(e::class.java.simpleName)
            throw e
        }
    }
}
