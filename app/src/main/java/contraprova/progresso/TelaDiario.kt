package contraprova.progresso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import contraprova.dados.RegistroFalhas
import contraprova.ui.Botao
import contraprova.ui.Escala
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.EstadoVazio
import contraprova.ui.Fio
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.PainelErroLocal
import contraprova.ui.Raios
import contraprova.ui.Tela
import contraprova.ui.TituloGrande
import contraprova.ui.TopoTela
import contraprova.ui.executarEstadoTela
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.util.UUID

@Composable
fun TelaDiario(
    progresso: ServicoProgresso,
    voltar: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var estadoTela by remember {
        mutableStateOf<EstadoTela<List<EntradaDiario>>>(EstadoTela.Carregando)
    }
    var tentativa by remember { mutableIntStateOf(0) }
    var texto by rememberSaveable { mutableStateOf("") }
    var registrando by remember { mutableStateOf(false) }
    var erroAcao by remember { mutableStateOf<String?>(null) }
    val zona = remember { ZoneId.systemDefault() }
    val tintas = LocalTintas.current

    BackHandler(onBack = voltar)

    LaunchedEffect(tentativa) {
        estadoTela = EstadoTela.Carregando
        estadoTela =
            executarEstadoTela("Não foi possível carregar o diário.") {
                progresso.diario()
            }
    }

    Tela(
        cor = tintas.papel,
        topo = { TopoTela(titulo = null, onVoltar = voltar) },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TituloGrande("O que você levou para o trabalho?")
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
                    Spacer(Modifier.height(2.dp))
                    OutlinedTextField(
                        value = texto,
                        onValueChange = { texto = it },
                        placeholder = { Text("Levei para o trabalho", color = tintas.tinta2) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 112.dp),
                        shape = RoundedCornerShape(Raios.campo),
                        colors =
                            OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = tintas.azulTexto,
                                unfocusedBorderColor = tintas.tinta2,
                                focusedContainerColor = tintas.papel,
                                unfocusedContainerColor = tintas.papel,
                                cursorColor = tintas.azulTexto,
                            ),
                    )
                    Botao(
                        enabled = texto.isNotBlank() && !registrando,
                        modifier = Modifier.fillMaxWidth(),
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
                    ) { Text(if (registrando) "Guardando…" else "Guardar") }
                    if (atual.dados.isEmpty()) {
                        EstadoVazio(
                            titulo = "Nenhum registro no diário ainda",
                            descricao = "Anote acima um aprendizado ou pergunta que você levou para o trabalho.",
                        )
                    } else {
                        Spacer(Modifier.height(6.dp))
                        atual.dados.forEach { entrada ->
                            Fio()
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = dataCurta(entrada.criadaEm, zona),
                                    color = tintas.tinta2,
                                    style = Escala.apoio,
                                )
                                Text(
                                    text = entrada.texto,
                                    color = tintas.tinta,
                                    style = Escala.corpo.copy(fontSize = 18.sp, lineHeight = 24.5.sp),
                                )
                            }
                        }
                    }
                    Text(
                        text = "Não escreva nome nem dado de cliente real.",
                        color = tintas.tinta2,
                        style = Escala.apoio,
                        modifier = Modifier.padding(bottom = 16.dp),
                    )
                }
            }
        }
    }
}
