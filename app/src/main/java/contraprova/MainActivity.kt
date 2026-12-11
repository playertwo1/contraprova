package contraprova

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import contraprova.dados.RepositorioConfig
import contraprova.dados.RepositorioConfigRoom
import contraprova.dados.abrirBanco
import contraprova.ia.ContaKeystore
import contraprova.ia.ProvedorIa
import contraprova.ia.ProvedorOpenAi

/** Dependências Android montadas uma vez com o contexto da aplicação. */
object Dependencias {
    lateinit var conta: ContaKeystore
        private set
    lateinit var provedorIa: ProvedorIa
        private set
    lateinit var repositorioConfig: RepositorioConfig
        private set

    fun inicializar(context: android.content.Context) {
        if (::conta.isInitialized) return
        val banco = abrirBanco(context)
        val repo = RepositorioConfigRoom(banco.documentoDao())
        val contaLocal = ContaKeystore(context.applicationContext)
        conta = contaLocal
        repositorioConfig = repo
        provedorIa = ProvedorOpenAi(contaLocal) { papel -> repo.carregar().modelos.getValue(papel) }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Dependencias.inicializar(applicationContext)
        setContent { App() }
    }
}
