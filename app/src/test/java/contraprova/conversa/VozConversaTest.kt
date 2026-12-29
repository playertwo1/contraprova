package contraprova.conversa

import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class VozConversaTest {
    @Test fun mesclarTextoDitadoTrataRascunhoVazioExistenteEDitadoEmBranco() {
        assertEquals("Bom dia", mesclarTextoDitado("", "  Bom dia  "))
        assertEquals("Olá, tudo bem?", mesclarTextoDitado("Olá,", "tudo bem?"))
        assertEquals("Olá, tudo bem?", mesclarTextoDitado("Olá,   ", "  tudo bem? "))
        assertEquals("Rascunho intacto", mesclarTextoDitado("Rascunho intacto", "   "))
    }

    @Test fun textoConsentimentoDitadoDiferenciaProcessamentoLocalERemoto() {
        val local = textoConsentimentoDitado(reconhecimentoLocalDisponivel = true)
        val remoto = textoConsentimentoDitado(reconhecimentoLocalDisponivel = false)
        assertTrue(local.contains("local"))
        assertTrue(local.contains("pt-BR"))
        assertTrue(remoto.contains("servidores"))
        assertTrue(remoto.contains("pt-BR"))
    }

    @Test fun mensagemErroReconhecimentoTraduzCodigosDoAndroidParaMensagensClaras() {
        assertTrue(
            mensagemErroReconhecimento(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
                .contains("Permissão"),
        )
        assertTrue(
            mensagemErroReconhecimento(SpeechRecognizer.ERROR_NETWORK)
                .contains("conexão"),
        )
        assertTrue(
            mensagemErroReconhecimento(SpeechRecognizer.ERROR_NO_MATCH)
                .contains("entender"),
        )
        assertTrue(
            mensagemErroReconhecimento(SpeechRecognizer.ERROR_AUDIO)
                .contains("microfone"),
        )
        assertTrue(
            mensagemErroReconhecimento(SpeechRecognizer.ERROR_RECOGNIZER_BUSY)
                .contains("ocupado"),
        )
        assertTrue(
            mensagemErroReconhecimento(999)
                .contains("Continue digitando"),
        )
    }

    @Test fun reconhecedorVozAndroidAdiaChecagemDeDisponibilidadeECacheiaResultado() {
        var chamadasLocal = 0
        var chamadasRemoto = 0
        val reconhecedor =
            ReconhecedorVozAndroid(
                checarLocal = {
                    chamadasLocal++
                    false
                },
                checarRemoto = {
                    chamadasRemoto++
                    true
                },
            )
        assertEquals(0, chamadasLocal)
        assertEquals(0, chamadasRemoto)

        // Cancelar e liberar sem iniciar nunca devem disparar checagem ou IPC.
        reconhecedor.cancelar()
        reconhecedor.liberar()
        assertEquals(0, chamadasLocal)
        assertEquals(0, chamadasRemoto)

        val primeira = reconhecedor.verificarDisponibilidade()
        val segunda = reconhecedor.verificarDisponibilidade()
        assertEquals(true to false, primeira)
        assertEquals(primeira, segunda)
        assertTrue(reconhecedor.disponivel)
        assertFalse(reconhecedor.reconhecimentoLocalDisponivel)
        assertEquals(1, chamadasLocal)
        assertEquals(1, chamadasRemoto)
    }

    @Test fun leitorVozAndroidAdiaFocoETtsAtePrimeiraFala() {
        var focosCriados = 0
        var ttsCriados = 0
        val leitor =
            LeitorVozAndroid(
                criarFoco = {
                    focosCriados++
                    error("foco não deveria ser criado sem TTS")
                },
                despacharPrincipal = { it() },
                criarMotor = { _ ->
                    ttsCriados++
                    null
                },
            )
        assertTrue(leitor.disponivel)
        assertEquals(0, focosCriados)
        assertEquals(0, ttsCriados)

        leitor.parar()
        assertEquals(0, focosCriados)
        assertEquals(0, ttsCriados)

        var erroRecebido: String? = null
        var terminou = false
        leitor.falar("m1", "Olá", aoTerminar = { terminou = true }, aoErro = { erroRecebido = it })
        assertEquals(1, ttsCriados)
        assertEquals(0, focosCriados)
        assertTrue(terminou)
        assertTrue(erroRecebido != null)
        assertFalse(leitor.disponivel)
    }

    @Test fun leitorVozAndroidLiberadoSemFalarNaoCriaTtsNemFoco() {
        var focosCriados = 0
        var ttsCriados = 0
        val leitor =
            LeitorVozAndroid(
                criarFoco = {
                    focosCriados++
                    error("foco não deveria ser criado")
                },
                despacharPrincipal = { it() },
                criarMotor = { _ ->
                    ttsCriados++
                    null
                },
            )
        leitor.liberar()
        assertFalse(leitor.disponivel)
        assertEquals(0, focosCriados)
        assertEquals(0, ttsCriados)
    }

    @Test fun initSincronoRegistraProgressoAntesDeDefinirIdiomaEFalaEmSeguida() {
        val foco = FocoFalso()
        val motor = MotorTtsFalso(resultadoIdioma = TextToSpeech.LANG_AVAILABLE)
        val filaPrincipal = mutableListOf<() -> Unit>()

        val leitor =
            LeitorVozAndroid(
                criarFoco = { foco },
                despacharPrincipal = { filaPrincipal.add(it) },
                criarMotor = { aoIniciar ->
                    // Simula TextToSpeech disparando OnInitListener sincronamente no construtor.
                    aoIniciar(TextToSpeech.SUCCESS)
                    motor
                },
            )

        assertTrue(leitor.disponivel)
        assertTrue(motor.eventos.isEmpty())

        val terminou = AtomicBoolean(false)
        leitor.falar("m1", "Olá", aoTerminar = { terminou.set(true) }, aoErro = {})
        assertEquals(listOf("registrarProgresso", "definirIdioma:pt-BR"), motor.eventos)
        assertEquals(1, motor.falas.size)

        motor.concluirFala(motor.falas.single().second)
        assertFalse(terminou.get())
        filaPrincipal.forEach { it() }
        assertTrue(terminou.get())
    }

    @Test fun definirIdiomaNuloFalhaInitEDisparaErroETerminoParaPendente() {
        val foco = FocoFalso()
        val motor = MotorTtsFalso(resultadoIdioma = null)
        var aoIniciarCapturado: ((Int) -> Unit)? = null
        val filaPrincipal = mutableListOf<() -> Unit>()

        val leitor =
            LeitorVozAndroid(
                criarFoco = { foco },
                despacharPrincipal = { filaPrincipal.add(it) },
                criarMotor = { aoIniciar ->
                    aoIniciarCapturado = aoIniciar
                    motor
                },
            )

        val eventos = mutableListOf<String>()
        leitor.falar(
            mensagemId = "m1",
            texto = "Texto",
            aoTerminar = { eventos.add("terminar") },
            aoErro = { eventos.add("erro:$it") },
        )

        aoIniciarCapturado!!.invoke(TextToSpeech.SUCCESS)

        assertFalse(leitor.disponivel)
        assertTrue(motor.falas.isEmpty())
        assertTrue(eventos.isEmpty())

        filaPrincipal.forEach { it() }
        assertEquals(
            listOf(
                "erro:Voz em português (pt-BR) indisponível neste aparelho.",
                "terminar",
            ),
            eventos,
        )
    }

    @Test fun falhaInitComStatusErroDisparaErroETerminoParaPendenteNoDespachante() {
        val foco = FocoFalso()
        val motor = MotorTtsFalso()
        var aoIniciarCapturado: ((Int) -> Unit)? = null
        val filaPrincipal = mutableListOf<() -> Unit>()

        val leitor =
            LeitorVozAndroid(
                criarFoco = { foco },
                despacharPrincipal = { filaPrincipal.add(it) },
                criarMotor = { aoIniciar ->
                    aoIniciarCapturado = aoIniciar
                    motor
                },
            )

        val eventos = mutableListOf<String>()
        leitor.falar(
            mensagemId = "m1",
            texto = "Texto",
            aoTerminar = { eventos.add("terminar") },
            aoErro = { eventos.add("erro:$it") },
        )

        aoIniciarCapturado!!.invoke(TextToSpeech.ERROR)

        assertFalse(leitor.disponivel)
        assertTrue(eventos.isEmpty())
        filaPrincipal.forEach { it() }
        assertEquals(
            listOf(
                "erro:Leitura em voz alta indisponível neste aparelho.",
                "terminar",
            ),
            eventos,
        )
    }

    @Test fun idiomaNaoSuportadoDisparaErroETerminoParaPendenteNoDespachante() {
        val foco = FocoFalso()
        val motor = MotorTtsFalso(resultadoIdioma = TextToSpeech.LANG_MISSING_DATA)
        var aoIniciarCapturado: ((Int) -> Unit)? = null
        val filaPrincipal = mutableListOf<() -> Unit>()

        val leitor =
            LeitorVozAndroid(
                criarFoco = { foco },
                despacharPrincipal = { filaPrincipal.add(it) },
                criarMotor = { aoIniciar ->
                    aoIniciarCapturado = aoIniciar
                    motor
                },
            )

        val eventos = mutableListOf<String>()
        leitor.falar(
            mensagemId = "m1",
            texto = "Texto",
            aoTerminar = { eventos.add("terminar") },
            aoErro = { eventos.add("erro:$it") },
        )

        aoIniciarCapturado!!.invoke(TextToSpeech.SUCCESS)

        assertFalse(leitor.disponivel)
        filaPrincipal.forEach { it() }
        assertEquals(
            listOf(
                "erro:Voz em português (pt-BR) indisponível neste aparelho.",
                "terminar",
            ),
            eventos,
        )
    }

    @Test fun falarSubstituiPendenteAnteriorSemDispararCallbacksAntigos() {
        val foco = FocoFalso()
        val motor = MotorTtsFalso()
        var aoIniciarCapturado: ((Int) -> Unit)? = null

        val leitor =
            LeitorVozAndroid(
                criarFoco = { foco },
                despacharPrincipal = { it() },
                criarMotor = { aoIniciar ->
                    aoIniciarCapturado = aoIniciar
                    motor
                },
            )

        val eventosPrimeira = mutableListOf<String>()
        val eventosSegunda = mutableListOf<String>()
        leitor.falar("m1", "Primeira", aoTerminar = { eventosPrimeira.add("t1") }, aoErro = { eventosPrimeira.add(it) })
        leitor.falar("m2", "Segunda", aoTerminar = { eventosSegunda.add("t2") }, aoErro = { eventosSegunda.add(it) })

        aoIniciarCapturado!!.invoke(TextToSpeech.SUCCESS)

        assertEquals(1, motor.falas.size)
        assertEquals("Segunda", motor.falas.single().first)
        assertTrue(eventosPrimeira.isEmpty())

        motor.concluirFala(motor.falas.single().second)
        assertEquals(listOf("t2"), eventosSegunda)
        assertTrue(eventosPrimeira.isEmpty())
    }

    @Test fun liberarAntesDoInitDescartaPendenteENaoChamaFalar() {
        val foco = FocoFalso()
        val motor = MotorTtsFalso()
        var aoIniciarCapturado: ((Int) -> Unit)? = null

        val leitor =
            LeitorVozAndroid(
                criarFoco = { foco },
                despacharPrincipal = { it() },
                criarMotor = { aoIniciar ->
                    aoIniciarCapturado = aoIniciar
                    motor
                },
            )

        val eventos = mutableListOf<String>()
        leitor.falar("m1", "Primeira", aoTerminar = { eventos.add("t") }, aoErro = { eventos.add("e:$it") })
        leitor.liberar()
        aoIniciarCapturado!!.invoke(TextToSpeech.SUCCESS)

        assertFalse(leitor.disponivel)
        assertTrue(motor.falas.isEmpty())
        assertTrue(eventos.isEmpty())
        assertEquals(1, motor.encerramentos.get())
        assertFalse(motor.eventos.any { it.startsWith("definirIdioma") })
    }

    @Test fun trocaRapidaDeMensagemIgnoraCallbackAntigoENaoSoltaFocoDaNova() {
        val foco = FocoFalso()
        val motor = MotorTtsFalso()
        val filaPrincipal = mutableListOf<() -> Unit>()

        val leitor =
            LeitorVozAndroid(
                criarFoco = { foco },
                despacharPrincipal = { filaPrincipal.add(it) },
                criarMotor = { aoIniciar ->
                    aoIniciar(TextToSpeech.SUCCESS)
                    motor
                },
            )

        val eventosM1 = mutableListOf<String>()
        val eventosM2 = mutableListOf<String>()
        leitor.falar("m1", "Primeira", aoTerminar = { eventosM1.add("t1") }, aoErro = { eventosM1.add(it) })
        val utterance1 = motor.falas[0].second

        leitor.falar("m2", "Segunda", aoTerminar = { eventosM2.add("t2") }, aoErro = { eventosM2.add(it) })
        val utterance2 = motor.falas[1].second

        val solturasAntes = foco.solturas.get()
        // Callbacks atrasados da fala 1 não podem encerrar a fala 2 nem soltar o foco novo.
        motor.concluirFala(utterance1)
        motor.falharFala(utterance1)
        filaPrincipal.forEach { it() }
        filaPrincipal.clear()

        assertEquals(solturasAntes, foco.solturas.get())
        assertTrue(foco.ativo)
        assertTrue(eventosM1.isEmpty())
        assertTrue(eventosM2.isEmpty())

        // Apenas a fala 2 encerra a leitura atual e solta o foco.
        motor.concluirFala(utterance2)
        assertEquals(solturasAntes + 1, foco.solturas.get())
        assertFalse(foco.ativo)
        assertTrue(eventosM2.isEmpty())

        filaPrincipal.forEach { it() }
        assertEquals(listOf("t2"), eventosM2)
        assertTrue(eventosM1.isEmpty())
    }

    @Test fun erroAoFalarSoltaFocoEDisparaErroETerminoNoDespachante() {
        val foco = FocoFalso()
        val motor = MotorTtsFalso(resultadoFalar = TextToSpeech.ERROR)
        val filaPrincipal = mutableListOf<() -> Unit>()

        val leitor =
            LeitorVozAndroid(
                criarFoco = { foco },
                despacharPrincipal = { filaPrincipal.add(it) },
                criarMotor = { aoIniciar ->
                    aoIniciar(TextToSpeech.SUCCESS)
                    motor
                },
            )

        val eventos = mutableListOf<String>()
        leitor.falar("m1", "Texto", aoTerminar = { eventos.add("terminar") }, aoErro = { eventos.add("erro:$it") })

        assertFalse(foco.ativo)
        assertEquals(1, foco.solturas.get())
        assertTrue(eventos.isEmpty())

        filaPrincipal.forEach { it() }
        assertEquals(
            listOf(
                "erro:Não foi possível ler a mensagem em voz alta.",
                "terminar",
            ),
            eventos,
        )
    }

    @Test fun perdaDeFocoParaMotorSoltaFocoEDisparaCallbacksUmaVez() {
        val foco = FocoFalso()
        val motor = MotorTtsFalso(notificarStopAoParar = true)
        val filaPrincipal = mutableListOf<() -> Unit>()

        val leitor =
            LeitorVozAndroid(
                criarFoco = { foco },
                despacharPrincipal = { filaPrincipal.add(it) },
                criarMotor = { aoIniciar ->
                    aoIniciar(TextToSpeech.SUCCESS)
                    motor
                },
            )

        val eventos = mutableListOf<String>()
        leitor.falar("m1", "Texto", aoTerminar = { eventos.add("terminar") }, aoErro = { eventos.add("erro:$it") })

        foco.simularPerda("Leitura interrompida por outro áudio.")
        filaPrincipal.forEach { it() }

        assertFalse(foco.ativo)
        assertEquals(1, motor.paradas.get())
        assertEquals(
            listOf(
                "erro:Leitura interrompida por outro áudio.",
                "terminar",
            ),
            eventos,
        )
    }

    @Test fun callbacksDeThreadDeBinderSempreExecutamNaThreadDoDespachante() {
        val foco = FocoFalso()
        val motor = MotorTtsFalso()
        val threadPrincipal = Executors.newSingleThreadExecutor()
        val threadBinder = Executors.newSingleThreadExecutor()
        try {
            val nomeThreadPrincipal =
                threadPrincipal.submit<String> { Thread.currentThread().name }.get(5, TimeUnit.SECONDS)
            val threadsObservadas = CopyOnWriteArrayList<String>()
            val concluido = CountDownLatch(1)

            val leitor =
                LeitorVozAndroid(
                    criarFoco = { foco },
                    despacharPrincipal = { acao -> threadPrincipal.execute(acao) },
                    criarMotor = { aoIniciar ->
                        aoIniciar(TextToSpeech.SUCCESS)
                        motor
                    },
                )

            leitor.falar(
                mensagemId = "m1",
                texto = "Texto",
                aoTerminar = {
                    threadsObservadas.add(Thread.currentThread().name)
                    concluido.countDown()
                },
                aoErro = { threadsObservadas.add(Thread.currentThread().name) },
            )

            val idFala = motor.falas.single().second
            threadBinder.execute { motor.concluirFala(idFala) }

            assertTrue(concluido.await(5, TimeUnit.SECONDS))
            assertEquals(listOf(nomeThreadPrincipal), threadsObservadas.toList())
        } finally {
            threadPrincipal.shutdownNow()
            threadBinder.shutdownNow()
        }
    }

    @Test fun falarAplicaVelocidadePadraoAntesDeFalar() {
        val foco = FocoFalso()
        val motor = MotorTtsFalso()
        val leitor =
            LeitorVozAndroid(
                criarFoco = { foco },
                despacharPrincipal = { it() },
                criarMotor = { aoIniciar ->
                    aoIniciar(TextToSpeech.SUCCESS)
                    motor
                },
            )

        leitor.falar("m1", "Bom dia", aoTerminar = {}, aoErro = {})

        assertEquals(listOf(1.0f), motor.velocidades)
        assertEquals(listOf("definirVelocidade:1.0", "falar:Bom dia"), motor.operacoesFala)
    }

    @Test fun falarAplicaVelocidadeSolicitadaAntesDeFalar() {
        val foco = FocoFalso()
        val motor = MotorTtsFalso()
        var aoIniciarCapturado: ((Int) -> Unit)? = null
        val leitor =
            LeitorVozAndroid(
                criarFoco = { foco },
                despacharPrincipal = { it() },
                criarMotor = { aoIniciar ->
                    aoIniciarCapturado = aoIniciar
                    motor
                },
            )

        leitor.falar("m1", "Primeira", aoTerminar = {}, aoErro = {}, velocidade = 0.75f)
        aoIniciarCapturado!!.invoke(TextToSpeech.SUCCESS)
        leitor.falar("m2", "Segunda", aoTerminar = {}, aoErro = {}, velocidade = 1.5f)

        assertEquals(listOf(0.75f, 1.5f), motor.velocidades)
        assertEquals(
            listOf(
                "definirVelocidade:0.75",
                "falar:Primeira",
                "definirVelocidade:1.5",
                "falar:Segunda",
            ),
            motor.operacoesFala,
        )
    }

    @Test fun erroAoDefinirVelocidadeNaoImpedeFala() {
        val foco = FocoFalso()
        val motor = MotorTtsFalso(resultadoVelocidade = TextToSpeech.ERROR)
        val leitor =
            LeitorVozAndroid(
                criarFoco = { foco },
                despacharPrincipal = { it() },
                criarMotor = { aoIniciar ->
                    aoIniciar(TextToSpeech.SUCCESS)
                    motor
                },
            )

        var erroRecebido: String? = null
        leitor.falar("m1", "Proposta", aoTerminar = {}, aoErro = { erroRecebido = it }, velocidade = 1.25f)

        assertEquals(listOf(1.25f), motor.velocidades)
        assertEquals(1, motor.falas.size)
        assertEquals(null, erroRecebido)
    }

    @Test fun modoMaosLivresEncadeiaTurnoCompletoSemToquesManuais() {
        val ouvindo =
            proximoEstadoMaosLivres(
                EstadoMaosLivres.PAUSADO,
                EventoMaosLivres.Ativar(),
            )
        assertEquals(EstadoMaosLivres.OUVINDO, ouvindo)

        val contagem =
            proximoEstadoMaosLivres(
                ouvindo,
                EventoMaosLivres.DitadoEncerrado(textoAtual = "Podemos parcelar em duas vezes."),
            )
        assertEquals(EstadoMaosLivres.CONTAGEM_ENVIO, contagem)

        val pensando = proximoEstadoMaosLivres(contagem, EventoMaosLivres.ContagemConcluida)
        assertEquals(EstadoMaosLivres.CLIENTE_PENSANDO, pensando)

        val falando =
            proximoEstadoMaosLivres(
                pensando,
                EventoMaosLivres.RespostaClienteRecebida(fechado = false, iniciarLeitura = true),
            )
        assertEquals(EstadoMaosLivres.CLIENTE_FALANDO, falando)

        val rearmado =
            proximoEstadoMaosLivres(
                falando,
                EventoMaosLivres.LeituraConcluida(houveErro = false, fechado = false),
            )
        assertEquals(EstadoMaosLivres.OUVINDO, rearmado)
    }

    @Test fun modoMaosLivresPausaEmTextoVazioErroFocoSessaoFechadaECancelamentos() {
        assertEquals(
            EstadoMaosLivres.PAUSADO,
            proximoEstadoMaosLivres(
                EstadoMaosLivres.OUVINDO,
                EventoMaosLivres.DitadoEncerrado(textoAtual = "   "),
            ),
        )
        assertEquals(
            EstadoMaosLivres.PAUSADO,
            proximoEstadoMaosLivres(
                EstadoMaosLivres.OUVINDO,
                EventoMaosLivres.DitadoEncerrado(textoAtual = "Texto parcial", houveErro = true),
            ),
        )
        assertEquals(
            EstadoMaosLivres.PAUSADO,
            proximoEstadoMaosLivres(EstadoMaosLivres.CONTAGEM_ENVIO, EventoMaosLivres.EditarContagem),
        )
        assertEquals(
            EstadoMaosLivres.PAUSADO,
            proximoEstadoMaosLivres(EstadoMaosLivres.CONTAGEM_ENVIO, EventoMaosLivres.CancelarContagem),
        )
        assertEquals(
            EstadoMaosLivres.PAUSADO,
            proximoEstadoMaosLivres(EstadoMaosLivres.CLIENTE_PENSANDO, EventoMaosLivres.ErroRespostaCliente),
        )
        assertEquals(
            EstadoMaosLivres.PAUSADO,
            proximoEstadoMaosLivres(
                EstadoMaosLivres.CLIENTE_FALANDO,
                EventoMaosLivres.LeituraConcluida(houveErro = true, fechado = false),
            ),
        )
        assertEquals(
            EstadoMaosLivres.PAUSADO,
            proximoEstadoMaosLivres(
                EstadoMaosLivres.CLIENTE_FALANDO,
                EventoMaosLivres.LeituraConcluida(houveErro = false, fechado = true),
            ),
        )
        assertEquals(
            EstadoMaosLivres.PAUSADO,
            proximoEstadoMaosLivres(EstadoMaosLivres.OUVINDO, EventoMaosLivres.InterrupcaoExterna),
        )
        assertEquals(
            EstadoMaosLivres.PAUSADO,
            proximoEstadoMaosLivres(EstadoMaosLivres.CLIENTE_PENSANDO, EventoMaosLivres.SessaoFechada),
        )
    }

    @Test fun modoMaosLivresInterromperEFalarERetomarVoltamParaOuvindo() {
        assertEquals(
            EstadoMaosLivres.OUVINDO,
            proximoEstadoMaosLivres(EstadoMaosLivres.CLIENTE_FALANDO, EventoMaosLivres.InterromperEFalar),
        )
        assertEquals(
            EstadoMaosLivres.OUVINDO,
            proximoEstadoMaosLivres(EstadoMaosLivres.PAUSADO, EventoMaosLivres.Retomar),
        )
        assertEquals(
            EstadoMaosLivres.CLIENTE_PENSANDO,
            proximoEstadoMaosLivres(
                EstadoMaosLivres.PAUSADO,
                EventoMaosLivres.Ativar(carregando = true),
            ),
        )
        assertEquals(
            EstadoMaosLivres.CLIENTE_FALANDO,
            proximoEstadoMaosLivres(
                EstadoMaosLivres.PAUSADO,
                EventoMaosLivres.Ativar(lendo = true),
            ),
        )
    }

    @Test fun rotulosEProgressoDoModoMaosLivresRefletemOsCincoEstados() {
        assertEquals("Ouvindo", rotuloEstadoMaosLivres(EstadoMaosLivres.OUVINDO))
        assertEquals("Enviando em 2s", rotuloEstadoMaosLivres(EstadoMaosLivres.CONTAGEM_ENVIO, 2_000L))
        assertEquals("Enviando em 2s", rotuloEstadoMaosLivres(EstadoMaosLivres.CONTAGEM_ENVIO, 1_001L))
        assertEquals("Enviando em 1s", rotuloEstadoMaosLivres(EstadoMaosLivres.CONTAGEM_ENVIO, 1_000L))
        assertEquals("Enviando em 1s", rotuloEstadoMaosLivres(EstadoMaosLivres.CONTAGEM_ENVIO, 1L))
        assertEquals("Cliente pensando", rotuloEstadoMaosLivres(EstadoMaosLivres.CLIENTE_PENSANDO))
        assertEquals("Cliente falando", rotuloEstadoMaosLivres(EstadoMaosLivres.CLIENTE_FALANDO))
        assertEquals("Pausado", rotuloEstadoMaosLivres(EstadoMaosLivres.PAUSADO))

        assertEquals(1f, progressoContagemEnvio(2_000L, 2_000L), 0.001f)
        assertEquals(0.5f, progressoContagemEnvio(1_000L, 2_000L), 0.001f)
        assertEquals(0f, progressoContagemEnvio(0L, 2_000L), 0.001f)
        assertEquals(0f, progressoContagemEnvio(500L, 0L), 0.001f)
    }

    private class FocoFalso(
        var conceder: Boolean = true,
    ) : ControladorFocoLeitura {
        var ativo = false
            private set
        val solturas = AtomicInteger(0)
        private var aoPerderAtual: ((String) -> Unit)? = null

        @Synchronized
        override fun assumir(aoPerder: (String) -> Unit): Boolean {
            if (!conceder) return false
            ativo = true
            aoPerderAtual = aoPerder
            return true
        }

        @Synchronized
        override fun soltar() {
            ativo = false
            aoPerderAtual = null
            solturas.incrementAndGet()
        }

        fun simularPerda(motivo: String) {
            val callback =
                synchronized(this) {
                    val atual = aoPerderAtual
                    ativo = false
                    aoPerderAtual = null
                    atual
                }
            callback?.invoke(motivo)
        }
    }

    private class MotorTtsFalso(
        private val resultadoIdioma: Int? = TextToSpeech.LANG_AVAILABLE,
        private val resultadoVelocidade: Int = TextToSpeech.SUCCESS,
        private val resultadoFalar: Int = TextToSpeech.SUCCESS,
        private val notificarStopAoParar: Boolean = false,
    ) : MotorTts {
        val eventos = CopyOnWriteArrayList<String>()
        val velocidades = CopyOnWriteArrayList<Float>()
        val operacoesFala = CopyOnWriteArrayList<String>()
        val falas = CopyOnWriteArrayList<Pair<String, String>>()
        val paradas = AtomicInteger(0)
        val encerramentos = AtomicInteger(0)

        @Volatile private var aoTerminar: ((String?) -> Unit)? = null

        @Volatile private var aoErro: ((String?) -> Unit)? = null

        @Volatile private var ultimaUtterance: String? = null

        override fun definirIdioma(locale: Locale): Int? {
            eventos.add("definirIdioma:${locale.toLanguageTag()}")
            return resultadoIdioma
        }

        override fun definirVelocidade(velocidade: Float): Int {
            velocidades.add(velocidade)
            operacoesFala.add("definirVelocidade:$velocidade")
            return resultadoVelocidade
        }

        override fun registrarProgresso(
            aoTerminar: (String?) -> Unit,
            aoErro: (String?) -> Unit,
        ) {
            eventos.add("registrarProgresso")
            this.aoTerminar = aoTerminar
            this.aoErro = aoErro
        }

        override fun falar(
            texto: String,
            utteranceId: String,
        ): Int {
            ultimaUtterance = utteranceId
            operacoesFala.add("falar:$texto")
            falas.add(texto to utteranceId)
            return resultadoFalar
        }

        override fun parar() {
            paradas.incrementAndGet()
            if (notificarStopAoParar) {
                aoTerminar?.invoke(ultimaUtterance)
            }
        }

        override fun encerrar() {
            encerramentos.incrementAndGet()
        }

        fun concluirFala(utteranceId: String) {
            aoTerminar?.invoke(utteranceId)
        }

        fun falharFala(utteranceId: String) {
            aoErro?.invoke(utteranceId)
        }
    }
}
