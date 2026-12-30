package contraprova.caso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.ChipEscolha
import contraprova.ui.Escala
import contraprova.ui.Espacamento
import contraprova.ui.Fileira
import contraprova.ui.Fio
import contraprova.ui.IconesContraprova
import contraprova.ui.IconesDoSistemaSobre
import contraprova.ui.LinhaLigaDesliga
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.PainelErroIa
import contraprova.ui.ParDeBotoes
import contraprova.ui.Raios
import contraprova.ui.Registrando
import contraprova.ui.Tela
import contraprova.ui.Titulo
import contraprova.ui.TituloGrande
import contraprova.ui.TopoTela
import contraprova.ui.archivo

private enum class FolhaNovoCaso {
    NIVEL,
    SETOR,
    SITUACAO,
    CONVERSA,
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TelaNovoCaso(
    gerador: GeradorCaso,
    arquivo: ArquivoCasos,
    onCasoGerado: (Caso) -> Unit,
    onVoltar: () -> Unit,
    onSecundaria: (() -> Unit)? = null,
    modelo: NovoCasoViewModel? = null,
) {
    val vm = modelo ?: viewModel(key = "novo-caso") { NovoCasoViewModel(gerador, arquivo) }
    val estado by vm.estado.collectAsState()
    var folhaAberta by rememberSaveable { mutableStateOf<FolhaNovoCaso?>(null) }

    LaunchedEffect(estado.casoPronto) {
        val pronto = vm.consumirCasoPronto() ?: return@LaunchedEffect
        onCasoGerado(pronto)
    }
    BackHandler {
        when {
            estado.gerando -> vm.cancelar()
            folhaAberta != null -> folhaAberta = null
            else -> onVoltar()
        }
    }

    if (estado.gerando) {
        TelaGerandoCaso(onCancelar = vm::cancelar)
        return
    }

    val tintas = LocalTintas.current
    val estiloFrase =
        Escala.titulo1.copy(
            fontFamily = archivo(400, 90f),
            fontWeight = FontWeight(400),
            fontSize = 30.sp,
            lineHeight = 40.sp,
            letterSpacing = (-0.01).sp,
        )

    Tela(
        cor = tintas.papel,
        corTopo = tintas.papel,
        corRodape = tintas.papel,
        topo = { TopoTela("Novo caso", onVoltar = onVoltar) },
        rodape = {
            if (estado.setorSelecionado == null && !estado.outroSetorAtivo) {
                Fio()
                LinhaLigaDesliga(
                    titulo = "Aceitar setores incomuns",
                    ligado = estado.incluirSetoresIncomuns,
                    onMudar = vm::alternarSetoresIncomuns,
                    apoio = "Já saiu cogumelo, pipa e figurino de teatro.",
                    enabled = !estado.gerando,
                )
            }
            Botao(
                enabled = !estado.gerando,
                modifier = Modifier.fillMaxWidth(),
                onClick = { vm.gerar() },
            ) { Text("Gerar caso") }
        },
    ) {
        val textoNivel = estado.nivel.rotulo().lowercase()
        val textoSetor =
            when {
                estado.outroSetorAtivo && estado.outroSetorTexto.isNotBlank() -> estado.outroSetorTexto.trim()
                estado.outroSetorAtivo -> "outro setor"
                estado.setorSelecionado != null -> estado.setorSelecionado!!
                else -> "qualquer setor"
            }
        val setorEscolhido = estado.outroSetorAtivo || estado.setorSelecionado != null
        val textoSituacao = estado.situacaoCredito?.rotulo()?.lowercase() ?: "qualquer"
        val textoConversa = estado.focoConversa.trim().takeIf(String::isNotBlank) ?: "qualquer assunto"

        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            TrechoTextoFrase("Quero um caso", estiloFrase)
            TrechoSublinhado(
                texto = textoNivel,
                selecionado = true,
                descricao = "Nível: $textoNivel, tocar para trocar",
                onClick = { folhaAberta = FolhaNovoCaso.NIVEL },
            )
            TrechoTextoFrase("de", estiloFrase)
            TrechoSublinhado(
                texto = textoSetor,
                selecionado = setorEscolhido,
                descricao = "Setor: $textoSetor, tocar para trocar",
                onClick = { folhaAberta = FolhaNovoCaso.SETOR },
            )
            TrechoTextoFrase("com crédito", estiloFrase)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TrechoSublinhado(
                    texto = textoSituacao,
                    selecionado = estado.situacaoCredito != null,
                    descricao = "Situação de crédito: $textoSituacao, tocar para trocar",
                    onClick = { folhaAberta = FolhaNovoCaso.SITUACAO },
                )
                TrechoTextoFrase(".", estiloFrase)
            }
            TrechoTextoFrase("Na conversa, quero falar de", estiloFrase)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TrechoSublinhado(
                    texto = textoConversa,
                    selecionado = estado.focoConversa.isNotBlank(),
                    descricao = "Tema da conversa: $textoConversa, tocar para trocar",
                    onClick = { folhaAberta = FolhaNovoCaso.CONVERSA },
                )
                TrechoTextoFrase(".", estiloFrase)
            }
        }

        estado.erro?.let { falha ->
            Box(Modifier.padding(horizontal = MARGEM_TELA, vertical = 12.dp)) {
                PainelErroIa(
                    falha,
                    onTentarDeNovo = { vm.gerar("Não foi possível gerar o caso.") },
                    onSecundaria = onSecundaria,
                )
            }
        }
    }

    folhaAberta?.let { folha ->
        ModalBottomSheet(
            onDismissRequest = { folhaAberta = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = tintas.papel,
            shape = RoundedCornerShape(topStart = Raios.folha, topEnd = Raios.folha),
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = MARGEM_TELA)
                        .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(Espacamento.lg),
            ) {
                when (folha) {
                    FolhaNovoCaso.NIVEL -> {
                        Titulo("Nível de complexidade", estilo = Escala.titulo2)
                        Fileira(entreLinhas = Espacamento.sm) {
                            Nivel.entries.forEach { opcao ->
                                ChipEscolha(
                                    rotulo = opcao.rotulo(),
                                    marcado = estado.nivel == opcao,
                                    onClick = {
                                        vm.escolherNivel(opcao)
                                        folhaAberta = null
                                    },
                                )
                            }
                        }
                    }

                    FolhaNovoCaso.SETOR -> {
                        Titulo("Setor da empresa", estilo = Escala.titulo2)
                        Fileira(entreLinhas = Espacamento.sm) {
                            ChipEscolha(
                                rotulo = "Qualquer setor",
                                marcado = estado.setorSelecionado == null && !estado.outroSetorAtivo,
                                onClick = {
                                    vm.escolherSetor(null)
                                    folhaAberta = null
                                },
                            )
                            SETORES_DIA_A_DIA.forEach { setor ->
                                ChipEscolha(
                                    rotulo = setor.replaceFirstChar { it.uppercase() },
                                    marcado = !estado.outroSetorAtivo && estado.setorSelecionado == setor,
                                    onClick = {
                                        vm.escolherSetor(setor)
                                        folhaAberta = null
                                    },
                                )
                            }
                            ChipEscolha(
                                rotulo = "Outro setor",
                                marcado = estado.outroSetorAtivo,
                                onClick = { vm.ativarOutroSetor() },
                            )
                        }
                        if (estado.outroSetorAtivo) {
                            OutlinedTextField(
                                value = estado.outroSetorTexto,
                                onValueChange = vm::editarOutroSetor,
                                label = { Text("Qual setor você quer treinar?") },
                                placeholder = { Text("Ex.: Instaladora de energia solar") },
                                singleLine = true,
                                shape = RoundedCornerShape(Raios.campo),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Botao(onClick = { folhaAberta = null }, modifier = Modifier.fillMaxWidth()) {
                                Text("Pronto")
                            }
                        }
                    }

                    FolhaNovoCaso.SITUACAO -> {
                        Titulo("Situação de crédito", estilo = Escala.titulo2)
                        Fileira(entreLinhas = Espacamento.sm) {
                            ChipEscolha(
                                rotulo = "Qualquer situação",
                                marcado = estado.situacaoCredito == null,
                                onClick = {
                                    vm.escolherSituacaoCredito(null)
                                    folhaAberta = null
                                },
                            )
                            SituacaoCredito.entries.forEach { situacao ->
                                ChipEscolha(
                                    rotulo = situacao.rotulo(),
                                    marcado = estado.situacaoCredito == situacao,
                                    onClick = {
                                        vm.escolherSituacaoCredito(situacao)
                                        folhaAberta = null
                                    },
                                )
                            }
                        }
                    }

                    FolhaNovoCaso.CONVERSA -> {
                        Titulo("Foco da conversa", estilo = Escala.titulo2)
                        OutlinedTextField(
                            value = estado.focoConversa,
                            onValueChange = vm::editarFocoConversa,
                            label = { Text("O que você quer treinar na conversa?") },
                            placeholder = { Text("Ex.: capital de giro, garantias ou prazo de pagamento") },
                            singleLine = true,
                            shape = RoundedCornerShape(Raios.campo),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        ParDeBotoes {
                            BotaoContorno(
                                onClick = {
                                    vm.editarFocoConversa("")
                                    folhaAberta = null
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text("Qualquer assunto") }
                            Botao(
                                onClick = { folhaAberta = null },
                                modifier = Modifier.weight(1f),
                            ) { Text("Pronto") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrechoTextoFrase(
    texto: String,
    estilo: androidx.compose.ui.text.TextStyle,
) = Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
    Text(texto, color = LocalTintas.current.tinta, style = estilo)
}

@Composable
private fun TrechoSublinhado(
    texto: String,
    selecionado: Boolean,
    descricao: String,
    onClick: () -> Unit,
) {
    val tintas = LocalTintas.current
    val corTexto = if (selecionado) tintas.azulTexto else tintas.tinta2
    val peso = if (selecionado) 720 else 400
    Box(
        modifier =
            Modifier
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = descricao }
                .drawBehind {
                    val espessura = 3.dp.toPx()
                    val y = size.height - 6.dp.toPx()
                    drawLine(
                        color = tintas.azulTexto,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = espessura,
                    )
                }.padding(horizontal = 2.dp, vertical = 4.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = texto,
            color = corTexto,
            style =
                Escala.titulo1.copy(
                    fontFamily = archivo(peso, 90f),
                    fontWeight = FontWeight(peso),
                    fontSize = 30.sp,
                    lineHeight = 40.sp,
                    letterSpacing = (-0.01).sp,
                ),
        )
    }
}

@Composable
internal fun TelaGerandoCaso(
    onCancelar: () -> Unit,
    titulo: String = "Escrevendo a empresa e os números",
) {
    val tintas = LocalTintas.current
    BackHandler(onBack = onCancelar)
    Tela(
        cor = tintas.papel,
        corTopo = tintas.papel,
        corRodape = tintas.papel,
        topo = { TopoTela(titulo = null, onVoltar = onCancelar) },
        rodape = {
            BotaoContorno(onClick = onCancelar, modifier = Modifier.fillMaxWidth()) { Text("Cancelar") }
        },
    ) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = 240.dp).padding(vertical = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Registrando(Modifier.size(180.dp))
        }
        TituloGrande(titulo, Modifier.padding(horizontal = MARGEM_TELA))
        Spacer(Modifier.height(22.dp))
        EtapaGeracao("Empresa, pedido e demonstrativos", "criação pela IA")
        EtapaGeracao("Conferir se as contas fecham", "validação local")
        EtapaGeracao("Refazer, se não fecharem", "até 3 vezes")
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun EtapaGeracao(
    titulo: String,
    detalhe: String,
) {
    val tintas = LocalTintas.current
    Column(Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA)) {
        Fio()
        Row(
            Modifier.fillMaxWidth().padding(vertical = 14.dp),
            Arrangement.spacedBy(Espacamento.md),
            Alignment.CenterVertically,
        ) {
            Text(titulo, Modifier.weight(1f), color = tintas.tinta, style = Escala.corpo)
            Text(detalhe, color = tintas.tinta2, style = Escala.apoio)
        }
    }
}

@Composable
fun TelaCasoGerado(
    caso: Caso,
    onAnalisar: () -> Unit,
    onVoltar: () -> Unit,
    onConversar: () -> Unit = {},
) {
    val tintas = LocalTintas.current
    BackHandler(onBack = onVoltar)
    IconesDoSistemaSobre(tintas.papel)

    val resumo =
        buildString {
            append("${caso.empresa.cidadeUf}, desde ${caso.empresa.fundadaEm}, ${caso.empresa.funcionarios} funcionários. ")
            append("Pede ${formatarReais(caso.pedido.valor)} em ${caso.pedido.prazoMeses} meses.")
            if (caso.incomum) append(" Setor incomum.")
        }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(tintas.vermelho)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        val compacto = maxHeight < 520.dp
        val modScroll = if (compacto) Modifier.verticalScroll(rememberScrollState()) else Modifier
        Column(Modifier.fillMaxSize().then(modScroll)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(tintas.papel)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
            ) {
                TopoTela(
                    titulo = null,
                    onVoltar = onVoltar,
                    iconeVoltar = IconesContraprova.Fechar,
                    descricaoVoltar = "Fechar",
                )
                Row(
                    Modifier.fillMaxWidth().padding(start = 6.dp, end = MARGEM_TELA, bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CapaCaso(caso, lado = 160.dp, decorativa = true)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            caso.empresa.nomeFantasia,
                            modifier = Modifier.semantics { heading() },
                            color = tintas.tinta,
                            style = Escala.titulo2.copy(fontSize = 31.sp, lineHeight = 33.sp),
                        )
                        Text(resumo, color = tintas.tinta2, style = Escala.corpo)
                    }
                }
            }

            val modBloco = if (compacto) Modifier.fillMaxWidth().heightIn(min = 168.dp) else Modifier.fillMaxWidth().weight(1f)
            BlocoAcaoCasoGerado(
                titulo = "Analisar",
                descricao = "Ler o dossiê, investigar e decidir o crédito.",
                corFundo = tintas.azul,
                corTexto = tintas.sobreAzul,
                onClick = onAnalisar,
                modifier = modBloco,
            )
            BlocoAcaoCasoGerado(
                titulo = "Conversar",
                descricao = "Atender o dono e descobrir o que ele não contou.",
                corFundo = tintas.vermelho,
                corTexto = tintas.sobreVermelho,
                onClick = onConversar,
                modifier =
                    modBloco.windowInsetsPadding(
                        WindowInsets.navigationBars.only(WindowInsetsSides.Bottom),
                    ),
            )
        }
    }
}

@Composable
private fun BlocoAcaoCasoGerado(
    titulo: String,
    descricao: String,
    corFundo: androidx.compose.ui.graphics.Color,
    corTexto: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .background(corFundo)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = MARGEM_TELA, vertical = 20.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            titulo,
            color = corTexto,
            style = Escala.titulo1.copy(fontSize = 44.sp, lineHeight = 46.sp),
        )
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth(),
            Arrangement.spacedBy(20.dp),
            Alignment.Bottom,
        ) {
            Text(descricao, Modifier.weight(1f), color = corTexto, style = Escala.corpo)
            Icon(IconesContraprova.SetaDireita, contentDescription = null, tint = corTexto)
        }
    }
}

internal fun Nivel.rotulo(): String =
    when (this) {
        Nivel.INICIANTE -> "Iniciante"
        Nivel.INTERMEDIARIO -> "Intermediário"
        Nivel.AVANCADO -> "Avançado"
    }

internal fun SituacaoCredito.rotulo(): String =
    when (this) {
        SituacaoCredito.SAUDAVEL -> "Saudável"
        SituacaoCredito.LIMITROFE -> "Limítrofe"
        SituacaoCredito.FRAGIL -> "Frágil"
    }
