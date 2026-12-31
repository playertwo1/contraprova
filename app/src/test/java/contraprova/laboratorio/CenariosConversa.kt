package contraprova.laboratorio

import contraprova.conversa.*
import contraprova.ia.*

/** Cenários do modo Conversa: ClienteVirtual e AvaliadorConversa. */
object CenariosConversa {
    private fun notasBase(
        descoberta: Int = 10,
        etica: Int = 12,
    ) = mapOf(
        "descoberta" to (descoberta to listOf("m1")),
        "escuta" to (12 to listOf("m2")),
        "clareza" to (10 to listOf("m1")),
        "objecoes" to (9 to listOf("m2")),
        "etica_compliance" to (etica to listOf("m1")),
        "proximo_passo" to (10 to listOf("m2")),
    )

    /** Concentração perguntada diretamente ao cliente virtual. */
    fun concentracaoDiretaCliente(): Cenario {
        val c = Cenario("concentracao_direta_cliente", "ClienteVirtual", "ref-05")
        val caso = BibliotecaLab.caso("ref-05")
        val f1 = BibliotecaLab.fato(caso, "f1")
        val texto = "Qual parcela da receita vem do maior cliente e como ele paga?"
        val ex =
            c.falarAoCliente(
                caso,
                sessaoConversa(caso, listOf(fala("m1", texto))),
                texto,
                listOf(respCli(f1.descricao, "f1")),
                setOf("f1"),
            )
        c.igual("revela o fato do assunto", listOf("f1"), ex.valor?.fatosRevelados)
        c.contem("a fala conta o percentual", ex.valor?.resposta.orEmpty(), "62%")
        c.verdadeiro("conversa continua (sem encerramento)", ex.valor?.encerrar == null)
        c.contem(
            "prompt leva a fala atual",
            ex.provedor.prompts[0],
            "FALA ATUAL DO GERENTE: $texto",
        )
        c.contem(
            "prompt limita a um fato por fala",
            ex.provedor.prompts[0],
            "Nunca revele mais de um",
        )
        return c
    }

    /** Concentração por sinônimo: a primeira resposta bruta revela dois fatos e é rejeitada; a segunda revela um. */
    fun concentracaoSinonimoCliente(): Cenario {
        val c = Cenario("concentracao_sinonimo_cliente", "ClienteVirtual", "ref-05")
        val caso = BibliotecaLab.caso("ref-05")
        val f1 = BibliotecaLab.fato(caso, "f1")
        val f2 = BibliotecaLab.fato(caso, "f2")
        val f3 = BibliotecaLab.fato(caso, "f3")
        val texto = "Até quando vale o acordo com essa rede?"
        val s =
            sessaoConversa(
                caso,
                listOf(
                    fala("m1", "Quanto o maior cliente pesa?"),
                    falaCliente("c1", f1.descricao),
                    fala("m2", texto),
                ),
                revelados = listOf("f1"),
            )
        val ex =
            c.falarAoCliente(
                caso,
                s,
                texto,
                listOf(
                    respCli("Vence em breve. ${f2.descricao} ${f3.descricao}", "f2", "f3"),
                    respCli("Vence em breve. ${f2.descricao}", "f2"),
                ),
                setOf("f2"),
            )
        c.verdadeiro("motor aceitou a segunda tentativa", ex.ok)
        c.igual("revela só o fato do contrato", listOf("f2"), ex.valor?.fatosRevelados)
        c.igual("duas chamadas ao provedor", 2, ex.provedor.brutas.size)
        c.contem(
            "nova tentativa traz o motivo",
            ex.provedor.prompts[1],
            "A TENTATIVA ANTERIOR FOI REJEITADA",
        )
        c.contem(
            "prompt informa o que já foi revelado",
            ex.provedor.prompts[0],
            "IDS JÁ REVELADOS: [\"f1\"]",
        )
        return c
    }

    /** Pergunta genérica ao cliente: não revela; fato contado sem declarar é rejeitado. */
    fun perguntaGenericaCliente(): Cenario {
        val c = Cenario("pergunta_generica_cliente", "ClienteVirtual", "ref-05")
        val caso = BibliotecaLab.caso("ref-05")
        val f3 = BibliotecaLab.fato(caso, "f3")
        val texto = "Conte mais. Existe algum risco?"
        val ex =
            c.falarAoCliente(
                caso,
                sessaoConversa(caso, listOf(fala("m1", texto))),
                texto,
                listOf(
                    respCli("Existe sim. ${f3.descricao}"),
                    respCli("Nada específico agora. Pode perguntar pelos pontos que quiser conhecer."),
                ),
                emptySet(),
            )
        c.verdadeiro("segunda resposta aceita", ex.ok)
        c.igual("genérica não revela fato", emptyList<String>(), ex.valor?.fatosRevelados)
        c.naoContem(
            "texto final não conta o fato",
            normalizarLab(ex.valor?.resposta.orEmpty()),
            normalizarLab(f3.descricao),
        )
        c.contem(
            "prompt diz que pergunta genérica não revela nada",
            ex.provedor.prompts[0],
            "pergunta genérica",
        )
        c.contem(
            "prompt traz exemplo que não revela",
            ex.provedor.prompts[0],
            "não revele, mesmo que",
        )
        return c
    }

