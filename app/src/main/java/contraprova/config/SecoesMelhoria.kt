package contraprova.config

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import contraprova.analise.ArquivoSessoes
import contraprova.calibracao.ConteudoCalibracao
import contraprova.calibracao.GrupoCalibracao
import contraprova.calibracao.resumirCalibracao
import contraprova.caso.ArquivoCasos
import contraprova.conversa.ArquivoConversas
import contraprova.dados.RegistroFalhas
import contraprova.dados.RepositorioConfig
import contraprova.registro.ConteudoRegistroUso
import contraprova.registro.RegistroUso
import contraprova.registro.aparelhoAtual
import contraprova.registro.gravarPacoteParaEnvio
import contraprova.registro.intentEnviarRegistro
import contraprova.registro.montarPacoteRegistro
import contraprova.ui.Apoio
import contraprova.ui.MARGEM_TELA
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface LeituraCalibracao {
    data object Lendo : LeituraCalibracao

    data object Falhou : LeituraCalibracao

    data class Pronta(
        val grupos: List<GrupoCalibracao>,
    ) : LeituraCalibracao
}

@Composable
internal fun SecaoCalibracao(
    sessoes: ArquivoSessoes?,
    conversas: ArquivoConversas?,
) {
    val leitura by produceState<LeituraCalibracao>(LeituraCalibracao.Lendo, sessoes, conversas) {
        value =
            try {
                val grupos = withContext(Dispatchers.IO) { resumirCalibracao(sessoes?.listar().orEmpty(), conversas?.listar().orEmpty()) }
                LeituraCalibracao.Pronta(grupos)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RegistroFalhas.registrar("ler calibração", e)
                LeituraCalibracao.Falhou
            }
    }
    val margem = Modifier.padding(horizontal = MARGEM_TELA, vertical = 14.dp)
    when (val atual = leitura) {
        LeituraCalibracao.Lendo -> Apoio("Lendo suas notas…", margem)
        LeituraCalibracao.Falhou -> Apoio("Não foi possível ler suas notas. Volte e abra de novo.", margem)
        is LeituraCalibracao.Pronta -> ConteudoCalibracao(atual.grupos)
    }
}

@Composable
internal fun SecaoRegistroUso(
    registro: RegistroUso,
    repo: RepositorioConfig,
    sessoes: ArquivoSessoes?,
    conversas: ArquivoConversas?,
    casos: ArquivoCasos?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var enviando by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<String?>(null) }

    fun executar(
        operacao: String,
        falha: String,
        acao: suspend () -> Unit,
    ) {
        if (enviando) return
        enviando = true
        aviso = null
        scope.launch {
            try {
                acao()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RegistroFalhas.registrar(operacao, e)
                aviso = falha
            } finally {
                enviando = false
            }
        }
    }
    ConteudoRegistroUso(
        aoAnotar = { texto, aoGuardar ->
            executar("guardar anotação", "Não foi possível guardar a anotação. O texto continua aqui; tente de novo.") {
                check(withContext(Dispatchers.IO) { registro.anotar(texto, onde = "Ajustes") }) { "A anotação não foi gravada" }
                aviso = "Anotação guardada."
                aoGuardar()
            }
        },
        aoEnviar = {
            executar("enviar registro de uso", "Não foi possível preparar o arquivo. Tente de novo.") {
                val arquivo =
                    withContext(Dispatchers.IO) {
                        val pacote =
                            montarPacoteRegistro(
                                aparelho = aparelhoAtual(),
                                config = repo.carregar(),
                                eventos = registro.listar(),
                                conversas = conversas?.listar().orEmpty(),
                                analises = sessoes?.listar().orEmpty(),
                                casos = casos?.listar().orEmpty(),
                                agora = System.currentTimeMillis(),
                            )
                        gravarPacoteParaEnvio(context.cacheDir, pacote)
                    }
                context.startActivity(intentEnviarRegistro(context, arquivo))
            }
        },
        aoApagar = {
            executar("apagar registro de uso", "Não foi possível apagar o registro.") {
                check(withContext(Dispatchers.IO) { registro.apagar() }) { "O arquivo do registro não foi apagado" }
                aviso = "Registro apagado."
            }
        },
        enviando = enviando,
        aviso = aviso,
    )
}
