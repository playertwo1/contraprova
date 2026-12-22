package contraprova.dados

/**
 * Registro de falhas sem conteúdo sensível: grava só o nome da operação e o tipo da exceção.
 * Mensagens de exceção e textos de casos, diário ou senhas nunca entram no log.
 */
object RegistroFalhas {
    internal var escritor: (
        String,
    ) -> Unit = { texto -> runCatching { android.util.Log.w("Contraprova", texto) } }

    fun registrar(
        operacao: String,
        causa: Throwable,
    ) = escritor("$operacao falhou: ${causa::class.java.simpleName}")
}
