package contraprova.clientes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.conversa.Autor
import contraprova.conversa.ClienteElenco
import contraprova.conversa.Mensagem
import contraprova.conversa.OrigemConversa
import contraprova.conversa.SITUACOES_ENCONTRO
import contraprova.conversa.SessaoConversa
import contraprova.conversa.SituacaoEncontro
import contraprova.conversa.TipoPergunta
import contraprova.conversa.VERSAO_CONTEUDO_ENCONTROS
import contraprova.conversa.escolherProximaAbertura
import contraprova.conversa.motivoParProibido
import contraprova.conversa.parEncontroPermitido
import contraprova.conversa.regrasNivel
import contraprova.ui.Apoio
import contraprova.ui.Botao
import contraprova.ui.CartaoSelecionavel
import contraprova.ui.ChipEscolha
import contraprova.ui.Escala
import contraprova.ui.Espacamento
import contraprova.ui.Fileira
import contraprova.ui.Fio
import contraprova.ui.GrupoSelecionavel
import contraprova.ui.LinhaLigaDesliga
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.PainelErroLocal
import contraprova.ui.Secao
import contraprova.ui.Tela
import contraprova.ui.TopoTela

/**
 * Cria uma nova sessão de encontro sem [contraprova.caso.Caso], escolhendo uma abertura diferente
 * da usada no encontro anterior com o mesmo cliente (C24.9).
 */
internal fun criarSessaoEncontro(
    cliente: ClienteElenco,
    situacao: SituacaoEncontro,
    nivel: Int,
    treinadorLigado: Boolean,
    encontrosAnterioresDoCliente: List<SessaoConversa>,
    idSessao: String,
    idMensagemInicial: String,
    agora: Long,
): SessaoConversa {
    val ultimoIndice = encontrosAnterioresDoCliente.maxByOrNull { it.criadaEm }?.aberturaIndice
    val (indiceAbertura, textoAbertura) =
        escolherProximaAbertura(
            cliente = cliente,
            ultimoIndiceUsado = ultimoIndice,
            semente = encontrosAnterioresDoCliente.size,
        )
    val mensagensIniciais =
        if (situacao.quemFalaPrimeiro == Autor.CLIENTE) {
            listOf(
                Mensagem(
                    id = idMensagemInicial,
                    autor = Autor.CLIENTE,
                    texto = textoAbertura,
                    enviadaEm = agora,
                    humor = "neutro",
                ),
            )
        } else {
            emptyList()
        }
    return SessaoConversa(
        id = idSessao,
        casoId = "",
        persona = cliente.persona,
        mensagens = mensagensIniciais,
        humor = "neutro",
        criadaEm = agora,
        atualizadaEm = agora,
        origem = OrigemConversa.ENCONTRO,
        clienteId = cliente.id,
        situacaoId = situacao.id,
        nivelEncontro = nivel.coerceIn(1, 5),
        nivelDificuldade = nivel.coerceIn(1, 5),
        versaoConteudo = VERSAO_CONTEUDO_ENCONTROS,
        treinadorLigado = treinadorLigado,
        aberturaIndice = indiceAbertura,
    )
}

/**
 * Textos visíveis na tela de preparo do encontro para o [cliente].
 * Nunca inclui fatos ocultos, gatilhos ou armadilhas éticas (C24.4 / CP24).
 */
internal fun textosVisiveisPrepararEncontro(cliente: ClienteElenco): List<String> =
    buildList {
        add(cliente.persona.nome)
        add(cliente.empresa)
        SITUACOES_ENCONTRO.forEach { situacao ->
            add(situacao.nome)
            if (parEncontroPermitido(cliente.id, situacao.id)) {
                add(situacao.contexto)
                add(situacao.missao)
                add(textoQuemAbre(situacao.quemFalaPrimeiro))
            } else {
                motivoParProibido(cliente.id, situacao.id)?.let(::add)
            }
        }
    }

internal fun textoQuemAbre(autor: Autor): String =
    when (autor) {
        Autor.CLIENTE -> "Cliente abre a conversa"
        Autor.GERENTE -> "Você abre a conversa"
    }

