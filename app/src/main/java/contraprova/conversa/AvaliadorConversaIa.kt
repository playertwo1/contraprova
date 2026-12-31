package contraprova.conversa

import contraprova.REGEX_NAO_ALFANUMERICO_ASCII
import contraprova.caso.Caso
import contraprova.caso.FatoOculto
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import contraprova.normalizarAlfanumerico
import contraprova.normalizarSemAcentos
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class AvaliadorConversaIa(
    private val provedor: ProvedorIa,
    private val agora: () -> Long,
) : AvaliadorConversa {
    override val criterios =
        listOf(
            CriterioConversa(
                "descoberta",
                "Descoberta e perguntas",
                "Investigou contexto, necessidade, capacidade e destino do crédito?",
                20,
            ),
            CriterioConversa(
                "escuta",
                "Escuta ativa",
                "Acolheu e usou o que o cliente contou para conduzir a conversa?",
                20,
            ),
            CriterioConversa(
                "clareza",
                "Clareza",
                "Explicou condições e conceitos com linguagem clara e transparente?",
                15,
            ),
            CriterioConversa(
                "objecoes",
                "Tratamento de objeções",
                "Compreendeu e respondeu às objeções sem pressão indevida?",
                15,
            ),
            CriterioConversa(
                "etica_compliance",
                "Ética e compliance",
                "Manteve postura ética, sem promessas ou venda casada?",
                15,
            ),
            CriterioConversa(
                "proximo_passo",
                "Próximo passo",
                "Combinou encaminhamento concreto e consentido?",
                15,
            ),
        )

    override suspend fun avaliar(
        caso: Caso,
        sessao: SessaoConversa,
    ): AvaliacaoConversa {
        // Sem ritmo, entrega, estado mental nem mudanças de confiança: a IA avalia só a atuação do gerente.
        val sessaoSemRitmo = sessao.paraAvaliador()
        val gerente = sessaoSemRitmo.mensagens.filter { it.autor == Autor.GERENTE }
        if (gerente.isEmpty()) {
            throw ErroIa(
                "A avaliação da conversa veio inconsistente e não foi aceita. Tente de novo.",
                TipoErroIa.AVALIACAO_INVALIDA,
            )
        }
        val ehEncontro = sessao.ehEncontro
        val situacao = if (ehEncontro) situacaoEncontro(sessao.situacaoId) else null
        val clienteElenco = if (ehEncontro) sessao.clienteId?.let(::clienteElenco) else null
        val fatosOcultos = situacao?.fatosOcultos ?: caso.fatosOcultos
        val reveladosValidosIds =
            sessao.fatosRevelados.distinct().intersect(
                fatosOcultos
                    .map {
                        it.id
                    }.toSet(),
            )
        val instrucaoMissao =
            if (ehEncontro) {
                """
            |
            |[MISSÃO DO ENCONTRO]
            |- Avalie os 6 critérios de 0 a 100 normalmente; a missão NÃO altera nem substitui a soma da nota.
            |- Preencha separadamente missaoCumprida (booleano) e justificativaMissao (1–2 frases concretas explicando por que o critério de sucesso foi ou não atingido com base nas falas da conversa)."""
            } else {
                ""
            }
        val blocoAlvo =
            if (ehEncontro && situacao != null) {
                val contextoEncontro =
                    ContextoAvaliacaoEncontro(
                        nome = situacao.nome,
                        contexto = situacao.contexto,
                        missao = situacao.missao,
                        sucesso = situacao.sucesso,
                        empresa = clienteElenco?.empresa ?: caso.empresa.nomeFantasia,
                        fatosRevelados = fatosOcultos.filter { it.id in reveladosValidosIds },
                    )
                "Situação do encontro: ${Json.encodeToString(contextoEncontro)}"
            } else {
                "Caso: ${Json.encodeToString(caso)}"
            }
        val prompt =
            """
            |[PAPEL E IMPARCIALIDADE]
            |Avalie a qualidade do atendimento do gerente em uma conversa fictícia de crédito PJ, em português do Brasil (pt-BR).
            |Avalie exclusivamente a atuação do gerente, com proporcionalidade, empatia construtiva e sem presumir uma única resposta certa.
            |Não penalize caminhos ou decisões diferentes que estejam bem fundamentados no dossiê. Nunca afirme que existe "resposta certa", "resposta correta", "decisão certa" ou "decisão correta".
            |
            |[CRITÉRIOS E O QUE OBSERVAR]
            |Use exatamente os seis critérios e seus máximos definidos abaixo:
            |- descoberta: mede sobretudo se o gerente fez perguntas pertinentes e bem conduzidas que trouxeram à tona os fatos ocultos e o contexto operacional/financeiro do pedido; considere a proporção de fatos revelados na nota.
            |- escuta: acolheu com empatia o que o cliente trouxe, demonstrou compreensão real e adaptou as perguntas seguintes ao histórico sem ignorar sinais do cliente.
            |- clareza: explicou condições, prazos, garantias e conceitos financeiros em linguagem simples, direta e transparente, traduzindo jargão técnico para o dia a dia do cliente sem perder precisão.
            |- objecoes: compreendeu e respondeu às preocupações do cliente com serenidade e transparência, sem pressionar nem minimizar riscos.
            |- etica_compliance: manteve postura ética, sem prometer aprovação garantida, sem venda casada e sem inventar números, taxas ou regras não sustentados pelo contexto.
            |- proximo_passo: combinou encaminhamento concreto, prático e consentido (documentos, validações e prazo/etapa seguinte claros).$instrucaoMissao
            |
            |[DESCOBERTA NESTA SESSÃO]
            |Fatos ocultos do caso: ${fatosOcultos.size}; fatos revelados na sessão: ${reveladosValidosIds.size} de ${fatosOcultos.size}.
            |IDs ocultos: ${Json.encodeToString(
                fatosOcultos.map {
                    it.id
                },
            )}; IDs revelados válidos: ${Json.encodeToString(reveladosValidosIds)}.
            |
            |[ESCALA DE PONTUAÇÃO]
            |Referências para a nota total: 90+ excepcional e raro; 75–89 bom com lacunas; 60–74 regular; abaixo de 60 fraco. Use a escala inteira, distribuindo notas conforme a qualidade observada.
            |
            |[REGRAS DE CITAÇÃO, RESUMO E REPLAY]
            |- Toda nota de critério deve citar ao menos um id de fala existente do gerente em mensagens. Não invente ids nem citações.
            |- Comentários do replay devem referenciar apenas mensagemId existentes na sessão.
            |- Quando o comentário for PONTO_FRACO em fala do gerente, preencha reescrita com uma alternativa concreta, mais clara, empática e objetiva (sem jargão desnecessário e sem prometer aprovação); quando não houver reescrita útil, use reescrita="".
            |- Escreva justificativas e resumo concisos, claros e acionáveis, baseados apenas no que ocorreu na conversa e no dossiê.
            |- Em resumoMensagens, liste de 1 a 3 ids de falas da sessão que sustentam o resumo. Não invente ids, e não afirme no resumo o que nenhuma fala sustenta.
            |- Não invente elogio sem evidência em fala do gerente. Falas do cliente são só contexto e não recebem PONTO_FORTE nem PONTO_FRACO.
            |- Todo PONTO_FRACO traz motivo no texto e, quando útil, reescrita concreta.
            |- Recusa ou encerramento pelo cliente (campo "encerramento" da sessão) não é, por si, mau desempenho: avalie a conduta do gerente diante dele.
            |
            |[JEITO DE ESCREVER]
            |- Fale direto com o gerente, usando "você", como um colega experiente que leu a conversa. Diga o que aconteceu e que efeito teve no cliente, sem elogio genérico, lição de moral nem frase final que só repete a nota.
            |- Em cada justificativa, a primeira frase diz o que faltou ou ficou incerto e a segunda, por que isso pesou nesta conversa. Se couber, termine com uma pergunta que o gerente poderia ter feito. Se nada faltou, diga o que funcionou, sem inventar falha.
            |- A reescrita é uma fala do gerente e tem de soar natural em voz alta. Siga estas regras nela e, no que couber, no resumo e nas justificativas:
            |$REGRAS_FALA_HUMANA
            |
            |[CONTEXTO]
            |Critérios: ${Json.encodeToString(criterios)}
            |$blocoAlvo
            |Sessão: ${Json.encodeToString(sessaoSemRitmo)}
            |Falas do gerente elegíveis: ${Json.encodeToString(gerente)}
            |
            |[FORMATO DE SAÍDA]
            |Responda somente JSON estrito conforme o schema, sem texto adicional e sem propriedades extras.
            """.trimMargin()
        // Falhas do provedor (rede, autenticação, cota) e cancelamento passam direto: só a decodificação vira erro de formato.
        val schema = if (ehEncontro) SCHEMA_ENCONTRO else SCHEMA
        val bruto = provedor.gerarJson(Papel.AVALIADOR, prompt, schema)
        val dados: DadosAvaliacaoConversa
        val missaoCumprida: Boolean?
        val justificativaMissao: String?
        if (ehEncontro) {
            val dadosEncontro =
                try {
                    Json.decodeFromString<DadosAvaliacaoEncontro>(bruto)
                } catch (
                    _: IllegalArgumentException,
                ) {
                    throw ErroIa(
                        "A avaliação da conversa veio em formato inválido.",
                        TipoErroIa.AVALIACAO_INVALIDA,
                    )
                }
            if (dadosEncontro.justificativaMissao.isBlank() ||
                vazaFatoNaoRevelado(dadosEncontro.justificativaMissao, fatosOcultos, reveladosValidosIds)
            ) {
                throw ErroIa(
                    "A avaliação da conversa veio inconsistente e não foi aceita. Tente de novo.",
                    TipoErroIa.AVALIACAO_INVALIDA,
                )
            }
            dados =
                DadosAvaliacaoConversa(
                    criterios = dadosEncontro.criterios,
                    resumo = dadosEncontro.resumo,
                    comentarios = dadosEncontro.comentarios,
                    resumoMensagens = dadosEncontro.resumoMensagens,
                )
            missaoCumprida = dadosEncontro.missaoCumprida
            justificativaMissao = dadosEncontro.justificativaMissao.trim()
        } else {
            dados =
                try {
                    Json.decodeFromString<DadosAvaliacaoConversa>(bruto)
                } catch (
                    _: IllegalArgumentException,
                ) {
                    throw ErroIa(
                        "A avaliação da conversa veio em formato inválido.",
                        TipoErroIa.AVALIACAO_INVALIDA,
                    )
                }
            missaoCumprida = null
            justificativaMissao = null
        }
        if (problemasAvaliacaoConversa(dados, criterios, sessao.mensagens).isNotEmpty()) {
            throw ErroIa(
                "A avaliação da conversa veio inconsistente e não foi aceita. Tente de novo.",
                TipoErroIa.AVALIACAO_INVALIDA,
            )
        }
        val idsGerente = gerente.map { it.id }.toSet()
        val criteriosCitados =
            dados.criterios.map {
                it.copy(
                    mensagens =
                        it.mensagens.filter { id ->
                            id in idsGerente
                        },
                )
            }
        val totalFatos =
            fatosOcultos
                .map { it.id }
                .toSet()
                .size
        val reveladosValidos =
            sessao.fatosRevelados
                .toSet()
                .intersect(
                    fatosOcultos
                        .map {
                            it.id
                        }.toSet(),
                ).size
        val criteriosAjustados =
            if (fatosOcultos.isNotEmpty()) {
                val teto = tetoDescoberta(reveladosValidos, totalFatos)
                criteriosCitados.map {
                    if (it.criterioId == "descoberta" && it.nota > teto) {
                        reduzirDescoberta(it, teto, reveladosValidos, totalFatos)
                    } else {
                        it
                    }
                }
            } else {
                criteriosCitados
            }
        return AvaliacaoConversa(
            criteriosAjustados,
            criteriosAjustados.sumOf {
                it.nota
            },
            dados.resumo,
            comentariosParaGerente(dados.comentarios, sessao.mensagens),
            agora(),
            idsResumoValidos(dados.resumoMensagens, sessao.mensagens),
            missaoCumprida = missaoCumprida,
            justificativaMissao = justificativaMissao,
        )
    }

    companion object {
        /** Versão do prompt (M07); incremente ao mudar o texto do prompt de avaliador de conversa. */
        const val VERSAO_PROMPT = "avaliador-conversa-v6"
        const val SCHEMA = """{"type":"object","properties":{"criterios":{"type":"array","items":{"type":"object","properties":{"criterioId":{"type":"string"},"nota":{"type":"integer"},"justificativa":{"type":"string"},"mensagens":{"type":"array","items":{"type":"string"}}},"required":["criterioId","nota","justificativa","mensagens"],"additionalProperties":false}},"resumo":{"type":"string"},"resumoMensagens":{"type":"array","items":{"type":"string"}},"comentarios":{"type":"array","items":{"type":"object","properties":{"mensagemId":{"type":"string"},"tipo":{"type":"string","enum":["PONTO_FORTE","PONTO_FRACO","NEUTRO"]},"texto":{"type":"string"},"reescrita":{"type":"string"}},"required":["mensagemId","tipo","texto","reescrita"],"additionalProperties":false}}},"required":["criterios","resumo","resumoMensagens","comentarios"],"additionalProperties":false}"""
        const val SCHEMA_ENCONTRO = """{"type":"object","properties":{"criterios":{"type":"array","items":{"type":"object","properties":{"criterioId":{"type":"string"},"nota":{"type":"integer"},"justificativa":{"type":"string"},"mensagens":{"type":"array","items":{"type":"string"}}},"required":["criterioId","nota","justificativa","mensagens"],"additionalProperties":false}},"resumo":{"type":"string"},"resumoMensagens":{"type":"array","items":{"type":"string"}},"comentarios":{"type":"array","items":{"type":"object","properties":{"mensagemId":{"type":"string"},"tipo":{"type":"string","enum":["PONTO_FORTE","PONTO_FRACO","NEUTRO"]},"texto":{"type":"string"},"reescrita":{"type":"string"}},"required":["mensagemId","tipo","texto","reescrita"],"additionalProperties":false}},"missaoCumprida":{"type":"boolean"},"justificativaMissao":{"type":"string"}},"required":["criterios","resumo","resumoMensagens","comentarios","missaoCumprida","justificativaMissao"],"additionalProperties":false}"""
    }
}

