package contraprova.dados

import contraprova.analise.ArquivoSessoes
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.ArquivoConversasRoom
import contraprova.conversa.Autor
import contraprova.conversa.AvaliacaoConversa
import contraprova.conversa.CriterioConversa
import contraprova.conversa.Mensagem
import contraprova.conversa.NotaCriterioConversa
import contraprova.conversa.OrigemConversa
import contraprova.conversa.PersonaCliente
import contraprova.conversa.SessaoConversa
import contraprova.progresso.ArquivoProgresso
import contraprova.progresso.ChaveRevisao
import contraprova.progresso.CicloProgresso
import contraprova.progresso.EntradaDiario
import contraprova.progresso.ItemRevisao
import contraprova.progresso.MapaPontosCegos
import contraprova.progresso.MapeadorPontosCegos
import contraprova.progresso.OrigemRevisao
import contraprova.progresso.PontoChave
import contraprova.progresso.RetencaoRevisao
import contraprova.progresso.ServicoProgressoPadrao
import contraprova.progresso.TrechoAtivo
import contraprova.progresso.carregarEstadoDosCasos
import contraprova.progresso.estadoParaCasoDoDia
import contraprova.progresso.novoCiclo
import contraprova.relatorio.BlocoRelatorio
import contraprova.relatorio.SecoesRelatorio
import contraprova.relatorio.montarRelatorioConversa
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class EncontrosDadosBackupD9PdfTest {
    private val zonaUtc = ZoneOffset.UTC
    private val inicioSemanaMs =
        LocalDate
            .of(2026, 12, 28)
            .atStartOfDay(zonaUtc)
            .toInstant()
            .toEpochMilli()
    private val avaliadaNaSemanaMs = inicioSemanaMs + 10_000_000L

    private fun personaFicticia() =
        PersonaCliente(
            nome = "Carlos Menezes",
            idade = 52,
            cargo = "Proprietário",
            temperamento = "Cético",
            estiloFala = "Direto",
            prioridades = listOf("Previsibilidade"),
            irritaCom = listOf("Promessa vaga"),
            objecoes = listOf("Taxa"),
            naoAceita = "Cláusula oculta",
        )

    private fun encontroAvaliado(
        id: String = "enc-1",
        atualizadaEm: Long = avaliadaNaSemanaMs,
        missaoCumprida: Boolean? = true,
        justificativaMissao: String? = "Agendou retorno com a contadora na quinta.",
    ) = SessaoConversa(
        id = id,
        casoId = "",
        persona = personaFicticia(),
        mensagens =
            listOf(
                Mensagem("m1", Autor.GERENTE, "Bom dia, como está o caixa?", inicioSemanaMs + 1000),
                Mensagem("m2", Autor.CLIENTE, "Está apertado no fim do mês.", inicioSemanaMs + 2000),
            ),
        avaliacao =
            AvaliacaoConversa(
                criterios =
                    listOf(
                        NotaCriterioConversa("abertura", 15, "Boa abertura.", listOf("m1")),
                    ),
                total = 78,
                resumo = "Conduziu bem a conversa inicial.",
                comentarios = emptyList(),
                avaliadaEm = atualizadaEm,
                missaoCumprida = missaoCumprida,
                justificativaMissao = justificativaMissao,
            ),
        criadaEm = inicioSemanaMs + 1000,
        atualizadaEm = atualizadaEm,
        origem = OrigemConversa.ENCONTRO,
        clienteId = "carlos_padaria",
        situacaoId = "relacionamento_inicial",
        nivelEncontro = 2,
        versaoConteudo = 2,
        treinadorLigado = false,
        aberturaIndice = 0,
    )

    @Test fun backupLegadoSemCamposDeEncontroImportaSemErro() {
        val jsonLegado =
            """{"id":"conv-legada","casoId":"c1","criadaEm":1000,"atualizadaEm":2000}"""
        val sessao = Json { ignoreUnknownKeys = true }.decodeFromString(SessaoConversa.serializer(), jsonLegado)
        assertEquals(OrigemConversa.CASO, sessao.origem)
        assertFalse(sessao.ehEncontro)
        assertNull(sessao.clienteId)
        assertNull(sessao.situacaoId)
    }

    @Test fun backupComEncontroRestauraSemCasoESemDuplicar() =
        runTest {
            val encontro = encontroAvaliado()
            val recebido = DadosBackup(conversas = listOf(encontro))
            val plano1 = planejarImportacao(recebido = recebido, atual = DadosBackup(), zona = zonaUtc)
            assertEquals(1, plano1.pacote.conversas.size)
            assertEquals(1, plano1.resumos.first { it.tipo == "Conversa" }.novos)

            val restauracaoDao = FakeRestauracaoDao()
            ImportadorBackup(restauracaoDao).aplicar(plano1)
            val entidade = restauracaoDao.sessoes.single()
            assertNull(entidade.casoId)
            assertEquals("ENCONTRO", entidade.origem)
            assertEquals("carlos_padaria", entidade.clienteId)
            assertEquals("relacionamento_inicial", entidade.situacaoId)

            val plano2 = planejarImportacao(recebido = recebido, atual = plano1.pacote, zona = zonaUtc)
            assertEquals(1, plano2.pacote.conversas.size)
            assertEquals(0, plano2.resumos.first { it.tipo == "Conversa" }.novos)
            assertEquals(1, plano2.resumos.first { it.tipo == "Conversa" }.iguais)
        }

    @Test fun backupComConflitoDeEncontroPreservaMaisRecente() {
        val antigo = encontroAvaliado(id = "enc-1", atualizadaEm = 10_000L, justificativaMissao = "Versão antiga")
        val recente = encontroAvaliado(id = "enc-1", atualizadaEm = 20_000L, justificativaMissao = "Versão recente")

        val plano = planejarImportacao(recebido = DadosBackup(conversas = listOf(recente)), atual = DadosBackup(conversas = listOf(antigo)), zona = zonaUtc)
        assertEquals(
            20_000L,
            plano.pacote.conversas
                .single()
                .atualizadaEm,
        )
        assertEquals(
            "Versão recente",
            plano.pacote.conversas
                .single()
                .avaliacao
                ?.justificativaMissao,
        )
        assertTrue(plano.conflitos.single().backupSubstitui)

        val planoInverso = planejarImportacao(recebido = DadosBackup(conversas = listOf(antigo)), atual = DadosBackup(conversas = listOf(recente)), zona = zonaUtc)
        assertEquals(
            20_000L,
            planoInverso.pacote.conversas
                .single()
                .atualizadaEm,
        )
        assertFalse(planoInverso.conflitos.single().backupSubstitui)
    }

    @Test fun arquivoConversasRoomGravaEncontroComCasoIdNuloEIgnoraBuscaVazia() =
        runTest {
            val dao = FakeSessaoDao()
            val arquivo = ArquivoConversasRoom(RepositorioSessoes(dao), Dispatchers.Unconfined)
            val encontro = encontroAvaliado()

            arquivo.salvar(encontro)
            val gravada = dao.itens.getValue(encontro.id)
            assertNull(gravada.casoId)
            assertEquals("ENCONTRO", gravada.origem)
            assertEquals("carlos_padaria", gravada.clienteId)
            assertEquals("relacionamento_inicial", gravada.situacaoId)

            assertEquals(encontro, arquivo.buscar(encontro.id))
            assertEquals(listOf(encontro), arquivo.listar())
            assertNull(arquivo.doCaso(""))
            assertNull(arquivo.doCaso("   "))
        }

    @Test fun estadoDoCasoDoDiaEHistoricoIgnoramEncontros() =
        runTest {
            val encontro = encontroAvaliado()
            val estado = estadoParaCasoDoDia(sessoes = emptyList(), conversas = listOf(encontro))
            assertTrue(estado.comAnalise.isEmpty())
            assertTrue(estado.comConversa.isEmpty())

            val carregado =
                carregarEstadoDosCasos(
                    sessoes = FakeArquivoSessoes(emptyList()),
                    conversas = FakeArquivoConversas(listOf(encontro)),
                )
            assertTrue(carregado.comAnalise.isEmpty())
            assertTrue(carregado.comConversa.isEmpty())
            assertTrue(carregado.resumos.isEmpty())
        }

    @Test fun encontroAvaliadoContaNaMetaSemanalD9ENaoEntraEmPontosCegos() =
        runTest {
            val encontro = encontroAvaliado()
            val ciclo = novoCiclo(inicioSemanaMs, zonaUtc).copy(iniciadoPeloUsuario = true)
            val duracao12Min = listOf(TrechoAtivo(inicioSemanaMs + 1_000L, inicioSemanaMs + 1_000L + 12 * 60_000L))
            val arquivoProgresso =
                FakeArquivoProgresso(
                    ciclosIniciais = listOf(ciclo),
                    trechosIniciais = mapOf(encontro.id to duracao12Min),
                )
            val servico =
                ServicoProgressoPadrao(
                    arquivo = arquivoProgresso,
                    casos = FakeArquivoCasos(emptyList()),
                    sessoes = FakeArquivoSessoes(emptyList()),
                    conversas = FakeArquivoConversas(listOf(encontro)),
                    mapeador = FakeMapeadorPontosCegos(),
                    agora = { avaliadaNaSemanaMs },
                    zona = zonaUtc,
                )

            val metricas = servico.metricas(avaliadaNaSemanaMs)
            assertEquals(1, metricas.sessoesNaSemana)
            assertEquals(
                1,
                metricas.ciclo
                    ?.semanas
                    ?.first()
                    ?.sessoesAvaliadas,
            )
            assertEquals(
                1,
                metricas.ciclo
                    ?.semanas
                    ?.first()
                    ?.sessoesNaFaixa,
            )
            assertEquals(0, metricas.ciclo?.recorrencia?.casosNovosAteSemana1)
            assertEquals(0, metricas.ciclo?.recorrencia?.casosNovosAteSemana4)
            assertTrue(
                metricas.ciclo
                    ?.recorrencia
                    ?.recorrentesSemana1
                    .orEmpty()
                    .isEmpty(),
            )
            assertTrue(
                metricas.ciclo
                    ?.recorrencia
                    ?.recorrentesSemana4
                    .orEmpty()
                    .isEmpty(),
            )
        }

    @Test fun relatorioDeEncontroExibeClienteSituacaoEMissaoSemPedidoZerado() {
        val encontro = encontroAvaliado(missaoCumprida = true, justificativaMissao = "Confirmou reunião com a contadora.")
        val criterios = listOf(CriterioConversa("abertura", "Abertura", "Abriu bem?", 20))
        val relatorio = montarRelatorioConversa(caso = null, sessao = encontro, criterios = criterios, zona = zonaUtc, agora = avaliadaNaSemanaMs)

        assertNotNull(relatorio)
        val r = requireNotNull(relatorio)
        assertEquals("Carlos Menezes", r.tituloPrincipal)
        assertTrue(r.subtitulo.contains("Encontro"))
        assertTrue(r.subtitulo.contains("Primeiro contato"))
        assertTrue(r.nomeArquivoSugerido.startsWith("contraprova-encontro-"))

        val blocosResumo = r.secoes.first { it.id == SecoesRelatorio.RESUMO_PONTUACAO }.blocos
        val blocoMissao = blocosResumo.filterIsInstance<BlocoRelatorio.BlocoDestaque>().firstOrNull { it.titulo == "Missão" }
        assertNotNull(blocoMissao)
        assertEquals("Missão cumprida", blocoMissao?.subtitulo)
        assertEquals(listOf("Confirmou reunião com a contadora."), blocoMissao?.itens)

        val todoTexto =
            r.secoes
                .flatMap { it.blocos }
                .joinToString(" ") {
                    when (it) {
                        is BlocoRelatorio.CabecalhoSecao -> it.titulo
                        is BlocoRelatorio.Paragrafo -> it.texto
                        is BlocoRelatorio.BlocoDestaque -> "${it.titulo} ${it.subtitulo} ${it.itens.joinToString(" ")}"
                        is BlocoRelatorio.ListaItens -> it.itens.joinToString(" ")
                        is BlocoRelatorio.BlocoCriterio -> "${it.nome} ${it.justificativa}"
                        is BlocoRelatorio.BlocoMeta -> "${it.nome} ${it.detalhe}"
                    }
                }
        assertFalse(todoTexto.contains("R$ 0"))
        assertFalse(todoTexto.contains("0 meses"))
    }

    private class FakeSessaoDao : SessaoDao {
        val itens = linkedMapOf<String, SessaoEntidade>()

        override suspend fun salvar(sessao: SessaoEntidade) {
            itens[sessao.id] = sessao
        }

        override suspend fun buscar(id: String): SessaoEntidade? = itens[id]

        override suspend fun listar(): List<SessaoEntidade> = itens.values.toList()

        override suspend fun listarPorModo(modo: String): List<SessaoEntidade> = itens.values.filter { it.modo == modo }

        override suspend fun doCaso(
            casoId: String,
            modo: String,
        ): List<SessaoEntidade> = itens.values.filter { it.casoId == casoId && it.modo == modo }

        override suspend fun excluir(id: String) {
            itens.remove(id)
        }
    }

    private class FakeRestauracaoDao : RestauracaoDao() {
        val sessoes = mutableListOf<SessaoEntidade>()

        override suspend fun inserirCasos(itens: List<CasoEntidade>) = Unit

        override suspend fun inserirSessoes(itens: List<SessaoEntidade>) {
            sessoes.clear()
            sessoes.addAll(itens)
        }

        override suspend fun inserirMapas(itens: List<MapaEntidade>) = Unit

        override suspend fun inserirRevisoes(itens: List<RevisaoEntidade>) = Unit

        override suspend fun inserirDiario(itens: List<DiarioEntidade>) = Unit

        override suspend fun inserirCiclos(itens: List<CicloEntidade>) = Unit

        override suspend fun inserirTrechos(itens: List<TrechoEntidade>) = Unit

        override suspend fun inserirDocumentos(documentos: List<DocumentoEntidade>) = Unit

        override suspend fun inserirExercicios(itens: List<ExercicioRapidoEntidade>) = Unit
    }

    private class FakeArquivoCasos(
        private val itens: List<Caso>,
    ) : ArquivoCasos {
        override suspend fun salvar(caso: Caso) = Unit

        override suspend fun buscar(id: String): Caso? = itens.firstOrNull { it.id == id }

        override suspend fun listar(): List<Caso> = itens

        override suspend fun marcarFraco(
            id: String,
            motivo: String,
            agora: Long,
        ) = Unit
    }

    private class FakeArquivoSessoes(
        private val itens: List<SessaoAnalise>,
    ) : ArquivoSessoes {
        override suspend fun salvar(sessao: SessaoAnalise) = Unit

        override suspend fun buscar(id: String): SessaoAnalise? = itens.firstOrNull { it.id == id }

        override suspend fun listar(): List<SessaoAnalise> = itens

        override suspend fun doCaso(casoId: String): SessaoAnalise? = itens.firstOrNull { it.casoId == casoId }
    }

    private class FakeArquivoConversas(
        private val itens: List<SessaoConversa>,
    ) : ArquivoConversas {
        override suspend fun salvar(sessao: SessaoConversa) = Unit

        override suspend fun buscar(id: String): SessaoConversa? = itens.firstOrNull { it.id == id }

        override suspend fun listar(): List<SessaoConversa> = itens

        override suspend fun doCaso(casoId: String): SessaoConversa? = if (casoId.isBlank()) null else itens.firstOrNull { it.casoId == casoId }
    }

    private class FakeMapeadorPontosCegos : MapeadorPontosCegos {
        override val catalogo: List<PontoChave> = emptyList()

        override suspend fun mapear(
            caso: Caso,
            sessao: SessaoAnalise,
        ): MapaPontosCegos = error("Não deve mapear pontos cegos para encontros")
    }

    private class FakeArquivoProgresso(
        ciclosIniciais: List<CicloProgresso>,
        trechosIniciais: Map<String, List<TrechoAtivo>>,
    ) : ArquivoProgresso {
        private val ciclos = ciclosIniciais.toMutableList()
        private val trechos = trechosIniciais.toMutableMap()

        override suspend fun mapas(): List<MapaPontosCegos> = emptyList()

        override suspend fun salvarMapa(mapa: MapaPontosCegos) = Unit

        override suspend fun revisoes(): List<ItemRevisao> = emptyList()

        override suspend fun salvarRevisoes(itens: List<ItemRevisao>) = Unit

        override suspend fun salvarRevisao(item: ItemRevisao) = Unit

        override suspend fun revisaoPorId(id: String): ItemRevisao? = null

        override suspend fun revisoesPendentes(agora: Long): List<ItemRevisao> = emptyList()

        override suspend fun revisoesProximas(
            agora: Long,
            ate: Long?,
        ): List<ItemRevisao> = emptyList()

        override suspend fun revisoesSuspensas(): List<ItemRevisao> = emptyList()

        override suspend fun excluirRevisao(id: String) = Unit

        override suspend fun contarRevisoesPendentes(agora: Long): Int = 0

        override suspend fun retencaoRevisoes(): RetencaoRevisao = RetencaoRevisao(0, 0, 0, 0, 0)

        override suspend fun chavesExistentes(
            origem: OrigemRevisao,
            referencias: Collection<String>,
        ): Set<ChaveRevisao> = emptySet()

        override suspend fun mapaPorSessao(sessaoId: String): MapaPontosCegos? = null

        override suspend fun atualizarRevisao(
            id: String,
            transformar: (ItemRevisao) -> ItemRevisao?,
        ) = Unit

        override suspend fun salvarMapaERevisoes(
            mapa: MapaPontosCegos?,
            origem: OrigemRevisao,
            referenciasCandidatas: Collection<String>,
            novas: (Set<ChaveRevisao>) -> List<ItemRevisao>,
        ) = Unit

        override suspend fun salvarEntradaDiario(item: EntradaDiario) = Unit

        override suspend fun diario(): List<EntradaDiario> = emptyList()

        override suspend fun diarioOrdenado(): List<EntradaDiario> = emptyList()

        override suspend fun salvarDiario(itens: List<EntradaDiario>) = Unit

        override suspend fun ciclos(): List<CicloProgresso> = ciclos

        override suspend fun salvarCiclos(itens: List<CicloProgresso>) {
            ciclos.clear()
            ciclos.addAll(itens)
        }

        override suspend fun trechos(): Map<String, List<TrechoAtivo>> = trechos

        override suspend fun salvarTrecho(
            sessaoId: String,
            trecho: TrechoAtivo,
        ) {
            trechos[sessaoId] = trechos[sessaoId].orEmpty() + trecho
        }
    }
}
