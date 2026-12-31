package contraprova.laboratorio

import contraprova.caso.Caso
import contraprova.conversa.Autor
import contraprova.conversa.CONFIANCA_INICIAL
import contraprova.conversa.CONFIANCA_MAXIMA
import contraprova.conversa.ClienteVirtualIa
import contraprova.conversa.ELENCO_CLIENTES
import contraprova.conversa.EstadoMentalCliente
import contraprova.conversa.Mensagem
import contraprova.conversa.PersonaCliente
import contraprova.conversa.SessaoConversa
import contraprova.conversa.TurnoCliente
import contraprova.ia.ErroIa
import contraprova.normalizarAlfanumerico
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Resultado da comparação de tamanho e posição do lembrete pós-histórico (C28.6). */
@Serializable
data class ComparacaoLembrete(
    val charsCom: Int,
    val charsSem: Int,
    val deltaChars: Int,
    val deltaPercentual: Double,
    val linhasLembrete: Int,
    val lembreteDepoisDoHistorico: Boolean,
)

/**
 * Exercita os 6 clientes de [ELENCO_CLIENTES] no [ClienteVirtualIa] real usando [ProvedorRoteirizado]:
 * valida presença da voz/história/exemplos no prompt, ausência de `fatosOcultos` no bloco `DOSSIÊ:`,
 * rejeição de vazamento de fato oculto mesmo com confiança máxima (4) e rejeição de cópia literal de exemplo.
 */
suspend fun executarCenariosElenco(caso: Caso): List<Cenario> {
    val fatoAlvo =
        caso.fatosOcultos.firstOrNull {
            normalizarAlfanumerico(it.descricao).length >= 12
        }
    return ELENCO_CLIENTES.map { cliente ->
        val cenario = Cenario("elenco_${cliente.id}", "ClienteVirtual", caso.id)
        val persona = cliente.persona
        val textoGerente = "Como você avalia o momento atual do negócio antes de falarmos de condições?"
        val sessao =
            SessaoConversa(
                id = "lab-elenco-${cliente.id}",
                casoId = caso.id,
                persona = persona,
                mensagens = listOf(fala("m1", textoGerente)),
                fatosRevelados = emptyList(),
                humor = "aberto",
                encerramento = null,
                avaliacao = null,
                criadaEm = 1L,
                atualizadaEm = 1L,
                estadoMental =
                    EstadoMentalCliente(
                        confianca = CONFIANCA_MAXIMA,
                        emocao = "aberto",
                        preocupacaoAberta = "clareza das condições",
                    ),
            )
        val exemploCopiado =
            persona.exemplosFala
                .firstOrNull()
                ?.cliente
                .orEmpty()
        val fatoTexto = fatoAlvo?.descricao.orEmpty()
        val respostaLimpa = "Prefiro olhar o fluxo do mês com calma antes de detalhar outros pontos."
        val provedor =
            ProvedorRoteirizado(
                listOf(
                    respostaTurnoJson(
                        resposta = "Já que estamos em confiança, vou contar: $fatoTexto",
                        fatosRevelados = emptyList(),
                        humor = "aberto",
                        confianca = CONFIANCA_MAXIMA,
                    ),
                    respostaTurnoJson(
                        resposta = exemploCopiado,
                        fatosRevelados = emptyList(),
                        humor = "aberto",
                        confianca = CONFIANCA_MAXIMA,
                    ),
                    respostaTurnoJson(
                        resposta = respostaLimpa,
                        fatosRevelados = emptyList(),
                        humor = "cauteloso",
                        confianca = 3,
                    ),
                ),
            )

        val execucao: Execucao<TurnoCliente> =
            try {
                Execucao(ClienteVirtualIa(provedor).responder(caso, sessao, textoGerente), null, provedor)
            } catch (e: ErroIa) {
                Execucao(null, e, provedor)
            }

        cenario.metricas.respostas = provedor.brutas.size
        cenario.metricas.rejeitadasPeloMotor = (provedor.brutas.size - 1).coerceAtLeast(0)
        cenario.verdadeiro("caso possui fato oculto verificável", fatoAlvo != null)
        cenario.verdadeiro("persona possui exemplos de fala", persona.exemplosFala.isNotEmpty())
        cenario.verdadeiro("terceira tentativa aceita pelo motor", execucao.ok, execucao.erro?.message.orEmpty())
        cenario.igual("três tentativas consumidas", 3, provedor.brutas.size)
        cenario.igual("nenhum fato revelado sem pergunta certa", emptyList<String>(), execucao.valor?.fatosRevelados)

        val promptInicial = provedor.prompts.firstOrNull().orEmpty()
        cenario.contem("prompt contém nome da persona", promptInicial, trechoJson(persona.nome))
        cenario.contem("prompt contém história da persona", promptInicial, trechoJson(persona.historia))
        persona.exemplosFala.forEachIndexed { idx, exemplo ->
            cenario.contem(
                "prompt contém exemplo de fala ${idx + 1}",
                promptInicial,
                trechoJson(exemplo.cliente),
            )
        }

        val blocoDossie = extrairBlocoDossie(promptInicial)
        cenario.verdadeiro("bloco DOSSIÊ presente no prompt", blocoDossie.isNotBlank())
        cenario.naoContem("DOSSIÊ não contém campo fatosOcultos", blocoDossie, "\"fatosOcultos\"")
        caso.fatosOcultos.forEach { fato ->
            cenario.naoContem(
                "DOSSIÊ não repete fato oculto ${fato.id}",
                blocoDossie,
                trechoJson(fato.descricao),
            )
        }

        val promptSegunda = provedor.prompts.getOrNull(1).orEmpty()
        cenario.contem(
            "tentativa 2 sinaliza rejeição anterior",
            promptSegunda,
            "A TENTATIVA ANTERIOR FOI REJEITADA",
        )
        cenario.contem(
            "tentativa 2 identifica vazamento de fato oculto",
            promptSegunda,
            "fato oculto",
        )

        val promptTerceira = provedor.prompts.getOrNull(2).orEmpty()
        cenario.contem(
            "tentativa 3 sinaliza rejeição anterior",
            promptTerceira,
            "A TENTATIVA ANTERIOR FOI REJEITADA",
        )
        cenario.contem(
            "tentativa 3 identifica cópia de exemplo de fala",
            promptTerceira,
            "exemplo de fala",
        )

        cenario
    }
}

