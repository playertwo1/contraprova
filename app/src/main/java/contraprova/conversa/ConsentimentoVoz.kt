package contraprova.conversa

import android.content.Context

private const val PREFS_VOZ = "contraprova_voz"

private const val CHAVE_CONSENTIMENTO_DITADO = "consentimento_ditado"

private const val CHAVE_RITMO_AUTORIZADO = "ritmo_autorizado"

/** Explica ao usuário se o reconhecimento de voz disponível no aparelho é local ou remoto. */
internal fun textoConsentimentoDitado(reconhecimentoLocalDisponivel: Boolean): String =
    if (reconhecimentoLocalDisponivel) {
        "O ditado usa o reconhecimento de voz do próprio Android em português (pt-BR), com processamento local disponível neste aparelho. O áudio não é gravado nem salvo no backup; apenas o texto que você revisar e enviar entra na conversa."
    } else {
        "O ditado usa o serviço de reconhecimento de voz configurado no Android em português (pt-BR), que pode enviar o áudio aos servidores do provedor do sistema para transcrição. O Contraprova não grava áudio nem salva gravações no backup; apenas o texto que você revisar e enviar entra na conversa."
    }

internal fun consentimentoDitadoRegistrado(context: Context): Boolean =
    context
        .getSharedPreferences(PREFS_VOZ, Context.MODE_PRIVATE)
        .getBoolean(CHAVE_CONSENTIMENTO_DITADO, false)

internal fun registrarConsentimentoDitado(context: Context) {
    context
        .getSharedPreferences(PREFS_VOZ, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(CHAVE_CONSENTIMENTO_DITADO, true)
        .apply()
}

internal fun retirarConsentimentoDitado(context: Context) {
    context
        .getSharedPreferences(PREFS_VOZ, Context.MODE_PRIVATE)
        .edit()
        .remove(CHAVE_CONSENTIMENTO_DITADO)
        .remove(CHAVE_RITMO_AUTORIZADO)
        .apply()
}

/** Padrão falso: o ritmo das falas só é medido e guardado se o usuário autorizar. */
internal fun ritmoAutorizado(context: Context): Boolean =
    context
        .getSharedPreferences(PREFS_VOZ, Context.MODE_PRIVATE)
        .getBoolean(CHAVE_RITMO_AUTORIZADO, false)

internal fun definirRitmoAutorizado(
    context: Context,
    autorizado: Boolean,
) {
    context
        .getSharedPreferences(PREFS_VOZ, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(CHAVE_RITMO_AUTORIZADO, autorizado)
        .apply()
}
