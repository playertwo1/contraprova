package contraprova

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import contraprova.config.TelaConfiguracoes
import contraprova.conta.TelaConta
import contraprova.diagnostico.TelaTesteIa
import contraprova.ia.EstadoConta
import contraprova.caso.Caso
import contraprova.caso.TelaDossie
import contraprova.caso.TelaNovoCaso
import contraprova.caso.TelaCasoGerado

private enum class Rota { INICIO, CONTA, CONFIGURACOES, TESTE_IA, NOVO_CASO, CASO_GERADO, DOSSIÊ }

@Composable
fun App() {
    MaterialTheme {
        var conectada by remember { mutableStateOf(Dependencias.conta.estado() != EstadoConta.DESCONECTADA) }
        var rota by remember(conectada) { mutableStateOf(if (conectada) Rota.INICIO else Rota.CONTA) }
        var casoSelecionado by remember { mutableStateOf<Caso?>(null) }
        val voltarInicio: () -> Unit = { rota = Rota.INICIO }

        when (rota) {
            Rota.CONTA -> TelaConta(
                conta = Dependencias.conta,
                onConcluido = {
                    conectada = Dependencias.conta.estado() != EstadoConta.DESCONECTADA
                    rota = if (conectada) Rota.INICIO else Rota.CONTA
                },
                onVoltar = if (conectada) voltarInicio else null,
            )
            Rota.CONFIGURACOES -> TelaConfiguracoes(Dependencias.repositorioConfig, voltarInicio)
            Rota.TESTE_IA -> TelaTesteIa(Dependencias.provedorIa, Dependencias.repositorioConfig, voltarInicio)
            Rota.NOVO_CASO -> TelaNovoCaso(
                Dependencias.geradorCaso,
                Dependencias.arquivoCasos,
                onCasoGerado = { casoSelecionado = it; rota = Rota.CASO_GERADO },
                onVoltar = voltarInicio,
            )
            Rota.CASO_GERADO -> casoSelecionado?.let { caso ->
                TelaCasoGerado(caso, onAnalisar = { rota = Rota.DOSSIÊ }, onVoltar = voltarInicio)
            } ?: run { rota = Rota.INICIO }
            Rota.DOSSIÊ -> casoSelecionado?.let { caso ->
                TelaDossie(caso, Dependencias.arquivoCasos, voltarInicio)
            } ?: run { rota = Rota.INICIO }
            Rota.INICIO -> {
                BackHandler(enabled = true) { }
                var recentes by remember { mutableStateOf<List<Caso>>(emptyList()) }
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    recentes = Dependencias.arquivoCasos.listar()
                }
                Column(
                    Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text("Início", style = MaterialTheme.typography.headlineMedium)
                    Button(onClick = { rota = Rota.NOVO_CASO }, modifier = Modifier.fillMaxWidth()) { Text("Novo caso") }
                    Text("Casos recentes", style = MaterialTheme.typography.titleLarge)
                    if (recentes.isEmpty()) Text("Seus casos gerados aparecerão aqui.")
                    recentes.forEach { caso ->
                        TextButton(onClick = { casoSelecionado = caso; rota = Rota.DOSSIÊ }) {
                            Text("${caso.empresa.nomeFantasia} · ${caso.empresa.setor}")
                        }
                    }
                    Button(onClick = { rota = Rota.TESTE_IA }) { Text("Testar IA") }
                    Button(onClick = { rota = Rota.CONFIGURACOES }) { Text("Configurações") }
                    TextButton(onClick = { rota = Rota.CONTA }) { Text("Conta") }
                }
            }
        }
    }
}
