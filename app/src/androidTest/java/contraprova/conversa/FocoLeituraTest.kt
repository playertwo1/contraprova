package contraprova.conversa

import android.content.Context
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class FocoLeituraTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val contexto: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val audio = contexto.getSystemService(AudioManager::class.java)
    private val foco = FocoLeitura(contexto)
    private val pedidosDoTeste = mutableListOf<AudioFocusRequest>()

    @Before
    fun montarTela() {
        compose.setContent { Text("Foco de áudio") }
    }

    @After
    fun devolverFocoDoTeste() {
        pedidosDoTeste.forEach { audio.abandonAudioFocusRequest(it) }
        pedidosDoTeste.clear()
        foco.soltar()
    }

    @Test
    fun assumirDevolveVerdadeiro() {
        assertTrue(foco.assumir { })
    }

    @Test
    fun outroAudioTirandoOFocoAvisaUmaVez() {
        val avisos = CopyOnWriteArrayList<String>()
        assertTrue(foco.assumir { avisos.add(it) })

        assertEquals(AudioManager.AUDIOFOCUS_REQUEST_GRANTED, pedirFocoConcorrente())

        compose.waitUntil(timeoutMillis = 5_000) { avisos.isNotEmpty() }
        esperarEntregaDeEventos()
        assertEquals(listOf("Leitura interrompida por outro áudio."), avisos.toList())
    }

    @Test
    fun depoisDeSoltarOutroAudioNaoAvisa() {
        val avisos = CopyOnWriteArrayList<String>()
        assertTrue(foco.assumir { avisos.add(it) })
        foco.soltar()

        assertEquals(AudioManager.AUDIOFOCUS_REQUEST_GRANTED, pedirFocoConcorrente())

        esperarEntregaDeEventos()
        assertTrue(avisos.isEmpty())
    }

    @Test
    fun foneDesconectadoAvisaUmaVez() {
        val avisos = CopyOnWriteArrayList<String>()
        assertTrue(foco.assumir { avisos.add(it) })

        foco.tratarFoneDesconectado()
        foco.tratarFoneDesconectado()

        compose.waitForIdle()
        assertEquals(listOf("Fone desconectado. A leitura parou."), avisos.toList())
    }

    /** A voz do sistema não pode tirar o foco da própria leitura. Só roda onde há voz em português. */
    @Test
    fun leituraRealTerminaSemSerInterrompida() {
        val erros = CopyOnWriteArrayList<String>()
        val terminou = CountDownLatch(1)
        val leitor = LeitorVozAndroid(contexto)
        try {
            leitor.falar("m1", "Bom dia.", aoTerminar = { terminou.countDown() }, aoErro = { erros.add(it) })
            terminou.await(20, TimeUnit.SECONDS)
            assumeTrue("Sem voz pt-BR: $erros", erros.none { "indisponível" in it })
            assertEquals(emptyList<String>(), erros.toList())
            assertEquals(0L, terminou.count)
        } finally {
            leitor.liberar()
        }
    }

    /** Outro pedido de foco feito pelo teste; ele é devolvido no @After. */
    private fun pedirFocoConcorrente(): Int {
        val pedido =
            AudioFocusRequest
                .Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setOnAudioFocusChangeListener { }
                .build()
        pedidosDoTeste.add(pedido)
        return audio.requestAudioFocus(pedido)
    }

    /** Dá tempo para o sistema entregar a mudança de foco na thread principal. */
    private fun esperarEntregaDeEventos() {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        Thread.sleep(500)
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
    }
}