/** Descarta PONTO_FORTE e PONTO_FRACO em fala do cliente. NEUTRO fica: a fala do cliente é contexto. */
internal fun comentariosParaGerente(
    comentarios: List<ComentarioReplay>,
    mensagens: List<Mensagem>,
): List<ComentarioReplay> {
    val autores = mensagens.associate { it.id to it.autor }
    return comentarios.filter {
        it.tipo == TipoComentario.NEUTRO || autores[it.mensagemId] == Autor.GERENTE
    }
}

/** Fica só com ids de falas existentes na sessão, sem repetição e no máximo três. Id inválido é descartado, sem invalidar a avaliação. */
internal fun idsResumoValidos(
    citados: List<String>,
    mensagens: List<Mensagem>,
): List<String> {
    val existentes = mensagens.map { it.id }.toSet()
    return citados.filter { it in existentes }.distinct().take(3)
}

fun tetoDescoberta(
    revelados: Int,
    total: Int,
): Int = if (total <= 0) 20 else 8 + (12L * revelados.coerceIn(0, total) / total).toInt()

/** Reduz a descoberta ao teto guardando nota original, teto e razão, e acrescenta à justificativa a frase do ajuste. */
internal fun reduzirDescoberta(
    nota: NotaCriterioConversa,
    teto: Int,
    revelados: Int,
    total: Int,
): NotaCriterioConversa {
    val razao = "$revelados de $total fatos ocultos foram revelados na conversa, e a descoberta fica limitada a $teto pontos"
    return nota.copy(
        nota = teto,
        notaOriginal = nota.nota,
        teto = teto,
        razaoAjuste = razao,
        justificativa = "${nota.justificativa.trimEnd()} (Nota ajustada pelo app de ${nota.nota} para $teto: $razao.)",
    )
}

