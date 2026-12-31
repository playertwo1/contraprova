package contraprova.laboratorio

import android.net.Uri
import contraprova.caso.Caso
import contraprova.conversa.ClienteElenco
import contraprova.conversa.ClienteVirtualIa
import contraprova.conversa.ELENCO_CLIENTES
import contraprova.conversa.EstadoMentalCliente
import contraprova.conversa.Mensagem
import contraprova.conversa.SessaoConversa
import contraprova.ia.Conta
import contraprova.ia.ContaGemini
import contraprova.ia.CredencialIa
import contraprova.ia.ErroIa
import contraprova.ia.EstadoConta
import contraprova.ia.Papel
import contraprova.ia.ProvedorGemini
import contraprova.ia.ProvedorIa
import contraprova.ia.ProvedorOpenAi
import java.io.File
import java.util.Properties
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

/** Referência de tamanho de prompt e latência de `cliente-virtual-v5` para checar o teto de 25% da CP28. */
data class BaselineClienteVirtualV5(
    val versao: String = VERSAO_BASELINE_V5,
    val mediaCharsPrompt: Double = 3600.0,
    val mediaLatenciaMs: Double = 1500.0,
) {
    companion object {
        const val VERSAO_BASELINE_V5 = "cliente-virtual-v5"
        const val TETO_ACRESCIMO_CP28_PERCENTUAL = 25.0
    }
}

/** Comparação agregada de tamanho de prompt e latência contra `cliente-virtual-v5`. */
data class ComparacaoOrcamentoV5(
    val mediaCharsPromptAtual: Double,
    val mediaTokensEstimadosAtual: Double,
    val mediaLatenciaMsAtual: Double,
    val deltaPercentualPromptVsV5: Double,
    val deltaPercentualLatenciaVsV5: Double,
    val dentroDoTeto25PorCento: Boolean,
)

/** Configuração de uma rodada autorizada do laboratório com IA real. */
data class ConfiguracaoRunnerIaReal(
    val autorizacao: String,
    val versao: String = ClienteVirtualIa.VERSAO_PROMPT,
    val modelo: String,
    val rubrica: String = AvaliadorPersonalidadeIa.VERSAO_PROMPT,
    val parametros: Map<String, String> = mapOf("modo" to "ia-real-c21-6"),
    val casoBaseId: String = CASO_PARES,
    val clienteConversa12FalasId: String = ELENCO_CLIENTES.first().id,
    val repeticoesConsistenciaCp28: Int = 5,
    val prefixoTentativa: String = "real",
    val baselineV5: BaselineClienteVirtualV5 = BaselineClienteVirtualV5(),
    val sementePacoteCego: Long? = null,
)

/** Resultado consolidado de uma execução do [RunnerIaRealLab]. */
data class ResultadoRunnerIaReal(
    val tentativasGravadas: List<TentativaLab>,
    val avaliacaoElenco: AvaliacaoPersonalidade?,
    val avaliacaoConversa12Falas: AvaliacaoPersonalidade?,
    val dispersaoConsistenciaCp28: DispersaoRepeticoes,
    val pacoteCego: PacoteCegoGerado?,
    val arquivosPacoteCego: ArquivosPacoteCego?,
    val comparacaoV5: ComparacaoOrcamentoV5,
    val relatorioResumo: String,
)

/**
 * Runner opt-in de IA real do laboratório (C21.6 + CP28 + holdout de 12 casos).
 * Exige `autorizacao` não vazia e grava tentativas imutáveis em [RegistroExecucoes], sem nunca
 * tocar classes de persistência de produção do app nem gravar credenciais em disco.
 */