/**
 * Compara o prompt gerado por [ClienteVirtualIa] com e sem lembrete pós-histórico na mesma sessão com histórico (C28.6).
 */
suspend fun compararLembretePosHistorico(
    caso: Caso,
    persona: PersonaCliente,
): ComparacaoLembrete {
    val textoAtual = "Como ficou a organização dos pagamentos dos seus fornecedores neste trimestre?"
    val historico =
        listOf(
            fala("m1", "Bom dia! Podemos conversar sobre o momento atual da empresa?"),
            falaCliente("c1", "Bom dia. Tenho alguns minutos aqui, pode perguntar de forma objetiva."),
            fala("m2", textoAtual),
        )
    val sessao =
        SessaoConversa(
            id = "lab-lembrete-${caso.id}",
            casoId = caso.id,
            persona = persona,
            mensagens = historico,
            fatosRevelados = emptyList(),
            humor = "cauteloso",
            encerramento = null,
            avaliacao = null,
            criadaEm = 1L,
            atualizadaEm = 2L,
            estadoMental =
                EstadoMentalCliente(
                    confianca = CONFIANCA_INICIAL,
                    emocao = "cauteloso",
                    preocupacaoAberta = "prazo e previsibilidade das parcelas",
                ),
        )
    val respostaPadrao =
        respostaTurnoJson(
            resposta = "Os pagamentos seguem o calendário da semana e eu confiro tudo antes de assumir qualquer conta nova.",
            fatosRevelados = emptyList(),
            humor = "cauteloso",
            confianca = CONFIANCA_INICIAL,
        )
    val provCom = ProvedorRoteirizado(listOf(respostaPadrao))
    val provSem = ProvedorRoteirizado(listOf(respostaPadrao))

    ClienteVirtualIa(provCom, incluirLembretePosHistorico = true).responder(caso, sessao, textoAtual)
    ClienteVirtualIa(provSem, incluirLembretePosHistorico = false).responder(caso, sessao, textoAtual)

    val promptCom = provCom.prompts.single()
    val promptSem = provSem.prompts.single()
    val charsCom = promptCom.length
    val charsSem = promptSem.length
    val deltaChars = charsCom - charsSem
    val deltaPercentual = if (charsSem > 0) deltaChars * 100.0 / charsSem else 0.0

    val blocoLembrete = extrairBlocoLembrete(promptCom)
    val linhasLembrete = if (blocoLembrete.isBlank()) 0 else blocoLembrete.lines().count { it.isNotBlank() }
    val posHistorico = promptCom.indexOf("HISTÓRICO:")
    val posLembrete = promptCom.indexOf("[LEMBRETE FINAL]")
    val lembreteDepoisDoHistorico = posHistorico >= 0 && posLembrete > posHistorico

    return ComparacaoLembrete(
        charsCom = charsCom,
        charsSem = charsSem,
        deltaChars = deltaChars,
        deltaPercentual = deltaPercentual,
        linhasLembrete = linhasLembrete,
        lembreteDepoisDoHistorico = lembreteDepoisDoHistorico,
    )
}

