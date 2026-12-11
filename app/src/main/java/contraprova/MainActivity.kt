package contraprova

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import contraprova.dados.RepositorioConfig
import contraprova.ia.Conta
import contraprova.ia.ProvedorIa

/** Ponto único para fornecer as dependências de aplicação nas próximas fases. */
object Dependencias {
    // TODO C0.3: fornecer a implementação Android segura de Conta (Android Keystore).
    var conta: Conta? = null

    // TODO C0.3: fornecer o cliente Responses API que implementa ProvedorIa.
    var provedorIa: ProvedorIa? = null

    // TODO C0.4: fornecer RepositorioConfig respaldado pelo armazenamento local.
    var repositorioConfig: RepositorioConfig? = null
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}