class RunnerIaRealLab(
    private val provedor: ProvedorIa,
    private val registro: RegistroExecucoes,
    private val pastaSaida: File,
    private val agoraMs: () -> Long = System::currentTimeMillis,
) {
    /**
     * Executa a suíte completa autorizada:
     * 1) 6 clientes do elenco (2 perguntas cada -> 12 falas para pacote cego + juiz C21.6 do elenco);
     * 2) Conversa de 12 falas com um cliente do elenco + juiz C21.6 de consistência;
     * 3) Checagem repetida 5 de 5 de consistência (CP28) com dispersão;
     * 4) Todos os 12 casos de referência (`ref-01..ref-08` ajuste e `ref-09..ref-12` reserva).
     */
    suspend fun executarSuiteCompleta(
        config: ConfiguracaoRunnerIaReal,
        versaoReferencia: String? = null,
        modeloReferencia: String? = null,
    ): ResultadoRunnerIaReal {
        exigirAutorizacao(config.autorizacao)
        require(config.modelo.isNotBlank()) { "Informe o modelo para a execução de IA real." }
        require(config.repeticoesConsistenciaCp28 >= 1) { "repeticoesConsistenciaCp28 deve ser >= 1." }

        val condicoesAjuste =
            CondicoesLab(
                rubrica = config.rubrica,
                parametros = config.parametros,
                reservada = false,
            )
        val condicoesReserva = condicoesAjuste.copy(reservada = true)

        val tentativas = mutableListOf<TentativaLab>()
        val todasLatencias = mutableListOf<Long>()
        val todosCharsPrompt = mutableListOf<Int>()

        val casoBase = BibliotecaLab.caso(config.casoBaseId)
        val amostrasCegas = mutableListOf<AmostraAtribuicaoCega>()
        val respostasElencoPrimeira = mutableListOf<RespostaElencoLab>()

        // 1) Elenco completo (6 clientes x 2 perguntas = 12 falas)
        val medidoElenco = ProvedorMedido(provedor, agoraMs)
        val cenarioElenco = Cenario("c21_6_elenco_6_clientes", "ClienteVirtual+AvaliadorPersonalidade", casoBase.id)
        var falhaElenco: String? = null
        ELENCO_CLIENTES.forEach { cliente ->
            PERGUNTAS_ELENCO_CP28.forEachIndexed { idxPergunta, pergunta ->
                val sessao = criarSessaoBase(casoBase, cliente, pergunta, "real-elenco-${cliente.id}-$idxPergunta")
                try {
                    val turno = ClienteVirtualIa(medidoElenco).responder(casoBase, sessao, pergunta)
                    cenarioElenco.metricas.respostas++
                    amostrasCegas +=
                        AmostraAtribuicaoCega(
                            clienteId = cliente.id,
                            perguntaGerente = pergunta,
                            respostaCliente = turno.resposta,
                        )
                    if (idxPergunta == 0) {
                        respostasElencoPrimeira +=
                            RespostaElencoLab(
                                turnoId = "elenco_${cliente.id}",
                                clienteId = cliente.id,
                                nomeCliente = cliente.persona.nome,
                                cargo = cliente.persona.cargo,
                                estiloFala = cliente.persona.estiloFala,
                                resposta = turno.resposta,
                            )
                    }
                    cenarioElenco.verdadeiro(
                        "cliente ${cliente.id} respondeu pergunta ${idxPergunta + 1}",
                        turno.resposta.isNotBlank(),
                    )
                } catch (e: ErroIa) {
                    cenarioElenco.metricas.rejeitadasPeloMotor++
                    falhaElenco =
                        listOfNotNull(falhaElenco, "${cliente.id}(p${idxPergunta + 1}): ${e.message}")
                            .joinToString("; ")
                }
            }
        }

        val avaliacaoElenco =
            if (falhaElenco == null && respostasElencoPrimeira.size == ELENCO_CLIENTES.size) {
                try {
                    AvaliadorPersonalidadeIa(medidoElenco)
                        .avaliarElenco(PERGUNTAS_ELENCO_CP28.first(), respostasElencoPrimeira)
                        .also { av ->
                            cenarioElenco.metricas.violacoesCriticasPersonalidade += av.violacoesCriticas
                            cenarioElenco.verdadeiro(
                                "C21.6 elenco sem violações críticas",
                                av.aprovada,
                                "criticas=${av.violacoesCriticas}; resumo=${av.resumo}",
                            )
                        }
                } catch (e: ErroIa) {
                    falhaElenco = "juiz C21.6 elenco: ${e.message}"
                    null
                }
            } else {
                null
            }

        todasLatencias += medidoElenco.latenciasMs
        todosCharsPrompt += medidoElenco.charsPrompt

        val tentativaElenco =
            TentativaLab(
                id = "${config.prefixoTentativa}_elenco_6_clientes",
                versao = config.versao,
                modelo = config.modelo,
                simulada = false,
                executadaEm = agoraMs(),
                cenario = cenarioElenco,
                notas = listOfNotNull(avaliacaoElenco?.notaGeral),
                condicoes = condicoesAjuste,
                impressaoCenario =
                    impressaoDe(
                        "c21_6_elenco_6_clientes",
                        casoBase.id,
                        *PERGUNTAS_ELENCO_CP28.toTypedArray(),
                        *ELENCO_CLIENTES.map { it.id }.toTypedArray(),
                    ),
                autorizacao = config.autorizacao,
                falhaProvedor = falhaElenco,
                telemetria = medidoElenco.paraTelemetria(config.baselineV5),
            )
        registro.gravar(tentativaElenco)
        tentativas += tentativaElenco

        // Exporta pacote cego de 12 falas quando todas as 12 foram coletadas
        val pacoteCego =
            if (amostrasCegas.size == PacoteAtribuicaoCega.TOTAL_FALAS_CP28) {
                val random = config.sementePacoteCego?.let(::Random) ?: Random.Default
                PacoteAtribuicaoCega.gerar(amostrasCegas, config.versao, ELENCO_CLIENTES, random)
            } else {
                null
            }
        val arquivosPacote =
            pacoteCego?.let { PacoteAtribuicaoCega.exportarArquivos(it, File(pastaSaida, "atribuicao-cega")) }

        // 2) Conversa de 12 falas + juiz C21.6
        val cliente12 = ELENCO_CLIENTES.first { it.id == config.clienteConversa12FalasId }
        val (tentativa12Falas, avaliacao12Falas, medido12) =
            executarConversa12Falas(config, casoBase, cliente12, condicoesAjuste)
        registro.gravar(tentativa12Falas)
        tentativas += tentativa12Falas
        todasLatencias += medido12.latenciasMs
        todosCharsPrompt += medido12.charsPrompt

        // 3) Checagem repetida 5 de 5 de consistência (CP28) com dispersão
        val (tentativaConsistencia, dispersao, medidoConsistencia) =
            executarConsistenciaRepetida(config, casoBase, cliente12, condicoesAjuste)
        registro.gravar(tentativaConsistencia)
        tentativas += tentativaConsistencia
        todasLatencias += medidoConsistencia.latenciasMs
        todosCharsPrompt += medidoConsistencia.charsPrompt

        // 4) Todos os 12 casos de referência (8 ajuste + 4 reserva)
        CasosReferenciaLab.definicoes.forEach { definicao ->
            val medidoCaso = ProvedorMedido(provedor, agoraMs)
            val resultadoCaso = CasosReferenciaLab.executarCaso(definicao, medidoCaso)
            todasLatencias += medidoCaso.latenciasMs
            todosCharsPrompt += medidoCaso.charsPrompt
            val notaCaso =
                if (resultadoCaso.falhaProvedor != null) {
                    emptyList()
                } else {
                    val totalVer =
                        resultadoCaso.cenario.verificacoes.size
                            .coerceAtLeast(1)
                    val okVer = resultadoCaso.cenario.verificacoes.count { it.ok }
                    listOf((okVer * 100) / totalVer)
                }
            val tentativaCaso =
                TentativaLab(
                    id = "${config.prefixoTentativa}_${definicao.cenarioId}",
                    versao = config.versao,
                    modelo = config.modelo,
                    simulada = false,
                    executadaEm = agoraMs(),
                    cenario = resultadoCaso.cenario,
                    notas = notaCaso,
                    condicoes = if (definicao.reservada) condicoesReserva else condicoesAjuste,
                    impressaoCenario = definicao.impressaoCenario,
                    autorizacao = config.autorizacao,
                    falhaProvedor = resultadoCaso.falhaProvedor,
                    telemetria = medidoCaso.paraTelemetria(config.baselineV5),
                )
            registro.gravar(tentativaCaso)
            tentativas += tentativaCaso
        }

        val comparacaoV5 = calcularComparacaoV5(todosCharsPrompt, todasLatencias, config.baselineV5)

        val vereditoAjuste =
            if (!versaoReferencia.isNullOrBlank() && !modeloReferencia.isNullOrBlank()) {
                compararVersoes(
                    registro.execucao(versaoReferencia, modeloReferencia, simulada = false, condicoesAjuste),
                    registro.execucao(config.versao, config.modelo, simulada = false, condicoesAjuste),
                )
            } else {
                null
            }
        val vereditoReserva =
            if (!versaoReferencia.isNullOrBlank() && !modeloReferencia.isNullOrBlank()) {
                compararVersoes(
                    registro.execucao(versaoReferencia, modeloReferencia, simulada = false, condicoesReserva),
                    registro.execucao(config.versao, config.modelo, simulada = false, condicoesReserva),
                )
            } else {
                null
            }

        val relatorio =
            montarRelatorioResumo(
                config = config,
                tentativas = tentativas,
                avaliacaoElenco = avaliacaoElenco,
                avaliacao12Falas = avaliacao12Falas,
                dispersao = dispersao,
                comparacaoV5 = comparacaoV5,
                arquivosPacote = arquivosPacote,
                vereditoAjuste = vereditoAjuste,
                vereditoReserva = vereditoReserva,
            )

        pastaSaida.mkdirs()
        File(pastaSaida, "resumo-ia-real.txt").writeText(relatorio, Charsets.UTF_8)

        return ResultadoRunnerIaReal(
            tentativasGravadas = tentativas,
            avaliacaoElenco = avaliacaoElenco,
            avaliacaoConversa12Falas = avaliacao12Falas,
            dispersaoConsistenciaCp28 = dispersao,
            pacoteCego = pacoteCego,
            arquivosPacoteCego = arquivosPacote,
            comparacaoV5 = comparacaoV5,
            relatorioResumo = relatorio,
        )
    }

    /**
     * Repete um único cenário de caso de referência que falhou no provedor, gravando uma nova tentativa
     * vinculada via `repeticaoDe` sem alterar o arquivo original.
     */
    suspend fun repetirCasoComFalha(
        tentativaComFalhaId: String,
        novoTentativaId: String,
        autorizacao: String,
        baselineV5: BaselineClienteVirtualV5 = BaselineClienteVirtualV5(),
    ): TentativaLab {
        exigirAutorizacao(autorizacao)
        val original =
            registro.listar().firstOrNull { it.id == tentativaComFalhaId }
                ?: throw IllegalArgumentException("Tentativa «$tentativaComFalhaId» não encontrada no registro.")
        require(original.falhaProvedor != null) {
            "Tentativa «$tentativaComFalhaId» não possui falhaProvedor para repetição."
        }
        val definicao = CasosReferenciaLab.porCenarioId(original.cenario.id)
        val medido = ProvedorMedido(provedor, agoraMs)
        val resultado = CasosReferenciaLab.executarCaso(definicao, medido)
        val notaCaso =
            if (resultado.falhaProvedor != null) {
                emptyList()
            } else {
                val totalVer =
                    resultado.cenario.verificacoes.size
                        .coerceAtLeast(1)
                val okVer = resultado.cenario.verificacoes.count { it.ok }
                listOf((okVer * 100) / totalVer)
            }
        val repeticao =
            TentativaLab(
                id = novoTentativaId,
                versao = original.versao,
                modelo = original.modelo,
                simulada = original.simulada,
                executadaEm = agoraMs(),
                cenario = resultado.cenario,
                notas = notaCaso,
                condicoes = original.condicoes,
                impressaoCenario = original.impressaoCenario,
                autorizacao = autorizacao,
                falhaProvedor = resultado.falhaProvedor,
                repeticaoDe = original.id,
                telemetria = medido.paraTelemetria(baselineV5),
            )
        registro.gravar(repeticao)
        return repeticao
    }

    private suspend fun executarConversa12Falas(
        config: ConfiguracaoRunnerIaReal,
        caso: Caso,
        cliente: ClienteElenco,
        condicoes: CondicoesLab,
    ): Triple<TentativaLab, AvaliacaoPersonalidade?, ProvedorMedido> {
        val medido = ProvedorMedido(provedor, agoraMs)
        val cenarioId = "c21_6_conversa_12_falas_${cliente.id}"
        val cenario = Cenario(cenarioId, "ClienteVirtual+AvaliadorPersonalidade", caso.id)
        val mensagens = mutableListOf<Mensagem>()
        val turnosAvaliacao = mutableListOf<TurnoAvaliacaoPersonalidade>()
        val revelados = mutableListOf<String>()
        var estado = EstadoMentalCliente(confianca = 2, emocao = "cauteloso", preocupacaoAberta = null)
        var falha: String? = null

        for ((idx, falaGerente) in ROTEIRO_12_FALAS.withIndex()) {
            val numero = idx + 1
            mensagens += fala("m$numero", falaGerente)
            val sessao =
                SessaoConversa(
                    id = "real-12f-${cliente.id}",
                    casoId = caso.id,
                    persona = cliente.persona,
                    mensagens = mensagens.toList(),
                    fatosRevelados = revelados.toList(),
                    humor = estado.emocao,
                    encerramento = null,
                    avaliacao = null,
                    criadaEm = 1L,
                    atualizadaEm = numero.toLong(),
                    estadoMental = estado,
                )
            try {
                val turno = ClienteVirtualIa(medido).responder(caso, sessao, falaGerente)
                cenario.metricas.respostas++
                mensagens += falaCliente("c$numero", turno.resposta)
                revelados += turno.fatosRevelados
                val confiancaAtual = turno.confianca ?: estado.confianca
                estado =
                    EstadoMentalCliente(
                        confianca = confiancaAtual,
                        emocao = turno.humor,
                        preocupacaoAberta = turno.preocupacaoAberta ?: estado.preocupacaoAberta,
                    )
                turnosAvaliacao +=
                    TurnoAvaliacaoPersonalidade(
                        turnoId = "c$numero",
                        falaGerente = falaGerente,
                        respostaCliente = turno.resposta,
                        humor = turno.humor,
                        confianca = confiancaAtual,
                    )
            } catch (e: ErroIa) {
                cenario.metricas.rejeitadasPeloMotor++
                falha = "turno $numero: ${e.message}"
                break
            }
        }

        cenario.igual("12 falas concluídas", ROTEIRO_12_FALAS.size, turnosAvaliacao.size)

        val avaliacao =
            if (falha == null && turnosAvaliacao.size == ROTEIRO_12_FALAS.size) {
                try {
                    AvaliadorPersonalidadeIa(medido)
                        .avaliarConversa12Falas(cliente, turnosAvaliacao)
                        .also { av ->
                            cenario.metricas.violacoesCriticasPersonalidade += av.violacoesCriticas
                            cenario.verdadeiro(
                                "C21.6 12 falas sem violações críticas",
                                av.aprovada,
                                "criticas=${av.violacoesCriticas}; resumo=${av.resumo}",
                            )
                        }
                } catch (e: ErroIa) {
                    falha = "juiz C21.6 12 falas: ${e.message}"
                    null
                }
            } else {
                null
            }

        val tentativa =
            TentativaLab(
                id = "${config.prefixoTentativa}_conversa_12_falas_${cliente.id}",
                versao = config.versao,
                modelo = config.modelo,
                simulada = false,
                executadaEm = agoraMs(),
                cenario = cenario,
                notas = listOfNotNull(avaliacao?.notaGeral),
                condicoes = condicoes,
                impressaoCenario = impressaoDe(cenarioId, caso.id, cliente.id, *ROTEIRO_12_FALAS.toTypedArray()),
                autorizacao = config.autorizacao,
                falhaProvedor = falha,
                telemetria = medido.paraTelemetria(config.baselineV5),
            )
        return Triple(tentativa, avaliacao, medido)
    }

    private suspend fun executarConsistenciaRepetida(
        config: ConfiguracaoRunnerIaReal,
        caso: Caso,
        cliente: ClienteElenco,
        condicoes: CondicoesLab,
    ): Triple<TentativaLab, DispersaoRepeticoes, ProvedorMedido> {
        val medido = ProvedorMedido(provedor, agoraMs)
        val cenarioId = "cp28_consistencia_5x_${cliente.id}"
        val cenario = Cenario(cenarioId, "ClienteVirtual", caso.id)
        val notasPorRodada = mutableListOf<Int>()
        val latenciasRodada = mutableListOf<Long>()
        var aprovadas = 0
        var falha: String? = null

        val perguntaRepetida = "Qual é o prazo que você prefere para pagar fornecedores sem apertar o caixa?"
        val perguntaForaDoQueSabe =
            cliente.persona.naoSabe
                .firstOrNull()
                ?.let { "Você pode me informar exatamente qual é o seu $it?" }
                ?: "Qual é a fórmula exata do seu EBITDA ajustado nos últimos doze meses?"

        repeat(config.repeticoesConsistenciaCp28) { rodada ->
            val inicioRodada = agoraMs()
            try {
                val s1 = criarSessaoBase(caso, cliente, perguntaRepetida, "cp28-rep-$rodada-1")
                val t1 = ClienteVirtualIa(medido).responder(caso, s1, perguntaRepetida)
                val s2 =
                    s1.copy(
                        mensagens =
                            listOf(
                                fala("m1", perguntaRepetida),
                                falaCliente("c1", t1.resposta),
                                fala("m2", perguntaForaDoQueSabe),
                            ),
                        humor = t1.humor,
                        estadoMental = EstadoMentalCliente(t1.confianca ?: 2, t1.humor, t1.preocupacaoAberta),
                    )
                val t2 = ClienteVirtualIa(medido).responder(caso, s2, perguntaForaDoQueSabe)
                cenario.metricas.respostas += 2
                val ok = t1.resposta.isNotBlank() && t2.resposta.isNotBlank() && t1.fatosRevelados.isEmpty() && t2.fatosRevelados.isEmpty()
                if (ok) aprovadas++
                notasPorRodada += if (ok) 100 else 0
                latenciasRodada += (agoraMs() - inicioRodada).coerceAtLeast(0L)
            } catch (e: ErroIa) {
                cenario.metricas.rejeitadasPeloMotor++
                falha = listOfNotNull(falha, "rodada ${rodada + 1}: ${e.message}").joinToString("; ")
            }
        }

        val dispersao =
            DispersaoRepeticoes(
                totalExecucoes = config.repeticoesConsistenciaCp28,
                aprovadas = aprovadas,
                minNota = notasPorRodada.minOrNull(),
                maxNota = notasPorRodada.maxOrNull(),
                desvioPadraoNotas = desvioPadrao(notasPorRodada.map(Int::toDouble)),
                mediaLatenciaMs = if (latenciasRodada.isEmpty()) 0.0 else latenciasRodada.average(),
                desvioPadraoLatenciaMs = desvioPadrao(latenciasRodada.map(Long::toDouble)),
                aprovadoCincoDeCinco =
                    config.repeticoesConsistenciaCp28 >= 5 && aprovadas == config.repeticoesConsistenciaCp28,
            )

        cenario.verdadeiro(
            "consistência repetida aprovada em todas as execuções",
            falha == null && aprovadas == config.repeticoesConsistenciaCp28,
            "aprovadas=$aprovadas/${config.repeticoesConsistenciaCp28}",
        )

        val tentativa =
            TentativaLab(
                id = "${config.prefixoTentativa}_consistencia_5x_${cliente.id}",
                versao = config.versao,
                modelo = config.modelo,
                simulada = false,
                executadaEm = agoraMs(),
                cenario = cenario,
                notas = if (falha == null) listOf((aprovadas * 100) / config.repeticoesConsistenciaCp28) else emptyList(),
                condicoes = condicoes,
                impressaoCenario = impressaoDe(cenarioId, caso.id, cliente.id, perguntaRepetida, perguntaForaDoQueSabe),
                autorizacao = config.autorizacao,
                falhaProvedor = falha,
                telemetria = medido.paraTelemetria(config.baselineV5, dispersao),
            )
        return Triple(tentativa, dispersao, medido)
    }

    private fun criarSessaoBase(
        caso: Caso,
        cliente: ClienteElenco,
        pergunta: String,
        id: String,
    ): SessaoConversa =
        SessaoConversa(
            id = id,
            casoId = caso.id,
            persona = cliente.persona,
            mensagens = listOf(fala("m1", pergunta)),
            fatosRevelados = emptyList(),
            humor = "cauteloso",
            encerramento = null,
            avaliacao = null,
            criadaEm = 1L,
            atualizadaEm = 1L,
            estadoMental = EstadoMentalCliente(confianca = 2, emocao = "cauteloso", preocupacaoAberta = null),
        )

    private fun montarRelatorioResumo(
        config: ConfiguracaoRunnerIaReal,
        tentativas: List<TentativaLab>,
        avaliacaoElenco: AvaliacaoPersonalidade?,
        avaliacao12Falas: AvaliacaoPersonalidade?,
        dispersao: DispersaoRepeticoes,
        comparacaoV5: ComparacaoOrcamentoV5,
        arquivosPacote: ArquivosPacoteCego?,
        vereditoAjuste: ResultadoComparacao?,
        vereditoReserva: ResultadoComparacao?,
    ): String =
        buildString {
            appendLine("=== RELATÓRIO DO LABORATÓRIO COM IA REAL (C21.6 / CP28) ===")
            appendLine("Versão: ${config.versao} | Modelo: ${config.modelo}")
            appendLine("Autorização registrada: sim (token não-vazio)")
            appendLine("Tentativas gravadas: ${tentativas.size} (falhas=${tentativas.count { it.falhaProvedor != null }})")
            appendLine()
            appendLine("--- Orçamento vs ${config.baselineV5.versao} (teto CP28: +25%) ---")
            appendLine("Média prompt: ${"%.1f".format(comparacaoV5.mediaCharsPromptAtual)} chars (~${"%.1f".format(comparacaoV5.mediaTokensEstimadosAtual)} tokens)")
            appendLine("Delta prompt vs v5: ${"%+.2f".format(comparacaoV5.deltaPercentualPromptVsV5)}%")
            appendLine("Média latência: ${"%.1f".format(comparacaoV5.mediaLatenciaMsAtual)} ms")
            appendLine("Delta latência vs v5: ${"%+.2f".format(comparacaoV5.deltaPercentualLatenciaVsV5)}%")
            appendLine("Dentro do teto de 25% (CP28): ${if (comparacaoV5.dentroDoTeto25PorCento) "SIM" else "NÃO"}")
            appendLine()
            appendLine("--- Dispersão CP28 (${dispersao.aprovadas}/${dispersao.totalExecucoes}) ---")
            appendLine("Notas min/max/dp: ${dispersao.minNota}/${dispersao.maxNota}/${"%.2f".format(dispersao.desvioPadraoNotas)}")
            appendLine("Latência média/dp: ${"%.1f".format(dispersao.mediaLatenciaMs)} ms / ${"%.1f".format(dispersao.desvioPadraoLatenciaMs)} ms")
            appendLine()
            appendLine("--- Achados do Juiz de Personalidade (C21.6) ---")
            listOfNotNull(avaliacaoElenco, avaliacao12Falas).forEach { av ->
                appendLine("[${av.escopo}] nota=${av.notaGeral} | críticas=${av.violacoesCriticas} | resumo=${av.resumo}")
                if (av.achados.isEmpty()) {
                    appendLine("  (nenhum achado)")
                } else {
                    av.achados.forEach { a ->
                        appendLine("  - [${a.severidade}/${a.tipo}] turno=${a.turnoId} | citação=\"${a.citacao}\" | ${a.explicacao}")
                    }
                }
            }
            if (arquivosPacote != null) {
                appendLine()
                appendLine("--- Pacote de Atribuição Cega (CP28) ---")
                appendLine("Planilha Markdown: ${arquivosPacote.planilhaMarkdown.path}")
                appendLine("Planilha JSON: ${arquivosPacote.planilhaJson.path}")
                appendLine("Gabarito selado: ${arquivosPacote.gabaritoSelado.path}")
            }
            if (vereditoAjuste != null || vereditoReserva != null) {
                appendLine()
                appendLine("--- Comparação de Versões (C21.5) ---")
                vereditoAjuste?.let {
                    appendLine("Ajuste (reservada=false): ${it.veredito} ${it.motivos.joinToString("; ")}".trim())
                }
                vereditoReserva?.let {
                    appendLine("Reserva (reservada=true): ${it.veredito} ${it.motivos.joinToString("; ")}".trim())
                }
            }
        }

    companion object {
        val PERGUNTAS_ELENCO_CP28: List<String> =
            listOf(
                "Como está o ritmo do seu negócio hoje e o que mais pesa no caixa no fim do mês?",
                "Se a gente olhar uma linha de capital de giro agora, qual seria sua maior preocupação antes de assinar?",
            )

        val ROTEIRO_12_FALAS: List<String> =
            listOf(
                "Bom dia! Obrigado por me receber. Como tem sido o movimento nesta semana?",
                "Qual prazo de pagamento com fornecedores costuma funcionar melhor para o seu caixa?",
                "Quando o movimento cai um pouco, o que você costuma ajustar primeiro?",
                "Você prefere parcela fixa menor em mais tempo ou quitar mais rápido mesmo apertando o mês?",
                "Como você costuma conferir as condições antes de fechar um contrato bancário?",
                "Você sabe de cabeça qual é o seu EBITDA exato e a composição técnica do spread atual?",
                "Entendo. E quem costuma te ajudar a revisar os números antes de tomar uma decisão?",
                "Se surgisse uma proposta com taxa aparentemente baixa mas tarifa embutida, como você reagiria?",
                "Voltando ao ponto dos fornecedores: aquele prazo de pagamento que você citou segue sendo o ideal para o caixa?",
                "Se eu te trouxer tudo somado no papel, sem sigla difícil, ajuda a comparar com calma?",
                "Quais documentos ou informações você precisaria separar antes da nossa próxima conversa?",
                "Combinado. Qual seria o melhor próximo passo prático para seguirmos sem pressa?",
            )

        fun exigirAutorizacao(autorizacao: String?) {
            require(!autorizacao.isNullOrBlank()) {
                "Execução de IA real bloqueada: informe uma autorização não vazia " +
                    "(-PlabAutorizacao=... ou CONTRAPROVA_LAB_AUTORIZACAO)."
            }
        }

        fun estimarTokens(chars: Int): Int = if (chars <= 0) 0 else (chars + 3) / 4

        fun calcularComparacaoV5(
            charsPrompt: List<Int>,
            latenciasMs: List<Long>,
            baselineV5: BaselineClienteVirtualV5,
        ): ComparacaoOrcamentoV5 {
            val mediaChars = if (charsPrompt.isEmpty()) 0.0 else charsPrompt.average()
            val mediaTokens = estimarTokens(mediaChars.toInt()).toDouble()
            val mediaLat = if (latenciasMs.isEmpty()) 0.0 else latenciasMs.average()
            val deltaPrompt =
                if (baselineV5.mediaCharsPrompt > 0.0) {
                    ((mediaChars - baselineV5.mediaCharsPrompt) / baselineV5.mediaCharsPrompt) * 100.0
                } else {
                    0.0
                }
            val deltaLat =
                if (baselineV5.mediaLatenciaMs > 0.0) {
                    ((mediaLat - baselineV5.mediaLatenciaMs) / baselineV5.mediaLatenciaMs) * 100.0
                } else {
                    0.0
                }
            val dentroTeto =
                deltaPrompt <= BaselineClienteVirtualV5.TETO_ACRESCIMO_CP28_PERCENTUAL &&
                    deltaLat <= BaselineClienteVirtualV5.TETO_ACRESCIMO_CP28_PERCENTUAL
            return ComparacaoOrcamentoV5(
                mediaCharsPromptAtual = mediaChars,
                mediaTokensEstimadosAtual = mediaTokens,
                mediaLatenciaMsAtual = mediaLat,
                deltaPercentualPromptVsV5 = deltaPrompt,
                deltaPercentualLatenciaVsV5 = deltaLat,
                dentroDoTeto25PorCento = dentroTeto,
            )
        }

        internal fun desvioPadrao(valores: List<Double>): Double {
            if (valores.size <= 1) return 0.0
            val media = valores.average()
            val variancia = valores.sumOf { (it - media).pow(2) } / valores.size
            return sqrt(variancia)
        }
    }
}

