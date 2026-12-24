package contraprova.treino

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.caso.CasoReferencia
import contraprova.caso.GeradorCaso
import contraprova.caso.GeradorCasoIa
import contraprova.caso.Nivel
import contraprova.caso.carregarCasosReferencia
import contraprova.caso.rotulo
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.ui.BotaoVoltarPadrao
import contraprova.ui.PainelErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

suspend fun GeradorCaso.gerarParaTreino(
    nivel: Nivel,
    foco: String?,
): Caso = if (this is GeradorCasoIa) gerarComFoco(nivel, foco) else gerar(nivel)

@Composable
fun CartaoTreinoDeHoje(
    recomendacao: RecomendacaoDia?,
    onAbrir: () -> Unit,
    onRapidos: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Treino de hoje",
                style = MaterialTheme.typography.titleLarge,
                modifier =
                    Modifier.semantics {
                        heading()
                    },
            )
            if (recomendacao == null) {
                Text("Calculando a recomendação a partir do histórico salvo.")
            } else {
                Text(recomendacao.competencia.rotulo, style = MaterialTheme.typography.titleMedium)
                Text(recomendacao.justificativa)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onAbrir, enabled = recomendacao != null) { Text("Abrir treino") }
                OutlinedButton(onClick = onRapidos) { Text("Exercícios rápidos") }
            }
        }
    }
}

@Composable
fun TelaTreino(
    recomendacao: RecomendacaoDia,
    gerador: GeradorCaso,
    arquivo: ArquivoCasos,
    onCasoGerado: (Caso) -> Unit,
    onLivre: () -> Unit,
    onExercicios: () -> Unit,
    onVoltar: () -> Unit,
    onAntesDeGerar: (Nivel) -> Boolean = { true },
    nivelGeracaoAutomatica: Nivel? = null,
    onGeracaoAutomaticaIniciada: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var nivel by remember { mutableStateOf(nivelGeracaoAutomatica ?: Nivel.INICIANTE) }
    var gerando by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<ErroIa?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }

    fun gerar(nivelEscolhido: Nivel = nivel) {
        if (gerando || job?.isActive == true) return
        if (!onAntesDeGerar(nivelEscolhido)) return
        erro = null
        gerando = true
        job =
            scope.launch {
                try {
                    val caso = gerador.gerarParaTreino(nivelEscolhido, recomendacao.focoGeracao)
                    arquivo.salvar(caso)
                    onCasoGerado(caso)
                } catch (cancelamento: CancellationException) {
                    throw cancelamento
                } catch (falha: ErroIa) {
                    erro = falha
                } catch (_: Exception) {
                    erro = ErroIa("Não foi possível gerar o caso.", TipoErroIa.OUTRO)
                } finally {
                    gerando = false
                    job = null
                }
            }
    }
    LaunchedEffect(nivelGeracaoAutomatica) {
        val pendente = nivelGeracaoAutomatica ?: return@LaunchedEffect
        nivel = pendente
        onGeracaoAutomaticaIniciada()
        gerar(pendente)
    }
    BackHandler(onBack = { if (gerando) job?.cancel() else onVoltar() })
    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(
                rememberScrollState(),
            ).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BotaoVoltarPadrao(onClick = { if (gerando) job?.cancel() else onVoltar() })
        Text(
            "Treino de hoje",
            style = MaterialTheme.typography.headlineMedium,
            modifier =
                Modifier.semantics {
                    heading()
                },
        )
        Text(recomendacao.competencia.rotulo, style = MaterialTheme.typography.titleLarge)
        Text(recomendacao.justificativa)
        Text(
            "O setor do caso recomendado continua sendo sorteado. O foco só diz qual competência praticar.",
        )
        Text("Nível de complexidade", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Nivel.entries.forEach { opcao ->
            FilterChip(selected = nivel == opcao, onClick = {
                nivel = opcao
            }, label = { Text(opcao.rotulo()) }, enabled = !gerando)
        }
        Button(enabled = !gerando, modifier = Modifier.fillMaxWidth(), onClick = {
            gerar()
        }) { Text("Gerar caso recomendado") }
        OutlinedButton(onClick = onLivre, enabled = !gerando, modifier = Modifier.fillMaxWidth()) {
            Text("Treino livre")
        }
        TextButton(onClick = onExercicios, enabled = !gerando) { Text("Exercícios de 5 minutos") }
        if (gerando) {
            CircularProgressIndicator()
            Text(
                "Gerando um caso fictício para ${recomendacao.competencia.rotulo.lowercase()}. O setor sai do sorteio.",
            )
        }
        erro?.let { PainelErroIa(it, onTentarDeNovo = { gerar() }, onSecundaria = null) }
    }
}

