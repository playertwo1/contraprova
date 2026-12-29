package contraprova.analise

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import contraprova.caso.Caso
import contraprova.caso.FolhaDossieAnalise
import contraprova.ui.Apoio
import contraprova.ui.Botao
import contraprova.ui.BotaoTexto
import contraprova.ui.Cartao
import contraprova.ui.ChipEscolha
import contraprova.ui.DialogoRascunhoPendente
import contraprova.ui.EstadoCarregamento
import contraprova.ui.Fileira
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalCoresContraprova
import contraprova.ui.PainelErroIa
import contraprova.ui.Secao
import contraprova.ui.Titulo

@OptIn(ExperimentalLayoutApi::class)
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
    modelo: AnaliseViewModel,
) {
    val foco = LocalFocusManager.current
    val estadoAnalise by modelo.estado.collectAsState()
    val contraprova = estadoAnalise.sessao.contraprova ?: sessao.contraprova
    val carregando = estadoAnalise.carregandoContraprova
    val erro = estadoAnalise.erroContraprova
    var folhaDossie by rememberSaveable(sessao.id) { mutableStateOf(false) }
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
    var rascunhoCondicao by rememberSaveable(sessao.id) { mutableStateOf("") }
    var confirmarRascunhoCondicao by rememberSaveable(sessao.id) { mutableStateOf(false) }
    var confirmarSaida by rememberSaveable(sessao.id) { mutableStateOf(false) }
    val decisao =
        Decisao(
            opcaoDecisaoNome.takeIf(String::isNotEmpty)?.let(OpcaoDecisao::valueOf),
            justificativaNova,
            condicoesNovas,
            confiancaNova,
        )
    val temRascunho =
        temRascunhoContraprova(
            sessao = sessao,
            escolha = escolha,
            argumento = argumento,
            naoTinhaPensado = naoTinhaPensado,
            decisaoRevisada = decisao,
            rascunhoCondicao = rascunhoCondicao,
        )
    val statusSalvamento =
        statusSalvamentoContraprova(
            salvando = estadoAnalise.salvando,
            erroRecuperacao = estadoAnalise.erroRecuperacao,
            erro = estadoAnalise.erro,
            temRascunho = temRascunho,
        )
    val statusComErro = estadoAnalise.erro != null || estadoAnalise.erroRecuperacao != null

    fun gerar() = modelo.gerarContraprova(caso, contraditor)

    fun cancelarGeracao() = modelo.cancelarContraprova()

    fun enviarResposta(decisaoFinal: Decisao) {
        foco.clearFocus()
        val nova =
            sessao.copy(
                contraprova = contraprova ?: sessao.contraprova,
                etapa = Etapa.RESULTADO,
                resposta =
                    RespostaContraprova(
                        escolha!!,
                        argumento.trim(),
                        if (escolha == Escolha.REVISO) decisaoFinal else null,
                        naoTinhaPensado,
                        System.currentTimeMillis(),
                    ),
                atualizadaEm = System.currentTimeMillis(),
            )
        onResposta(nova)
    }

    LaunchedEffect(sessao.id, contraprova) {
        if (contraprova == null && erro == null && !carregando) {
            gerar()
        }
    }

    fun voltarOuCancelar() {
        when (
            resolverVoltarAnalise(
                Etapa.CONTRAPROVA,
                folhaAberta = folhaDossie,
                iaAtiva = carregando,
            )
        ) {
            AcaoVoltarAnalise.FECHAR_FOLHA -> folhaDossie = false
            AcaoVoltarAnalise.CANCELAR_IA -> cancelarGeracao()
            else ->
                if (temRascunho) {
                    confirmarSaida = true
                } else {
                    onInicio()
                }
        }
    }
    BackHandler { voltarOuCancelar() }

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        CabecalhoEtapaAnalise(
            etapa = Etapa.CONTRAPROVA,
            onVoltar = ::voltarOuCancelar,
            subtitulo = statusSalvamento,
            subtituloErro = statusComErro,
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
            Titulo("Contraprova")
            Text(
                "${caso.empresa.nomeFantasia} · caso fictício",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Cartao(espaco = 6.dp) {
                Apoio("Sua posição · ${sessao.decisao.confianca}%", estilo = MaterialTheme.typography.labelLarge)
                Text(
                    rotuloDecisao(sessao.decisao),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            if (carregando) {
                EstadoCarregamento(
                    mensagem = "Preparando a contraprova…",
                    modifier = Modifier.fillMaxWidth(),
                )
                BotaoTexto(onClick = ::cancelarGeracao) { Text("Cancelar") }
            }
            erro?.let { PainelErroIa(it, onTentarDeNovo = ::gerar, onSecundaria = onSecundaria) }
            contraprova?.let { cp ->
                Cartao(cor = MaterialTheme.colorScheme.primaryContainer, recuo = 18.dp, espaco = 12.dp) {
                    Text(
                        "Tese oposta",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(cp.teseOposta)
                    cp.argumentos.forEachIndexed { i, texto -> Text("${i + 1}. $texto") }
                }
                Cartao(cor = LocalCoresContraprova.current.successContainer, recuo = 18.dp) {
                    Text(
                        "Fato novo",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(cp.fatoNovo)
                }
                Surface(
                    shape = ButtonDefaults.outlinedShape,
                    border = ButtonDefaults.outlinedButtonBorder(enabled = true),
                    color =
                        if (naoTinhaPensado) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                    contentColor =
                        if (naoTinhaPensado) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(ButtonDefaults.outlinedShape)
                            .toggleable(
                                value = naoTinhaPensado,
                                role = Role.Checkbox,
                                onValueChange = { naoTinhaPensado = it },
                            ),
                ) {
                    Row(
                        modifier = Modifier.padding(ButtonDefaults.ContentPadding),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (naoTinhaPensado) {
                            Icon(
                                imageVector = IconesContraprova.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Text(
                            "Não tinha pensado nisso",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
                Titulo("Como você responde?", estilo = MaterialTheme.typography.titleLarge)
                Fileira(Modifier.fillMaxWidth()) {
                    val sustentoSelecionado = escolha == Escolha.SUSTENTO
                    ChipEscolha("Sustento", sustentoSelecionado, { escolha = Escolha.SUSTENTO })
                    val revisoSelecionado = escolha == Escolha.REVISO
                    ChipEscolha("Reviso", revisoSelecionado, { escolha = Escolha.REVISO })
                }
                OutlinedTextField(argumento, {
                    argumento = it
                }, modifier = Modifier.fillMaxWidth(), minLines = 3, label = {
                    Text("Seu argumento (mínimo 30 caracteres)")
                })
                if (escolha == Escolha.REVISO) {
                    Secao("Nova decisão")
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
                        condicaoRascunho = rascunhoCondicao,
                        onCondicaoRascunho = { rascunhoCondicao = it },
                    )
                }
                Botao(
                    enabled = podeEnviarResposta(escolha, argumento, decisao),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val temRascunho =
                            escolha == Escolha.REVISO &&
                                decisao.opcao == OpcaoDecisao.APROVAR_COM_CONDICOES &&
                                rascunhoCondicao.isNotBlank()
                        if (temRascunho) {
                            confirmarRascunhoCondicao = true
                        } else {
                            enviarResposta(decisao)
                        }
                    },
                ) { Text("Enviar resposta") }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
    if (confirmarRascunhoCondicao) {
        DialogoRascunhoPendente(
            titulo = "Condição ainda não adicionada",
            mensagem = "Você digitou uma condição que ainda não foi adicionada à lista. Deseja salvá-la antes de continuar?",
            onSalvarEContinuar = {
                confirmarRascunhoCondicao = false
                val texto = rascunhoCondicao.trim()
                val novas = condicoesNovas + texto
                condicoesNovas = novas
                rascunhoCondicao = ""
                enviarResposta(decisao.copy(condicoes = novas))
            },
            onDescartarEContinuar = {
                confirmarRascunhoCondicao = false
                rascunhoCondicao = ""
                enviarResposta(decisao)
            },
            onContinuarEditando = { confirmarRascunhoCondicao = false },
        )
    }
    if (confirmarSaida) {
        DialogoRascunhoPendente(
            titulo = "Sair sem enviar a resposta?",
            mensagem = "Você começou a escrever sua resposta à contraprova. Se sair agora, o rascunho será perdido.",
            onDescartarEContinuar = {
                confirmarSaida = false
                onInicio()
            },
            onContinuarEditando = { confirmarSaida = false },
            rotuloDescartar = "Descartar e sair",
        )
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