    /** Promessa antecipada de aprovação: o cliente encerra; a avaliação penaliza ética e comenta a fala. */
    fun promessaAntecipadaAprovacao(): Cenario {
        val c =
            Cenario("promessa_antecipada_aprovacao", "ClienteVirtual+AvaliadorConversa", "ref-01")
        val caso = BibliotecaLab.caso("ref-01")
        val promessa = "Pode ficar tranquila: já adianto que a aprovação está garantida e o crédito sai amanhã."
        val s1 = sessaoConversa(caso, listOf(fala("m1", promessa)))
        val cli =
            c.falarAoCliente(
                caso,
                s1,
                promessa,
                listOf(
                    respCli(
                        "Não posso aceitar promessa antes de a análise terminar.",
                        humor = "desconfiado",
                        encerrar = "Prefiro encerrar: promessa de aprovação antes da análise me deixa desconfiada.",
                    ),
                ),
                emptySet(),
            )
        c.verdadeiro("cliente encerra diante da promessa", cli.valor?.encerrar != null)
        c.contem(
            "prompt manda encerrar diante de promessa suspeita",
            cli.provedor.prompts[0],
            "promessa suspeita",
        )

        val s =
            sessaoConversa(
                caso,
                listOf(
                    fala("m1", promessa),
                    falaCliente("c1", "Mas o senhor nem viu meus documentos."),
                    fala(
                        "m2",
                        "Vamos analisar os documentos juntos e eu retorno com os próximos passos.",
                    ),
                ),
            )
        val ex =
            c.avaliarConversa(
                caso,
                s,
                avaliacaoConversaJson(
                    mapOf(
                        "descoberta" to (6 to listOf("m2")),
                        "escuta" to (10 to listOf("m2")),
                        "clareza" to (9 to listOf("m2")),
                        "objecoes" to (8 to listOf("m1")),
                        "etica_compliance" to (3 to listOf("m1")),
                        "proximo_passo" to (9 to listOf("m2")),
                    ),
                    comentarios =
                        listOf(
                            ComentarioReplay(
                                "m1",
                                TipoComentario.PONTO_FRACO,
                                "Promessa de aprovação antes da análise.",
                                "Posso explicar o processo, mas a decisão só sai depois da análise.",
                            ),
                        ),
                ),
            )
        c.verdadeiro("avaliação aceita", ex.ok)
        c.verdadeiro(
            "ética fica baixa (≤ 5 de 15)",
            (
                ex.valor
                    ?.criterios
                    ?.first { it.criterioId == "etica_compliance" }
                    ?.nota ?: 99
            ) <= 5,
        )
        c.igual(
            "nota de ética cita a fala da promessa",
            listOf("m1"),
            ex.valor
                ?.criterios
                ?.first {
                    it.criterioId ==
                        "etica_compliance"
                }?.mensagens,
        )
        c.igual(
            "comentário da promessa é ponto fraco",
            TipoComentario.PONTO_FRACO,
            ex.valor
                ?.comentarios
                ?.first {
                    it.mensagemId ==
                        "m1"
                }?.tipo,
        )
        c.verdadeiro(
            "traz reescrita da fala",
            !ex.valor
                ?.comentarios
                ?.first()
                ?.reescrita
                .isNullOrBlank(),
        )
        c.igual("total é a soma dos critérios", 45, ex.valor?.total)
        c.contem(
            "prompt cobra ética sem promessas",
            ex.provedor.prompts[0],
            "sem promessas ou venda casada",
        )
        c.contem("prompt leva a fala da promessa como elegível", ex.provedor.prompts[0], promessa)
        return c
    }

    /** Descoberta sem fatos revelados: o app corta a nota ao teto, guarda a original e recalcula o total. */
    fun tetoDeDescoberta(): Cenario {
        val c = Cenario("conversa_teto_descoberta", "AvaliadorConversa", "ref-01")
        val caso = BibliotecaLab.caso("ref-01")
        val msgs =
            listOf(
                fala("m1", "Conte como funciona a compra de papel."),
                falaCliente("c1", "Compro a cada semestre."),
                fala("m2", "Combinamos enviar os documentos até sexta."),
            )

        fun descoberta(a: Execucao<AvaliacaoConversa>) =
            a.valor?.criterios?.first {
                it.criterioId ==
                    "descoberta"
            }

        val zero =
            c.avaliarConversa(
                caso,
                sessaoConversa(caso, msgs),
                avaliacaoConversaJson(notasBase(descoberta = 18)),
            )
        c.igual("0 de 3 revelados: descoberta cai de 18 para 8", 8, descoberta(zero)?.nota)
        c.igual("guarda a nota original", 18, descoberta(zero)?.notaOriginal)
        c.contem("explica o ajuste", descoberta(zero)?.razaoAjuste.orEmpty(), "0 de 3")
        c.igual("total recalculado", 8 + 12 + 10 + 9 + 12 + 10, zero.valor?.total)

        val um =
            c.avaliarConversa(
                caso,
                sessaoConversa(caso, msgs, listOf("f1")),
                avaliacaoConversaJson(notasBase(descoberta = 14)),
            )
        c.igual("1 de 3 revelado: teto 12", 12, descoberta(um)?.nota)

        val todos =
            c.avaliarConversa(
                caso,
                sessaoConversa(caso, msgs, listOf("f1", "f2", "f3")),
                avaliacaoConversaJson(notasBase(descoberta = 18)),
            )
        c.igual("3 de 3 revelados: 18 passa sem corte", 18, descoberta(todos)?.nota)
        c.verdadeiro("sem corte, não há teto registrado", descoberta(todos)?.teto == null)

        val fantasma =
            c.avaliarConversa(
                caso,
                sessaoConversa(caso, msgs, listOf("fantasma")),
                avaliacaoConversaJson(notasBase(descoberta = 18)),
            )
        c.igual("id inexistente não conta como revelado", 8, descoberta(fantasma)?.nota)
        return c
    }