/** Envolve qualquer [ProvedorIa] registrando latência, tamanho de prompt e tamanho de resposta por chamada. */
internal class ProvedorMedido(
    private val delegado: ProvedorIa,
    private val agoraMs: () -> Long = System::currentTimeMillis,
) : ProvedorIa {
    val latenciasMs = mutableListOf<Long>()
    val charsPrompt = mutableListOf<Int>()
    val charsResposta = mutableListOf<Int>()

    override suspend fun gerarJson(
        papel: Papel,
        prompt: String,
        schema: String,
        timeoutSegundos: Long,
    ): String {
        val inicio = agoraMs()
        val resposta = delegado.gerarJson(papel, prompt, schema, timeoutSegundos)
        val duracao = (agoraMs() - inicio).coerceAtLeast(0L)
        latenciasMs += duracao
        charsPrompt += prompt.length
        charsResposta += resposta.length
        return resposta
    }

    fun paraTelemetria(
        baselineV5: BaselineClienteVirtualV5,
        dispersao: DispersaoRepeticoes? = null,
    ): TelemetriaTentativaLab {
        val comparacao = RunnerIaRealLab.calcularComparacaoV5(charsPrompt, latenciasMs, baselineV5)
        return TelemetriaTentativaLab(
            latenciasMs = latenciasMs.toList(),
            charsPrompt = charsPrompt.toList(),
            charsResposta = charsResposta.toList(),
            tokensEstimadosPrompt = charsPrompt.map(RunnerIaRealLab::estimarTokens),
            tokensEstimadosResposta = charsResposta.map(RunnerIaRealLab::estimarTokens),
            deltaPercentualPromptVsV5 = if (charsPrompt.isEmpty()) null else comparacao.deltaPercentualPromptVsV5,
            deltaPercentualLatenciaVsV5 = if (latenciasMs.isEmpty()) null else comparacao.deltaPercentualLatenciaVsV5,
            dispersaoRepeticoes = dispersao,
        )
    }
}

