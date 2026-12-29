package contraprova.conversa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import contraprova.caso.Caso
import contraprova.caso.ConteudoDossieSomenteLeitura
import contraprova.caso.LinhaContexto
import contraprova.caso.SecaoContexto
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.ui.Apoio
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoTexto
import contraprova.ui.Cartao
import contraprova.ui.Espacamento
import contraprova.ui.Etiqueta
import contraprova.ui.Fileira
import contraprova.ui.LocalAbrirConta
import contraprova.ui.LocalTintas
import contraprova.ui.Registrando
import contraprova.ui.Secao
import contraprova.ui.Titulo
import contraprova.ui.textoErro

internal enum class AbaContextoConversa(
    val rotulo: String,
) {
    DOSSIE("Dossiê"),
    PERSONA("Persona"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FolhaContextoConversa(
    caso: Caso,
    persona: PersonaCliente?,
    aba: AbaContextoConversa,
    onSelecionarAba: (AbaContextoConversa) -> Unit,
    onDispensar: () -> Unit,
) = ModalBottomSheet(onDispensar, containerColor = MaterialTheme.colorScheme.surface) {
    PrimaryTabRow(aba.ordinal, containerColor = MaterialTheme.colorScheme.surface) {
        AbaContextoConversa.entries.forEach { opcao ->
            Tab(opcao == aba, { onSelecionarAba(opcao) }, text = { Text(opcao.rotulo) })
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = Espacamento.lg, top = Espacamento.lg, end = Espacamento.lg, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(Espacamento.lg),
    ) {
        when (aba) {
            AbaContextoConversa.DOSSIE -> ConteudoDossieSomenteLeitura(caso)
            AbaContextoConversa.PERSONA -> ConteudoPersonaConversa(persona)
        }
    }
}

@Composable
private fun ConteudoPersonaConversa(persona: PersonaCliente?) {
    if (persona == null) return Apoio("Persona ainda não disponível.")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(persona.nome, style = MaterialTheme.typography.titleLarge)
        Apoio("${persona.idade} anos · ${persona.cargo}")
        LinhaContexto("Temperamento", persona.temperamento)
        LinhaContexto("Estilo de fala", persona.estiloFala, divisoria = false)
        listOf(
            "Prioridades" to persona.prioridades,
            "O que irrita" to persona.irritaCom,
            "Objeções esperadas" to persona.objecoes,
        ).forEach { (titulo, itens) ->
            SecaoContexto(titulo) {
                Column(Modifier.padding(Espacamento.md), verticalArrangement = Arrangement.spacedBy(Espacamento.xs)) {
                    if (itens.isEmpty()) Apoio("Nenhum item registrado")
                    itens.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FolhaDicaTreinador(
    estado: EstadoTelaConversa,
    onAplicarDica: (String) -> Unit,
    onSolicitarDicaIa: () -> Unit,
    onCancelarDicaIa: () -> Unit,
    onSecundaria: (() -> Unit)?,
    onDispensar: () -> Unit,
) {
    val dicaLocal = estado.dicaLocal ?: return
    ModalBottomSheet(
        onDismissRequest = onDispensar,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = Espacamento.xl, end = Espacamento.xl, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(Espacamento.md),
        ) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Titulo("Dica do treinador", estilo = MaterialTheme.typography.titleLarge)
                if (estado.sessao.dicasUsadas > 0) Etiqueta(formatarContagemDicas(estado.sessao.dicasUsadas))
            }
            Column {
                Text("Foco sugerido", style = MaterialTheme.typography.labelLarge)
                Text(dicaLocal.foco, style = MaterialTheme.typography.bodyLarge)
            }
            Apoio("Sugestões rápidas (offline)", estilo = MaterialTheme.typography.labelMedium)
            dicaLocal.sugestoes.forEach { FalaSugerida(it) { onAplicarDica(it) } }

            HorizontalDivider()

            Secao("Sugestão contextual da IA")
            estado.erroDicaIa?.let { ErroDicaIa(it, onSolicitarDicaIa, onSecundaria) }
            when {
                estado.carregandoDicaIa ->
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Espacamento.md), Alignment.CenterVertically) {
                        Registrando(Modifier.size(28.dp))
                        Apoio("Gerando sugestão contextual…", Modifier.weight(1f))
                        BotaoTexto(onCancelarDicaIa) { Text("Cancelar") }
                    }
                estado.dicaIa != null -> SugestaoEditavel(estado.dicaIa, onAplicarDica)
                else -> {
                    Apoio(
                        "Receba uma justificativa tática e uma sugestão de fala editável para o turno atual. A IA só é chamada quando você pedir.",
                        estilo = MaterialTheme.typography.bodySmall,
                    )
                    BotaoContorno(onSolicitarDicaIa, Modifier.fillMaxWidth()) { Text("Sugestão da IA") }
                }
            }
        }
    }
}

/** Fala pronta, já no formato do balão de quem treina: um toque leva para o campo. */
@Composable
private fun FalaSugerida(
    texto: String,
    onClick: () -> Unit,
) {
    val tintas = LocalTintas.current
    Surface(onClick, Modifier.fillMaxWidth().padding(start = 32.dp), shape = FORMA_GERENTE, color = tintas.azulClaro, contentColor = tintas.tinta) {
        Text(
            texto,
            Modifier.padding(horizontal = Espacamento.lg, vertical = Espacamento.md),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun SugestaoEditavel(
    dica: DicaIaConversa,
    onAplicar: (String) -> Unit,
) {
    var rascunho by remember(dica.sugestaoFala) { mutableStateOf(dica.sugestaoFala) }
    Apoio(dica.justificativa)
    OutlinedTextField(
        value = rascunho,
        onValueChange = { rascunho = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Sugestão editável") },
        minLines = 2,
    )
    Botao({ onAplicar(rascunho) }, Modifier.fillMaxWidth(), enabled = rascunho.isNotBlank()) { Text("Usar na minha fala") }
}

@Composable
private fun ErroDicaIa(
    falha: ErroIa,
    onTentarDeNovo: () -> Unit,
    onSecundaria: (() -> Unit)?,
) {
    val texto = textoErro(falha.tipo)
    val descricao =
        when (falha.tipo) {
            TipoErroIa.SEM_INTERNET -> "As sugestões rápidas acima continuam disponíveis offline."
            TipoErroIa.COTA -> "Aguarde um pouco ou troque o modelo do papel em Ajustes."
            TipoErroIa.AUTENTICACAO -> "A IA recusou o acesso. Entre de novo ou confira a chave em Conta."
            else -> falha.message ?: "Não foi possível gerar a sugestão da IA agora. Use as sugestões rápidas acima."
        }
    val (rotulo, saida) =
        when (falha.tipo) {
            TipoErroIa.COTA -> "Ajustes" to onSecundaria
            TipoErroIa.AUTENTICACAO -> "Entrar na conta" to (LocalAbrirConta.current ?: onSecundaria)
            else -> "" to null
        }
    Cartao(cor = LocalTintas.current.bandeja) {
        Text(texto.titulo, style = MaterialTheme.typography.titleMedium)
        Text(descricao, style = MaterialTheme.typography.bodyMedium)
        Fileira {
            BotaoContorno(onTentarDeNovo) { Text(texto.acao) }
            saida?.let { BotaoContorno(it) { Text(rotulo) } }
        }
    }
}
