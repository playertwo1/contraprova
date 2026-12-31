package contraprova.config

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import contraprova.dados.ConfigApp
import contraprova.dados.PlanoImportacao
import contraprova.dados.RegistroFalhas
import contraprova.dados.SenhaBackupInvalida
import contraprova.ui.EstadoTela
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal sealed interface FeedbackBackup {
    val titulo: String
    val mensagem: String

    data class Sucesso(
        override val mensagem: String,
        override val titulo: String = "Backup concluído",
    ) : FeedbackBackup

    data class Erro(
        override val mensagem: String,
        override val titulo: String = "Não foi possível concluir o backup",
    ) : FeedbackBackup
}

/**
 * Retém o estado pesado de backup e tarefas em andamento durante mudanças de configuração
 * (rotação de tela e troca de tema) sem gravar payloads grandes ou grafos não-Parcelable no Bundle.
 */
internal class ConfiguracoesViewModel(
    val controleBackup: ControleBackupEmAndamento = ControleBackupEmAndamento(),
) : ViewModel() {
    var estadoConfig by mutableStateOf<EstadoTela<ConfigApp>>(EstadoTela.Carregando)
        private set

    var textoCifrado by mutableStateOf<String?>(null)
        private set

    var erroSenhaImportacao by mutableStateOf<String?>(null)
        private set

    var previa by mutableStateOf<PlanoImportacao?>(null)
        private set

    var feedbackBackup by mutableStateOf<FeedbackBackup?>(null)
        private set

    var configImportadaPendente by mutableStateOf<ConfigApp?>(null)
        private set

    var versaoConfigImportada by mutableIntStateOf(0)
        private set

    fun atualizarEstadoConfig(novo: EstadoTela<ConfigApp>) {
        estadoConfig = novo
    }

    fun registrarSucessoBackup(
        mensagem: String,
        titulo: String = "Backup concluído",
    ) {
        feedbackBackup = FeedbackBackup.Sucesso(mensagem = mensagem, titulo = titulo)
    }

    fun registrarErroBackup(
        mensagem: String,
        titulo: String = "Não foi possível concluir o backup",
    ) {
        feedbackBackup = FeedbackBackup.Erro(mensagem = mensagem, titulo = titulo)
    }

    fun limparFeedbackBackup() {
        feedbackBackup = null
    }

    fun definirTextoCifrado(texto: String) {
        erroSenhaImportacao = null
        textoCifrado = texto
    }

    fun definirErroSenhaImportacao(erro: String?) {
        erroSenhaImportacao = erro
    }

    fun limparTextoCifrado() {
        textoCifrado = null
        erroSenhaImportacao = null
    }

    fun definirPrevia(plano: PlanoImportacao) {
        previa = plano
    }

    fun limparPrevia() {
        previa = null
    }

    fun cancelarPrevia() {
        previa = null
        registrarSucessoBackup(
            mensagem = "Importação cancelada. Nada foi alterado.",
            titulo = "Importação cancelada",
        )
    }

    fun consumirConfigImportada(): ConfigApp? {
        val pendente = configImportadaPendente
        configImportadaPendente = null
        return pendente
    }

    fun iniciarExportacao(
        controle: ControleBackupEmAndamento = controleBackup,
        comSenha: Boolean,
        executar: suspend () -> Unit,
    ) {
        if (!controle.iniciar("Exportando backup…")) return
        limparFeedbackBackup()
        executarBackup(controle) {
            try {
                executar()
                registrarSucessoBackup(
                    mensagem = if (comSenha) "Backup exportado com senha." else "Backup exportado.",
                    titulo = "Backup exportado",
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RegistroFalhas.registrar("exportar backup", e)
                registrarErroBackup("Não foi possível exportar o backup.")
            }
        }
    }

    fun iniciarLeituraImportacao(
        controle: ControleBackupEmAndamento = controleBackup,
        lerTexto: suspend () -> String,
        ehCifrado: (String) -> Boolean,
        prepararPrevia: suspend (String) -> PlanoImportacao,
    ) {
        if (!controle.iniciar("Lendo backup…")) return
        limparFeedbackBackup()
        executarBackup(controle) {
            try {
                val texto = lerTexto()
                if (ehCifrado(texto)) {
                    definirTextoCifrado(texto)
                } else {
                    definirPrevia(prepararPrevia(texto))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                RegistroFalhas.registrar("ler backup", e)
                registrarErroBackup("Backup não importado: ${e.message ?: "arquivo inválido"}")
            } catch (e: Exception) {
                RegistroFalhas.registrar("ler backup", e)
                registrarErroBackup("Backup não importado: não foi possível ler o arquivo.")
            }
        }
    }

    fun iniciarDecifragemImportacao(
        controle: ControleBackupEmAndamento = controleBackup,
        decifrar: suspend () -> String,
        prepararPrevia: suspend (String) -> PlanoImportacao,
    ) {
        if (!controle.iniciar("Abrindo backup…")) return
        definirErroSenhaImportacao(null)
        executarBackup(controle) {
            try {
                val aberto = decifrar()
                limparTextoCifrado()
                definirPrevia(prepararPrevia(aberto))
            } catch (e: CancellationException) {
                throw e
            } catch (e: SenhaBackupInvalida) {
                definirErroSenhaImportacao("Senha incorreta ou arquivo alterado.")
            } catch (e: IllegalArgumentException) {
                RegistroFalhas.registrar("abrir backup cifrado", e)
                limparTextoCifrado()
                registrarErroBackup("Backup não importado: ${e.message ?: "arquivo inválido"}")
            } catch (e: Exception) {
                RegistroFalhas.registrar("abrir backup cifrado", e)
                limparTextoCifrado()
                registrarErroBackup("Backup não importado: não foi possível abrir o arquivo.")
            }
        }
    }

    fun iniciarAplicacaoImportacao(
        plano: PlanoImportacao,
        controle: ControleBackupEmAndamento = controleBackup,
        aplicarECarregarConfig: suspend () -> ConfigApp,
    ) {
        if (!controle.iniciar("Importando backup…")) return
        limparPrevia()
        limparFeedbackBackup()
        executarBackup(controle) {
            try {
                val nova = aplicarECarregarConfig()
                estadoConfig = EstadoTela.Sucesso(nova)
                configImportadaPendente = nova
                versaoConfigImportada++
                registrarSucessoBackup(
                    mensagem =
                        "Backup importado: ${plano.pacote.casos.size} casos e ${plano.pacote.analises.size + plano.pacote.conversas.size} sessões no total, mais o progresso e as configurações.",
                    titulo = "Backup importado",
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RegistroFalhas.registrar("importar backup", e)
                registrarErroBackup("Backup não importado: ocorreu um erro e nada foi alterado.")
            }
        }
    }

    private fun executarBackup(
        controle: ControleBackupEmAndamento,
        executar: suspend () -> Unit,
    ) {
        viewModelScope.launch {
            try {
                executar()
            } finally {
                controle.finalizar()
            }
        }
    }
}