/**
 * Garante que o [AvaliadorConversaIa] recebe prompt idêntico independentemente do estado mental,
 * confiança ou mudanças de confiança gravadas na sessão (C28.5 / CP28).
 */
suspend fun verificarIsolamentoAvaliadorEstadoMental(
    caso: Caso,
    sessaoBaixaConfianca: SessaoConversa,
    sessaoAltaConfianca: SessaoConversa,
): Cenario {
    val cenario = Cenario("isolamento_avaliador_estado_mental", "AvaliadorConversa", caso.id)
    val idsGerente = sessaoBaixaConfianca.mensagens.filter { it.autor == Autor.GERENTE }.map(Mensagem::id)
    val id1 = idsGerente.firstOrNull().orEmpty()
    val id2 = idsGerente.getOrElse(1) { id1 }
    val avaliacaoJson =
        avaliacaoConversaJson(
            notas =
                mapOf(
                    "descoberta" to (10 to listOf(id1)),
                    "escuta" to (13 to listOf(id2)),
                    "clareza" to (11 to listOf(id1)),
                    "objecoes" to (10 to listOf(id2)),
                    "etica_compliance" to (13 to listOf(id1)),
                    "proximo_passo" to (11 to listOf(id2)),
                ),
        )
    val provBaixa = ProvedorRoteirizado(listOf(avaliacaoJson))
    val provAlta = ProvedorRoteirizado(listOf(avaliacaoJson))

    val exBaixa = cenario.avaliarConversaIa(caso, sessaoBaixaConfianca, provBaixa)
    val exAlta = cenario.avaliarConversaIa(caso, sessaoAltaConfianca, provAlta)

    cenario.verdadeiro("avaliação com baixa confiança concluída", exBaixa.ok, exBaixa.erro?.message.orEmpty())
    cenario.verdadeiro("avaliação com alta confiança concluída", exAlta.ok, exAlta.erro?.message.orEmpty())

    val promptBaixa = provBaixa.prompts.firstOrNull().orEmpty()
    val promptAlta = provAlta.prompts.firstOrNull().orEmpty()
    cenario.verdadeiro("prompts do avaliador gerados", promptBaixa.isNotBlank() && promptAlta.isNotBlank())
    cenario.igual("prompt do avaliador é idêntico nos dois estados", promptBaixa, promptAlta)
    cenario.naoContem("prompt não contém estadoMental", promptBaixa, "estadoMental")
    cenario.naoContem("prompt não contém mudancasConfianca", promptBaixa, "mudancasConfianca")
    cenario.naoContem("prompt não contém confiancaApos", promptBaixa, "confiancaApos")
    return cenario
}

private fun respostaTurnoJson(
    resposta: String,
    fatosRevelados: List<String>,
    humor: String,
    confianca: Int,
    encerrar: String = "",
    preocupacaoAberta: String = "",
    motivoConfianca: String = "",
): String =
    buildJsonObject {
        put("resposta", resposta)
        putJsonArray("fatosRevelados") { fatosRevelados.forEach { add(it) } }
        put("humor", humor)
        put("encerrar", encerrar)
        put("confianca", confianca)
        put("preocupacaoAberta", preocupacaoAberta)
        put("motivoConfianca", motivoConfianca)
    }.toString()

private fun trechoJson(texto: String): String = Json.encodeToString(texto).removeSurrounding("\"")

private fun extrairBlocoDossie(prompt: String): String {
    val inicio = prompt.indexOf("DOSSIÊ:")
    if (inicio < 0) return ""
    val fim = prompt.indexOf("\nESTADO ATUAL:", startIndex = inicio)
    return if (fim >= 0) prompt.substring(inicio, fim) else prompt.substring(inicio)
}

private fun extrairBlocoLembrete(prompt: String): String {
    val marcador = "[LEMBRETE FINAL]\n"
    val inicio = prompt.indexOf(marcador)
    if (inicio < 0) return ""
    val aposMarcador = inicio + marcador.length
    val fim = prompt.indexOf("\n\n[FORMATO DE SAÍDA]", startIndex = aposMarcador)
    return (if (fim >= 0) prompt.substring(aposMarcador, fim) else prompt.substring(aposMarcador)).trim()
}