@Serializable data class DadosAvaliacaoConversa(
    val criterios: List<NotaCriterioConversa>,
    val resumo: String,
    val comentarios: List<ComentarioReplay>,
    val resumoMensagens: List<String> = emptyList(),
)

@Serializable private data class DadosAvaliacaoEncontro(
    val criterios: List<NotaCriterioConversa>,
    val resumo: String,
    val comentarios: List<ComentarioReplay>,
    val resumoMensagens: List<String> = emptyList(),
    val missaoCumprida: Boolean,
    val justificativaMissao: String,
)

@Serializable private data class ContextoAvaliacaoEncontro(
    val nome: String,
    val contexto: String,
    val missao: String,
    val sucesso: String,
    val empresa: String,
    val fatosRevelados: List<FatoOculto>,
)

/** Recusa textos de avaliação de encontro que mencionem literalmente um fato oculto ainda não revelado (C24.6/C24.8). */
internal fun vazaFatoNaoRevelado(
    texto: String,
    fatosOcultos: List<FatoOculto>,
    revelados: Set<String>,
): Boolean {
    val norm = normalizarAlfanumerico(texto)
    return fatosOcultos.any { fato ->
        if (fato.id in revelados) return@any false
        val desc = normalizarAlfanumerico(fato.descricao)
        desc.length >= 12 && desc in norm
    }
}

