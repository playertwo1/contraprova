package contraprova.conversa

fun falasDoGerente(sessao: SessaoConversa): Int = sessao.mensagens.count { it.autor == Autor.GERENTE }
fun podeEnviar(sessao: SessaoConversa, limite: Int, texto: String, aguardando: Boolean = false): Boolean =
    !aguardando && sessao.encerramento == null && falasDoGerente(sessao) < limite && texto.isNotBlank()
fun podeAvaliar(sessao: SessaoConversa): Boolean = falasDoGerente(sessao) > 0
