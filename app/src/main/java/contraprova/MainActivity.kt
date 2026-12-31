package contraprova

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import contraprova.analise.ArquivoSessoes
import contraprova.analise.ArquivoSessoesRoom
import contraprova.analise.Avaliador
import contraprova.analise.AvaliadorIa
import contraprova.analise.AvisoCota
import contraprova.analise.Contraditor
import contraprova.analise.ContraditorIa
import contraprova.analise.Investigador
import contraprova.analise.InvestigadorIa
import contraprova.caso.ArquivoCasos
import contraprova.caso.ArquivoCasosRoom
import contraprova.caso.ArquivoMarcas
import contraprova.caso.ArquivoMarcasRoom
import contraprova.caso.GeradorCaso
import contraprova.caso.GeradorCasoIa
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.ArquivoConversasRoom
import contraprova.conversa.AvaliadorConversa
import contraprova.conversa.AvaliadorConversaIa
import contraprova.conversa.ClienteVirtual
import contraprova.conversa.ClienteVirtualIa
import contraprova.conversa.GeradorPersona
import contraprova.conversa.GeradorPersonaIa
import contraprova.conversa.TreinadorConversa
import contraprova.conversa.TreinadorConversaIa
import contraprova.dados.RepositorioCasos
import contraprova.dados.RepositorioConfig
import contraprova.dados.RepositorioConfigRoom
import contraprova.dados.RepositorioSessoes
import contraprova.dados.abrirBanco
import contraprova.ia.AvisoCotaRecente
import contraprova.ia.ContaChatGpt
import contraprova.ia.ContaGemini
import contraprova.ia.ContaGeminiKeystore
import contraprova.ia.ContaKeystore
import contraprova.ia.ContaUnificada
import contraprova.ia.ProvedorGemini
import contraprova.ia.ProvedorIa
import contraprova.ia.ProvedorIaRoteado
import contraprova.ia.ProvedorOpenAi
import contraprova.ia.RegistroCota
import contraprova.lembretes.EXTRA_DESTINO_NOTIFICACAO
import contraprova.lembretes.criarCanalLembretes
import contraprova.lembretes.resolverDestinoNotificacao
import contraprova.progresso.ArquivoProgressoRoom
import contraprova.progresso.MapeadorPontosCegosIa
import contraprova.progresso.ServicoProgresso
import contraprova.progresso.ServicoProgressoPadrao
import contraprova.registro.ProvedorIaRegistrado
import contraprova.registro.RegistroUso
import contraprova.registro.iniciarRegistroUso
import contraprova.relatorio.limparTemporariosRelatorio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.UUID

/** Garante execução única com double-checked locking e permite nova tentativa se a inicialização falhar. */
internal class GuardaInicializacao {
    @Volatile
    private var inicializado = false

    fun garantir(acao: () -> Unit) {
        if (inicializado) return
        synchronized(this) {
            if (inicializado) return
            acao()
            inicializado = true
        }
    }
}

/** Dependências Android montadas uma vez com o contexto da aplicação. */
object Dependencias {
    private val guardaInicializacao = GuardaInicializacao()

    lateinit var conta: ContaUnificada
        private set
    lateinit var contaGemini: ContaGemini
        private set
    lateinit var provedorIa: ProvedorIa
        private set
    lateinit var repositorioConfig: RepositorioConfig
        private set
    lateinit var arquivoCasos: ArquivoCasos
        private set
    lateinit var geradorCaso: GeradorCaso
        private set
    lateinit var investigador: Investigador
        private set
    lateinit var arquivoSessoes: ArquivoSessoes
        private set
    lateinit var avisoCota: AvisoCota
        private set
    lateinit var contraditor: Contraditor
        private set
    lateinit var avaliador: Avaliador
        private set
    lateinit var geradorPersona: GeradorPersona
        private set
    lateinit var clienteVirtual: ClienteVirtual
        private set
    lateinit var treinadorConversa: TreinadorConversa
        private set
    lateinit var avaliadorConversa: AvaliadorConversa
        private set
    lateinit var arquivoConversas: ArquivoConversas
        private set
    lateinit var arquivoMarcas: ArquivoMarcas
        private set
    lateinit var progresso: ServicoProgresso
        private set
    lateinit var registroUso: RegistroUso
        private set

