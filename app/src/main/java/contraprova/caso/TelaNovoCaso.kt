package contraprova.caso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.ui.PainelErroIa

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelaNovoCaso(
    gerador: GeradorCaso,
    arquivo: ArquivoCasos,
    onCasoGerado: (Caso) -> Unit,
    onVoltar: () -> Unit,
    onSecundaria: (() -> Unit)? = null,
) {
    val fabrica = remember(gerador, arquivo) { NovoCasoViewModel.Factory(gerador, arquivo) }
    val modelo = viewModel<NovoCasoViewModel>(key = "novo-caso", factory = fabrica)
    val estado by modelo.estado.collectAsState()
    LaunchedEffect(estado.casoPronto) {
        val pronto = modelo.consumirCasoPronto() ?: return@LaunchedEffect
        onCasoGerado(pronto)
    }
    BackHandler(onBack = { if (estado.gerando) modelo.cancelar() else onVoltar() })

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(
                rememberScrollState(),
            ).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TextButton(
            onClick =
                if (estado.gerando) {
                    (
                        {
                            modelo.cancelar()
                        }
                    )
                } else {
                    onVoltar
                },
        ) { Text("←  Voltar") }
        Text(
            "Novo caso",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            "Nível de complexidade",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Nivel.entries.forEach { opcao ->
                FilterChip(
                    selected = estado.nivel == opcao,
                    onClick = { modelo.escolherNivel(opcao) },
                    label = { Text(opcao.rotulo()) },
                    enabled = !estado.gerando,
                )
            }
        }
        Text(
            "Setor da empresa (opcional)",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FilterChip(
                selected = estado.setorSelecionado == null && !estado.outroSetorAtivo,
                onClick = { modelo.escolherSetor(null) },
                label = { Text("Aleatório") },
                enabled = !estado.gerando,
            )
            SETORES_DIA_A_DIA.forEach { setor ->
                FilterChip(
                    selected = !estado.outroSetorAtivo && estado.setorSelecionado == setor,
                    onClick = { modelo.escolherSetor(setor) },
                    label = { Text(setor.replaceFirstChar { it.uppercase() }) },
                    enabled = !estado.gerando,
                )
            }
            FilterChip(
                selected = estado.outroSetorAtivo,
                onClick = { modelo.ativarOutroSetor() },
                label = { Text("Outro setor") },
                enabled = !estado.gerando,
            )
        }
        if (estado.outroSetorAtivo) {
            OutlinedTextField(
                value = estado.outroSetorTexto,
                onValueChange = modelo::editarOutroSetor,
                label = { Text("Qual setor você quer treinar?") },
                placeholder = { Text("Ex.: Instaladora de energia solar") },
                singleLine = true,
                enabled = !estado.gerando,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (estado.setorSelecionado == null && !estado.outroSetorAtivo) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        "Incluir setores incomuns",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        "Permite sortear negócios fora do comum para ampliar o repertório.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = estado.incluirSetoresIncomuns,
                    onCheckedChange = modelo::alternarSetoresIncomuns,
                    enabled = !estado.gerando,
                )
            }
        }
        Text(
            "Situação de crédito (opcional)",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FilterChip(
                selected = estado.situacaoCredito == null,
                onClick = { modelo.escolherSituacaoCredito(null) },
                label = { Text("Aleatória") },
                enabled = !estado.gerando,
            )
            SituacaoCredito.entries.forEach { situacao ->
                FilterChip(
                    selected = estado.situacaoCredito == situacao,
                    onClick = { modelo.escolherSituacaoCredito(situacao) },
                    label = { Text(situacao.rotulo()) },
                    enabled = !estado.gerando,
                )
            }
        }
        OutlinedTextField(
            value = estado.focoConversa,
            onValueChange = modelo::editarFocoConversa,
            label = { Text("Foco da conversa (opcional)") },
            placeholder = { Text("Ex.: capital de giro, garantias ou prazo de pagamento") },
            singleLine = true,
            enabled = !estado.gerando,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            enabled = !estado.gerando,
            modifier = Modifier.fillMaxWidth(),
            onClick = { modelo.gerar() },
        ) { Text("Gerar caso") }
        if (estado.gerando) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text("Gerando empresa…", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Criando empresa fictícia, demonstrativos e fatos ocultos… validando se os números fecham.",
                    )
                    OutlinedButton(onClick = { modelo.cancelar() }) { Text("Cancelar") }
                }
            }
        }
        estado.erro?.let { falha ->
            PainelErroIa(
                falha,
                onTentarDeNovo = { modelo.gerar("Não foi possível gerar o caso.") },
                onSecundaria = onSecundaria,
            )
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
    BackHandler(onBack = onVoltar)
    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(
                rememberScrollState(),
            ).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TextButton(onClick = onVoltar) { Text("←  Voltar") }
        Text("Caso pronto", style = MaterialTheme.typography.headlineMedium)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Empresa gerada", color = MaterialTheme.colorScheme.primary)
                Text(caso.empresa.nomeFantasia, style = MaterialTheme.typography.titleLarge)
                Text("${caso.empresa.setor} · ${caso.empresa.cidadeUf}")
                Text(
                    "${caso.empresa.funcionarios} funcionários · fundada em ${caso.empresa.fundadaEm}",
                )
                Text(
                    "Pede ${formatarReais(
                        caso.pedido.valor,
                    )} para ${caso.pedido.finalidade.lowercase()} · prazo de ${caso.pedido.prazoMeses} meses",
                )
                if (caso.incomum) Text("Setor incomum", color = MaterialTheme.colorScheme.primary)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Analisar", style = MaterialTheme.typography.titleLarge)
                Text("Examine o dossiê e avalie a solicitação de crédito.")
                Button(onClick = onAnalisar, modifier = Modifier.fillMaxWidth()) {
                    Text("Analisar")
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Conversar com o cliente", style = MaterialTheme.typography.titleLarge)
                Text("Treine a conversa com o cliente virtual deste caso.")
                OutlinedButton(onClick = onConversar, modifier = Modifier.fillMaxWidth()) {
                    Text("Conversar com o cliente")
                }
            }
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
