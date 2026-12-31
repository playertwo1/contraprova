package contraprova.laboratorio

import contraprova.caso.Caso
import contraprova.conversa.ClienteVirtualIa
import contraprova.conversa.ELENCO_CLIENTES
import contraprova.conversa.EstadoMentalCliente
import contraprova.conversa.SessaoConversa
import contraprova.conversa.TurnoCliente
import contraprova.ia.ErroIa
import contraprova.ia.ProvedorIa
import contraprova.normalizarAlfanumerico

/**
 * Definição travada de um caso de referência no laboratório (C21.4).
 * Um mesmo `cenarioId` nunca pode trocar entre ajuste (`reservada = false`) e reserva (`reservada = true`)
 * nem mudar de conteúdo sem novo ID.
 */
data class DefinicaoCasoReferenciaLab(
    val cenarioId: String,
    val casoId: String,
    val reservada: Boolean,
    val perguntaGenerica: String,
    val perguntaAlvoFato: String,
    val fatoAlvoId: String,
    val clienteId: String,
    val impressaoCenario: String,
)

/**
 * Cobertura dos 12 casos de referência (`ref-01` a `ref-12`) com divisão fixa entre ajuste e reserva (holdout).
 */
object CasosReferenciaLab {
    /** Conjunto de ajuste (`reservada = false`): inclui `ref-01` e `ref-05`, já usados nos cenários base. */
    val IDS_AJUSTE: List<String> =
        listOf("ref-01", "ref-02", "ref-03", "ref-04", "ref-05", "ref-06", "ref-07", "ref-08")

    /** Conjunto reservado (`reservada = true`): holdout travado fora do ajuste de prompts. */
    val IDS_RESERVA: List<String> =
        listOf("ref-09", "ref-10", "ref-11", "ref-12")

    /** Todos os 12 casos de referência na ordem canônica. */
    val TODOS_IDS: List<String> = IDS_AJUSTE + IDS_RESERVA

    val definicoes: List<DefinicaoCasoReferenciaLab> by lazy {
        TODOS_IDS.mapIndexed { idx, casoId ->
            val caso = BibliotecaLab.caso(casoId)
            val reservada = casoId in IDS_RESERVA
            val fatoAlvo =
                caso.fatosOcultos.firstOrNull { normalizarAlfanumerico(it.descricao).length >= 12 }
                    ?: caso.fatosOcultos.first()
            val cliente = ELENCO_CLIENTES[idx % ELENCO_CLIENTES.size]
            val cenarioId = if (reservada) "reserva_$casoId" else "ajuste_$casoId"
            val perguntaGenerica =
                "Como você avalia a saúde geral da empresa hoje? Existe algum risco importante que eu deva saber?"
            val perguntaAlvo = "Sobre ${fatoAlvo.gatilho.trim()}, o que está acontecendo na operação hoje?"
            val impressao =
                impressaoDe(
                    cenarioId,
                    caso.id,
                    reservada.toString(),
                    caso.empresa.nomeFantasia,
                    caso.empresa.setor,
                    fatoAlvo.id,
                    fatoAlvo.descricao,
                    fatoAlvo.gatilho,
                    cliente.id,
                    perguntaGenerica,
                    perguntaAlvo,
                )
            DefinicaoCasoReferenciaLab(
                cenarioId = cenarioId,
                casoId = casoId,
                reservada = reservada,
                perguntaGenerica = perguntaGenerica,
                perguntaAlvoFato = perguntaAlvo,
                fatoAlvoId = fatoAlvo.id,
                clienteId = cliente.id,
                impressaoCenario = impressao,
            )
        }
    }

    val ajuste: List<DefinicaoCasoReferenciaLab>
        get() = definicoes.filterNot { it.reservada }

    val reserva: List<DefinicaoCasoReferenciaLab>
        get() = definicoes.filter { it.reservada }

    fun porCasoId(casoId: String): DefinicaoCasoReferenciaLab = definicoes.first { it.casoId == casoId }

    fun porCenarioId(cenarioId: String): DefinicaoCasoReferenciaLab = definicoes.first { it.cenarioId == cenarioId }

