package contraprova.clientes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.Autor
import contraprova.conversa.SessaoConversa
import contraprova.ui.*

internal data class ClienteSalvo(
    val caso: Caso,
    val sessaoId: String,
    val nome: String,
    val fala: String,
) {
    val identificacao: String get() = "$nome, ${caso.empresa.nomeFantasia}"
}

/** Só a abertura da fala cabe na lista; o corte fica entre palavras. */
internal fun encurtarFala(
    texto: String,
    limite: Int = 140,
): String {
    val limpo = texto.trim()
    if (limpo.length <= limite) return limpo
    return limpo.take(limite).substringBeforeLast(' ').trimEnd(',', ';', ':', '.', ' ') + "…"
}

internal fun clientesSalvos(
    casos: List<Caso>,
    conversas: List<SessaoConversa>,
): List<ClienteSalvo> {
    val porId = casos.associateBy(Caso::id)
    return conversas.sortedByDescending(SessaoConversa::atualizadaEm).mapNotNull { sessao ->
        val caso = porId[sessao.casoId] ?: return@mapNotNull null
        val persona = sessao.persona ?: return@mapNotNull null
        val fala = sessao.mensagens.firstOrNull { it.autor == Autor.CLIENTE } ?: return@mapNotNull null
        ClienteSalvo(caso, sessao.id, persona.nome, encurtarFala(fala.texto))
    }
}

@Composable
internal fun TelaClientes(
    arquivoCasos: ArquivoCasos,
    arquivoConversas: ArquivoConversas,
    abrirCasos: () -> Unit,
    abrirConversa: (Caso, String) -> Unit,
    erroAoAbrir: String? = null,
    onDispensarErro: () -> Unit = {},
) {
    val tintas = LocalTintas.current
    var tentativa by remember { mutableStateOf(0) }
    var estado by remember { mutableStateOf<EstadoTela<List<ClienteSalvo>>>(EstadoTela.Carregando) }
    LaunchedEffect(tentativa) {
        estado =
            executarEstadoTela("Não foi possível carregar os clientes.") {
                clientesSalvos(arquivoCasos.listar(), arquivoConversas.listar())
            }
    }
    val primeiro = (estado as? EstadoTela.Sucesso)?.dados?.firstOrNull()
    Tela(
        corTopo = if (primeiro == null) tintas.papel else tintas.vermelho,
        topo = {
            Row(Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 14.dp)) {
                Text("Clientes", Modifier.semantics { heading() }, style = Escala.titulo2)
            }
        },
    ) {
        erroAoAbrir?.let { PainelErroLocal(it, Modifier.padding(horizontal = MARGEM_TELA, vertical = 8.dp), onDispensar = onDispensarErro) }
        when (val atual = estado) {
            EstadoTela.Carregando -> EstadoCarregamento("Carregando clientes…", Modifier.fillMaxWidth())
            is EstadoTela.Erro -> PainelErroLocal(atual.mensagem, Modifier.padding(horizontal = MARGEM_TELA, vertical = 8.dp), titulo = atual.titulo, onTentarDeNovo = { tentativa++ })
            is EstadoTela.Sucesso -> {
                if (primeiro == null) {
                    Column(Modifier.padding(MARGEM_TELA), Arrangement.spacedBy(16.dp)) {
                        TituloGrande("Nenhuma fala de cliente salva")
                        Text("Escolha um caso para começar uma conversa.")
                        Botao(abrirCasos) { Text("Escolher um caso") }
                    }
                } else {
                    BlocoTinta(
                        tintas.vermelho,
                        Modifier.clickable(role = Role.Button) { abrirConversa(primeiro.caso, primeiro.sessaoId) },
                    ) {
                        Text("“${primeiro.fala}”", style = if (primeiro.fala.length <= 70) Escala.titulo1 else Escala.titulo2)
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            Text(primeiro.identificacao, Modifier.weight(1f), style = Escala.apoio)
                            Icon(IconesContraprova.SetaDireita, null)
                        }
                    }
                    atual.dados.drop(1).forEach { cliente ->
                        LinhaIr(
                            "“${cliente.fala}”",
                            { abrirConversa(cliente.caso, cliente.sessaoId) },
                            apoio = cliente.identificacao,
                        )
                    }
                }
            }
        }
    }
}
