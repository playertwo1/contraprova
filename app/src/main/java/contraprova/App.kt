package contraprova

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import contraprova.config.TelaConfiguracoes
import contraprova.conta.TelaConta
import contraprova.diagnostico.TelaTesteIa
import contraprova.ia.EstadoConta

private enum class Rota { INICIO, CONTA, CONFIGURACOES, TESTE_IA }

@Composable
fun App() {
    MaterialTheme {
        var conectada by remember { mutableStateOf(Dependencias.conta.estado() != EstadoConta.DESCONECTADA) }
        var rota by remember(conectada) { mutableStateOf(if (conectada) Rota.INICIO else Rota.CONTA) }
        val voltarInicio = { rota = Rota.INICIO }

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
            Rota.INICIO -> {
                BackHandler(enabled = true) { }
                Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text("Início", style = MaterialTheme.typography.headlineMedium)
                    Button(onClick = { rota = Rota.TESTE_IA }) { Text("Testar IA") }
                    Button(onClick = { rota = Rota.CONFIGURACOES }) { Text("Configurações") }
                    TextButton(onClick = { rota = Rota.CONTA }) { Text("Conta") }
                }
            }
        }
    }
}
