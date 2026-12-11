package contraprova

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import contraprova.caso.ArquivoCasos
import contraprova.caso.ArquivoCasosRoom
import contraprova.caso.GeradorCaso
import contraprova.caso.GeradorCasoIndisponivel
import contraprova.dados.RepositorioCasos
import contraprova.dados.RepositorioConfig
import contraprova.dados.RepositorioConfigRoom
import contraprova.dados.abrirBanco
import contraprova.ia.ContaKeystore
import contraprova.ia.ContaChatGpt
import contraprova.ia.ContaUnificada
import contraprova.ia.ProvedorIa
import contraprova.ia.ProvedorOpenAi

/** Dependências Android montadas uma vez com o contexto da aplicação. */
object Dependencias {
    lateinit var conta: ContaUnificada
        private set
    lateinit var provedorIa: ProvedorIa
        private set
    lateinit var repositorioConfig: RepositorioConfig
        private set
    lateinit var arquivoCasos: ArquivoCasos
        private set
    lateinit var geradorCaso: GeradorCaso
        private set

    fun inicializar(context: android.content.Context) {
        if (::conta.isInitialized) return
        val banco = abrirBanco(context)
        val repo = RepositorioConfigRoom(banco.documentoDao())
        val contaLocal = ContaKeystore(context.applicationContext)
        val contaUnificada = ContaUnificada(contaLocal, ContaChatGpt(context.applicationContext))
        conta = contaUnificada
        repositorioConfig = repo
        provedorIa = ProvedorOpenAi(contaUnificada) { papel -> repo.carregar().modelos.getValue(papel) }
        arquivoCasos = ArquivoCasosRoom(RepositorioCasos(banco.casoDao()))
        geradorCaso = GeradorCasoIndisponivel
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Dependencias.inicializar(applicationContext)
        setContent { App() }
    }
}