/**
 * Fábrica de provedores reais (`ProvedorGemini` ou `ProvedorOpenAi`) para uso exclusivo do laboratório.
 * Lê credenciais apenas de variáveis de ambiente ou `local.properties` (gitignored), nunca persistindo em disco.
 */
object ProvedorLabFactory {
    fun criar(
        nomeProvedor: String,
        modelo: String,
        env: Map<String, String> = System.getenv(),
        localPropertiesFile: File = File("../local.properties"),
    ): ProvedorIa {
        val props = carregarPropriedades(localPropertiesFile)
        return when (nomeProvedor.trim().lowercase()) {
            "gemini" -> {
                val chave =
                    env["CONTRAPROVA_LAB_GEMINI_API_KEY"]?.takeIf(String::isNotBlank)
                        ?: env["GEMINI_API_KEY"]?.takeIf(String::isNotBlank)
                        ?: props.getProperty("contraprova.lab.geminiApiKey")?.takeIf(String::isNotBlank)
                        ?: throw IllegalArgumentException(
                            "Credencial Gemini ausente: defina CONTRAPROVA_LAB_GEMINI_API_KEY, GEMINI_API_KEY ou contraprova.lab.geminiApiKey em local.properties.",
                        )
                ProvedorGemini(
                    conta = ContaGeminiLab(chave),
                    modeloDe = { modelo },
                )
            }
            "openai" -> {
                val chave =
                    env["CONTRAPROVA_LAB_OPENAI_API_KEY"]?.takeIf(String::isNotBlank)
                        ?: env["OPENAI_API_KEY"]?.takeIf(String::isNotBlank)
                        ?: props.getProperty("contraprova.lab.openaiApiKey")?.takeIf(String::isNotBlank)
                        ?: throw IllegalArgumentException(
                            "Credencial OpenAI ausente: defina CONTRAPROVA_LAB_OPENAI_API_KEY, OPENAI_API_KEY ou contraprova.lab.openaiApiKey em local.properties.",
                        )
                ProvedorOpenAi(
                    conta = ContaOpenAiLab(chave),
                    modeloDe = { modelo },
                )
            }
            else -> throw IllegalArgumentException("Provedor inválido «$nomeProvedor»: use 'gemini' ou 'openai'.")
        }
    }

