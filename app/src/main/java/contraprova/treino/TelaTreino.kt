package contraprova.treino

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.caso.CasoReferencia
import contraprova.caso.GeradorCaso
import contraprova.caso.GeradorCasoIa
import contraprova.caso.Nivel
import contraprova.caso.rotulo
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoTexto
import contraprova.ui.BotaoVoltarPadrao
import contraprova.ui.Cartao
import contraprova.ui.ChipEscolha
import contraprova.ui.DialogoRascunhoPendente
import contraprova.ui.Espacamento
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.Fileira
import contraprova.ui.PainelErroIa
import contraprova.ui.PainelErroLocal
import contraprova.ui.Titulo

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
    Cartao(recuo = 20.dp) {
        Titulo("Treino de hoje", estilo = MaterialTheme.typography.titleLarge)
        if (recomendacao == null) {
            Text("Calculando a recomendação a partir do histórico salvo.")
        } else {
            Text(recomendacao.competencia.rotulo, style = MaterialTheme.typography.titleMedium)
            Text(recomendacao.justificativa)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Botao(onClick = onAbrir, enabled = recomendacao != null) { Text("Abrir treino") }
            BotaoContorno(onClick = onRapidos) { Text("Exercícios rápidos") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelaTreino(
    recomendacao: RecomendacaoDia,
    gerador: GeradorCaso,
    arquivo: ArquivoCasos,
    onCasoGerado: (Caso) -> Unit,
    onLivre: () -> Unit,
    onExercicios: () -> Unit,
    onVoltar: () -> Unit,
    onAbrirAjustes: (() -> Unit)? = null,
    onAntesDeGerar: (Nivel) -> Boolean = { true },
    nivelGeracaoAutomatica: Nivel? = null,
    onGeracaoAutomaticaIniciada: () -> Unit = {},
    modelo: TreinoViewModel? = null,
) {
    val vm =
        modelo ?: viewModel<TreinoViewModel>(
            key = "treino",
            factory =
                remember(gerador, arquivo) {
                    TreinoViewModel.Factory(gerador, arquivo)
                },
        )
    val estado by vm.estado.collectAsState()

    fun solicitarGeracao(nivelEscolhido: Nivel = estado.nivel) {
        if (estado.gerando) return
        if (!onAntesDeGerar(nivelEscolhido)) return
        vm.gerar(foco = recomendacao.focoGeracao, nivelEscolhido = nivelEscolhido)
    }

    LaunchedEffect(recomendacao) {
        vm.atualizarRecomendacao(recomendacao)
    }
    LaunchedEffect(nivelGeracaoAutomatica) {
        val pendente = nivelGeracaoAutomatica ?: return@LaunchedEffect
        vm.escolherNivel(pendente)
        onGeracaoAutomaticaIniciada()
        solicitarGeracao(pendente)
    }
    LaunchedEffect(estado.casoPronto) {
        val pronto = vm.consumirCasoPronto() ?: return@LaunchedEffect
        onCasoGerado(pronto)
    }
    BackHandler(onBack = { if (estado.gerando) vm.cancelar() else onVoltar() })
    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(
                rememberScrollState(),
            ).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BotaoVoltarPadrao(onClick = { if (estado.gerando) vm.cancelar() else onVoltar() })
        Titulo("Treino de hoje")
        Text(recomendacao.competencia.rotulo, style = MaterialTheme.typography.titleLarge)
        Text(recomendacao.justificativa)
        Text(
            "O setor do caso recomendado continua sendo sorteado. O foco só diz qual competência praticar.",
        )
        Text("Nível de complexidade", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Fileira(entreLinhas = Espacamento.xs) {
            Nivel.entries.forEach { opcao ->
                ChipEscolha(opcao.rotulo(), estado.nivel == opcao, { vm.escolherNivel(opcao) }, enabled = !estado.gerando)
            }
        }
        Botao(enabled = !estado.gerando, modifier = Modifier.fillMaxWidth(), onClick = {
            solicitarGeracao()
        }) { Text("Gerar caso recomendado") }
        BotaoContorno(onClick = onLivre, enabled = !estado.gerando, modifier = Modifier.fillMaxWidth()) {
            Text("Treino livre")
        }
        BotaoTexto(onClick = onExercicios, enabled = !estado.gerando) { Text("Exercícios de 5 minutos") }
        if (estado.gerando) {
            Cartao(recuo = 20.dp, espaco = 12.dp) {
                CircularProgressIndicator()
                Text("Gerando caso…", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Gerando um caso fictício para ${recomendacao.competencia.rotulo.lowercase()}. O setor sai do sorteio.",
                )
                BotaoContorno(onClick = vm::cancelar) { Text("Cancelar") }
            }
        }
        estado.erro?.let {
            PainelErroIa(
                it,
                onTentarDeNovo = { solicitarGeracao() },
                onSecundaria = onAbrirAjustes,
            )
        }
    }
}

@Composable
fun TelaExerciciosRapidos(
    registro: RegistroTreino,
    onVoltar: () -> Unit,
    carregar: (suspend () -> List<CasoReferencia>)? = null,
    modelo: ExerciciosRapidosViewModel? = null,
) {
    val contexto = LocalContext.current
    val vm =
        modelo ?: run {
            val carregador =
                carregar ?: remember(contexto) {
                    suspend { carregarCasosReferenciaAssets(contexto) }
                }
            viewModel<ExerciciosRapidosViewModel>(
                key = "exercicios-rapidos",
                factory =
                    remember(registro, carregador) {
                        ExerciciosRapidosViewModel.Factory(registro, carregador)
                    },
            )
        }
    val estado by vm.estado.collectAsState()
    var confirmarSaida by rememberSaveable { mutableStateOf(false) }

    fun aoVoltar() {
        when {
            estado.temRascunhoPendente -> confirmarSaida = true
            estado.tipoAberto != null -> vm.fecharExercicio()
            else -> onVoltar()
        }
    }

    BackHandler(onBack = ::aoVoltar)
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
        BotaoVoltarPadrao(onClick = ::aoVoltar)
        Titulo("Exercícios rápidos")
        Text(
            "Cerca de 5 minutos. Não entram na meta de sessões completas e uma repetição não conta como caso novo.",
        )
        when (val bibliotecaEstado = estado.estadoBiblioteca) {
            EstadoTela.Carregando -> {
                EstadoCarregamento(
                    mensagem = "Carregando casos de referência…",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            is EstadoTela.Erro -> {
                PainelErroLocal(
                    titulo = bibliotecaEstado.titulo,
                    mensagem = bibliotecaEstado.mensagem,
                    onTentarDeNovo = vm::recarregarBiblioteca,
                )
            }
            is EstadoTela.Sucesso -> {
                if (estado.tipoAberto == null) {
                    Text("Escolha um tipo. O caso é fictício e vem da biblioteca de referência.")
                    TipoExercicioRapido.entries.forEach { tipo ->
                        BotaoContorno(
                            onClick = { vm.abrirExercicio(tipo) },
                            enabled = !estado.abrindoExercicio,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(tipo.rotulo) }
                    }
                } else {
                    val atual = estado.exercicio
                    if (atual == null) {
                        CircularProgressIndicator()
                    } else {
                        Text(atual.tipo.rotulo, style = MaterialTheme.typography.titleLarge)
                        Text("Cerca de ${atual.minutos} minutos · caso fictício da biblioteca")
                        Text(atual.enunciado)
                        if (!estado.enviado) {
                            OutlinedTextField(
                                estado.resposta,
                                vm::editarResposta,
                                label = { Text("Sua resposta") },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 3,
                            )
                            Botao(
                                onClick = vm::enviarResposta,
                                enabled = estado.resposta.isNotBlank() && !estado.salvandoRegistro,
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Ver uma leitura possível") }
                        } else {
                            if (!estado.erroRegistro) {
                                Text(
                                    "Sua resposta ficou só nesta tela. O app guardou o tipo e o caso, sem criar sessão nem caso novo.",
                                )
                            }
                            Cartao {
                                Text(
                                    "Uma leitura possível",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(atual.devolutiva)
                            }
                            if (estado.erroRegistro) {
                                PainelErroLocal(
                                    titulo = "Não foi possível guardar o registro",
                                    mensagem = "Não foi possível guardar este exercício. Sua resposta não virou caso novo.",
                                    onTentarDeNovo =
                                        estado.itemPendenteRegistro?.let {
                                            { vm.tentarSalvarNovamente() }
                                        },
                                    onDispensar = vm::dispensarErroRegistro,
                                )
                            }
                            BotaoContorno(
                                onClick = vm::fecharExercicio,
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Outro exercício") }
                        }
                    }
                }
            }
        }
    }
    if (confirmarSaida && estado.temRascunhoPendente) {
        DialogoRascunhoPendente(
            titulo = "Sair sem enviar a resposta?",
            mensagem = "Você começou a escrever sua resposta neste exercício. Se sair agora, o rascunho será perdido.",
            onDescartarEContinuar = {
                confirmarSaida = false
                vm.fecharExercicio()
            },
            onContinuarEditando = { confirmarSaida = false },
            rotuloDescartar = "Descartar e sair",
        )
    }
}
