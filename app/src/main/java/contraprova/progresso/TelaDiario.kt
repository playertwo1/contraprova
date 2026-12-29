package contraprova.progresso

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import contraprova.dados.RegistroFalhas
import contraprova.ui.Apoio
import contraprova.ui.Botao
import contraprova.ui.Cartao
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.EstadoVazio
import contraprova.ui.PainelErroLocal
import contraprova.ui.executarEstadoTela
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.util.UUID

@Composable fun TelaDiario(
    progresso: ServicoProgresso,
    voltar: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var estadoTela by remember {
        mutableStateOf<EstadoTela<List<EntradaDiario>>>(EstadoTela.Carregando)
    }
    var tentativa by remember { mutableStateOf(0) }
    var texto by rememberSaveable { mutableStateOf("") }
    var registrando by remember { mutableStateOf(false) }
    var erroAcao by remember { mutableStateOf<String?>(null) }
    val zona = remember { ZoneId.systemDefault() }

    LaunchedEffect(tentativa) {
        estadoTela = EstadoTela.Carregando
        estadoTela =
            executarEstadoTela("Não foi possível carregar o diário.") {
                progresso.diario()
            }
    }

    Pagina("Diário", voltar) {
        when (val atual = estadoTela) {
            is EstadoTela.Carregando -> {
                EstadoCarregamento(
                    "Carregando diário…",
                    Modifier.fillMaxWidth().padding(vertical = 32.dp),
                )
            }
            is EstadoTela.Erro -> {
                PainelErroLocal(
                    titulo = atual.titulo,
                    mensagem = atual.mensagem,
                    onTentarDeNovo = { tentativa++ },
                )
            }
            is EstadoTela.Sucesso -> {
                erroAcao?.let { mensagem ->
                    PainelErroLocal(
                        titulo = "Não foi possível registrar no diário",
                        mensagem = mensagem,
                        onDispensar = { erroAcao = null },
                    )
                }
                OutlinedTextField(
                    value = texto,
                    onValueChange = { texto = it },
                    label = { Text("Levei para o trabalho") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Botao(
                    enabled = texto.isNotBlank() && !registrando,
                    onClick = {
                        val entrada = texto.trim()
                        if (entrada.isBlank() || registrando) return@Botao
                        registrando = true
                        erroAcao = null
                        scope.launch {
                            try {
                                val agora = System.currentTimeMillis()
                                progresso.registrarDiario(entrada, agora = agora)
                                val existentes = (estadoTela as? EstadoTela.Sucesso)?.dados.orEmpty()
                                val novaEntrada =
                                    EntradaDiario(
                                        id = UUID.randomUUID().toString(),
                                        texto = entrada,
                                        pontoId = null,
                                        criadaEm = agora,
                                    )
                                texto = ""
                                estadoTela = EstadoTela.Sucesso(listOf(novaEntrada) + existentes)
                            } catch (cancelamento: CancellationException) {
                                throw cancelamento
                            } catch (erro: Exception) {
                                RegistroFalhas.registrar("salvar registro no diário", erro)
                                erroAcao = "Não foi possível salvar o registro no diário. Tente novamente."
                            } finally {
                                registrando = false
                            }
                        }
                    },
                ) { Text(if (registrando) "Registrando…" else "Registrar") }
                if (atual.dados.isEmpty()) {
                    EstadoVazio(
                        titulo = "Nenhum registro no diário ainda",
                        descricao = "Anote acima um aprendizado ou pergunta que você levou para o trabalho.",
                    )
                } else {
                    atual.dados.forEach { entrada ->
                        Cartao(espaco = 4.dp) {
                            Apoio(dataCurta(entrada.criadaEm, zona), estilo = MaterialTheme.typography.labelMedium)
                            Text(
                                text = entrada.texto,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}