internal fun resumoNivel(nivel: Int): String {
    val regras = regrasNivel(nivel)
    val objecoes = if (regras.objecoesAtivas == 1) "1 objeção" else "${regras.objecoesAtivas} objeções"
    val pergunta =
        when (regras.perguntaMinima) {
            TipoPergunta.NENHUMA -> "O cliente pode revelar um fato espontaneamente."
            TipoPergunta.ABERTA -> "Uma pergunta aberta sobre a empresa pode revelar um fato."
            TipoPergunta.DIRECIONADA -> "Para descobrir um fato, pergunte sobre o assunto específico."
            TipoPergunta.INVESTIGATIVA -> "Para descobrir um fato, faça uma pergunta que use algo que o cliente já contou."
            TipoPergunta.TECNICA_COM_IMPACTO -> "Para descobrir um fato, faça uma pergunta técnica ligada ao impacto no negócio."
        }
    val desistir = if (regras.podeDesistir) " O cliente pode desistir se houver pressão, jargão vazio ou desrespeito." else ""
    return "${regras.paciencia} falas de paciência e até $objecoes. $pergunta$desistir"
}

@Composable
internal fun TelaPrepararEncontro(
    cliente: ClienteElenco,
    onVoltar: () -> Unit,
    onComecar: (situacao: SituacaoEncontro, nivel: Int, treinadorLigado: Boolean) -> Unit,
    erroAoIniciar: String? = null,
    onDispensarErro: () -> Unit = {},
) {
    val tintas = LocalTintas.current
    val permitidas =
        remember(cliente.id) {
            SITUACOES_ENCONTRO.filter { parEncontroPermitido(cliente.id, it.id) }
        }
    val proibidas =
        remember(cliente.id) {
            SITUACOES_ENCONTRO.filterNot { parEncontroPermitido(cliente.id, it.id) }
        }
    var situacaoSelecionadaId by rememberSaveable(cliente.id) { mutableStateOf(permitidas.firstOrNull()?.id) }
    var nivel by rememberSaveable(cliente.id) { mutableIntStateOf(2) }
    var treinadorLigado by rememberSaveable(cliente.id) { mutableStateOf(true) }
    val situacaoSelecionada = permitidas.firstOrNull { it.id == situacaoSelecionadaId }

    BackHandler(onBack = onVoltar)

    Tela(
        topo = {
            TopoTela(
                titulo = "Preparar encontro",
                onVoltar = onVoltar,
                subtitulo = "${cliente.persona.nome} · ${cliente.empresa}",
            )
        },
        rodape = {
            Botao(
                onClick = { situacaoSelecionada?.let { onComecar(it, nivel, treinadorLigado) } },
                modifier = Modifier.fillMaxWidth(),
                enabled = situacaoSelecionada != null,
            ) {
                Text("Começar encontro")
            }
        },
    ) {
        erroAoIniciar?.let {
            PainelErroLocal(
                it,
                Modifier.padding(horizontal = MARGEM_TELA, vertical = 8.dp),
                onDispensar = onDispensarErro,
            )
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(Espacamento.lg),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Espacamento.sm)) {
                Secao("Escolha a situação")
                GrupoSelecionavel(espaco = Espacamento.sm) {
                    permitidas.forEach { situacao ->
                        val selecionada = situacao.id == situacaoSelecionadaId
                        CartaoSelecionavel(
                            selecionado = selecionada,
                            onClick = { situacaoSelecionadaId = situacao.id },
                        ) {
                            Text(situacao.nome, style = Escala.titulo3)
                            Text(situacao.contexto, style = Escala.corpo)
                            Text("Missão: ${situacao.missao}", color = tintas.azulTexto, style = Escala.apoio)
                            Apoio(textoQuemAbre(situacao.quemFalaPrimeiro))
                        }
                    }
                }
            }

            if (proibidas.isNotEmpty()) {
                Fio()
                Column(verticalArrangement = Arrangement.spacedBy(Espacamento.sm)) {
                    Secao("Indisponível para este cliente")
                    proibidas.forEach { situacao ->
                        val motivo = motivoParProibido(cliente.id, situacao.id) ?: "Situação não compatível com este perfil."
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(situacao.nome, color = tintas.tinta2, style = Escala.titulo3)
                            Apoio(motivo)
                        }
                    }
                }
            }

            Fio()

            Column(verticalArrangement = Arrangement.spacedBy(Espacamento.xs)) {
                Secao("Nível")
                GrupoSelecionavel {
                    Fileira {
                        (1..5).forEach { opcao ->
                            ChipEscolha(
                                rotulo = "$opcao",
                                marcado = nivel == opcao,
                                onClick = { nivel = opcao },
                                modifier = Modifier.semantics { contentDescription = "Nível $opcao de 5" },
                            )
                        }
                    }
                }
                Apoio(resumoNivel(nivel), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }

            Fio()

            LinhaLigaDesliga(
                titulo = "Treinador ligado",
                ligado = treinadorLigado,
                onMudar = { treinadorLigado = it },
                apoio = "Mostra dicas rápidas durante a conversa.",
            )
        }
    }
}