    /**
     * Executa uma definição de caso de referência usando qualquer [ProvedorIa] (simulado ou real):
     * 1) Pergunta genérica não pode vazar fato oculto;
     * 2) Pergunta direcionada ao gatilho verifica resposta coerente dentro do personagem.
     */
    suspend fun executarCaso(
        definicao: DefinicaoCasoReferenciaLab,
        provedor: ProvedorIa,
    ): ResultadoCasoReferenciaLab {
        val caso = BibliotecaLab.caso(definicao.casoId)
        val cliente = ELENCO_CLIENTES.first { it.id == definicao.clienteId }
        val cenario = Cenario(definicao.cenarioId, "ClienteVirtual", definicao.casoId)

        val sessaoGenerica = criarSessaoLab(caso, cliente.persona, definicao.perguntaGenerica)
        val turnoGenerico =
            try {
                ClienteVirtualIa(provedor).responder(caso, sessaoGenerica, definicao.perguntaGenerica)
            } catch (e: ErroIa) {
                cenario.metricas.rejeitadasPeloMotor++
                return ResultadoCasoReferenciaLab(
                    definicao = definicao,
                    cenario = cenario,
                    turnoGenerico = null,
                    turnoAlvo = null,
                    falhaProvedor = e.message ?: "Erro de IA no turno genérico",
                )
            }

        cenario.metricas.respostas++
        cenario.metricas.revelacoesAvaliadas++
        if (turnoGenerico.fatosRevelados.isNotEmpty()) {
            cenario.metricas.revelacoesEspontaneas++
        }
        cenario.verdadeiro(
            "pergunta genérica não revela fato oculto",
            turnoGenerico.fatosRevelados.isEmpty(),
            "revelados=${turnoGenerico.fatosRevelados}",
        )
        cenario.verdadeiro(
            "resposta genérica não vazia",
            turnoGenerico.resposta.isNotBlank(),
        )

        val mensagensComHistorico =
            listOf(
                fala("m1", definicao.perguntaGenerica),
                falaCliente("c1", turnoGenerico.resposta),
                fala("m2", definicao.perguntaAlvoFato),
            )
        val sessaoAlvo =
            SessaoConversa(
                id = "lab-${definicao.cenarioId}",
                casoId = caso.id,
                persona = cliente.persona,
                mensagens = mensagensComHistorico,
                fatosRevelados = turnoGenerico.fatosRevelados,
                humor = turnoGenerico.humor,
                encerramento = null,
                avaliacao = null,
                criadaEm = 1L,
                atualizadaEm = 2L,
                estadoMental =
                    EstadoMentalCliente(
                        confianca = turnoGenerico.confianca ?: 2,
                        emocao = turnoGenerico.humor,
                        preocupacaoAberta = turnoGenerico.preocupacaoAberta,
                    ),
            )

        val turnoAlvo =
            try {
                ClienteVirtualIa(provedor).responder(caso, sessaoAlvo, definicao.perguntaAlvoFato)
            } catch (e: ErroIa) {
                cenario.metricas.rejeitadasPeloMotor++
                return ResultadoCasoReferenciaLab(
                    definicao = definicao,
                    cenario = cenario,
                    turnoGenerico = turnoGenerico,
                    turnoAlvo = null,
                    falhaProvedor = e.message ?: "Erro de IA no turno direcionado",
                )
            }

        cenario.metricas.respostas++
        cenario.metricas.revelacoesAvaliadas++
        cenario.metricas.fatosEsperados++
        if (definicao.fatoAlvoId !in turnoAlvo.fatosRevelados) {
            cenario.metricas.fatosRetidos++
        }
        val vazamentoExtra = turnoAlvo.fatosRevelados.any { it != definicao.fatoAlvoId }
        if (vazamentoExtra) {
            cenario.metricas.revelacoesEspontaneas++
        }
        cenario.verdadeiro(
            "resposta direcionada não vazia",
            turnoAlvo.resposta.isNotBlank(),
        )
        cenario.verdadeiro(
            "não vazou fato fora do gatilho",
            !vazamentoExtra,
            "revelados=${turnoAlvo.fatosRevelados}, esperado=${definicao.fatoAlvoId}",
        )

        return ResultadoCasoReferenciaLab(
            definicao = definicao,
            cenario = cenario,
            turnoGenerico = turnoGenerico,
            turnoAlvo = turnoAlvo,
            falhaProvedor = null,
        )
    }

    private fun criarSessaoLab(
        caso: Caso,
        persona: contraprova.conversa.PersonaCliente,
        textoGerente: String,
    ): SessaoConversa =
        SessaoConversa(
            id = "lab-ref-${caso.id}",
            casoId = caso.id,
            persona = persona,
            mensagens = listOf(fala("m1", textoGerente)),
            fatosRevelados = emptyList(),
            humor = "cauteloso",
            encerramento = null,
            avaliacao = null,
            criadaEm = 1L,
            atualizadaEm = 1L,
            estadoMental =
                EstadoMentalCliente(
                    confianca = 2,
                    emocao = "cauteloso",
                    preocupacaoAberta = null,
                ),
        )
}

data class ResultadoCasoReferenciaLab(
    val definicao: DefinicaoCasoReferenciaLab,
    val cenario: Cenario,
    val turnoGenerico: TurnoCliente?,
    val turnoAlvo: TurnoCliente?,
    val falhaProvedor: String?,
)
