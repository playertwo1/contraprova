package contraprova.conversa

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.caso.Caso
import contraprova.ui.Apoio
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoVoltarPadrao
import contraprova.ui.Cartao
import contraprova.ui.ChipEscolha
import contraprova.ui.Espacamento
import contraprova.ui.EsperaCancelavel
import contraprova.ui.Fileira
import contraprova.ui.LocalTintas
import contraprova.ui.PainelErroIa
import contraprova.ui.Secao
import contraprova.ui.Titulo
import contraprova.ui.pagina
import kotlinx.coroutines.flow.StateFlow

internal class PersonaViewModel(
    private val caso: Caso,
    inicial: SessaoConversa,
    private val gerador: GeradorPersona,
    arquivo: ArquivoConversas,
) : ViewModel() {
    private val executor =
        ExecutorOperacaoSessao(
            inicial = inicial,
            arquivo = arquivo,
            scope = viewModelScope,
            mensagemErroGenerico = "Não foi possível criar a persona.",
            recarregarAntesDaOperacao = false,
        )
    val estado: StateFlow<EstadoOperacaoSessao> = executor.estado

    fun definirAoSessao(callback: ((SessaoConversa) -> Unit)?) {
        executor.definirAoSessao(callback)
    }

    fun sincronizarEntrada(
        inicial: SessaoConversa,
        limparEstadoAnterior: Boolean,
    ) {
        executor.sincronizarEntrada(inicial, limparEstadoAnterior)
    }

    fun gerar(parametros: ParametrosPersona = ParametrosPersona()) {
        executor.executar(
            operacao = {
                if (parametros == ParametrosPersona()) {
                    gerador.gerar(caso)
                } else {
                    gerador.gerar(caso, parametros)
                }
            },
            mesclar = { base, persona -> base.copy(persona = persona) },
        )
    }

    fun gerarInicialSeNecessario() {
        executor.executarInicialSeNecessario({ it.persona == null }) { gerar() }
    }

    fun cancelar() {
        executor.cancelar()
    }
}

@Composable
fun TelaPersona(
    caso: Caso,
    inicial: SessaoConversa,
    gerador: GeradorPersona,
    arquivo: ArquivoConversas,
    onSessao: (SessaoConversa) -> Unit,
    onComecar: (SessaoConversa) -> Unit,
    onVoltar: () -> Unit,
    onSecundaria: (() -> Unit)? = null,
) {
    val modelo = viewModel(key = "persona-${inicial.id}") { PersonaViewModel(caso, inicial, gerador, arquivo) }
    EfeitoOperacaoSessao(
        chave = modelo,
        inicial = inicial,
        onSessao = onSessao,
        definirAoSessao = modelo::definirAoSessao,
        sincronizarEntrada = modelo::sincronizarEntrada,
        iniciarSeNecessario = modelo::gerarInicialSeNecessario,
    )
    val estado by modelo.estado.collectAsState()
    val sessao = estado.sessao
    val carregando = estado.carregando
    val erro = estado.erro
    var temperamentoEscolhido by rememberSaveable(inicial.id) { mutableStateOf<String?>(null) }
    var objecaoPersonalizada by rememberSaveable(inicial.id) { mutableStateOf("") }
    val podePersonalizar = sessao.mensagens.isEmpty()

    fun gerarPersona() {
        modelo.gerar(
            ParametrosPersona(
                temperamento = temperamentoEscolhido,
                objecaoPersonalizada = objecaoPersonalizada.trim().takeIf(String::isNotEmpty),
            ),
        )
    }

    BackHandler { if (carregando) modelo.cancelar() else onVoltar() }
    Column(
        Modifier.pagina(),
        verticalArrangement = Arrangement.spacedBy(Espacamento.lg),
    ) {
        BotaoVoltarPadrao(onClick = {
            modelo.cancelar()
            onVoltar()
        })
        Titulo("Conheça o cliente")
        Apoio(caso.empresa.nomeFantasia)
        if (carregando) EsperaCancelavel("Criando uma persona para este caso…", modelo::cancelar)
        erro?.let { PainelErroIa(it, onTentarDeNovo = ::gerarPersona, onSecundaria = onSecundaria) }
        if (estado.cancelada && !carregando && sessao.persona == null && erro == null) {
            Text("A criação da persona foi cancelada.")
            Botao(onClick = { gerarPersona() }, modifier = Modifier.fillMaxWidth()) { Text("Tentar de novo") }
        }
        if (podePersonalizar) {
            Cartao(espaco = 10.dp) {
                Secao("Ajustar persona (opcional)")
                Apoio("Temperamento", estilo = MaterialTheme.typography.labelLarge)
                Fileira(entreLinhas = Espacamento.xs) {
                    ChipEscolha("Aleatório", temperamentoEscolhido == null, { temperamentoEscolhido = null }, enabled = !carregando)
                    TEMPERAMENTOS_PERSONA.forEach { opcao ->
                        ChipEscolha(opcao, temperamentoEscolhido == opcao, { temperamentoEscolhido = opcao }, enabled = !carregando)
                    }
                }
                OutlinedTextField(
                    value = objecaoPersonalizada,
                    onValueChange = { objecaoPersonalizada = it },
                    label = { Text("Objeção específica (opcional)") },
                    placeholder = { Text("Ex.: resistência a oferecer garantia real") },
                    singleLine = true,
                    enabled = !carregando,
                    modifier = Modifier.fillMaxWidth(),
                )
                BotaoContorno(::gerarPersona, Modifier.fillMaxWidth(), enabled = !carregando) { Text("Gerar outra persona") }
            }
        }
        sessao.persona?.let { p ->
            Cartao(cor = LocalTintas.current.vermelhoClaro, recuo = Espacamento.xl) {
                Text(p.nome, style = MaterialTheme.typography.headlineSmall)
                Text("${p.idade} anos · ${p.cargo}")
                Text("Temperamento · ${p.temperamento}")
                Text("Estilo de fala · ${p.estiloFala}")
                listOf(
                    "Prioridades" to p.prioridades,
                    "O que irrita" to p.irritaCom,
                    "Objeções esperadas" to p.objecoes,
                ).forEach { (t, itens) ->
                    Text(t, style = MaterialTheme.typography.titleMedium)
                    itens.forEach { Text("• $it") }
                }
            }
            Botao({ onComecar(sessao) }, Modifier.fillMaxWidth(), enabled = !carregando) { Text("Começar conversa") }
        }
    }
}
