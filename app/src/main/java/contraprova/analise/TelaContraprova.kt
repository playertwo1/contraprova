package contraprova.analise

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import contraprova.caso.Caso
import contraprova.caso.FolhaDossieAnalise
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.ui.LocalCoresContraprova
import contraprova.ui.PainelErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun TelaContraprova(
    caso: Caso,
    sessao: SessaoAnalise,
    contraditor: Contraditor,
    onSessao: (SessaoAnalise) -> Unit,
    onResposta: (SessaoAnalise) -> Unit,
    onInicio: () -> Unit,
    onSecundaria: (() -> Unit)? = null,
    onAbrirDossieCompleto: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val foco = LocalFocusManager.current
    var contraprova by remember(sessao.id) { mutableStateOf(sessao.contraprova) }
    var carregando by remember(sessao.id) { mutableStateOf(false) }
    var erro by remember(sessao.id) { mutableStateOf<ErroIa?>(null) }
    var pedido by remember(sessao.id) { mutableStateOf<Job?>(null) }
    var geracao by remember(sessao.id) { mutableIntStateOf(0) }
    var folhaDossie by remember { mutableStateOf(false) }
    var escolha by rememberSaveable(sessao.id) {
        mutableStateOf<Escolha?>(sessao.resposta?.escolha)
    }
    var argumento by rememberSaveable(sessao.id) {
        mutableStateOf(sessao.resposta?.argumento.orEmpty())
    }
    var naoTinhaPensado by rememberSaveable(sessao.id) {
        mutableStateOf(
            sessao.resposta?.naoTinhaPensado == true,
        )
    }
    val decisaoInicial = sessao.resposta?.novaDecisao ?: sessao.decisao
    var opcaoDecisaoNome by rememberSaveable(sessao.id) {
        mutableStateOf(decisaoInicial.opcao?.name.orEmpty())
    }
    var justificativaNova by rememberSaveable(sessao.id) {
        mutableStateOf(decisaoInicial.justificativa)
    }
    var condicoesNovas by rememberSaveable(sessao.id) { mutableStateOf(decisaoInicial.condicoes) }
    var confiancaNova by rememberSaveable(sessao.id) { mutableIntStateOf(decisaoInicial.confianca) }
    val decisao =
        Decisao(
            opcaoDecisaoNome.takeIf(String::isNotEmpty)?.let(OpcaoDecisao::valueOf),
            justificativaNova,
            condicoesNovas,
            confiancaNova,
        )

    fun gerar() {
        val minha = ++geracao
        pedido?.cancel()
        carregando = true
        erro = null
        pedido =
            scope.launch {
                try {
                    val gerada = contraditor.gerar(caso, sessao)
                    if (minha != geracao) return@launch
                    contraprova = gerada
                    val atualizada =
                        sessao.copy(
                            contraprova = gerada,
                            atualizadaEm = System.currentTimeMillis(),
                        )
                    onSessao(atualizada)
                } catch (e: CancellationException) {
                    if (minha == geracao &&
                        contraprova == null
                    ) {
                        erro =
                            ErroIa("A contraprova foi cancelada. Tente de novo.", TipoErroIa.OUTRO)
                    }
                    throw e
                } catch (e: ErroIa) {
                    if (minha == geracao) erro = e
                } catch (_: Exception) {
                    if (minha ==
                        geracao
                    ) {
                        erro =
                            ErroIa(
                                "Não foi possível preparar a contraprova. Tente novamente.",
                                TipoErroIa.OUTRO,
                            )
                    }
                } finally {
                    if (minha == geracao) {
                        carregando = false
                        pedido = null
                    }
                }
            }
    }
    LaunchedEffect(sessao.id, contraprova) {
        if (contraprova == null &&
            erro == null &&
            !carregando
        ) {
            gerar()
        }
    }

    fun voltarOuCancelar() {
        when (
            resolverVoltarAnalise(
                Etapa.CONTRAPROVA,
                folhaAberta = folhaDossie,
                iaAtiva =
                    pedido?.isActive == true,
            )
        ) {
            AcaoVoltarAnalise.FECHAR_FOLHA -> folhaDossie = false
            AcaoVoltarAnalise.CANCELAR_IA -> pedido?.cancel()
            else -> onInicio()
        }
    }
    BackHandler { voltarOuCancelar() }

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        CabecalhoEtapaAnalise(
            etapa = Etapa.CONTRAPROVA,
            onVoltar = ::voltarOuCancelar,
            onAbrirDossie = { folhaDossie = true },
        )
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "Contraprova",
                style = MaterialTheme.typography.headlineMedium,
                modifier =
                    Modifier.semantics {
                        heading()
                    },
            )
            Text(
                "${caso.empresa.nomeFantasia} · caso fictício",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Sua posição · ${sessao.decisao.confianca}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        rotuloDecisao(sessao.decisao),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            if (carregando) {
                CircularProgressIndicator()
                Text("Preparando a contraprova…")
                TextButton(onClick = { pedido?.cancel() }) { Text("Cancelar") }
            }
            erro?.let { PainelErroIa(it, onTentarDeNovo = ::gerar, onSecundaria = onSecundaria) }
            contraprova?.let { cp ->
                Card(
                    Modifier.fillMaxWidth(),
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                ) {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            "Tese oposta",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(cp.teseOposta)
                        cp.argumentos.forEachIndexed { i, texto -> Text("${i + 1}. $texto") }
                    }
                }
                Card(
                    Modifier.fillMaxWidth(),
                    colors =
                        CardDefaults.cardColors(
                            containerColor = LocalCoresContraprova.current.successContainer,
                        ),
                ) {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "Fato novo",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(cp.fatoNovo)
                    }
                }
                OutlinedButton(
                    onClick = {
                        naoTinhaPensado = !naoTinhaPensado
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors =
                        ButtonDefaults.outlinedButtonColors(
                            containerColor = if (naoTinhaPensado) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                        ),
                ) {
                    Text(
                        if (naoTinhaPensado) "✓ Não tinha pensado nisso" else "Não tinha pensado nisso",
                    )
                }
                Text(
                    "Como você responde?",
                    style = MaterialTheme.typography.titleLarge,
                    modifier =
                        Modifier.semantics {
                            heading()
                        },
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = escolha == Escolha.SUSTENTO, onClick = {
                        escolha =
                            Escolha.SUSTENTO
                    }, label = { Text("Sustento") })
                    FilterChip(selected = escolha == Escolha.REVISO, onClick = {
                        escolha =
                            Escolha.REVISO
                    }, label = { Text("Reviso") })
                }
                OutlinedTextField(argumento, {
                    argumento = it
                }, modifier = Modifier.fillMaxWidth(), minLines = 3, label = {
                    Text("Seu argumento (mínimo 30 caracteres)")
                })
                if (escolha == Escolha.REVISO) {
                    Text(
                        "Nova decisão",
                        style = MaterialTheme.typography.titleMedium,
                        modifier =
                            Modifier.semantics {
                                heading()
                            },
                    )
                    FormularioDecisao(
                        decisao = decisao,
                        onDecisao = { nova ->
                            opcaoDecisaoNome = nova.opcao?.name.orEmpty()
                            justificativaNova = nova.justificativa
                            condicoesNovas = nova.condicoes
                            confiancaNova = nova.confianca
                        },
                        chaveRascunho = sessao.id,
                        rotuloCondicao = "Nova condição",
                        rotuloConfianca = { "Confiança: $it%" },
                        descricaoConfianca = { "Confiança: $it por cento" },
                    )
                }
                Button(
                    enabled = podeEnviarResposta(escolha, argumento, decisao),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        foco.clearFocus()
                        val nova =
                            sessao.copy(
                                etapa = Etapa.RESULTADO,
                                resposta =
                                    RespostaContraprova(
                                        escolha!!,
                                        argumento.trim(),
                                        if (escolha ==
                                            Escolha.REVISO
                                        ) {
                                            decisao
                                        } else {
                                            null
                                        },
                                        naoTinhaPensado,
                                        System.currentTimeMillis(),
                                    ),
                                atualizadaEm = System.currentTimeMillis(),
                            )
                        onResposta(nova)
                    },
                ) { Text("Enviar resposta") }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
    if (folhaDossie) {
        FolhaDossieAnalise(
            caso = caso,
            onDispensar = { folhaDossie = false },
            onAbrirDossieCompleto =
                onAbrirDossieCompleto?.let { abrir ->
                    {
                        folhaDossie = false
                        abrir()
                    }
                },
        )
    }
}
