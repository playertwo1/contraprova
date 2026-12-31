package contraprova.analise

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CabecalhoEtapaAnaliseTest {
    @Test fun etapasMapeiamRotulosProgressoEAcessoAoDossieDe1A5() {
        val investigacao = metadadosEtapaAnalise(Etapa.INVESTIGACAO)
        assertEquals("1/5 · Investigar", investigacao.rotulo)
        assertEquals(0.2f, investigacao.progresso, 0.0001f)
        assertEquals("Progresso da análise: 20 por cento", investigacao.descricaoProgresso)
        assertTrue(investigacao.permiteDossie)

        val hipoteses = metadadosEtapaAnalise(Etapa.HIPOTESES)
        assertEquals("2/5 · Hipóteses", hipoteses.rotulo)
        assertEquals(0.4f, hipoteses.progresso, 0.0001f)
        assertEquals("Progresso da análise: 40 por cento", hipoteses.descricaoProgresso)
        assertTrue(hipoteses.permiteDossie)

        val decisao = metadadosEtapaAnalise(Etapa.DECISAO)
        assertEquals("3/5 · Decidir", decisao.rotulo)
        assertEquals(0.6f, decisao.progresso, 0.0001f)
        assertEquals("Progresso da análise: 60 por cento", decisao.descricaoProgresso)
        assertTrue(decisao.permiteDossie)

        val contraprova = metadadosEtapaAnalise(Etapa.CONTRAPROVA)
        assertEquals("4/5 · Contraprova", contraprova.rotulo)
        assertEquals(0.8f, contraprova.progresso, 0.0001f)
        assertEquals("Progresso da análise: 80 por cento", contraprova.descricaoProgresso)
        assertTrue(contraprova.permiteDossie)

        val resultado = metadadosEtapaAnalise(Etapa.RESULTADO)
        assertEquals("5/5 · Resultado", resultado.rotulo)
        assertEquals(1.0f, resultado.progresso, 0.0001f)
        assertEquals("Progresso da análise: 100 por cento", resultado.descricaoProgresso)
        assertFalse(resultado.permiteDossie)

        val concluida = metadadosEtapaAnalise(Etapa.CONCLUIDA)
        assertEquals("5/5 · Resultado", concluida.rotulo)
        assertEquals(1.0f, concluida.progresso, 0.0001f)
        assertFalse(concluida.permiteDossie)
    }

    @Test fun voltarPriorizaFecharFolhaDepoisCancelarIaEDepoisNavegar() {
        assertEquals(
            AcaoVoltarAnalise.FECHAR_FOLHA,
            resolverVoltarAnalise(Etapa.INVESTIGACAO, folhaAberta = true, iaAtiva = true),
        )
        assertEquals(
            AcaoVoltarAnalise.CANCELAR_IA,
            resolverVoltarAnalise(Etapa.INVESTIGACAO, folhaAberta = false, iaAtiva = true),
        )
        assertEquals(
            AcaoVoltarAnalise.CANCELAR_IA,
            resolverVoltarAnalise(Etapa.CONTRAPROVA, folhaAberta = false, iaAtiva = true),
        )
        assertEquals(
            AcaoVoltarAnalise.CANCELAR_IA,
            resolverVoltarAnalise(Etapa.RESULTADO, folhaAberta = false, iaAtiva = true),
        )
    }

    @Test fun voltarOciosoSegueNavegacaoEsperadaPorEtapa() {
        assertEquals(
            AcaoVoltarAnalise.ETAPA_HIPOTESES,
            resolverVoltarAnalise(Etapa.DECISAO, folhaAberta = false, iaAtiva = false),
        )
        assertEquals(
            AcaoVoltarAnalise.ETAPA_INVESTIGACAO,
            resolverVoltarAnalise(Etapa.HIPOTESES, folhaAberta = false, iaAtiva = false),
        )
        assertEquals(
            AcaoVoltarAnalise.IR_DOSSIE,
            resolverVoltarAnalise(Etapa.INVESTIGACAO, folhaAberta = false, iaAtiva = false),
        )
        assertEquals(
            AcaoVoltarAnalise.IR_INICIO,
            resolverVoltarAnalise(Etapa.CONTRAPROVA, folhaAberta = false, iaAtiva = false),
        )
        assertEquals(
            AcaoVoltarAnalise.IR_DOSSIE,
            resolverVoltarAnalise(Etapa.RESULTADO, folhaAberta = false, iaAtiva = false),
        )
        assertEquals(
            AcaoVoltarAnalise.IR_DOSSIE,
            resolverVoltarAnalise(Etapa.CONCLUIDA, folhaAberta = false, iaAtiva = false),
        )
    }

    @Test fun tituloEIndiceEtapaMapeiamTodasAsEtapas() {
        assertEquals("Investigar", tituloEtapaAnalise(Etapa.INVESTIGACAO))
        assertEquals("Hipóteses e contradições", tituloEtapaAnalise(Etapa.HIPOTESES))
        assertEquals("Decisão", tituloEtapaAnalise(Etapa.DECISAO))
        assertEquals("Contraprova", tituloEtapaAnalise(Etapa.CONTRAPROVA))
        assertEquals("Resultado da análise", tituloEtapaAnalise(Etapa.RESULTADO))
        assertEquals("Resultado da análise", tituloEtapaAnalise(Etapa.CONCLUIDA))

        assertEquals(1, indiceEtapaAnalise(Etapa.INVESTIGACAO))
        assertEquals(2, indiceEtapaAnalise(Etapa.HIPOTESES))
        assertEquals(3, indiceEtapaAnalise(Etapa.DECISAO))
        assertEquals(4, indiceEtapaAnalise(Etapa.CONTRAPROVA))
        assertEquals(5, indiceEtapaAnalise(Etapa.RESULTADO))
        assertEquals(5, indiceEtapaAnalise(Etapa.CONCLUIDA))
    }
}
