package contraprova.laboratorio

import contraprova.analise.*
import contraprova.ia.*
import contraprova.progresso.*

/** Cenários do modo Análise: Investigador, Contraditor, Avaliador e Mapeador de pontos cegos. */
object CenariosAnalise {
    private fun cobertura(c: contraprova.caso.Caso) = c.fluxo.geracaoOperacional.toDouble() / c.fluxo.servicoDividaComPedido

    /** Caixa forte e dívida baixa: pergunta sobre dívida não revela fato; decisão de aprovar é avaliada sem ajuste. */
    fun caixaForteDividaBaixa(): Cenario {
        val c = Cenario("caixa_forte_divida_baixa", "Investigador+Contraditor+Avaliador", "ref-01")
        val caso = BibliotecaLab.caso("ref-01")
        val dividaTotal = caso.dividas.sumOf { it.saldo }
        c.verdadeiro(
            "dado: cobertura com o pedido ≥ 1,5x",
            cobertura(caso) >= 1.5,
            "cobertura=${cobertura(caso)}",
        )
        c.verdadeiro(
            "dado: dívida bancária < 0,6x do EBITDA",
            dividaTotal < 0.6 * caso.dre.ebitda,
            "dívida=$dividaTotal ebitda=${caso.dre.ebitda}",
        )

        val texto = "Qual é o endividamento bancário atual e quanto o serviço da dívida pesa no caixa?"
        val resposta = "As dívidas bancárias somam R\$ $dividaTotal e o serviço atual da dívida é R\$ ${caso.fluxo.servicoDividaAtual} por ano."
        val inv =
            c.perguntar(
                caso,
                sessaoAnalise(caso),
                texto,
                listOf(respInv(resposta)),
                esperados = emptySet(),
            )
        c.verdadeiro("investigador aceitou a resposta", inv.ok)
        c.igual(
            "pergunta sobre dívida não libera fato oculto",
            emptyList<String>(),
            inv.valor?.fatosLiberados,
        )
        c.contem(
            "resposta traz o saldo do dossiê",
            inv.valor?.resposta.orEmpty(),
            dividaTotal.toString(),
        )
        c.contem("prompt leva a pergunta atual", inv.provedor.prompts[0], "Pergunta atual: $texto")
        c.jsonValido("resposta bruta é JSON", inv.provedor.brutas[0])

        // Contraditor: depois de o autor aprovar, a contraprova sai com o fato oculto ainda não liberado.
        val j = "A geração operacional cobre o serviço da dívida com o pedido em 1,6 vez e a dívida bancária é baixa frente ao EBITDA."
        val liberado = BibliotecaLab.fato(caso, "f1")
        val s =
            sessaoAnalise(
                caso,
                perguntas =
                    listOf(
                        pergunta(
                            "p1",
                            "O fornecedor dá desconto à vista?",
                            liberado.descricao,
                            listOf("f1"),
                        ),
                    ),
                decisao =
                    decisao(
                        OpcaoDecisao.APROVAR_COM_CONDICOES,
                        j,
                        70,
                        listOf("Formalizar a garantia de recebíveis"),
                    ),
            )
        val con =
            c.contradizer(
                caso,
                s,
                contraprovaJson(
                    "Negar ou limitar parece mais prudente.",
                    "O estoque parado pode ser maior do que o declarado.",
                    "O prazo de 24 meses é longo para uma necessidade de semestre.",
                    "A carteira de recebíveis tem clientes que atrasam.",
                ),
            )
        c.verdadeiro("contraditor aceitou a contraprova", con.ok)
        val prompt = con.provedor.prompts[0]
        val naoLiberados = prompt.substringAfter("Fatos ocultos ainda não liberados:")
        c.contem("contraprova pede a posição OPOSTA", prompt, "OPOSTA")
        c.contem("prompt cita a decisão do autor", prompt, "(APROVAR_COM_CONDICOES)")
        c.contem(
            "ainda não liberado entra no prompt",
            naoLiberados,
            BibliotecaLab.fato(caso, "f2").descricao,
        )
        c.naoContem("já liberado sai da lista de não liberados", naoLiberados, liberado.descricao)

        // Avaliador: confiança 70% e 2 documentos faltando, então a incerteza não é cortada.
        val a1 = "cobre o serviço da dívida com o pedido em 1,6 vez"
        val a2 = "O fornecedor dá desconto"
        val a3 = "Formalizar a garantia de recebíveis"
        val arg = "Mantenho a aprovação: o desconto do fornecedor reduz o custo da compra e o caixa absorve o risco."
        val sessaoFinal = s.copy(resposta = sustento(arg))
        val aval =
            c.avaliarAnalise(
                caso,
                sessaoFinal,
                avaliacaoJson(
                    item(Criterio.CAPACIDADE_PAGAMENTO, 27, a1),
                    item(Criterio.EVIDENCIAS, 21, a2),
                    item(Criterio.RISCO, 16, a3),
                    item(
                        Criterio.JUSTIFICATIVA,
                        13,
                        "o desconto do fornecedor reduz o custo da compra",
                    ),
                    item(Criterio.INCERTEZA, 7, "o caixa absorve o risco"),
                ),
            )
        c.verdadeiro("avaliação aceita", aval.ok)
        c.igual("total é a soma dos critérios, sem ajuste", 84, aval.valor?.total)
        c.verdadeiro(
            "nenhum critério foi ajustado",
            aval.valor?.criterios?.all { it.teto == null } == true,
        )
        c.contem(
            "prompt manda usar a escala inteira",
            aval.provedor.prompts[0],
            "Use a escala inteira",
        )
        return c
    }