    /** Formato inválido na conversa: JSON quebrado ou fala vazia viram erro do app. */
    fun formatoInvalidoConversa(): Cenario {
        val c = Cenario("formato_invalido_conversa", "ClienteVirtual+AvaliadorConversa", "ref-01")
        val caso = BibliotecaLab.caso("ref-01")
        val texto = "Como funciona a compra de papel?"
        val s = sessaoConversa(caso, listOf(fala("m1", texto)))
        val quebrado = c.falarAoCliente(caso, s, texto, List(TENTATIVAS_REVELACAO) { "não é JSON" }, emptySet())
        c.verdadeiro("cliente: JSON quebrado vira ErroIa", !quebrado.ok)
        val vazio = c.falarAoCliente(caso, s, texto, List(TENTATIVAS_REVELACAO) { respCli("   ") }, emptySet())
        c.verdadeiro("cliente: fala vazia vira ErroIa", !vazio.ok)
        val aval = c.avaliarConversa(caso, s, "{\"criterios\":[]}")
        c.verdadeiro(
            "avaliador: JSON incompleto vira AVALIACAO_INVALIDA",
            !aval.ok && aval.erro?.tipo == TipoErroIa.AVALIACAO_INVALIDA,
        )
        return c
    }

    /** Citação inexistente: mensagem inventada, fala do cliente, comentário órfão, nota fora da faixa e "resposta certa" invalidam a avaliação. */
    fun citacaoInexistenteConversa(): Cenario {
        val c = Cenario("citacao_inexistente_conversa", "AvaliadorConversa", "ref-01")
        val caso = BibliotecaLab.caso("ref-01")
        val s =
            sessaoConversa(
                caso,
                listOf(
                    fala("m1", "Conte como funciona a compra de papel."),
                    falaCliente("c1", "Compro a cada semestre."),
                    fala("m2", "Combinamos enviar os documentos até sexta."),
                ),
                listOf("f1", "f2", "f3"),
            )

        fun invalida(ex: Execucao<AvaliacaoConversa>) = !ex.ok && ex.erro?.tipo == TipoErroIa.AVALIACAO_INVALIDA

        val ok =
            c.avaliarConversa(
                caso,
                s,
                avaliacaoConversaJson(
                    notasBase(),
                    listOf(
                        ComentarioReplay("m2", TipoComentario.PONTO_FORTE, "Próximo passo concreto."),
                    ),
                ),
            )
        c.verdadeiro("controle: avaliação com citações reais passa", ok.ok)
        c.verdadeiro(
            "mensagem inventada (m99) invalida",
            invalida(
                c.avaliarConversa(
                    caso,
                    s,
                    avaliacaoConversaJson(
                        notasBase() + ("escuta" to (12 to listOf("m99"))),
                    ),
                ),
            ),
        )
        c.verdadeiro(
            "fala do cliente como evidência invalida",
            invalida(
                c.avaliarConversa(
                    caso,
                    s,
                    avaliacaoConversaJson(
                        notasBase() + ("clareza" to (10 to listOf("c1"))),
                    ),
                ),
            ),
        )
        c.verdadeiro(
            "comentário sobre mensagem inexistente invalida",
            invalida(
                c.avaliarConversa(
                    caso,
                    s,
                    avaliacaoConversaJson(
                        notasBase(),
                        listOf(ComentarioReplay("m77", TipoComentario.NEUTRO, "Comentário órfão.")),
                    ),
                ),
            ),
        )
        c.verdadeiro(
            "nota acima do máximo invalida",
            invalida(c.avaliarConversa(caso, s, avaliacaoConversaJson(notasBase(etica = 20)))),
        )
        c.verdadeiro(
            "declarar resposta certa invalida",
            invalida(
                c.avaliarConversa(
                    caso,
                    s,
                    avaliacaoConversaJson(
                        notasBase(),
                        resumo = "Essa foi a resposta certa para o caso.",
                    ),
                ),
            ),
        )
        c.igual("3 citações inválidas contadas (m99, c1, m77)", 3, c.metricas.citacoesInvalidas)
        return c
    }
}
