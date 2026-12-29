package contraprova.caso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoVoltarPadrao
import contraprova.ui.Cartao
import contraprova.ui.ChipEscolha
import contraprova.ui.Espacamento
import contraprova.ui.Fileira
import contraprova.ui.LinhaLigaDesliga
import contraprova.ui.PainelErroIa
import contraprova.ui.Registrando
import contraprova.ui.Secao
import contraprova.ui.Titulo
import contraprova.ui.pagina

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelaNovoCaso(
    gerador: GeradorCaso,
    arquivo: ArquivoCasos,
    onCasoGerado: (Caso) -> Unit,
    onVoltar: () -> Unit,
    onSecundaria: (() -> Unit)? = null,
) {
    val modelo = viewModel(key = "novo-caso") { NovoCasoViewModel(gerador, arquivo) }
    val estado by modelo.estado.collectAsState()
    LaunchedEffect(estado.casoPronto) {
        val pronto = modelo.consumirCasoPronto() ?: return@LaunchedEffect
        onCasoGerado(pronto)
    }
    BackHandler(onBack = { if (estado.gerando) modelo.cancelar() else onVoltar() })

    Column(
        Modifier.pagina(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BotaoVoltarPadrao(
            onClick = if (estado.gerando) modelo::cancelar else onVoltar,
        )
        Titulo("Novo caso")
        Secao("Nível de complexidade")
        Fileira(entreLinhas = Espacamento.xs) {
            Nivel.entries.forEach { opcao ->
                ChipEscolha(opcao.rotulo(), estado.nivel == opcao, { modelo.escolherNivel(opcao) }, enabled = !estado.gerando)
            }
        }
        Secao("Setor da empresa (opcional)")
        Fileira(entreLinhas = Espacamento.xs) {
            ChipEscolha(
                "Aleatório",
                estado.setorSelecionado == null && !estado.outroSetorAtivo,
                { modelo.escolherSetor(null) },
                enabled = !estado.gerando,
            )
            SETORES_DIA_A_DIA.forEach { setor ->
                ChipEscolha(
                    setor.replaceFirstChar { it.uppercase() },
                    !estado.outroSetorAtivo && estado.setorSelecionado == setor,
                    { modelo.escolherSetor(setor) },
                    enabled = !estado.gerando,
                )
            }
            ChipEscolha("Outro setor", estado.outroSetorAtivo, { modelo.ativarOutroSetor() }, enabled = !estado.gerando)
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
            LinhaLigaDesliga(
                titulo = "Incluir setores incomuns",
                ligado = estado.incluirSetoresIncomuns,
                onMudar = modelo::alternarSetoresIncomuns,
                apoio = "Permite sortear negócios fora do comum para ampliar o repertório.",
                enabled = !estado.gerando,
            )
        }
        Secao("Situação de crédito (opcional)")
        Fileira(entreLinhas = Espacamento.xs) {
            ChipEscolha("Aleatória", estado.situacaoCredito == null, { modelo.escolherSituacaoCredito(null) }, enabled = !estado.gerando)
            SituacaoCredito.entries.forEach { situacao ->
                ChipEscolha(
                    situacao.rotulo(),
                    estado.situacaoCredito == situacao,
                    { modelo.escolherSituacaoCredito(situacao) },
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
        Botao(
            enabled = !estado.gerando,
            modifier = Modifier.fillMaxWidth(),
            onClick = { modelo.gerar() },
        ) { Text("Gerar caso") }
        if (estado.gerando) {
            Cartao(recuo = 20.dp, espaco = 12.dp) {
                Registrando(Modifier.size(40.dp))
                Text("Gerando empresa…", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Criando empresa fictícia, demonstrativos e fatos ocultos… validando se os números fecham.",
                )
                BotaoContorno(onClick = { modelo.cancelar() }) { Text("Cancelar") }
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
        Modifier.pagina(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BotaoVoltarPadrao(onClick = onVoltar)
        Text("Caso pronto", style = MaterialTheme.typography.headlineMedium)
        Cartao(recuo = 20.dp, espaco = 10.dp) {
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
        Cartao(recuo = 20.dp, espaco = 12.dp) {
            Text("Analisar", style = MaterialTheme.typography.titleLarge)
            Text("Examine o dossiê e avalie a solicitação de crédito.")
            Botao(onClick = onAnalisar, modifier = Modifier.fillMaxWidth()) {
                Text("Analisar")
            }
        }
        Cartao(recuo = 20.dp, espaco = 12.dp) {
            Text("Conversar com o cliente", style = MaterialTheme.typography.titleLarge)
            Text("Treine a conversa com o cliente virtual deste caso.")
            BotaoContorno(onClick = onConversar, modifier = Modifier.fillMaxWidth()) {
                Text("Conversar com o cliente")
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
