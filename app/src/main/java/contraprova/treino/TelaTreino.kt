package contraprova.treino

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.caso.CasoReferencia
import contraprova.caso.GeradorCaso
import contraprova.caso.GeradorCasoIa
import contraprova.caso.Nivel
import contraprova.caso.TelaGerandoCaso
import contraprova.caso.rotulo
import contraprova.ui.BlocoTinta
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoTexto
import contraprova.ui.Cartao
import contraprova.ui.ChipEscolha
import contraprova.ui.DialogoRascunhoPendente
import contraprova.ui.Escala
import contraprova.ui.Espacamento
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.Fileira
import contraprova.ui.Fio
import contraprova.ui.IconesContraprova
import contraprova.ui.LinhaIr
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.PainelErroIa
import contraprova.ui.PainelErroLocal
import contraprova.ui.Raios
import contraprova.ui.Tela
import contraprova.ui.Titulo
import contraprova.ui.TituloGrande
import contraprova.ui.TopoTela
import contraprova.ui.archivo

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
        Fileira {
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
    onExercicios: (TipoExercicioRapido) -> Unit,
    onVoltar: () -> Unit,
    onAbrirAjustes: (() -> Unit)? = null,
    onCasosProntos: (() -> Unit)? = null,
    onAntesDeGerar: (Nivel) -> Boolean = { true },
    nivelGeracaoAutomatica: Nivel? = null,
    onGeracaoAutomaticaIniciada: () -> Unit = {},
    modelo: TreinoViewModel? = null,
) {
    val vm = modelo ?: viewModel(key = "treino") { TreinoViewModel(gerador, arquivo) }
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

    if (estado.gerando) {
        TelaGerandoCaso(onCancelar = vm::cancelar)
        return
    }

    val tintas = LocalTintas.current
    Tela(
        cor = tintas.bandeja,
        corTopo = tintas.bandeja,
        corRodape = tintas.papel,
        topo = { TopoTela("Treino de hoje", onVoltar = onVoltar) },
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA)) {
            Spacer(Modifier.height(8.dp))
            TituloGrande(recomendacao.competencia.rotulo)
            Spacer(Modifier.height(14.dp))
            var contaAberta by rememberSaveable { mutableStateOf(false) }
            Text(if (contaAberta) recomendacao.justificativa else recomendacao.resumo, color = tintas.tinta, style = Escala.corpo)
            if (recomendacao.resumo != recomendacao.justificativa) {
                BotaoTexto({ contaAberta = !contaAberta }, contentPadding = PaddingValues(vertical = 8.dp)) {
                    Text(if (contaAberta) "Mostrar menos" else "Por que este treino")
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(
                "Nível",
                color = tintas.tinta,
                style = Escala.apoio.copy(fontFamily = archivo(640), fontWeight = FontWeight(640), fontSize = 16.sp),
            )
            Spacer(Modifier.height(10.dp))
            Fileira(entreLinhas = Espacamento.xs) {
                Nivel.entries.forEach { opcao ->
                    ChipEscolha(opcao.rotulo(), estado.nivel == opcao, { vm.escolherNivel(opcao) }, enabled = !estado.gerando)
                }
            }
            Spacer(Modifier.height(22.dp))
            Botao(
                enabled = !estado.gerando,
                modifier = Modifier.fillMaxWidth(),
                onClick = { solicitarGeracao() },
            ) { Text("Gerar caso para este treino") }
            estado.erro?.let {
                Spacer(Modifier.height(16.dp))
                PainelErroIa(
                    it,
                    onTentarDeNovo = { solicitarGeracao() },
                    onSecundaria = onAbrirAjustes,
                    onCasosProntos = onCasosProntos,
                )
            }
        }

        Spacer(Modifier.height(28.dp))

        Column(
            Modifier
                .fillMaxWidth()
                .background(tintas.papel),
        ) {
            Text(
                "Ou em 5 minutos",
                Modifier
                    .padding(start = MARGEM_TELA, end = MARGEM_TELA, top = 18.dp, bottom = 10.dp)
                    .semantics { heading() },
                color = tintas.tinta,
                style = Escala.titulo3,
            )
            TipoExercicioRapido.entries.forEachIndexed { indice, tipo ->
                LinhaIr(
                    titulo = tipo.rotulo,
                    onClick = { if (!estado.gerando) onExercicios(tipo) },
                    fio = indice > 0,
                )
            }
            Fio()
            Row(
                Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                BotaoTexto(
                    onClick = onLivre,
                    enabled = !estado.gerando,
                    cor = tintas.tinta,
                ) { Text("Treino livre") }
            }
        }
    }
}