@Composable
fun TelaExerciciosRapidos(
    registro: RegistroTreino,
    onVoltar: () -> Unit,
) {
    val contexto = LocalContext.current
    val scope = rememberCoroutineScope()
    var biblioteca by remember { mutableStateOf<List<CasoReferencia>?>(null) }
    var falhaCarga by remember { mutableStateOf(false) }
    var tipoAberto by remember { mutableStateOf<TipoExercicioRapido?>(null) }
    var exercicio by remember { mutableStateOf<ExercicioPronto?>(null) }
    var resposta by remember { mutableStateOf("") }
    var enviado by remember { mutableStateOf(false) }
    var erroRegistro by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val carregada =
            try {
                withContext(Dispatchers.IO) {
                    carregarCasosReferencia { caminho ->
                        contexto.assets
                            .open(caminho)
                            .bufferedReader()
                            .use { it.readText() }
                    }
                }
            } catch (cancelamento: CancellationException) {
                throw cancelamento
            } catch (_: Exception) {
                null
            }
        biblioteca = carregada
        falhaCarga = carregada == null
    }
    BackHandler(onBack = {
        if (tipoAberto != null) {
            tipoAberto = null
            exercicio = null
            resposta = ""
            enviado = false
        } else {
            onVoltar()
        }
    })
    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(
                rememberScrollState(),
            ).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BotaoVoltarPadrao(onClick = {
            if (tipoAberto != null) {
                tipoAberto = null
                exercicio = null
                resposta = ""
                enviado = false
            } else {
                onVoltar()
            }
        })
        Text(
            "Exercícios rápidos",
            style = MaterialTheme.typography.headlineMedium,
            modifier =
                Modifier.semantics {
                    heading()
                },
        )
        Text(
            "Cerca de 5 minutos. Não entram na meta de sessões completas e uma repetição não conta como caso novo.",
        )
        when {
            biblioteca == null && !falhaCarga -> CircularProgressIndicator()
            falhaCarga || biblioteca.isNullOrEmpty() ->
                Text(
                    "Não foi possível abrir os casos de referência.",
                )
            tipoAberto == null -> {
                Text("Escolha um tipo. O caso é fictício e vem da biblioteca de referência.")
                TipoExercicioRapido.entries.forEach { tipo ->
                    OutlinedButton(onClick = {
                        scope.launch {
                            val feitas =
                                try {
                                    registro.listar().count { it.tipo == tipo }
                                } catch (cancelamento: CancellationException) {
                                    throw cancelamento
                                } catch (_: Exception) {
                                    0
                                }
                            tipoAberto = tipo
                            exercicio = montarExercicio(tipo, biblioteca.orEmpty(), feitas)
                            resposta = ""
                            enviado = false
                            erroRegistro = false
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text(tipo.rotulo) }
                }
            }
            else -> {
                val atual = exercicio
                if (atual == null) {
                    CircularProgressIndicator()
                } else {
                    Text(atual.tipo.rotulo, style = MaterialTheme.typography.titleLarge)
                    Text("Cerca de ${atual.minutos} minutos · caso fictício da biblioteca")
                    Text(atual.enunciado)
                    if (!enviado) {
                        OutlinedTextField(
                            resposta,
                            { resposta = it },
                            label = { Text("Sua resposta") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 3,
                        )
                        Button(
                            onClick = {
                                scope.launch {
                                    val item =
                                        concluirExercicioRapido(
                                            atual.tipo,
                                            atual.casoId,
                                            System.currentTimeMillis(),
                                        ) {
                                            UUID.randomUUID().toString()
                                        }
                                    try {
                                        registro.registrar(item)
                                        erroRegistro = false
                                        enviado = true
                                    } catch (cancelamento: CancellationException) {
                                        throw cancelamento
                                    } catch (_: Exception) {
                                        erroRegistro = true
                                    }
                                }
                            },
                            enabled = resposta.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Ver uma leitura possível") }
                    } else {
                        Text(
                            "Sua resposta ficou só nesta tela. O app guardou o tipo e o caso, sem criar sessão nem caso novo.",
                        )
                        Card(Modifier.fillMaxWidth()) {
                            Column(
                                Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    "Uma leitura possível",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(atual.devolutiva)
                            }
                        }
                        OutlinedButton(onClick = {
                            tipoAberto = null
                            exercicio = null
                            resposta = ""
                            enviado = false
                        }, modifier = Modifier.fillMaxWidth()) { Text("Outro exercício") }
                    }
                    if (erroRegistro) {
                        Text(
                            "Não foi possível guardar este exercício. Sua resposta não virou caso novo.",
                        )
                    }
                }
            }
        }
    }
}
