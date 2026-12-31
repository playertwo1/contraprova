package contraprova.dados

import contraprova.ia.ErroIa

/**
 * Registro de falhas sem conteúdo sensível: grava só o nome da operação e o tipo da exceção.
 * Mensagens de exceção e textos de casos, diário ou senhas nunca entram no log.
 */
object RegistroFalhas {
    internal var escritor: (
        String,
    ) -> Unit = { texto -> runCatching { android.util.Log.w("Contraprova", texto) } }

    /** Recebe os mesmos dois dados, para o registro de uso do aparelho. */
    @Volatile
    internal var ouvinte: ((operacao: String, tipo: String) -> Unit)? = null

    fun registrar(
        operacao: String,
        causa: Throwable,
    ) {
        val tipo = causa::class.java.simpleName + if (causa is ErroIa) " ${causa.tipo.name}" else ""
        escritor("$operacao falhou: $tipo")
        ouvinte?.invoke(operacao, tipo)
    }
}