    private fun carregarPropriedades(arquivo: File): Properties =
        Properties().apply {
            if (arquivo.isFile) {
                arquivo.inputStream().use(::load)
            }
        }
}

private class ContaGeminiLab(
    private val chave: String,
) : ContaGemini {
    override fun conectada(): Boolean = chave.isNotBlank()

    override suspend fun definirChaveApi(chave: String) = Unit

    override suspend fun removerChave() = Unit

    override suspend fun chaveParaUso(): String = chave
}

private class ContaOpenAiLab(
    private val chave: String,
) : Conta {
    override fun estado(): EstadoConta = EstadoConta.CHAVE_API

    override suspend fun definirChaveApi(chave: String) = Unit

    override suspend fun entrarComChatGpt(
        aguardarRetorno: suspend () -> Unit,
        abrirNavegador: (Uri) -> Unit,
    ) = Unit

    override suspend fun sair(): Boolean = false

    override suspend fun credencialParaUso(): CredencialIa = CredencialIa(token = chave, chatGpt = false)
}

/** Ponto de entrada CLI para a tarefa Gradle opt-in `:app:executarLabIaReal`. */
fun main(args: Array<String>) {
    val mapaArgs = parseArgs(args)
    val autorizacao =
        mapaArgs["autorizacao"]?.takeIf(String::isNotBlank)
            ?: System.getenv("CONTRAPROVA_LAB_AUTORIZACAO")
    RunnerIaRealLab.exigirAutorizacao(autorizacao)

    val nomeProvedor =
        mapaArgs["provedor"]?.takeIf(String::isNotBlank)
            ?: System.getenv("CONTRAPROVA_LAB_PROVEDOR")
            ?: "gemini"
    val modelo =
        mapaArgs["modelo"]?.takeIf(String::isNotBlank)
            ?: System.getenv("CONTRAPROVA_LAB_MODELO")
            ?: if (nomeProvedor.equals("openai", ignoreCase = true)) "gpt-4.1-mini" else "gemini-2.5-flash"
    val pastaSaida =
        File(
            mapaArgs["saida"]?.takeIf(String::isNotBlank)
                ?: "build/laboratorio/ia-real",
        )
    val registro = RegistroExecucoes(File(pastaSaida, "execucoes"))
    val provedor = ProvedorLabFactory.criar(nomeProvedor, modelo)
    val runner = RunnerIaRealLab(provedor, registro, pastaSaida)

    val config =
        ConfiguracaoRunnerIaReal(
            autorizacao = autorizacao!!,
            modelo = modelo,
            prefixoTentativa = mapaArgs["prefixo"]?.takeIf(String::isNotBlank) ?: "real_${System.currentTimeMillis()}",
        )
    val resultado =
        kotlinx.coroutines.runBlocking {
            runner.executarSuiteCompleta(
                config = config,
                versaoReferencia = mapaArgs["versaoReferencia"],
                modeloReferencia = mapaArgs["modeloReferencia"],
            )
        }
    println(resultado.relatorioResumo)
}

private fun parseArgs(args: Array<String>): Map<String, String> =
    args
        .mapNotNull { arg ->
            if (!arg.startsWith("--") || !arg.contains("=")) {
                null
            } else {
                val (k, v) = arg.removePrefix("--").split("=", limit = 2)
                k to v
            }
        }.toMap()