@Composable
fun TelaExerciciosRapidos(
    registro: RegistroTreino,
    onVoltar: () -> Unit,
    carregar: (suspend () -> List<CasoReferencia>)? = null,
    modelo: ExerciciosRapidosViewModel? = null,
    tipoInicial: TipoExercicioRapido? = null,
    aoAbrirTipoInicial: () -> Unit = {},
) {
    val contexto = LocalContext.current
    val vm =
        modelo ?: viewModel(key = "exercicios-rapidos") {
            ExerciciosRapidosViewModel(registro, carregar ?: { carregarCasosReferenciaAssets(contexto) })
        }
    val estado by vm.estado.collectAsState()
    var confirmarSaida by rememberSaveable { mutableStateOf(false) }
    val bibliotecaPronta = estado.estadoBiblioteca is EstadoTela.Sucesso
    LaunchedEffect(tipoInicial, bibliotecaPronta) {
        if (tipoInicial == null || !bibliotecaPronta) return@LaunchedEffect
        if (estado.tipoAberto == null) vm.abrirExercicio(tipoInicial)
        aoAbrirTipoInicial()
    }

    fun aoVoltar() {
        when {
            estado.temRascunhoPendente -> confirmarSaida = true
            estado.tipoAberto != null -> vm.fecharExercicio()
            else -> onVoltar()
        }
    }

    BackHandler(onBack = ::aoVoltar)
    val tintas = LocalTintas.current
    val bibliotecaEstado = estado.estadoBiblioteca
    val atual = estado.exercicio

    Tela(
        cor = tintas.papel,
        corTopo = tintas.papel,
        corRodape = tintas.papel,
        topo = {
            if (estado.tipoAberto == null) {
                TopoTela(
                    titulo = "Exercícios rápidos",
                    subtitulo = "Cerca de 5 minutos · não entram na meta",
                    onVoltar = ::aoVoltar,
                )
            } else {
                TopoTela(
                    titulo = atual?.tipo?.rotulo ?: estado.tipoAberto?.rotulo,
                    subtitulo = atual?.let { "${it.minutos} minutos · caso fictício da biblioteca" },
                    onVoltar = ::aoVoltar,
                )
            }
        },
        rodape =
            if (bibliotecaEstado is EstadoTela.Sucesso && estado.tipoAberto != null && atual != null) {
                {
                    if (!estado.enviado) {
                        Botao(
                            onClick = vm::enviarResposta,
                            enabled = estado.resposta.isNotBlank() && !estado.salvandoRegistro,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Ver uma leitura possível") }
                    } else {
                        BotaoContorno(
                            onClick = vm::fecharExercicio,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Outro exercício") }
                    }
                }
            } else {
                null
            },
    ) {
        when (bibliotecaEstado) {
            EstadoTela.Carregando -> {
                EstadoCarregamento(
                    mensagem = "Carregando casos de referência…",
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            is EstadoTela.Erro -> {
                Box(Modifier.padding(horizontal = MARGEM_TELA, vertical = 12.dp)) {
                    PainelErroLocal(
                        titulo = bibliotecaEstado.titulo,
                        mensagem = bibliotecaEstado.mensagem,
                        onTentarDeNovo = vm::recarregarBiblioteca,
                    )
                }
            }

            is EstadoTela.Sucesso -> {
                if (estado.tipoAberto == null) {
                    Text(
                        "Escolha um tipo. O caso é fictício e vem da biblioteca de referência.",
                        Modifier.padding(start = MARGEM_TELA, end = MARGEM_TELA, top = 8.dp, bottom = 12.dp),
                        color = tintas.tinta2,
                        style = Escala.apoio,
                    )
                    TipoExercicioRapido.entries.forEach { tipo ->
                        Fio()
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !estado.abrindoExercicio, role = Role.Button) {
                                    vm.abrirExercicio(tipo)
                                }.heightIn(min = 64.dp)
                                .padding(horizontal = MARGEM_TELA, vertical = 12.dp),
                            Arrangement.spacedBy(14.dp),
                            Alignment.CenterVertically,
                        ) {
                            Text(
                                tipo.rotulo,
                                Modifier.weight(1f),
                                color = if (estado.abrindoExercicio) tintas.tinta2 else tintas.tinta,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Icon(IconesContraprova.SetaDireita, contentDescription = null, Modifier.size(22.dp))
                        }
                    }
                } else if (atual == null) {
                    EstadoCarregamento(
                        mensagem = "Preparando exercício…",
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            atual.enunciado,
                            Modifier.padding(horizontal = MARGEM_TELA),
                            color = tintas.tinta,
                            style = Escala.corpo.copy(fontSize = 17.sp, lineHeight = 24.sp),
                        )
                        if (!estado.enviado) {
                            OutlinedTextField(
                                estado.resposta,
                                vm::editarResposta,
                                label = { Text("Sua resposta") },
                                shape = RoundedCornerShape(Raios.campo),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA),
                                minLines = 3,
                            )
                            Text(
                                "Não conta como sessão da semana.",
                                Modifier.padding(horizontal = MARGEM_TELA),
                                color = tintas.tinta2,
                                style = Escala.apoio,
                            )
                        } else {
                            if (!estado.erroRegistro) {
                                Text(
                                    "Sua resposta ficou só nesta tela. O app guardou o tipo e o caso, sem criar sessão nem caso novo.",
                                    Modifier.padding(horizontal = MARGEM_TELA),
                                    color = tintas.tinta2,
                                    style = Escala.apoio,
                                )
                            }
                            BlocoTinta(tintas.bandeja) {
                                Titulo("Uma leitura possível", estilo = Escala.titulo3)
                                Text(atual.devolutiva, style = Escala.corpo)
                            }
                            if (estado.erroRegistro) {
                                Box(Modifier.padding(horizontal = MARGEM_TELA)) {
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
                            }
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
