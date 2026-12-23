package contraprova.progresso

import contraprova.analise.SessaoAnalise
import contraprova.analise.textosDoAutor
import contraprova.caso.Caso
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.Normalizer

class MapeadorPontosCegosIa(
    private val provedor: ProvedorIa,
    override val catalogo: List<PontoChave> = CATALOGO_PONTOS,
    private val agora: () -> Long = System::currentTimeMillis,
) : MapeadorPontosCegos {
    override suspend fun mapear(
        caso: Caso,
        sessao: SessaoAnalise,
    ): MapaPontosCegos {
        require(sessao.casoId == caso.id) { "A sessão não pertence ao caso." }
        val textos = textosDoAutor(sessao)
        val prompt =
            buildString {
                appendLine("[PAPEL E OBJETIVO]")
                appendLine(
                    "Mapeie os pontos cegos de uma análise de crédito PJ fictícia já concluída, em português do Brasil (pt-BR).",
                )
                appendLine()
                appendLine("[CLASSIFICAÇÃO DO CATÁLOGO]")
                appendLine(
                    "Classifique TODOS os pontos do catálogo, exatamente um item por id, com uma situação:",
                )
                appendLine(
                    "- investigado: o gerente cobriu o ponto em fala, hipótese, decisão ou argumento. Em evidenciaGerente cite um trecho LITERAL (mínimo 8 caracteres) dos textos do gerente abaixo.",
                )
                appendLine(
                    "- esquecido: o ponto se aplica a ESTE dossiê e o gerente não o cobriu. Em observado descreva objetivamente o fato do dossiê que o torna aplicável.",
                )
                appendLine(
                    "- nao_aplicavel: o dossiê mostra que o ponto não se aplica a esta empresa ou a este pedido; não é falha do gerente.",
                )
                appendLine(
                    "- informacao_insuficiente: o dossiê não permite saber se o ponto se aplica; não é falha do gerente.",
                )
                appendLine()
                appendLine("[REGRAS DE EVIDÊNCIA, CLAREZA E ANTI-ALUCINAÇÃO]")
                appendLine(
                    "Em observado ponha só o que está no dossiê ou nos textos do gerente, sem interpretar; em inferencia ponha a sua leitura prática (como aquele ponto afeta a atividade financeira, o caixa ou o risco do negócio em linguagem clara e acessível, sem jargão desnecessário). Não misture fato observado com inferência.",
                )
                appendLine(
                    "A evidência de cobertura vem SOMENTE dos textos do gerente abaixo (falas, hipóteses, decisão e argumento). O dossiê é só contexto e nunca prova cobertura; respostas da IA ao gerente também não.",
                )
                appendLine("Deixe evidenciaGerente vazio quando a situação não for investigado.")
                appendLine(
                    "Em riscosDoCaso liste de 1 a 3 riscos específicos e concretos desta empresa que o gerente não citou, explicando o impacto prático no negócio sem inventar fatos fora do dossiê.",
                )
                appendLine()
                appendLine("[FORMATO DE SAÍDA]")
                appendLine(
                    "Retorne apenas o JSON do schema estrito, sem texto adicional e sem propriedades extras.",
                )
                appendLine()
                appendLine("[CONTEXTO]")
                appendLine("Dossiê do caso (contexto): ${Json.encodeToString(caso)}")
                appendLine("Catálogo: ${Json.encodeToString(ListSerializerPonto, catalogo)}")
                appendLine("Textos do gerente: ${Json.encodeToString(textos)}")
            }
        // Falhas do provedor (rede, autenticação, cota) e cancelamento passam direto: só a decodificação vira erro de formato.
        val bruto = provedor.gerarJson(Papel.AVALIADOR, prompt, SCHEMA)
        val dados =
            try {
                JSON_ESTRITO.decodeFromString<DadosMapa>(bruto)
            } catch (_: IllegalArgumentException) {
                throw ErroIa(
                    "O mapa de pontos cegos veio em formato inválido",
                    TipoErroIa.AVALIACAO_INVALIDA,
                )
            }
        val riscos =
            dados.riscosDoCaso
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .take(3)
        if (riscos.isEmpty()) {
            throw ErroIa("O mapa de pontos cegos veio inconsistente", TipoErroIa.AVALIACAO_INVALIDA)
        }
        val textosNormalizados = textos.map { normalizar(it) }
        val daIa = dados.pontos.distinctBy { it.id }.associateBy { it.id }
        val pontos = catalogo.map { classificar(it.id, daIa[it.id], textosNormalizados) }
        return MapaPontosCegos(
            casoId = caso.id,
            sessaoId = sessao.id,
            esquecidos = pontos.filter { it.situacao == SituacaoPonto.ESQUECIDO }.map { it.id },
            cobertos = pontos.filter { it.situacao == SituacaoPonto.INVESTIGADO }.map { it.id },
            riscosDoCaso = riscos,
            geradoEm = agora(),
            pontos = pontos,
        )
    }

    /** Rebaixa para informação insuficiente, com motivo, o que a IA afirmou sem o respaldo exigido. */
    private fun classificar(
        id: String,
        ia: PontoIa?,
        textosNormalizados: List<String>,
    ): ClassificacaoPonto {
        if (ia == null) {
            return ClassificacaoPonto(
                id,
                SituacaoPonto.INFORMACAO_INSUFICIENTE,
                motivoAjuste = "A IA não classificou este ponto; ele não conta como esquecido.",
            )
        }
        val base =
            ClassificacaoPonto(
                id,
                ia.situacao,
                ia.observado.trim(),
                ia.inferencia.trim(),
                ia.evidenciaGerente.trim(),
            )
        return when (ia.situacao) {
            SituacaoPonto.INVESTIGADO -> {
                val evidencia = normalizar(base.evidenciaGerente)
                if (evidencia.length >= 8 && textosNormalizados.any { evidencia in it }) {
                    base
                } else {
                    base.copy(
                        situacao = SituacaoPonto.INFORMACAO_INSUFICIENTE,
                        evidenciaGerente = "",
                        motivoAjuste = "A IA indicou cobertura sem citar trecho literal das falas ou hipóteses do gerente; o ponto não conta como esquecido.",
                    )
                }
            }
            SituacaoPonto.ESQUECIDO ->
                if (base.observado.isNotEmpty()) {
                    base.copy(evidenciaGerente = "")
                } else {
                    base.copy(
                        situacao = SituacaoPonto.INFORMACAO_INSUFICIENTE,
                        evidenciaGerente = "",
                        motivoAjuste = "A IA indicou esquecimento sem apontar o risco observado no dossiê; o ponto não conta como esquecido.",
                    )
                }
            else -> base.copy(evidenciaGerente = "")
        }
    }

    companion object {
        /** Versão do prompt (M07); incremente ao mudar o texto do prompt de mapeador de pontos cegos. */
        const val VERSAO_PROMPT = "mapeador-pontos-cegos-v2"
        const val SCHEMA = """{"type":"object","properties":{"pontos":{"type":"array","items":{"type":"object","properties":{"id":{"type":"string"},"situacao":{"type":"string","enum":["investigado","esquecido","nao_aplicavel","informacao_insuficiente"]},"observado":{"type":"string"},"inferencia":{"type":"string"},"evidenciaGerente":{"type":"string"}},"required":["id","situacao","observado","inferencia","evidenciaGerente"],"additionalProperties":false}},"riscosDoCaso":{"type":"array","items":{"type":"string"}}},"required":["pontos","riscosDoCaso"],"additionalProperties":false}"""
        private val ListSerializerPonto =
            kotlinx.serialization.builtins.ListSerializer(
                PontoChave.serializer(),
            )
        private val JSON_ESTRITO = Json { ignoreUnknownKeys = false }

        private fun normalizar(s: String) =
            Normalizer
                .normalize(s, Normalizer.Form.NFD)
                .replace(
                    "\\p{M}+".toRegex(),
                    "",
                ).lowercase()
                .replace("[^a-z0-9]+".toRegex(), " ")
                .trim()
    }
}

@Serializable private data class DadosMapa(
    val pontos: List<PontoIa>,
    val riscosDoCaso: List<String>,
)

@Serializable private data class PontoIa(
    val id: String,
    val situacao: SituacaoPonto,
    val observado: String,
    val inferencia: String,
    val evidenciaGerente: String,
)
