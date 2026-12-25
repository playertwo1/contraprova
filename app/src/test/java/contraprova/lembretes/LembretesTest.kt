package contraprova.lembretes

import contraprova.Rota
import contraprova.dados.ConfigApp
import contraprova.ia.FakeSharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class LembretesTest {
    private val zona = ZoneId.of("America/Sao_Paulo")

    @Test
    fun atrasoInicialNoMesmoDiaAntesDoHorarioPreferido() {
        val agora = ZonedDateTime.of(2026, 6, 15, 14, 30, 0, 0, zona)
        val atraso = calcularAtrasoInicialMs(agora, horaPreferida = 19, minutoPreferido = 0)
        assertEquals(Duration.ofHours(4).plusMinutes(30).toMillis(), atraso)
    }

    @Test
    fun atrasoInicialNoHorarioExatoAgendaParaODiaSeguinte() {
        val agora = ZonedDateTime.of(2026, 6, 15, 19, 0, 0, 0, zona)
        val atraso = calcularAtrasoInicialMs(agora, horaPreferida = 19, minutoPreferido = 0)
        assertEquals(Duration.ofHours(24).toMillis(), atraso)
    }

    @Test
    fun atrasoInicialAposHorarioPreferidoAgendaParaAmanha() {
        val agora = ZonedDateTime.of(2026, 6, 15, 20, 15, 0, 0, zona)
        val atraso = calcularAtrasoInicialMs(agora, horaPreferida = 19, minutoPreferido = 0)
        assertEquals(Duration.ofHours(22).plusMinutes(45).toMillis(), atraso)
    }

    @Test
    fun atrasoInicialCruzaMeiaNoiteCorretamente() {
        val agora = ZonedDateTime.of(2026, 6, 15, 23, 50, 0, 0, zona)
        val atraso = calcularAtrasoInicialMs(agora, horaPreferida = 0, minutoPreferido = 15)
        assertEquals(Duration.ofMinutes(25).toMillis(), atraso)
    }

    @Test
    fun atrasoInicialLimitaHoraEMinutoForaDaFaixa() {
        val agora = ZonedDateTime.of(2026, 6, 15, 23, 0, 0, 0, zona)
        val atraso = calcularAtrasoInicialMs(agora, horaPreferida = 99, minutoPreferido = 99)
        assertEquals(Duration.ofMinutes(59).toMillis(), atraso)
    }

    @Test
    fun lembretesDesligadosNaoGeramNotificacao() {
        val config = ConfigApp(lembretesAtivos = false)
        assertNull(decidirLembrete(config, revisoesPendentes = 5, sessoesNaSemana = 0))
    }

    @Test
    fun revisoesPendentesNoLimiteGeramNotificacaoParaRevisoesSingular() {
        val config =
            ConfigApp(
                lembretesAtivos = true,
                lembreteMinimoRevisoes = 1,
                lembreteMetaSemanal = true,
            )
        val conteudo = decidirLembrete(config, revisoesPendentes = 1, sessoesNaSemana = 0)
        assertNotNull(conteudo)
        assertEquals(DestinoLembrete.REVISOES, conteudo!!.destino)
        assertEquals(Rota.REVISOES, conteudo.destino.rota)
        assertTrue(conteudo.mensagem.contains("1 revisão pendente"))
    }

    @Test
    fun revisoesPendentesAcimaDoLimiteGeramNotificacaoPluralComPrioridadeSobreMeta() {
        val config =
            ConfigApp(
                lembretesAtivos = true,
                lembreteMinimoRevisoes = 3,
                lembreteMetaSemanal = true,
            )
        val conteudo = decidirLembrete(config, revisoesPendentes = 4, sessoesNaSemana = 1)
        assertNotNull(conteudo)
        assertEquals(DestinoLembrete.REVISOES, conteudo!!.destino)
        assertTrue(conteudo.mensagem.contains("4 revisões pendentes"))
    }

    @Test
    fun semRevisoesSuficientesEnviaLembreteDeMetaSemanalPlural() {
        val config =
            ConfigApp(
                lembretesAtivos = true,
                lembreteMinimoRevisoes = 3,
                lembreteMetaSemanal = true,
            )
        val conteudo = decidirLembrete(config, revisoesPendentes = 2, sessoesNaSemana = 1, metaSemanal = 3)
        assertNotNull(conteudo)
        assertEquals(DestinoLembrete.INICIO, conteudo!!.destino)
        assertEquals(Rota.INICIO, conteudo.destino.rota)
        assertTrue(conteudo.mensagem.contains("Faltam 2 sessões"))
    }

    @Test
    fun semRevisoesComUmaSessaoRestanteEnviaLembreteSingular() {
        val config =
            ConfigApp(
                lembretesAtivos = true,
                lembreteMinimoRevisoes = 1,
                lembreteMetaSemanal = true,
            )
        val conteudo = decidirLembrete(config, revisoesPendentes = 0, sessoesNaSemana = 2, metaSemanal = 3)
        assertNotNull(conteudo)
        assertEquals(DestinoLembrete.INICIO, conteudo!!.destino)
        assertTrue(conteudo.mensagem.contains("Falta 1 sessão"))
    }

    @Test
    fun semRevisoesEMetaCumpridaPermaneceSilencioso() {
        val config =
            ConfigApp(
                lembretesAtivos = true,
                lembreteMinimoRevisoes = 1,
                lembreteMetaSemanal = true,
            )
        assertNull(decidirLembrete(config, revisoesPendentes = 0, sessoesNaSemana = 3, metaSemanal = 3))
    }

    @Test
    fun semRevisoesEMetaSemanalDesligadaPermaneceSilencioso() {
        val config =
            ConfigApp(
                lembretesAtivos = true,
                lembreteMinimoRevisoes = 1,
                lembreteMetaSemanal = false,
            )
        assertNull(decidirLembrete(config, revisoesPendentes = 0, sessoesNaSemana = 0, metaSemanal = 3))
    }

    @Test
    fun resolverDestinoNotificacaoAceitaApenasRotasPermitidas() {
        assertEquals(Rota.REVISOES, resolverDestinoNotificacao(Rota.REVISOES.name))
        assertEquals(Rota.INICIO, resolverDestinoNotificacao(Rota.INICIO.name))
        assertNull(resolverDestinoNotificacao(Rota.AJUSTES.name))
        assertNull(resolverDestinoNotificacao("INVALIDA"))
        assertNull(resolverDestinoNotificacao(""))
        assertNull(resolverDestinoNotificacao(null))
    }

    @Test
    fun formatarHorarioLembreteUsaDoisDigitos() {
        assertEquals("07:05", formatarHorarioLembrete(7, 5))
        assertEquals("19:00", formatarHorarioLembrete(19, 0))
        assertEquals("23:59", formatarHorarioLembrete(28, 75))
    }

    @Test
    fun controleDeNotificacaoDiariaEvitaDuplicidadeNoMesmoDia() {
        val prefs = FakeSharedPreferences()
        val hoje = LocalDate.of(2026, 6, 15)
        val amanha = LocalDate.of(2026, 6, 16)
        assertFalse(jaNotificouNoDia(prefs, hoje))
        registrarNotificacaoNoDia(prefs, hoje)
        assertTrue(jaNotificouNoDia(prefs, hoje))
        assertFalse(jaNotificouNoDia(prefs, amanha))
    }
}
