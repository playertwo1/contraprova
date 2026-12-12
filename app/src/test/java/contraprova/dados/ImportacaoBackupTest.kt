package contraprova.dados

import contraprova.progresso.OrigemRevisao
import org.junit.Assert.*
import org.junit.Test

class ImportacaoBackupTest {
    private fun resumo(plano: PlanoImportacao, tipo: String) = plano.resumos.first { it.tipo == tipo }
    private fun recusa(recebido: DadosBackup, atual: DadosBackup = DadosBackup()): String {
        try { planejarImportacao(recebido, atual); fail("deveria recusar") } catch (e: IllegalArgumentException) { return e.message!! }
        throw AssertionError()
    }

    @Test fun registrosNovosEntramEIguaisSaoContados() {
        val atual = DadosBackup(casos = listOf(casoFicticio("c1")))
        val recebido = DadosBackup(casos = listOf(casoFicticio("c1"), casoFicticio("c2")), analises = listOf(analiseFicticia("a1", "c2")))
        val plano = planejarImportacao(recebido, atual)
        assertEquals(ResumoImportacao("Caso", novos = 1, substituidos = 0, mantidos = 0, iguais = 1), resumo(plano, "Caso"))
        assertEquals(1, resumo(plano, "Análise").novos)
        assertEquals(listOf("c1", "c2"), plano.pacote.casos.map { it.id })
        assertTrue(plano.conflitos.isEmpty()); assertTrue(plano.temMudancas)
    }
    @Test fun emConflitoVenceASessaoMaisRecente() {
        val atual = DadosBackup(casos = listOf(casoFicticio("c1")), analises = listOf(analiseFicticia("a1", "c1", atualizadaEm = 10), analiseFicticia("a2", "c1", atualizadaEm = 50)))
        val recebido = DadosBackup(casos = listOf(casoFicticio("c1")), analises = listOf(analiseFicticia("a1", "c1", atualizadaEm = 20), analiseFicticia("a2", "c1", atualizadaEm = 40)))
        val plano = planejarImportacao(recebido, atual)
        assertEquals(20L, plano.pacote.analises.first { it.id == "a1" }.atualizadaEm)
        assertEquals(50L, plano.pacote.analises.first { it.id == "a2" }.atualizadaEm)
        assertEquals(ResumoImportacao("Análise", 0, 1, 1, 0), resumo(plano, "Análise"))
        assertEquals(listOf(true, false), plano.conflitos.map { it.backupSubstitui })
    }
    @Test fun empateMantemORegistroAtual() {
        val atual = DadosBackup(casos = listOf(casoFicticio("c1")), analises = listOf(analiseFicticia("a1", "c1", 10).copy(etapa = contraprova.analise.Etapa.DECISAO)))
        val recebido = DadosBackup(casos = listOf(casoFicticio("c1")), analises = listOf(analiseFicticia("a1", "c1", 10)))
        val plano = planejarImportacao(recebido, atual)
        assertEquals(contraprova.analise.Etapa.DECISAO, plano.pacote.analises.single().etapa)
        assertEquals(1, resumo(plano, "Análise").mantidos)
    }
    @Test fun casoMarcadoComoFracoDepoisEhMaisRecente() {
        val fraco = casoFicticio("c1").copy(fraco = contraprova.caso.MotivoFraco("motivo", 99))
        val plano = planejarImportacao(DadosBackup(casos = listOf(fraco)), DadosBackup(casos = listOf(casoFicticio("c1"))))
        assertNotNull(plano.pacote.casos.single().fraco)
    }
    @Test fun mapaRevisaoEDiarioSeguemARegraDoMaisRecente() {
        val atual = DadosBackup(casos = listOf(casoFicticio("c1")),
            mapas = listOf(mapaFicticio("c1", "a1", geradoEm = 5)), revisoes = listOf(revisaoFicticia("r1", etapa = 2, proximaEm = 100)), diario = listOf(diarioFicticio("d1", criadaEm = 9, texto = "atual")))
        val recebido = DadosBackup(casos = listOf(casoFicticio("c1")),
            mapas = listOf(mapaFicticio("c1", "a1", geradoEm = 8)), revisoes = listOf(revisaoFicticia("r1", etapa = 1, proximaEm = 500)), diario = listOf(diarioFicticio("d1", criadaEm = 3, texto = "backup")))
        val plano = planejarImportacao(recebido, atual)
        assertEquals(8L, plano.pacote.mapas.single().geradoEm)
        assertEquals(2, plano.pacote.revisoes.single().etapa)
        assertEquals("atual", plano.pacote.diario.single().texto)
        assertEquals(3, plano.conflitos.size)
    }
    @Test fun configuracaoSempreVemDoBackup() {
        val cfg = ConfigApp(modoTema = ModoTema.ESCURO)
        assertEquals(cfg, planejarImportacao(DadosBackup(configuracao = cfg), DadosBackup(configuracao = ConfigApp(modoTema = ModoTema.CLARO))).pacote.configuracao)
    }
    @Test fun sessaoApontandoParaCasoInexistenteRecusaOBackupTodo() {
        val msg = recusa(DadosBackup(casos = listOf(casoFicticio("c1")), analises = listOf(analiseFicticia("a1", "fantasma"))))
        assertTrue(msg, msg.contains("análise") && msg.contains("Nada foi importado"))
        assertTrue(recusa(DadosBackup(conversas = listOf(conversaFicticia("v1", "fantasma")))).contains("conversa"))
    }
    @Test fun mapaApontandoParaCasoInexistenteRecusaOBackup() {
        assertTrue(recusa(DadosBackup(mapas = listOf(mapaFicticio("fantasma", "a1")))).contains("mapa"))
    }
    @Test fun revisaoDeConversaPrecisaDeMensagemExistente() {
        val orfa = revisaoFicticia("r1", OrigemRevisao.CONVERSA, referencia = "m-fantasma")
        assertTrue(recusa(DadosBackup(casos = listOf(casoFicticio("c1")), conversas = listOf(conversaFicticia("v1", "c1", mensagens = listOf("m1"))), revisoes = listOf(orfa))).contains("revisão"))
        val boa = revisaoFicticia("r2", OrigemRevisao.CONVERSA, referencia = "m1")
        planejarImportacao(DadosBackup(casos = listOf(casoFicticio("c1")), conversas = listOf(conversaFicticia("v1", "c1", mensagens = listOf("m1"))), revisoes = listOf(boa)), DadosBackup())
    }
    @Test fun relacaoPodeSerSatisfeitaPeloBancoAtual() {
        val atual = DadosBackup(casos = listOf(casoFicticio("c1")))
        val plano = planejarImportacao(DadosBackup(analises = listOf(analiseFicticia("a1", "c1"))), atual)
        assertEquals(1, plano.pacote.analises.size)
    }
    @Test fun relacaoQuebradaJaNoBancoAtualNaoBloqueiaBackupValido() {
        val atual = DadosBackup(analises = listOf(analiseFicticia("antiga", "sumiu")))
        val plano = planejarImportacao(DadosBackup(casos = listOf(casoFicticio("c1"))), atual)
        assertEquals(2, plano.pacote.analises.size + plano.pacote.casos.size)
    }
    @Test fun mensagemDeErroNaoRepeteConteudo() {
        val msg = recusa(DadosBackup(analises = listOf(analiseFicticia("segredo-id", "caso-segredo"))))
        assertFalse(msg.contains("segredo"))
    }
}