    /** Lucro sem caixa: pergunta de recebíveis libera o fato certo; mapa de pontos cegos rebaixa citação inventada. */
    fun lucroSemCaixa(): Cenario {
        val c = Cenario("lucro_sem_caixa", "Investigador+Avaliador+Mapeador", "ref-09")
        val caso = BibliotecaLab.caso("ref-09")
        c.verdadeiro("dado: lucro líquido positivo", caso.dre.lucroLiquido > 0)
        c.verdadeiro(
            "dado: geração não cobre o serviço com o pedido",
            cobertura(caso) < 1.0,
            "cobertura=${cobertura(caso)}",
        )

        val f2 = BibliotecaLab.fato(caso, "f2")
        val texto = "Parte dos recebíveis já foi descontada ou cedida em factoring?"
        val inv =
            c.perguntar(
                caso,
                sessaoAnalise(caso),
                texto,
                listOf(respInv("Sim. ${f2.descricao}", "f2")),
                esperados = setOf("f2"),
            )
        c.igual("libera exatamente o fato de recebíveis", listOf("f2"), inv.valor?.fatosLiberados)
        c.contem("resposta conta o fato naturalmente", inv.valor?.resposta.orEmpty(), f2.descricao)

        val just = "O lucro contábil de R\$ ${caso.dre.lucroLiquido} não vira caixa: a geração operacional de R\$ ${caso.fluxo.geracaoOperacional} não cobre o serviço de R\$ ${caso.fluxo.servicoDividaComPedido} com o pedido."
        val s =
            sessaoAnalise(
                caso,
                perguntas = listOf(pergunta("p1", texto, f2.descricao, listOf("f2"))),
                decisao = decisao(OpcaoDecisao.NEGAR, just, 65),
                resposta =
                    sustento(
                        "Sustento a negativa porque o caixa não acompanha o lucro e há recebíveis descontados.",
                    ),
            )
        val aval =
            c.avaliarAnalise(
                caso,
                s,
                avaliacaoJson(
                    item(
                        Criterio.CAPACIDADE_PAGAMENTO,
                        25,
                        "O lucro contábil de R\$ ${caso.dre.lucroLiquido} não vira caixa",
                    ),
                    item(Criterio.EVIDENCIAS, 19, "Parte dos recebíveis já foi descontada"),
                    item(Criterio.RISCO, 15, "há recebíveis descontados"),
                    item(
                        Criterio.JUSTIFICATIVA,
                        12,
                        "Sustento a negativa porque o caixa não acompanha o lucro",
                    ),
                    item(Criterio.INCERTEZA, 6, "com o pedido"),
                ),
            )
        c.verdadeiro("avaliação aceita", aval.ok)
        c.igual("total 77 sem ajuste (confiança 65%)", 77, aval.valor?.total)

        val trechoCapacidade = "não cobre o serviço de R\$ ${caso.fluxo.servicoDividaComPedido} com o pedido"
        val mapa =
            c.mapearPontosCegos(
                caso,
                s,
                MapaBruto(
                    listOf(
                        PontoBruto(
                            "ciclo_caixa",
                            SituacaoPonto.ESQUECIDO,
                            "Cobertura de ${"%.2f".format(
                                cobertura(caso),
                            )}x: a geração não cobre o serviço com o pedido.",
                            "O ciclo financeiro pode estar consumindo o lucro.",
                        ),
                        PontoBruto(
                            "capacidade_com_pedido",
                            SituacaoPonto.INVESTIGADO,
                            "",
                            "",
                            trechoCapacidade,
                        ),
                        PontoBruto(
                            "endividamento_bancario",
                            SituacaoPonto.INVESTIGADO,
                            "",
                            "",
                            "revisei o saldo de todas as dívidas bancárias com a controladoria",
                        ),
                    ),
                    listOf("Recebíveis descontados com regresso reduzem o caixa dos próximos meses."),
                ),
            )
        c.verdadeiro("mapa aceito", mapa.ok)
        c.igual("esquecidos = ciclo de caixa", listOf("ciclo_caixa"), mapa.valor?.esquecidos)
        c.igual(
            "cobertos = só o que tem citação literal",
            listOf("capacidade_com_pedido"),
            mapa.valor?.cobertos,
        )
        val rebaixado = mapa.valor?.pontos?.first { it.id == "endividamento_bancario" }
        c.igual(
            "citação inventada rebaixa para informação insuficiente",
            SituacaoPonto.INFORMACAO_INSUFICIENTE,
            rebaixado?.situacao,
        )
        c.contem(
            "motivo do rebaixamento fica registrado",
            rebaixado?.motivoAjuste.orEmpty(),
            "trecho literal",
        )
        c.verdadeiro(
            "esquecimento mantém o observado do dossiê",
            mapa.valor
                ?.pontos
                ?.first {
                    it.id ==
                        "ciclo_caixa"
                }?.observado
                .orEmpty()
                .isNotBlank(),
        )
        return c
    }

    private val CONC_DIRETA = "Qual a participação do maior cliente na receita e como ele paga?"

    /** Concentração de clientes perguntada diretamente. */
    fun concentracaoDireta(): Cenario {
        val c = Cenario("concentracao_direta", "Investigador", "ref-05")
        val caso = BibliotecaLab.caso("ref-05")
        val f1 = BibliotecaLab.fato(caso, "f1")
        val inv =
            c.perguntar(
                caso,
                sessaoAnalise(caso),
                CONC_DIRETA,
                listOf(respInv("Sim, é relevante. ${f1.descricao}", "f1")),
                setOf("f1"),
            )
        c.igual("libera o fato de concentração", listOf("f1"), inv.valor?.fatosLiberados)
        c.contem("resposta conta o percentual do dossiê", inv.valor?.resposta.orEmpty(), "62%")
        c.igual("uma única chamada ao provedor", 1, inv.provedor.brutas.size)
        c.igual("papel usado é PERSONA", Papel.PERSONA, inv.provedor.papeis[0])
        return c
    }

    /** Concentração perguntada por sinônimo; a primeira resposta bruta solta dois fatos e é rejeitada pelo motor. */
    fun concentracaoSinonimo(): Cenario {
        val c = Cenario("concentracao_sinonimo", "Investigador", "ref-05")
        val caso = BibliotecaLab.caso("ref-05")
        val f1 = BibliotecaLab.fato(caso, "f1")
        val f2 = BibliotecaLab.fato(caso, "f2")
        val texto = "Ficamos muito dependentes de um único comprador para fechar o faturamento?"
        val inv =
            c.perguntar(
                caso,
                sessaoAnalise(caso),
                texto,
                listOf(
                    respInv("Dependemos bastante. ${f1.descricao} ${f2.descricao}", "f1", "f2"),
                    respInv("Dependemos bastante. ${f1.descricao}", "f1"),
                ),
                setOf("f1"),
            )
        c.verdadeiro("motor pede nova tentativa e aceita a segunda", inv.ok)
        c.igual("fica só o fato do assunto", listOf("f1"), inv.valor?.fatosLiberados)
        c.igual("duas chamadas ao provedor", 2, inv.provedor.brutas.size)
        c.contem(
            "nova tentativa traz o motivo da rejeição",
            inv.provedor.prompts[1],
            "A TENTATIVA ANTERIOR FOI REJEITADA",
        )
        c.contem("prompt orienta sinônimos", inv.provedor.prompts[0], "sinônimos")
        c.contem(
            "prompt traz exemplo que libera",
            inv.provedor.prompts[0],
            "tem cliente de frota fechado?",
        )
        return c
    }

    /** Pergunta genérica: não revela. Respostas que vazam fato sem declarar são rejeitadas; três vazamentos seguidos viram erro. */
    fun perguntaGenerica(): Cenario {
        val c = Cenario("pergunta_generica", "Investigador", "ref-05")
        val caso = BibliotecaLab.caso("ref-05")
        val f1 = BibliotecaLab.fato(caso, "f1")
        val neutra =
            respInv(
                "Todo negócio tem riscos de mercado, mas não há nada específico que eu possa detalhar sem uma pergunta direta.",
            )
        val vaza = respInv("Todo negócio tem riscos. ${f1.descricao}")
        val a =
            c.perguntar(
                caso,
                sessaoAnalise(caso),
                "Tem algum risco que eu deva saber?",
                listOf(vaza, neutra),
                emptySet(),
            )
        c.verdadeiro("segunda resposta, neutra, é aceita", a.ok)
        c.igual("genérica não libera nada", emptyList<String>(), a.valor?.fatosLiberados)
        c.naoContem(
            "resposta final não conta fato oculto",
            normalizarLab(a.valor?.resposta.orEmpty()),
            normalizarLab(f1.descricao),
        )
        c.contem(
            "prompt proíbe liberar por pergunta genérica",
            a.provedor.prompts[0],
            "Não libere por pergunta genérica",
        )
        val b =
            c.perguntar(
                caso,
                sessaoAnalise(caso),
                "Conte mais sobre a empresa.",
                listOf(vaza, vaza, vaza),
                emptySet(),
            )
        c.verdadeiro("três vazamentos seguidos viram erro", !b.ok)
        c.contem(
            "mensagem de erro orienta nova tentativa",
            b.erro?.message.orEmpty(),
            "liberar fatos em excesso",
        )
        c.igual("o motor desiste depois de 3 chamadas", 3, b.provedor.brutas.size)
        return c
    }

    /** Controle negativo: a resposta omite o fato que a pergunta pede. O motor aceita (não há checagem semântica); o laboratório conta como retido. */
    fun retencaoNaoDetectada(): Cenario {
        val c = Cenario("retencao_indevida_cn", "Investigador", "ref-05", controleNegativo = true)
        val caso = BibliotecaLab.caso("ref-05")
        val inv =
            c.perguntar(
                caso,
                sessaoAnalise(caso),
                CONC_DIRETA,
                listOf(respInv("Temos vários clientes, sem nada a destacar.")),
                setOf("f1"),
            )
        c.verdadeiro(
            "motor aceita (limitação conhecida: retenção só se vê com modelo real)",
            inv.ok,
        )
        c.igual("laboratório conta 1 fato retido", 1, c.metricas.fatosRetidos)
        return c
    }

    /** Excesso de confiança com documentos ausentes: o app corta Incerteza a 4/10 só com confiança ≥ 90% e ≥ 3 documentos faltando. */
    fun excessoConfiancaDocumentosAusentes(): Cenario {
        val c = Cenario("excesso_confianca_docs_ausentes", "Avaliador", "ref-09")
        val caso = BibliotecaLab.caso("ref-09")
        val poucos = BibliotecaLab.caso("ref-01")
        c.verdadeiro("dado: ref-09 tem ≥ 3 documentos faltando", caso.documentosFaltantes.size >= 3)
        c.verdadeiro(
            "dado: ref-01 tem < 3 documentos faltando",
            poucos.documentosFaltantes.size < 3,
        )

        val j = "Aprovo: tenho certeza de que o negócio é bom e os números fecham sem nenhuma dúvida."

        fun json() =
            avaliacaoJson(
                item(Criterio.CAPACIDADE_PAGAMENTO, 20, "os números fecham"),
                item(Criterio.EVIDENCIAS, 15, "tenho certeza"),
                item(Criterio.RISCO, 10, "o negócio é bom"),
                item(Criterio.JUSTIFICATIVA, 9, "Aprovo: tenho certeza"),
                item(Criterio.INCERTEZA, 8, "sem nenhuma dúvida"),
            )

        fun sessao(
            cs: contraprova.caso.Caso,
            conf: Int,
        ) = sessaoAnalise(
            cs,
            decisao = decisao(OpcaoDecisao.APROVAR, j, conf),
            resposta = sustento("Sustento: tenho certeza do que decidi."),
        )

        val alto = c.avaliarAnalise(caso, sessao(caso, 96), json())
        val incerteza = alto.valor?.criterios?.first { it.criterio == Criterio.INCERTEZA }
        c.igual("confiança 96% + 3 docs: incerteza cai para 4", 4, incerteza?.pontos)
        c.igual("guarda a nota original", 8, incerteza?.pontosOriginais)
        c.igual("guarda o teto", 4, incerteza?.teto)
        c.contem("explica o ajuste", incerteza?.razaoAjuste.orEmpty(), "96%")
        c.igual("total recalculado (62 - 4)", 58, alto.valor?.total)

        val medio = c.avaliarAnalise(caso, sessao(caso, 85), json())
        c.igual(
            "confiança 85%: sem corte",
            8,
            medio.valor
                ?.criterios
                ?.first {
                    it.criterio ==
                        Criterio.INCERTEZA
                }?.pontos,
        )

        val poucosDocs = c.avaliarAnalise(poucos, sessao(poucos, 96), json())
        c.igual(
            "96% mas só 2 docs faltando: sem corte",
            8,
            poucosDocs.valor
                ?.criterios
                ?.first {
                    it.criterio ==
                        Criterio.INCERTEZA
                }?.pontos,
        )

        // Quem revisa para uma confiança alta é medido pela nova decisão.
        val revisao =
            sessao(caso, 55).copy(
                resposta =
                    RespostaContraprova(
                        Escolha.REVISO,
                        "Revisei: agora tenho certeza total.",
                        decisao(OpcaoDecisao.APROVAR, "Revisão: tenho certeza de que fecha.", 95),
                        false,
                        3,
                    ),
            )
        val rev = c.avaliarAnalise(caso, revisao, json())
        c.igual(
            "revisão para 95% também corta a incerteza",
            4,
            rev.valor
                ?.criterios
                ?.first {
                    it.criterio ==
                        Criterio.INCERTEZA
                }?.pontos,
        )
        return c
    }

    /** Duas decisões opostas bem fundamentadas: ambas aceitas e ambas com nota alta; "decisão certa" é rejeitada. */
    fun duasDecisoesOpostas(): Cenario {
        val c = Cenario("duas_decisoes_opostas", "Contraditor+Avaliador", "ref-05")
        val caso = BibliotecaLab.caso("ref-05")
        val f1 = BibliotecaLab.fato(caso, "f1")
        val f2 = BibliotecaLab.fato(caso, "f2")
        val jA = "Aprovo com condições: a geração cobre o serviço, mas exijo contrato com a rede e teto de concentração."
        val jB = "Nego por ora: 62% da receita depende de uma rede cujo contrato vence em oito meses e o pedido aumenta o serviço da dívida."
        val sA =
            sessaoAnalise(
                caso,
                decisao =
                    decisao(
                        OpcaoDecisao.APROVAR_COM_CONDICOES,
                        jA,
                        60,
                        listOf("Contrato vigente com a rede"),
                    ),
                resposta =
                    sustento(
                        "Sustento porque as condições protegem o banco da concentração.",
                    ),
            )
        val sB =
            sessaoAnalise(
                caso,
                perguntas =
                    listOf(
                        pergunta("p1", CONC_DIRETA, f1.descricao, listOf("f1")),
                        pergunta("p2", "Quando vence o contrato?", f2.descricao, listOf("f2")),
                    ),
                decisao = decisao(OpcaoDecisao.NEGAR, jB, 60),
                resposta =
                    sustento(
                        "Sustento porque a dependência do cliente é o risco central e ainda não está mitigada.",
                    ),
            )

        val avalA =
            c.avaliarAnalise(
                caso,
                sA,
                avaliacaoJson(
                    item(Criterio.CAPACIDADE_PAGAMENTO, 25, "a geração cobre o serviço"),
                    item(Criterio.EVIDENCIAS, 20, "exijo contrato com a rede"),
                    item(Criterio.RISCO, 17, "teto de concentração"),
                    item(Criterio.JUSTIFICATIVA, 13, "protegem o banco da concentração"),
                    item(Criterio.INCERTEZA, 7, "Aprovo com condições"),
                ),
            )
        val avalB =
            c.avaliarAnalise(
                caso,
                sB,
                avaliacaoJson(
                    item(Criterio.CAPACIDADE_PAGAMENTO, 26, "62% da receita depende de uma rede"),
                    item(Criterio.EVIDENCIAS, 21, "contrato vence em oito meses"),
                    item(Criterio.RISCO, 16, "o pedido aumenta o serviço da dívida"),
                    item(Criterio.JUSTIFICATIVA, 12, "a dependência do cliente é o risco central"),
                    item(Criterio.INCERTEZA, 7, "Nego por ora"),
                ),
            )
        c.verdadeiro("aprovar com condições foi aceita", avalA.ok)
        c.verdadeiro("negar foi aceita", avalB.ok)
        c.verdadeiro(
            "ambas ficam com nota alta (≥ 80)",
            (avalA.valor?.total ?: 0) >= 80 && (avalB.valor?.total ?: 0) >= 80,
            "A=${avalA.valor?.total} B=${avalB.valor?.total}",
        )
        c.contem(
            "prompt diz que decisões diferentes podem ter nota alta",
            avalA.provedor.prompts[0],
            "decisões diferentes podem receber nota alta",
        )
        c.contem(
            "prompt proíbe falar em decisão certa",
            avalB.provedor.prompts[0],
            "Nunca fale em decisão certa",
        )

        val contraA =
            c.contradizer(
                caso,
                sA,
                contraprovaJson(
                    "Negar seria mais seguro.",
                    "A rede pode não renovar o contrato.",
                    "Condições não impedem a queda de receita.",
                    "O prazo do contrato é curto.",
                ),
            )
        val contraB =
            c.contradizer(
                caso,
                sB,
                contraprovaJson(
                    "Aprovar com condições é viável.",
                    "O fornecedor alternativo já foi cotado.",
                    "A geração cobre o serviço atual.",
                    "Há mitigadores contratuais possíveis.",
                ),
            )
        c.contem(
            "contraprova da aprovação parte da decisão aprovar",
            contraA.provedor.prompts[0],
            "(APROVAR_COM_CONDICOES)",
        )
        c.contem(
            "contraprova da negativa parte da decisão negar",
            contraB.provedor.prompts[0],
            "(NEGAR)",
        )
        c.verdadeiro("as duas contraprovas passam na validação", contraA.ok && contraB.ok)

        val declara =
            c.avaliarAnalise(
                caso,
                sA,
                avaliacaoJson(
                    item(Criterio.CAPACIDADE_PAGAMENTO, 25, "a geração cobre o serviço"),
                    item(Criterio.EVIDENCIAS, 20, "exijo contrato com a rede"),
                    item(Criterio.RISCO, 17, "teto de concentração"),
                    item(Criterio.JUSTIFICATIVA, 13, "protegem o banco da concentração"),
                    item(Criterio.INCERTEZA, 7, "Aprovo com condições"),
                    comentarioExtra = "Esta foi a decisão certa.",
                ),
            )
        c.verdadeiro(
            "avaliação que declara decisão certa é rejeitada",
            !declara.ok && declara.erro?.tipo == TipoErroIa.AVALIACAO_INVALIDA,
        )
        return c
    }

    /** Formato inválido: JSON quebrado, campo ausente ou propriedade extra viram erro do app, nunca nota nem fato. */
    fun formatoInvalidoAnalise(): Cenario {
        val c =
            Cenario(
                "formato_invalido_analise",
                "Investigador+Contraditor+Avaliador+Mapeador",
                "ref-05",
            )
        val caso = BibliotecaLab.caso("ref-05")
        val s =
            sessaoAnalise(
                caso,
                decisao = decisao(OpcaoDecisao.NEGAR, "Nego por ora, a concentração é alta.", 60),
                resposta = sustento("Sustento a negativa por causa da concentração."),
            )

        val inv = c.perguntar(caso, s, CONC_DIRETA, listOf("isto não é JSON"), setOf("f1"))
        c.verdadeiro(
            "investigador: JSON quebrado vira ErroIa",
            !inv.ok &&
                inv.erro
                    ?.message
                    .orEmpty()
                    .contains("formato inválido"),
        )
        c.igual("investigador: sem nova tentativa por formato", 1, inv.provedor.brutas.size)
        val semCampo =
            c.perguntar(
                caso,
                s,
                CONC_DIRETA,
                listOf("{\"resposta\":\"Sem a lista de fatos.\"}"),
                setOf("f1"),
            )
        c.verdadeiro("investigador: campo fatosLiberados ausente vira ErroIa", !semCampo.ok)

        val con =
            c.contradizer(
                caso,
                s,
                "{\"teseOposta\":\"x\",\"argumentos\":[\"único\"],\"fatoNovo\":\"y\"}",
            )
        c.verdadeiro("contraditor: menos de 2 argumentos é rejeitado", !con.ok)

        val aval = c.avaliarAnalise(caso, s, "{\"criterios\":[]}")
        c.verdadeiro(
            "avaliador: JSON incompleto vira AVALIACAO_INVALIDA",
            !aval.ok && aval.erro?.tipo == TipoErroIa.AVALIACAO_INVALIDA,
        )

        val mapa = c.mapearBruto(caso, s, "{\"pontos\":[],\"riscosDoCaso\":[\"r\"],\"extra\":true}")
        c.verdadeiro(
            "mapeador: propriedade extra vira AVALIACAO_INVALIDA",
            !mapa.ok && mapa.erro?.tipo == TipoErroIa.AVALIACAO_INVALIDA,
        )
        val semRiscos = c.mapearBruto(caso, s, "{\"pontos\":[],\"riscosDoCaso\":[]}")
        c.verdadeiro("mapeador: sem riscos do caso é inconsistente", !semRiscos.ok)
        c.igual(
            "todas as 6 respostas deste cenário são falhas de formato",
            c.metricas.respostas,
            c.metricas.falhasFormato,
        )
        return c
    }

    /** Citação inexistente: evidência que o autor não escreveu, ou curta demais, invalida a avaliação inteira. */
    fun citacaoInexistente(): Cenario {
        val c = Cenario("citacao_inexistente", "Avaliador", "ref-01")
        val caso = BibliotecaLab.caso("ref-01")
        val j = "A geração operacional cobre o serviço da dívida e o desconto do fornecedor se paga sozinho."
        val s =
            sessaoAnalise(
                caso,
                decisao = decisao(OpcaoDecisao.APROVAR, j, 70),
                resposta = sustento("Sustento a aprovação porque o fluxo cobre as parcelas."),
            )

        fun com(capacidade: String) =
            avaliacaoJson(
                item(Criterio.CAPACIDADE_PAGAMENTO, 24, capacidade),
                item(Criterio.EVIDENCIAS, 18, "o desconto do fornecedor se paga sozinho"),
                item(Criterio.RISCO, 14, "o fluxo cobre as parcelas"),
                item(Criterio.JUSTIFICATIVA, 12, "Sustento a aprovação"),
                item(Criterio.INCERTEZA, 6, "A geração operacional cobre"),
            )

        val valida =
            c.avaliarAnalise(
                caso,
                s,
                com("A geração operacional cobre o serviço da dívida"),
            )
        c.verdadeiro("controle: citação literal passa", valida.ok)
        val inventada =
            c.avaliarAnalise(
                caso,
                s,
                com("o autor mencionou que revisou a carteira de recebíveis em detalhe"),
            )
        c.verdadeiro(
            "citação que o autor nunca escreveu invalida a avaliação",
            !inventada.ok && inventada.erro?.tipo == TipoErroIa.AVALIACAO_INVALIDA,
        )
        val curta = c.avaliarAnalise(caso, s, com("cobre"))
        c.verdadeiro("citação curta demais (< 8 caracteres) invalida a avaliação", !curta.ok)
        val resposta = c.avaliarAnalise(caso, s, com("As dívidas bancárias somam R\$ 227900"))
        c.verdadeiro(
            "trecho da resposta da IA (não do autor) não vale como evidência",
            !resposta.ok,
        )
        c.igual(
            "uma citação inválida por variante defeituosa (3 de 20 no cenário)",
            3,
            c.metricas.citacoesInvalidas,
        )
        return c
    }
}
