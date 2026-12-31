package contraprova.clientes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import contraprova.calibracao.avaliacaoVisivel
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.ClienteElenco
import contraprova.conversa.SessaoConversa
import contraprova.conversa.situacaoEncontro
import contraprova.conversa.situacaoSemNota
import contraprova.ui.BlocoTinta
import contraprova.ui.Botao
import contraprova.ui.Escala
import contraprova.ui.Espacamento
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.Fio
import contraprova.ui.LinhaIr
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.PainelErroLocal
import contraprova.ui.Secao
import contraprova.ui.Tela
import contraprova.ui.TopoTela
import contraprova.ui.executarEstadoTela

/**
 * Textos visíveis da ficha do cliente e expostos à acessibilidade (TalkBack).
 * Nunca inclui fatos ocultos, gatilhos ou armadilhas éticas (C24.4 / CP24).
 */
internal fun textosVisiveisFichaCliente(cliente: ClienteElenco): List<String> =
    buildList {
        add(cliente.persona.nome)
        add(cliente.persona.cargo)
        add(cliente.empresa)
        add(cliente.setor)
        add(cliente.porte)
        add(cliente.bancoAtual)
        add(cliente.persona.aberturaTipica)
        add(cliente.persona.temperamento)
        add(cliente.persona.estiloFala)
        addAll(cliente.persona.prioridades)
        addAll(cliente.persona.irritaCom)
        add(cliente.persona.naoAceita)
    }

@Composable
internal fun TelaFichaCliente(
    cliente: ClienteElenco,
    arquivoConversas: ArquivoConversas,
    onVoltar: () -> Unit,
    onNovoEncontro: () -> Unit,
    onAbrirEncontro: (SessaoConversa) -> Unit,
    erroAoAbrir: String? = null,
    onDispensarErro: () -> Unit = {},
) {
    val tintas = LocalTintas.current
    var tentativa by remember { mutableStateOf(0) }
    var encontrosEstado by remember(cliente.id) { mutableStateOf<EstadoTela<List<SessaoConversa>>>(EstadoTela.Carregando) }

    BackHandler(onBack = onVoltar)

    LaunchedEffect(cliente.id, tentativa) {
        encontrosEstado =
            executarEstadoTela("Não foi possível carregar os encontros anteriores.") {
                arquivoConversas
                    .listar()
                    .filter { it.ehEncontro && it.clienteId == cliente.id }
                    .sortedByDescending { it.atualizadaEm }
            }
    }

    Tela(
        corTopo = tintas.vermelho,
        topo = {
            TopoTela(
                titulo = cliente.persona.nome,
                onVoltar = onVoltar,
                subtitulo = cliente.empresa,
            )
        },
        rodape = {
            Botao(onNovoEncontro, Modifier.fillMaxWidth()) {
                Text("Novo encontro")
            }
        },
    ) {
        erroAoAbrir?.let {
            PainelErroLocal(
                it,
                Modifier.padding(horizontal = MARGEM_TELA, vertical = 8.dp),
                onDispensar = onDispensarErro,
            )
        }
        BlocoTinta(tintas.vermelho) {
            Text(
                "“${cliente.persona.aberturaTipica}”",
                style = if (cliente.persona.aberturaTipica.length <= 70) Escala.titulo1 else Escala.titulo2,
            )
            Text(
                "${cliente.persona.nome} · ${cliente.persona.cargo}",
                style = Escala.apoio,
            )
            Text(
                "${cliente.empresa} · ${cliente.setor} · ${cliente.porte}",
                style = Escala.apoio,
            )
        }

        Column(
            Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(Espacamento.lg),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Espacamento.xs)) {
                Secao("Jeito")
                Text(cliente.persona.temperamento, style = Escala.titulo3)
                Text(cliente.persona.estiloFala, style = Escala.corpo)
            }

            Fio()

            Column(verticalArrangement = Arrangement.spacedBy(Espacamento.xs)) {
                Secao("O que pesa")
                cliente.persona.prioridades.forEach { item ->
                    Text("• $item", style = Escala.corpo)
                }
            }

            Fio()

            Column(verticalArrangement = Arrangement.spacedBy(Espacamento.xs)) {
                Secao("O que irrita")
                cliente.persona.irritaCom.forEach { item ->
                    Text("• $item", style = Escala.corpo)
                }
            }

            Fio()

            Column(verticalArrangement = Arrangement.spacedBy(Espacamento.xs)) {
                Secao("Não aceita")
                Text(cliente.persona.naoAceita, style = Escala.corpo)
            }
        }

        Secao("Encontros anteriores", Modifier.padding(horizontal = MARGEM_TELA, vertical = 8.dp))
        when (val atual = encontrosEstado) {
            EstadoTela.Carregando -> EstadoCarregamento("Carregando encontros…", Modifier.fillMaxWidth())
            is EstadoTela.Erro ->
                PainelErroLocal(
                    atual.mensagem,
                    Modifier.padding(horizontal = MARGEM_TELA, vertical = 8.dp),
                    titulo = atual.titulo,
                    onTentarDeNovo = { tentativa++ },
                )
            is EstadoTela.Sucesso -> {
                if (atual.dados.isEmpty()) {
                    Text(
                        "Nenhum encontro registrado com ${cliente.persona.nome} ainda.",
                        Modifier.padding(horizontal = MARGEM_TELA, vertical = 8.dp),
                        color = tintas.tinta2,
                        style = Escala.apoio,
                    )
                } else {
                    atual.dados.forEach { sessao ->
                        val situacao = situacaoEncontro(sessao.situacaoId)
                        val avaliacao = sessao.avaliacaoVisivel
                        val status =
                            when {
                                sessao.fichaPendente && sessao.avaliacao != null -> "Falta a sua nota"
                                avaliacao == null -> sessao.situacaoSemNota()
                                avaliacao.missaoCumprida == true -> "Nota ${avaliacao.total}/100 · Missão cumprida"
                                avaliacao.missaoCumprida == false -> "Nota ${avaliacao.total}/100 · Missão em aberto"
                                else -> "Nota ${avaliacao.total}/100"
                            }
                        LinhaIr(
                            titulo = situacao?.nome ?: "Encontro",
                            onClick = { onAbrirEncontro(sessao) },
                            apoio = "Nível ${sessao.nivelEncontro ?: 1} · $status",
                            valor = avaliacao?.total?.toString(),
                        )
                    }
                }
            }
        }
    }
}