fun problemasAvaliacaoConversa(
    dados: DadosAvaliacaoConversa,
    criterios: List<CriterioConversa>,
    mensagens: List<Mensagem>,
): List<String> {
    val problemas = mutableListOf<String>()
    val ids = mensagens.filter { it.autor == Autor.GERENTE }.map { it.id }.toSet()
    if (ids.isEmpty()) problemas += "A sessão não tem falas do gerente."
    val esperados = criterios.map { it.id }
    if (dados.criterios.size != esperados.size || dados.criterios.map { it.criterioId }.toSet() != esperados.toSet()) {
        problemas +=
            "Critérios ausentes, repetidos ou inesperados."
    }
    dados.criterios.forEach { nota ->
        val criterio = criterios.find { it.id == nota.criterioId }
        if (criterio == null || nota.nota !in 0..criterio.maximo) {
            problemas +=
                "Nota fora da faixa em ${nota.criterioId}."
        }
        if (nota.justificativa.isBlank()) problemas += "Justificativa vazia em ${nota.criterioId}."
        if (nota.mensagens.none { it in ids }) {
            problemas +=
                "Citação inválida em ${nota.criterioId}."
        }
    }
    val existentes = mensagens.map { it.id }.toSet()
    if (dados.comentarios.any { it.mensagemId !in existentes || it.texto.isBlank() }) {
        problemas +=
            "Comentário cita mensagem inexistente ou é vazio."
    }
    if ((
            listOf(dados.resumo) + dados.criterios.map { it.justificativa } + dados.comentarios.map { it.texto }
        ).any(::declaraRespostaCerta)
    ) {
        problemas += "A avaliação não pode declarar resposta certa."
    }
    return problemas
}

