package contraprova.conversa

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.caso.Caso
import contraprova.clientes.encurtarFala
import contraprova.clientes.resumoNivel
import contraprova.ui.Apoio
import contraprova.ui.ApoioNoBloco
import contraprova.ui.BlocoTinta
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.ChipEscolha
import contraprova.ui.Escala
import contraprova.ui.Espacamento
import contraprova.ui.EsperaCancelavel
import contraprova.ui.Fileira
import contraprova.ui.Fio
import contraprova.ui.GrupoSelecionavel
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.PainelErroIa
import contraprova.ui.PainelErroLocal
import contraprova.ui.ParDeBotoes
import contraprova.ui.Raios
import contraprova.ui.Registrando
import contraprova.ui.Secao
import contraprova.ui.Tela
import contraprova.ui.TopoTela
import contraprova.ui.archivo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

internal class PersonaViewModel(
    private val caso: Caso,
    inicial: SessaoConversa,
    private val gerador: GeradorPersona,
    private val arquivo: ArquivoConversas,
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
                val recentes =
                    if (parametros.personasRecentes.isEmpty()) {
                        arquivo
                            .listar()
                            .filter { it.tentativaDe == null }
                            .sortedByDescending { it.criadaEm }
                            .mapNotNull { it.persona }
                            .distinctBy { contraprova.normalizarAlfanumerico(it.nome) }
                            .take(5)
                    } else {
                        parametros.personasRecentes
                    }
                val efetivos =
                    if (recentes.isEmpty()) {
                        parametros
                    } else {
                        parametros.copy(personasRecentes = recentes)
                    }
                if (efetivos == ParametrosPersona()) {
                    gerador.gerar(caso)
                } else {
                    gerador.gerar(caso, efetivos)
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
    var nivel by rememberSaveable(inicial.id) { mutableIntStateOf(inicial.nivelDificuldade ?: nivelSugerido(caso.nivel)) }
    val escopo = rememberCoroutineScope()
    var salvandoNivel by remember(inicial.id) { mutableStateOf(false) }
    var erroNivel by rememberSaveable(inicial.id) { mutableStateOf(false) }
    val persona = sessao.persona
    val tintas = LocalTintas.current

    fun comecar() {
        if (salvandoNivel || carregando) return
        if (!podePersonalizar || sessao.nivelDificuldade == nivel) {
            onComecar(sessao)
            return
        }
        salvandoNivel = true
        erroNivel = false
        escopo.launch {
            val preparada =
                try {
                    val atual = arquivo.buscar(sessao.id) ?: sessao
                    if (atual.mensagens.isNotEmpty()) {
                        atual
                    } else {
                        atual
                            .copy(nivelDificuldade = nivel, atualizadaEm = maxOf(System.currentTimeMillis(), atual.atualizadaEm))
                            .also { arquivo.salvar(it) }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    erroNivel = true
                    return@launch
                } finally {
                    salvandoNivel = false
                }
            onComecar(preparada)
        }
    }

    fun gerarPersona() {
        modelo.gerar(
            ParametrosPersona(
                temperamento = temperamentoEscolhido,
                objecaoPersonalizada = objecaoPersonalizada.trim().takeIf(String::isNotEmpty),
            ),
        )
    }

    BackHandler { if (carregando) modelo.cancelar() else onVoltar() }

    Tela(
        cor = tintas.papel,
        corTopo = if (persona != null) tintas.vermelho else tintas.papel,
        corRodape = tintas.papel,
        topo = {
            TopoTela(
                titulo = if (persona == null) "Conheça o cliente" else null,
                subtitulo = if (persona == null) caso.empresa.nomeFantasia else null,
                onVoltar = {
                    modelo.cancelar()
                    onVoltar()
                },
            )
        },
        rodape =
            if (persona != null) {
                {
                    ParDeBotoes {
                        if (podePersonalizar) {
                            BotaoContorno(
                                onClick = ::gerarPersona,
                                modifier = Modifier.weight(0.8f),
                                enabled = !carregando && !salvandoNivel,
                            ) { Text("Trocar") }
                        }
                        Botao(
                            onClick = ::comecar,
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .semantics {
                                        if (salvandoNivel) {
                                            liveRegion = LiveRegionMode.Polite
                                        }
                                    },
                            enabled = !carregando && !salvandoNivel,
                        ) {
                            if (salvandoNivel) {
                                Registrando(Modifier.size(18.dp))
                                Spacer(Modifier.width(Espacamento.sm))
                                Text("Salvando…")
                            } else {
                                Text("Começar")
                            }
                        }
                    }
                }
            } else {
                null
            },
    ) {
        if (persona != null) {
            val primeiraFala =
                sessao.mensagens
                    .firstOrNull { it.autor == Autor.CLIENTE }
                    ?.texto
                    ?.let(::encurtarFala)
            BlocoTinta(
                cor = tintas.vermelho,
                recuo = PaddingValues(start = MARGEM_TELA, end = MARGEM_TELA, top = 6.dp, bottom = 28.dp),
                arranjo = Arrangement.spacedBy(0.dp),
            ) {
                if (primeiraFala != null) {
                    Text(
                        "“$primeiraFala”",
                        Modifier.semantics { heading() },
                        style =
                            Escala.titulo1.copy(
                                fontFamily = archivo(560, 92f),
                                fontSize = if (primeiraFala.length <= 70) 40.sp else 27.sp,
                                lineHeight = if (primeiraFala.length <= 70) 42.sp else 31.sp,
                            ),
                    )
                    Spacer(Modifier.height(18.dp))
                    Text(
                        "${persona.nome}, ${persona.idade}",
                        style = Escala.corpo.copy(fontFamily = archivo(680), fontSize = 18.sp),
                    )
                } else {
                    Text(
                        "${persona.nome}, ${persona.idade}",
                        Modifier.semantics { heading() },
                        style = Escala.titulo1,
                    )
                    Spacer(Modifier.height(10.dp))
                }
                ApoioNoBloco("${persona.cargo} · ${caso.empresa.nomeFantasia}")
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = MARGEM_TELA, vertical = Espacamento.md),
            verticalArrangement = Arrangement.spacedBy(Espacamento.lg),
        ) {
            if (carregando) {
                EsperaCancelavel("Criando uma persona para este caso…", modelo::cancelar)
            }
            erro?.let { PainelErroIa(it, onTentarDeNovo = ::gerarPersona, onSecundaria = onSecundaria) }
            if (estado.cancelada && !carregando && persona == null && erro == null) {
                Text("A criação da persona foi cancelada.", style = Escala.corpo)
                Botao(onClick = ::gerarPersona, modifier = Modifier.fillMaxWidth()) { Text("Tentar de novo") }
            }

            if (persona != null) {
                Column(Modifier.fillMaxWidth()) {
                    LinhaCampoPersona("Jeito", persona.temperamento, fio = false)
                    LinhaCampoPersona("Fala", persona.estiloFala)
                    LinhaCampoPersona("Quer", persona.prioridades.joinToString("\n").ifBlank { "—" })
                    LinhaCampoPersona("Irrita", persona.irritaCom.joinToString("\n").ifBlank { "—" })
                    val regras = if (podePersonalizar) regrasNivel(nivel) else sessao.regras
                    val objecoes = regras?.let { persona.objecoes.take(it.objecoesAtivas) } ?: persona.objecoes
                    LinhaCampoPersona("Vai contestar", objecoes.joinToString("\n").ifBlank { "—" })
                }
            }

            if (persona != null && podePersonalizar) {
                Column(verticalArrangement = Arrangement.spacedBy(Espacamento.xs)) {
                    Secao("Nível de dificuldade")
                    GrupoSelecionavel {
                        Fileira(entreLinhas = Espacamento.xs) {
                            (1..5).forEach { opcao ->
                                ChipEscolha(
                                    "Nível $opcao",
                                    nivel == opcao,
                                    { nivel = opcao },
                                    enabled = !carregando && !salvandoNivel,
                                )
                            }
                        }
                    }
                    Apoio(resumoNivel(nivel), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    if (erroNivel) {
                        PainelErroLocal("Não foi possível salvar o nível. Toque em Começar para tentar de novo.")
                    }
                }
            }

            if (podePersonalizar) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (persona != null) Fio()
                    Text(
                        "Prefere outro tipo de pessoa?",
                        style = Escala.corpo.copy(fontFamily = archivo(640)),
                    )
                    GrupoSelecionavel {
                        Fileira(entreLinhas = Espacamento.xs) {
                            ChipEscolha(
                                "Aleatório",
                                temperamentoEscolhido == null,
                                { temperamentoEscolhido = null },
                                enabled = !carregando && !salvandoNivel,
                            )
                            TEMPERAMENTOS_PERSONA.forEach { opcao ->
                                ChipEscolha(
                                    opcao,
                                    temperamentoEscolhido == opcao,
                                    { temperamentoEscolhido = opcao },
                                    enabled = !carregando && !salvandoNivel,
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = objecaoPersonalizada,
                        onValueChange = { objecaoPersonalizada = it },
                        label = { Text("Objeção específica (opcional)") },
                        placeholder = { Text("Ex.: resistência a oferecer garantia real") },
                        singleLine = true,
                        enabled = !carregando && !salvandoNivel,
                        shape = RoundedCornerShape(Raios.campo),
                        colors =
                            OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = tintas.azulTexto,
                                unfocusedBorderColor = tintas.fio,
                            ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (persona == null && !carregando && !estado.cancelada && erro == null) {
                        BotaoContorno(::gerarPersona, Modifier.fillMaxWidth()) { Text("Trocar") }
                    }
                }
            }
        }
    }
}

@Composable
private fun LinhaCampoPersona(
    rotulo: String,
    valor: String,
    fio: Boolean = true,
) {
    val tintas = LocalTintas.current
    if (fio) Fio()
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(
            rotulo,
            Modifier.width(112.dp),
            color = tintas.tinta2,
            style = Escala.corpo,
        )
        Text(
            valor,
            Modifier.weight(1f),
            style = Escala.corpo.copy(fontFamily = archivo(520)),
        )
    }
}
