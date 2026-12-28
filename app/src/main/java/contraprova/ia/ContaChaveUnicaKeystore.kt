package contraprova.ia

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun cofreKeystorePrivado(
    context: Context,
    nomePrefs: String,
    alias: String,
): CofreKeystore =
    CofreKeystore(
        context.applicationContext.getSharedPreferences(
            nomePrefs,
            Context.MODE_PRIVATE,
        ),
        alias,
    )

internal class ContaChaveUnicaKeystore(
    private val cofre: CofreKeystore,
    private val cipherPref: String,
    private val erroChaveEmBranco: String,
    private val erroChaveAusente: String,
) {
    fun contem(): Boolean = cofre.contem(cipherPref)

    suspend fun definirChaveApi(chave: String) =
        withContext(Dispatchers.IO) {
            if (chave.isBlank()) throw ErroIa(erroChaveEmBranco)
            try {
                cofre.gravar(mapOf(cipherPref to chave.trim()), "Não foi possível salvar a chave")
            } catch (e: ErroIa) {
                throw e
            } catch (_: Exception) {
                throw ErroIa("Não foi possível salvar a chave com segurança")
            }
        }

    suspend fun removerChave() =
        withContext(Dispatchers.IO) {
            cofre.limpar(listOf(cipherPref))
        }

    suspend fun chaveParaUso(): String =
        withContext(Dispatchers.IO) {
            try {
                cofre
                    .ler(cipherPref, "Não foi possível ler a chave salva")
                    ?.takeIf(String::isNotBlank)
                    ?: throw ErroIa(erroChaveAusente, TipoErroIa.AUTENTICACAO)
            } catch (e: ErroIa) {
                throw e
            } catch (_: Exception) {
                throw ErroIa("Não foi possível ler a chave salva com segurança")
            }
        }
}
