package contraprova.treino

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import contraprova.caso.CasoReferencia
import contraprova.caso.carregarCasosReferencia
import contraprova.dados.RegistroFalhas
import contraprova.ui.EstadoTela
import contraprova.ui.executarEstadoTela
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class EstadoExerciciosRapidos(
    val estadoBiblioteca: EstadoTela<List<CasoReferencia>> = EstadoTela.Carregando,
    val abrindoExercicio: Boolean = false,
    val tipoAberto: TipoExercicioRapido? = null,
    val exercicio: ExercicioPronto? = null,
    val resposta: String = "",
    val enviado: Boolean = false,
    val salvandoRegistro: Boolean = false,
    val itemPendenteRegistro: RegistroExercicioRapido? = null,
    val erroRegistro: Boolean = false,
) {
    val temRascunhoPendente: Boolean
        get() = tipoAberto != null && !enviado && resposta.isNotBlank()
}

internal suspend fun carregarCasosReferenciaAssets(contexto: Context): List<CasoReferencia> {
    val assets = contexto.applicationContext.assets
    return withContext(Dispatchers.IO) {
        carregarCasosReferencia { caminho ->
            assets
                .open(caminho)
                .bufferedReader()
                .use { it.readText() }
        }
    }
}

/** Mantém biblioteca, exercício aberto, resposta em memória e retentativa de gravação entre rotações. */
class ExerciciosRapidosViewModel(
    private val registro: RegistroTreino,
    private val carregar: suspend () -> List<CasoReferencia>,
    private val relogio: () -> Long = System::currentTimeMillis,
    private val novoId: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoExerciciosRapidos())
    val estado: StateFlow<EstadoExerciciosRapidos> = _estado.asStateFlow()
    private var jobBiblioteca: Job? = null

    init {
        recarregarBiblioteca()
    }

    fun recarregarBiblioteca() {
        if (jobBiblioteca?.isActive == true) return
        _estado.value = _estado.value.copy(estadoBiblioteca = EstadoTela.Carregando)
        jobBiblioteca =
            viewModelScope.launch {
                try {
                    val resultado =
                        executarEstadoTela(
                            mensagemPadrao = "Não foi possível abrir os casos de referência.",
                        ) {
                            carregar().also {
                                check(it.isNotEmpty()) { "A biblioteca de casos de referência está vazia." }
                            }
                        }
                    _estado.value = _estado.value.copy(estadoBiblioteca = resultado)
                } finally {
                    jobBiblioteca = null
                }
            }
    }

    fun abrirExercicio(tipo: TipoExercicioRapido) {
        val atual = _estado.value
        if (atual.abrindoExercicio) return
        val biblioteca = (atual.estadoBiblioteca as? EstadoTela.Sucesso)?.dados ?: return
        _estado.value = atual.copy(abrindoExercicio = true)
        viewModelScope.launch {
            try {
                val feitas =
                    try {
                        registro.listar().count { it.tipo == tipo }
                    } catch (cancelamento: CancellationException) {
                        throw cancelamento
                    } catch (_: Exception) {
                        0
                    }
                val pronto = montarExercicio(tipo, biblioteca, feitas)
                _estado.value =
                    _estado.value.copy(
                        tipoAberto = tipo,
                        exercicio = pronto,
                        resposta = "",
                        enviado = false,
                        itemPendenteRegistro = null,
                        erroRegistro = false,
                    )
            } finally {
                _estado.value = _estado.value.copy(abrindoExercicio = false)
            }
        }
    }

    fun editarResposta(texto: String) {
        if (_estado.value.enviado) return
        _estado.value = _estado.value.copy(resposta = texto)
    }

    fun enviarResposta() {
        val atual = _estado.value
        val exercicio = atual.exercicio ?: return
        if (atual.enviado || atual.resposta.isBlank() || atual.salvandoRegistro) return
        val item =
            concluirExercicioRapido(
                exercicio.tipo,
                exercicio.casoId,
                relogio(),
                novoId,
            )
        _estado.value = atual.copy(enviado = true)
        salvarRegistro(item)
    }

    fun tentarSalvarNovamente() {
        val pendente = _estado.value.itemPendenteRegistro ?: return
        salvarRegistro(pendente)
    }

    fun dispensarErroRegistro() {
        _estado.value =
            _estado.value.copy(
                erroRegistro = false,
                itemPendenteRegistro = null,
            )
    }

    fun fecharExercicio() {
        _estado.value =
            _estado.value.copy(
                tipoAberto = null,
                exercicio = null,
                resposta = "",
                enviado = false,
                itemPendenteRegistro = null,
                erroRegistro = false,
            )
    }

    private fun salvarRegistro(item: RegistroExercicioRapido) {
        if (_estado.value.salvandoRegistro) return
        _estado.value =
            _estado.value.copy(
                salvandoRegistro = true,
                erroRegistro = false,
                itemPendenteRegistro = item,
            )
        viewModelScope.launch {
            try {
                registro.registrar(item)
                if (_estado.value.itemPendenteRegistro?.id == item.id) {
                    _estado.value =
                        _estado.value.copy(
                            itemPendenteRegistro = null,
                            erroRegistro = false,
                        )
                }
            } catch (cancelamento: CancellationException) {
                throw cancelamento
            } catch (falha: Exception) {
                RegistroFalhas.registrar("guardar exercício rápido", falha)
                if (_estado.value.itemPendenteRegistro?.id == item.id) {
                    _estado.value = _estado.value.copy(erroRegistro = true)
                }
            } finally {
                _estado.value = _estado.value.copy(salvandoRegistro = false)
            }
        }
    }

    class Factory(
        private val registro: RegistroTreino,
        private val carregar: suspend () -> List<CasoReferencia>,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(ExerciciosRapidosViewModel::class.java))
            return ExerciciosRapidosViewModel(registro, carregar) as T
        }
    }
}
