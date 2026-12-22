package contraprova.ia

import android.content.Context
import contraprova.analise.AvisoCota

interface LeitorRegistroCota {
    fun ultimaFalhaCota(): Long?
}

class RegistroCota(
    context: Context,
) : LeitorRegistroCota {
    private val prefs =
        context.applicationContext.getSharedPreferences(
            "contraprova_cota",
            Context.MODE_PRIVATE,
        )

    fun registrarFalhaCota() {
        prefs.edit().putLong(CHAVE, System.currentTimeMillis()).apply()
    }

    fun limparFalhaCota() {
        prefs.edit().remove(CHAVE).apply()
    }

    override fun ultimaFalhaCota(): Long? = prefs.getLong(CHAVE, 0L).takeIf { it > 0L }

    private companion object {
        const val CHAVE = "ultima_falha_cota"
    }
}

class AvisoCotaRecente(
    private val registro: LeitorRegistroCota,
    private val agora: () -> Long,
) : AvisoCota {
    override suspend fun aviso(): String? {
        val falha = registro.ultimaFalhaCota() ?: return null
        val decorrido = agora() - falha
        return if (decorrido in 0 until SEIS_HORAS_MS) MENSAGEM else null
    }

    companion object {
        const val MENSAGEM = "Sua cota de IA acabou há pouco. A análise pode parar no meio."
        private const val SEIS_HORAS_MS = 6 * 60 * 60 * 1000L
    }
}
