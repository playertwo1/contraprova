package contraprova.relatorio

import contraprova.analise.Avaliacao
import contraprova.analise.Criterio
import contraprova.analise.Decisao
import contraprova.analise.Etapa
import contraprova.analise.Nota
import contraprova.analise.NotaCriterio
import contraprova.analise.OpcaoDecisao
import contraprova.analise.Pergunta
import contraprova.analise.SessaoAnalise
import contraprova.analise.TipoNota
import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.conversa.Autor
import contraprova.conversa.AvaliacaoConversa
import contraprova.conversa.ComentarioReplay
import contraprova.conversa.CriterioConversa
import contraprova.conversa.Mensagem
import contraprova.conversa.NotaCriterioConversa
import contraprova.conversa.OrigemConversa
import contraprova.conversa.RitmoFala
import contraprova.conversa.SessaoConversa
import contraprova.conversa.TipoComentario
import contraprova.progresso.CATALOGO_PONTOS
import contraprova.progresso.CicloProgresso
import contraprova.progresso.ContraprovaCiclo
import contraprova.progresso.MapaPontosCegos
import contraprova.progresso.MetricasCiclo
import contraprova.progresso.RecorrenciaCiclo
import contraprova.progresso.SemanaCiclo
import contraprova.progresso.SituacaoRecorrencia
import contraprova.progresso.resultadoDasMetas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class MontadorRelatorioTest {
    private val zonaUtc = ZoneOffset.UTC
    private val dataBaseMs = Instant.parse("2026-12-23T12:00:00Z").toEpochMilli()

    private fun casoFicticio(nome: String = "Metalúrgica Planalto Ltda"): Caso =
        Caso(
            id = "caso-1",
            empresa =
                Empresa(
                    nomeFantasia = nome,
                    razaoSocial = "$nome S.A.",
                    setor = "Metalurgia",
                    cidadeUf = "Joinville/SC",
                    fundadaEm = 2012,
                    funcionarios = 85,
                    historia = "Empresa fictícia de peças industriais.",
                ),
            nivel = Nivel.INTERMEDIARIO,
            incomum = false,
            pedido =
                Pedido(
                    linha = "Capital de giro",
                    valor = 500_000L,
                    prazoMeses = 24,
                    finalidade = "Reforço de estoque e prazo de clientes",
                    carenciaMeses = 3,
                ),
            dre = Dre("2025", 10_000_000, 1_000_000, 9_000_000, 5_500_000, 2_000_000, 1_500_000, 200_000, -300_000, 1_000_000),
            balanco = Balanco("31/12/2025", 3_000_000, 4_000_000, 7_000_000, 2_000_000, 2_000_000, 3_000_000, 7_000_000, 55, 35, 40),
            fluxo = FluxoCaixa("2025", 1_400_000, 600_000, 900_000),
            dividas = emptyList(),
            garantias = emptyList(),
            documentosFaltantes = emptyList(),
            fatosOcultos = emptyList(),
            criadoEm = dataBaseMs,
        )

    private val criteriosConversa =
        listOf(
            CriterioConversa("abertura", "Abertura e contexto", "Criou contexto?", 15),
            CriterioConversa("escuta", "Escuta e descoberta", "Investigou objeções?", 25),
            CriterioConversa("valor", "Ancoragem de valor", "Ancorou retorno?", 20),
        )

    @Test
    fun conversaSemAvaliacaoRetornaNulo() {
        val sessao =
            SessaoConversa(
                id = "conv-vazia",
                casoId = "caso-1",
                avaliacao = null,
                criadaEm = dataBaseMs,
                atualizadaEm = dataBaseMs,
            )
        assertNull(montarRelatorioConversa(casoFicticio(), sessao, criteriosConversa, zonaUtc, dataBaseMs))
    }

    @Test
    fun conversaIncluiMetadadosPontuacaoEExcluiTranscricaoCompletaERitmo() {
        val falaCitada =
            Mensagem(
                id = "m1",
                autor = Autor.GERENTE,
                texto = "Qual impacto esse prazo de 60 dias traz para o caixa mensal?",
                enviadaEm = dataBaseMs,
                ritmo = RitmoFala(duracaoMs = 8_000, palavras = 12, pausas = 2),
            )
        val falaNaoCitada =
            Mensagem(
                id = "m2",
                autor = Autor.CLIENTE,
                texto = "FALA_NAO_CITADA_TRANSCRICAO_BRUTA_SECRETA_999",
                enviadaEm = dataBaseMs + 1000,
            )
        val falaMelhoria =
            Mensagem(
                id = "m3",
                autor = Autor.GERENTE,
                texto = "Podemos fechar a taxa hoje mesmo.",
                enviadaEm = dataBaseMs + 2000,
            )
        val avaliacao =
            AvaliacaoConversa(
                criterios =
                    listOf(
                        NotaCriterioConversa(
                            criterioId = "escuta",
                            nota = 22,
                            justificativa = "Explorou bem o gargalo de caixa. Faltou validar a sazonalidade. Como o faturamento varia no inverno?",
                            mensagens = listOf("m1"),
                        ),
                        NotaCriterioConversa(
                            criterioId = "valor",
                            nota = 14,
                            justificativa = "Pressionou o fechamento antes de consolidar retorno.",
                            mensagens = listOf("m3"),
                        ),
                    ),
                total = 82,
                resumo = "Condução clara das objeções de prazo, com espaço para aprofundar a ancoragem de valor.",
                comentarios =
                    listOf(
                        ComentarioReplay("m1", TipoComentario.PONTO_FORTE, "Boa pergunta aberta sobre caixa."),
                        ComentarioReplay(
                            "m3",
                            TipoComentario.PONTO_FRACO,
                            "Fechamento precipitado.",
                            reescrita = "Antes de falar de taxa, faz sentido validarmos o ganho trimestral?",
                        ),
                    ),
                avaliadaEm = dataBaseMs,
                resumoMensagens = listOf("m1"),
            )
        val sessao =
            SessaoConversa(
                id = "conv-1",
                casoId = "caso-1",
                mensagens = listOf(falaCitada, falaNaoCitada, falaMelhoria),
                encerramento = "Cliente pediu proposta formal por escrito",
                avaliacao = avaliacao,
                criadaEm = dataBaseMs,
                atualizadaEm = dataBaseMs,
                modelo = "gpt-5-mini",
                versaoPrompt = "v3+v4",
                dicasUsadas = 2,
            )

        val relatorio =
            montarRelatorioConversa(casoFicticio(), sessao, criteriosConversa, zonaUtc, dataBaseMs)
        assertNotNull(relatorio)
        relatorio!!

        assertEquals("Metalúrgica Planalto Ltda", relatorio.tituloPrincipal)
        assertEquals("82/100", relatorio.pontuacaoDestaque)
        assertTrue(relatorio.subtitulo.contains("23/12/2026"))
        assertTrue(relatorio.subtitulo.contains("2 dicas"))

        // Todas as seções marcadas, inclusive procedência
        val todasSecoes = relatorio.secoes.map { it.id }.toSet()
        val textoCompleto = formatarTextoResumo(relatorio, todasSecoes)

        // Consistência de notas, citações, reescritas e procedência
        assertTrue(textoCompleto.contains("82/100"))
        assertTrue(textoCompleto.contains("Entrega da fala"))
        assertTrue(textoCompleto.contains("Equilíbrio de fala:"))
        assertTrue(textoCompleto.contains("90 ppm"))
        assertTrue(textoCompleto.contains("Escuta e descoberta: 22/25"))
        assertTrue(textoCompleto.contains(falaCitada.texto))
        assertTrue(textoCompleto.contains("Antes de falar de taxa, faz sentido validarmos o ganho trimestral?"))
        assertTrue(textoCompleto.contains("gpt-5-mini"))
        assertTrue(textoCompleto.contains("v3+v4"))

        // Privacidade: transcrição completa não citada, ritmo/áudio, diário e credenciais nunca entram
        assertFalse(textoCompleto.contains("FALA_NAO_CITADA_TRANSCRICAO_BRUTA_SECRETA_999"))
        assertFalse(textoCompleto.contains("palavras por minuto"))
        assertFalse(textoCompleto.contains("sk-"))
        assertFalse(textoCompleto.contains("Bearer"))
        assertTrue(textoCompleto.contains(AVISO_PRIVACIDADE_RELATORIO))

        // Procedência vem desmarcada por padrão
        val padrao = relatorio.secoesPadrao()
        assertFalse(SecoesRelatorio.PROCEDENCIA_MODELO in padrao)
        val textoPadrao = formatarTextoResumo(relatorio, padrao)
        assertFalse(textoPadrao.contains("gpt-5-mini"))
    }

    @Test
    fun encontroSemResultadoDaMissaoNaoAfirmaMissaoEmAberto() {
        fun texto(missaoCumprida: Boolean?): String {
            val avaliacao = AvaliacaoConversa(emptyList(), 70, "Resumo.", emptyList(), dataBaseMs, missaoCumprida = missaoCumprida)
            val sessao =
                SessaoConversa("enc-1", "caso-1", origem = OrigemConversa.ENCONTRO, avaliacao = avaliacao, criadaEm = dataBaseMs, atualizadaEm = dataBaseMs)
            val relatorio = montarRelatorioConversa(casoFicticio(), sessao, criteriosConversa, zonaUtc, dataBaseMs)!!
            return formatarTextoResumo(relatorio, relatorio.secoes.map { it.id }.toSet())
        }

        assertFalse(texto(null).contains("Missão"))
        assertTrue(texto(false).contains("Missão em aberto"))
        assertTrue(texto(true).contains("Missão cumprida"))
    }

    @Test
    fun analiseIncluiConfiancaCriteriosPontosCegosEExcluiPerguntasNaoCitadas() {
        val avaliacao =
            Avaliacao(
                criterios =
                    listOf(
                        NotaCriterio(
                            criterio = Criterio.CAPACIDADE_PAGAMENTO,
                            pontos = 24,
                            evidencia = "EBITDA cobre 1,5x o serviço da dívida",
                            comentario = "Boa leitura de geração operacional. Faltou testar estresse de receita.",
                        ),
                        NotaCriterio(
                            criterio = Criterio.RISCO,
                            pontos = 16,
                            evidencia = "Concentração em dois clientes relevantes",
                            comentario = "Identificou risco comercial relevante.",
                        ),
                    ),
                total = 78,
                observado = listOf("Prazo médio de recebimento em 55 dias."),
                inferencia = listOf("Capital de giro pressionado pela carteira."),
                desconhecido = listOf("Qualidade dos recebíveis vencidos."),
                desfechosAlternativos = listOf("Reduzir limite com garantia real."),
                avaliadaEm = dataBaseMs,
            )
        val sessao =
            SessaoAnalise(
                id = "ana-1",
                casoId = "caso-1",
                etapa = Etapa.CONCLUIDA,
                perguntas =
                    listOf(
                        Pergunta("p1", "EBITDA cobre 1,5x o serviço da dívida?", "Sim, em 2025.", emptyList(), dataBaseMs),
                        Pergunta("p2", "PERGUNTA_BRUTA_NAO_CITADA_XYZ", "RESPOSTA_BRUTA_NAO_CITADA_XYZ", emptyList(), dataBaseMs),
                    ),
                notas =
                    listOf(
                        Nota("n1", TipoNota.HIPOTESE, "Concentração em dois clientes relevantes", emptyList(), dataBaseMs),
                    ),
                decisao = Decisao(opcao = OpcaoDecisao.APROVAR_COM_CONDICOES, justificativa = "Aprovo condicionado à garantia.", confianca = 70),
                avaliacao = avaliacao,
                criadaEm = dataBaseMs,
                atualizadaEm = dataBaseMs,
                modelo = "gpt-5",
                versaoPrompt = "inv2+con1+ava3",
                confiancaAntes = 75,
                confiancaDepois = 65,
            )
        val pontoCatalogo = CATALOGO_PONTOS.first()
        val mapa =
            MapaPontosCegos(
                casoId = "caso-1",
                sessaoId = "ana-1",
                esquecidos = listOf(pontoCatalogo.id),
                cobertos = emptyList(),
                riscosDoCaso = listOf("Dependência de fornecedor único"),
                geradoEm = dataBaseMs,
            )

        val relatorio = montarRelatorioAnalise(casoFicticio(), sessao, mapa, zonaUtc, dataBaseMs)
        assertNotNull(relatorio)
        relatorio!!

        assertEquals("78/100", relatorio.pontuacaoDestaque)
        val texto = formatarTextoResumo(relatorio, relatorio.secoes.map { it.id }.toSet())
        assertTrue(texto.contains("78/100"))
        assertTrue(texto.contains("Capacidade de pagamento: 24/30"))
        assertTrue(texto.contains("EBITDA cobre 1,5x o serviço da dívida"))
        assertTrue(texto.contains("Confiança antes da contraprova: 75% · depois: 65% · caiu 10 pontos."))
        assertTrue(texto.contains(pontoCatalogo.texto))
        assertTrue(texto.contains("Dependência de fornecedor único"))
        assertTrue(texto.contains("gpt-5"))
        assertFalse(texto.contains("PERGUNTA_BRUTA_NAO_CITADA_XYZ"))
        assertFalse(texto.contains("RESPOSTA_BRUTA_NAO_CITADA_XYZ"))

        // Toggle de Pontos cegos remove a seção quando desmarcado
        val semPontosCegos = relatorio.secoesPadrao() - SecoesRelatorio.PONTOS_CEGOS
        val textoSemPontos = formatarTextoResumo(relatorio, semPontosCegos)
        assertFalse(textoSemPontos.contains("Dependência de fornecedor único"))
    }

    @Test
    fun analiseSemAvaliacaoRetornaNulo() {
        val sessao = SessaoAnalise(id = "ana-vazia", casoId = "caso-1", avaliacao = null, criadaEm = dataBaseMs, atualizadaEm = dataBaseMs)
        assertNull(montarRelatorioAnalise(casoFicticio(), sessao, null, zonaUtc, dataBaseMs))
    }

    @Test
    fun cicloIncluiDenominadoresAmostraCurtaIntervalosVaziosESemTextoDeDiario() {
        val diaMs = 86_400_000L
        val inicio = Instant.parse("2026-11-01T00:00:00Z").toEpochMilli()
        val fim = inicio + 28 * diaMs
        val pontoRecorrente = CATALOGO_PONTOS.first()
        val semanas =
            listOf(
                SemanaCiclo(1, inicio, inicio + 7 * diaMs, 3, 3, 0, 0, 14.5, 2, 2, 2, 1),
                SemanaCiclo(2, inicio + 7 * diaMs, inicio + 14 * diaMs, 0, 0, 0, 0, null, 0, 0, 0, 0),
                SemanaCiclo(3, inicio + 14 * diaMs, inicio + 21 * diaMs, 1, 0, 1, 0, 8.0, 1, 0, 1, 0),
                SemanaCiclo(4, inicio + 21 * diaMs, fim, 0, 0, 0, 0, null, 0, 0, 0, 0),
            )
        val metricas =
            MetricasCiclo(
                ciclo = CicloProgresso(inicio, fim, iniciadoPeloUsuario = true),
                semanas = semanas,
                semanasComHabito = 1,
                recorrencia =
                    RecorrenciaCiclo(
                        situacao = SituacaoRecorrencia.AMOSTRA_INSUFICIENTE,
                        recorrentesSemana1 = listOf(pontoRecorrente),
                        recorrentesSemana4 = listOf(pontoRecorrente),
                        casosNovosAteSemana1 = 2,
                        casosNovosAteSemana4 = 3,
                    ),
                contraprova = ContraprovaCiclo(contraprovasRespondidas = 2, casosComContraprova = 2, casosComNaoTinhaPensado = 1),
                entradasDiario = 2,
                casosNovos = 3,
                repeticoes = 1,
                casosSemMapa = 1,
            )
        val agoraDepois = fim + diaMs
        val relatorio = montarRelatorioCiclo(metricas, agoraDepois, zonaUtc)
        val texto = formatarTextoResumo(relatorio, relatorio.secoes.map { it.id }.toSet())

        // Consistência com resultadoDasMetas
        val metasUi = resultadoDasMetas(metricas, agoraDepois)
        metasUi.forEach { meta ->
            assertTrue("Meta ${meta.nome} ausente", texto.contains(meta.nome))
            assertTrue("Status ${meta.status.rotulo} ausente", texto.contains(meta.status.rotulo))
        }
        assertTrue(texto.contains("01/11/2026 a 28/11/2026"))
        assertTrue(texto.contains("Intervalo sem sessões avaliadas."))
        assertTrue(texto.contains("amostra insuficiente"))
        assertTrue(texto.contains("Amostra curta em Contraprova"))
        assertTrue(texto.contains("Casos novos: 3"))
        assertTrue(texto.contains("Registros no diário (apenas contagem, sem textos pessoais): 2"))
        assertTrue(texto.contains(pontoRecorrente.texto))
    }

    @Test
    fun cicloSemSessoesExibeOrientacaoDeEstadoVazio() {
        val diaMs = 86_400_000L
        val inicio = Instant.parse("2026-12-01T00:00:00Z").toEpochMilli()
        val fim = inicio + 28 * diaMs
        val semanas =
            (1..4).map { n ->
                SemanaCiclo(n, inicio + (n - 1) * 7 * diaMs, inicio + n * 7 * diaMs, 0, 0, 0, 0, null, 0, 0, 0, 0)
            }
        val metricas =
            MetricasCiclo(
                ciclo = CicloProgresso(inicio, fim, iniciadoPeloUsuario = true),
                semanas = semanas,
                semanasComHabito = 0,
                recorrencia = RecorrenciaCiclo(SituacaoRecorrencia.AMOSTRA_INSUFICIENTE, emptyList(), emptyList(), 0, 0),
                contraprova = ContraprovaCiclo(0, 0, 0),
                entradasDiario = 0,
                casosNovos = 0,
                repeticoes = 0,
                casosSemMapa = 0,
            )
        val relatorio = montarRelatorioCiclo(metricas, inicio + diaMs, zonaUtc)
        val texto = formatarTextoResumo(relatorio, relatorio.secoesPadrao())
        assertTrue(texto.contains("Nenhuma sessão avaliada neste período até o momento."))
        assertTrue(texto.contains("Ainda não começou"))
    }
}
