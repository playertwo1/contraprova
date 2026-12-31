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
import contraprova.conversa.ClienteElenco
import contraprova.conversa.ELENCO_CLIENTES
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

private data class DadosClientes(
    val elenco: List<ClienteElenco>,
    val encontrosPorCliente: Map<String, Int>,
    val conversasDeCasos: List<ClienteSalvo>,
)

private fun textoEncontros(total: Int): String =
    when (total) {
        0 -> "Nenhum encontro ainda"
        1 -> "1 encontro anterior"
        else -> "$total encontros anteriores"
    }

@Composable
internal fun TelaClientes(
    arquivoCasos: ArquivoCasos,
    arquivoConversas: ArquivoConversas,
    abrirCasos: () -> Unit,
    abrirConversa: (Caso, String) -> Unit,
    erroAoAbrir: String? = null,
    onDispensarErro: () -> Unit = {},
    abrirCliente: (String) -> Unit = {},
) {
    val tintas = LocalTintas.current
    var tentativa by remember { mutableStateOf(0) }
    var estado by remember { mutableStateOf<EstadoTela<DadosClientes>>(EstadoTela.Carregando) }
    LaunchedEffect(tentativa) {
        estado =
            executarEstadoTela("Não foi possível carregar os clientes.") {
                val casos = arquivoCasos.listar()
                val conversas = arquivoConversas.listar()
                val encontrosPorCliente =
                    conversas
                        .filter { it.ehEncontro && !it.clienteId.isNullOrBlank() }
                        .groupingBy { it.clienteId.orEmpty() }
                        .eachCount()
                DadosClientes(
                    elenco = ELENCO_CLIENTES,
                    encontrosPorCliente = encontrosPorCliente,
                    conversasDeCasos = clientesSalvos(casos, conversas),
                )
            }
    }
    val primeiro = (estado as? EstadoTela.Sucesso)?.dados?.elenco?.firstOrNull()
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
                        TituloGrande("Nenhum cliente disponível")
                        Text("Escolha um caso para começar uma conversa.")
                        Botao(abrirCasos) { Text("Escolher um caso") }
                    }
                } else {
                    val encontrosPrimeiro = atual.dados.encontrosPorCliente[primeiro.id] ?: 0
                    val aberturaPrimeiro = encurtarFala(primeiro.persona.aberturaTipica)
                    BlocoTinta(
                        tintas.vermelho,
                        Modifier.clickable(role = Role.Button) { abrirCliente(primeiro.id) },
                    ) {
                        Text("“$aberturaPrimeiro”", style = if (aberturaPrimeiro.length <= 70) Escala.titulo1 else Escala.titulo2)
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            Text(
                                "${primeiro.persona.nome} · ${primeiro.empresa} · ${textoEncontros(encontrosPrimeiro)}",
                                Modifier.weight(1f),
                                style = Escala.apoio,
                            )
                            Icon(IconesContraprova.SetaDireita, null)
                        }
                    }
                    atual.dados.elenco.drop(1).forEach { cliente ->
                        val totalEncontros = atual.dados.encontrosPorCliente[cliente.id] ?: 0
                        LinhaIr(
                            "“${encurtarFala(cliente.persona.aberturaTipica)}”",
                            { abrirCliente(cliente.id) },
                            apoio = "${cliente.persona.nome} · ${cliente.empresa} · ${textoEncontros(totalEncontros)}",
                        )
                    }
                    if (atual.dados.conversasDeCasos.isNotEmpty()) {
                        Fio()
                        Secao(
                            "Conversas de casos",
                            Modifier.padding(start = MARGEM_TELA, end = MARGEM_TELA, top = 16.dp, bottom = 4.dp),
                        )
                        atual.dados.conversasDeCasos.forEach { salvo ->
                            LinhaIr(
                                "“${salvo.fala}”",
                                { abrirConversa(salvo.caso, salvo.sessaoId) },
                                apoio = salvo.identificacao,
                            )
                        }
                    }
                }
            }
        }
    }
}