    fun inicializar(context: android.content.Context) {
        guardaInicializacao.garantir {
            val banco = abrirBanco(context)
            val repo = RepositorioConfigRoom(banco.documentoDao())
            val contaLocal = ContaKeystore(context.applicationContext)
            val contaUnificada = ContaUnificada(contaLocal, ContaChatGpt(context.applicationContext))
            conta = contaUnificada
            contaGemini = ContaGeminiKeystore(context.applicationContext)
            repositorioConfig = repo
            registroUso = iniciarRegistroUso(context.applicationContext)
            val registroCota = RegistroCota(context.applicationContext)
            val provedorOpenAi =
                ProvedorOpenAi(
                    contaUnificada,
                    registroCota::registrarFalhaCota,
                    { papel -> repo.carregar().modelos.getValue(papel) },
                    registroCota::limparFalhaCota,
                    esforcoDe = { papel -> repo.carregar().esforcos.getValue(papel) },
                )
            val provedorGemini =
                ProvedorGemini(
                    contaGemini,
                    { papel -> repo.carregar().modelos.getValue(papel) },
                    { papel -> repo.carregar().esforcos.getValue(papel) },
                )
            provedorIa =
                ProvedorIaRegistrado(
                    ProvedorIaRoteado(
                        { papel -> repo.carregar().provedores.getValue(papel) },
                        provedorOpenAi,
                        provedorGemini,
                    ),
                    registroUso,
                    repo::carregar,
                )
            arquivoCasos = ArquivoCasosRoom(RepositorioCasos(banco.casoDao()))
            geradorCaso = GeradorCasoIa(provedorIa)
            investigador = InvestigadorIa(provedorIa, System::currentTimeMillis, { UUID.randomUUID().toString() })
            arquivoSessoes = ArquivoSessoesRoom(RepositorioSessoes(banco.sessaoDao()))
            avisoCota = AvisoCotaRecente(registroCota, System::currentTimeMillis)
            contraditor = ContraditorIa(provedorIa, System::currentTimeMillis)
            avaliador = AvaliadorIa(provedorIa, System::currentTimeMillis)
            geradorPersona = GeradorPersonaIa(provedorIa)
            clienteVirtual = ClienteVirtualIa(provedorIa)
            treinadorConversa = TreinadorConversaIa(provedorIa)
            avaliadorConversa = AvaliadorConversaIa(provedorIa, System::currentTimeMillis)
            arquivoConversas = ArquivoConversasRoom(RepositorioSessoes(banco.sessaoDao()))
            arquivoMarcas = ArquivoMarcasRoom(banco.documentoDao())
            progresso =
                ServicoProgressoPadrao(
                    ArquivoProgressoRoom(banco.progressoDao()),
                    arquivoCasos,
                    arquivoSessoes,
                    arquivoConversas,
                    MapeadorPontosCegosIa(provedorIa),
                    config = repo,
                )
        }
    }
}

private const val ESTADO_DESTINO_NOTIFICACAO = "contraprova.estado.destino_notificacao"

internal data class ResultadoDestinoNotificacao(
    val destino: Rota?,
    val limparExtraIntent: Boolean,
)

internal fun resolverDestinoInicialNotificacao(
    temEstadoSalvo: Boolean,
    destinoEstadoSalvo: String?,
    destinoIntent: String?,
    flagsIntent: Int,
): ResultadoDestinoNotificacao {
    if (temEstadoSalvo) {
        return ResultadoDestinoNotificacao(
            destino = resolverDestinoNotificacao(destinoEstadoSalvo),
            limparExtraIntent = destinoIntent != null,
        )
    }
    val vindoDoHistorico = (flagsIntent and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
    if (vindoDoHistorico) {
        return ResultadoDestinoNotificacao(
            destino = null,
            limparExtraIntent = destinoIntent != null,
        )
    }
    return ResultadoDestinoNotificacao(
        destino = resolverDestinoNotificacao(destinoIntent),
        limparExtraIntent = destinoIntent != null,
    )
}

internal fun resolverDestinoNovoIntent(
    destinoAtual: Rota?,
    destinoIntent: String?,
    flagsIntent: Int,
): ResultadoDestinoNotificacao {
    val vindoDoHistorico = (flagsIntent and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
    val novoDestino = if (vindoDoHistorico) null else resolverDestinoNotificacao(destinoIntent)
    return ResultadoDestinoNotificacao(
        destino = novoDestino ?: destinoAtual,
        limparExtraIntent = destinoIntent != null,
    )
}

class MainActivity : ComponentActivity() {
    private var destinoNotificacao by mutableStateOf<Rota?>(null)

    private companion object {
        var aberturaIniciada = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val aberturaFria = savedInstanceState == null && !aberturaIniciada
        aberturaIniciada = true
        enableEdgeToEdge()
        Dependencias.inicializar(applicationContext)
        criarCanalLembretes(applicationContext)
        val resultado =
            resolverDestinoInicialNotificacao(
                temEstadoSalvo = savedInstanceState != null,
                destinoEstadoSalvo = savedInstanceState?.getString(ESTADO_DESTINO_NOTIFICACAO),
                destinoIntent = intent?.getStringExtra(EXTRA_DESTINO_NOTIFICACAO),
                flagsIntent = intent?.flags ?: 0,
            )
        destinoNotificacao = resultado.destino
        if (resultado.limparExtraIntent) {
            intent?.removeExtra(EXTRA_DESTINO_NOTIFICACAO)
        }
        if (savedInstanceState == null) {
            val pastaCache = applicationContext.cacheDir
            CoroutineScope(Dispatchers.IO).launch {
                limparTemporariosRelatorio(pastaCache)
            }
        }
        setContent {
            App(
                destinoNotificacao = destinoNotificacao,
                aberturaFria = aberturaFria,
                oferecerPrimeiraDecisao = true,
                aoConsumirDestinoNotificacao = {
                    destinoNotificacao = null
                    intent?.removeExtra(EXTRA_DESTINO_NOTIFICACAO)
                },
            )
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        destinoNotificacao?.let { rota ->
            outState.putString(ESTADO_DESTINO_NOTIFICACAO, rota.name)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val resultado =
            resolverDestinoNovoIntent(
                destinoAtual = destinoNotificacao,
                destinoIntent = intent.getStringExtra(EXTRA_DESTINO_NOTIFICACAO),
                flagsIntent = intent.flags,
            )
        if (resultado.limparExtraIntent) {
            intent.removeExtra(EXTRA_DESTINO_NOTIFICACAO)
        }
        setIntent(intent)
        destinoNotificacao = resultado.destino
    }
}