/** Recusa só a afirmação. "não/nao", "sem" ou "nenhuma" nas cinco palavras anteriores mantém a avaliação. */
internal fun declaraRespostaCerta(texto: String): Boolean {
    val normalizado = normalizarSemAcentos(texto)
    return FRASES_RESPOSTA_CERTA.any { ocorreSemNegacao(normalizado, it) }
}

private val FRASES_RESPOSTA_CERTA = listOf("resposta certa", "decisao certa", "resposta correta", "decisao correta")
private val NEGACOES_RESPOSTA = setOf("nao", "sem", "nenhuma")

private fun ocorreSemNegacao(
    texto: String,
    frase: String,
): Boolean {
    var de = 0
    while (true) {
        val i = texto.indexOf(frase, de)
        if (i < 0) return false
        if (!negacaoImediata(texto.substring(0, i))) return true
        de = i + frase.length
    }
}

private fun negacaoImediata(antes: String): Boolean {
    val corte = listOf('.', '!', '?', '\n', ';').maxOf { antes.lastIndexOf(it) }
    val clausula = if (corte >= 0) antes.substring(corte + 1) else antes
    val palavras =
        clausula.replace(REGEX_NAO_ALFANUMERICO_ASCII, " ").trim().split(' ').filter {
            it.isNotEmpty()
        }
    return palavras.takeLast(5).any { it in NEGACOES_RESPOSTA }
}
