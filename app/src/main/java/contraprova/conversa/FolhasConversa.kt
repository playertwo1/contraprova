package contraprova.conversa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import contraprova.caso.Caso
import contraprova.caso.ConteudoDossieSomenteLeitura
import contraprova.caso.LinhaContexto
import contraprova.caso.SecaoContexto
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.ui.Apoio
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.Cartao
import contraprova.ui.Escala
import contraprova.ui.Espacamento
import contraprova.ui.EsperaCancelavel
import contraprova.ui.Fileira
import contraprova.ui.Fio
import contraprova.ui.LocalAbrirConta
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.ParDeBotoes
import contraprova.ui.Secao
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
) {
    val tintas = LocalTintas.current
    ModalBottomSheet(onDispensar, containerColor = tintas.papel, contentColor = tintas.tinta) {
        PrimaryTabRow(aba.ordinal, containerColor = tintas.papel, contentColor = tintas.tinta) {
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
}

@Composable
private fun ConteudoPersonaConversa(persona: PersonaCliente?) {
    if (persona == null) return Apoio("Persona ainda não disponível.")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(persona.nome, style = Escala.titulo2)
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
                    itens.forEach { Text("• $it", style = Escala.corpo) }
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
    val tintas = LocalTintas.current
    var indiceSugestao by rememberSaveable(dicaLocal.sugestoes) { mutableIntStateOf(0) }
    val dicaIa = estado.dicaIa
    val explicacao = dicaIa?.justificativa ?: dicaLocal.foco
    val fraseAtiva =
        dicaIa?.sugestaoFala
            ?: dicaLocal.sugestoes.getOrElse(indiceSugestao) { dicaLocal.sugestoes.firstOrNull().orEmpty() }

    ModalBottomSheet(
        onDismissRequest = onDispensar,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tintas.papel,
        contentColor = tintas.tinta,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = MARGEM_TELA, end = MARGEM_TELA, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                if (dicaIa != null) "Sugestão da IA" else "Dica do treinador",
                Modifier.semantics { heading() },
                style = Escala.titulo2,
            )
            Text(explicacao, style = Escala.corpo.copy(fontSize = 17.sp))
            if (fraseAtiva.isNotBlank()) {
                FalaSugerida(fraseAtiva) { onAplicarDica(fraseAtiva) }
            }
            ParDeBotoes(Modifier.padding(top = 4.dp)) {
                BotaoContorno(onDispensar, Modifier.weight(0.8f)) { Text("Fechar") }
                Botao(
                    onClick = { onAplicarDica(fraseAtiva) },
                    modifier = Modifier.weight(1f),
                    enabled = fraseAtiva.isNotBlank(),
                ) { Text("Usar e editar") }
            }
            Text(
                if (estado.sessao.dicasUsadas > 0) {
                    "Conversa assistida · ${formatarContagemDicas(estado.sessao.dicasUsadas)}"
                } else {
                    "Esta conversa passa a contar como assistida"
                },
                Modifier.fillMaxWidth(),
                color = tintas.tinta2,
                style = Escala.apoio,
                textAlign = TextAlign.Center,
            )

            Fio()

            if (dicaIa == null && dicaLocal.sugestoes.size > 1) {
                Text("Sugestões rápidas (offline)", color = tintas.tinta2, style = Escala.apoio)
                dicaLocal.sugestoes.forEachIndexed { indice, sugestao ->
                    if (indice != indiceSugestao) {
                        FalaSugerida(sugestao) { indiceSugestao = indice }
                    }
                }
            }

            estado.erroDicaIa?.let { ErroDicaIa(it, onSolicitarDicaIa, onSecundaria) }
            when {
                estado.carregandoDicaIa -> EsperaCancelavel("Gerando sugestão contextual…", onCancelarDicaIa)
                dicaIa == null -> {
                    Text(
                        "A IA lê apenas o que já apareceu nesta conversa e só é chamada quando você pedir.",
                        color = tintas.tinta2,
                        style = Escala.apoio,
                    )
                    BotaoContorno(onSolicitarDicaIa, Modifier.fillMaxWidth()) { Text("Sugestão da IA") }
                }
            }
        }
    }
}

/** Fala pronta, no azul claro: tocar escolhe ou aplica na conversa. */
@Composable
private fun FalaSugerida(
    texto: String,
    onClick: () -> Unit,
) {
    val tintas = LocalTintas.current
    Surface(
        onClick,
        Modifier.fillMaxWidth().padding(start = 30.dp),
        shape = FORMA_GERENTE,
        color = tintas.azulClaro,
        contentColor = tintas.tinta,
    ) {
        Text(
            texto,
            Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            style = Escala.corpo.copy(fontSize = 17.sp),
        )
    }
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
        Secao(texto.titulo)
        Text(descricao, style = Escala.corpo)
        Fileira {
            BotaoContorno(onTentarDeNovo) { Text(texto.acao) }
            saida?.let { BotaoContorno(it) { Text(rotulo) } }
        }
    }
}
