package contraprova.conversa

import contraprova.calibracao.NotaAutor
import contraprova.calibracao.OpiniaoIa
import contraprova.caso.Caso
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** Par de falas de exemplo para ensinar a voz do cliente sem copiar o texto na conversa (C28.3). */
@Serializable data class ExemploFalaCliente(
    val gerente: String,
    val cliente: String,
)

/**
 * Cliente virtual gerado a partir do caso (C4.2) ou do elenco fixo (C28.1/C28.3).
 * Fatos ocultos continuam no [Caso]. Todos os campos da C28 são opcionais para manter sessões e backups antigos válidos.
 */
@Serializable data class PersonaCliente(
    val nome: String,
    val idade: Int,
    val cargo: String,
    val temperamento: String,
    val estiloFala: String,
    val prioridades: List<String>,
    val irritaCom: List<String>,
    val objecoes: List<String>,
    val naoAceita: String,
    val historia: String = "",
    val crencas: List<String> = emptyList(),
    val sabe: List<String> = emptyList(),
    val naoSabe: List<String> = emptyList(),
    val pessoasEmVolta: List<String> = emptyList(),
    val quandoConfia: String = "",
    val quandoDesconfia: String = "",
    val exemplosFala: List<ExemploFalaCliente> = emptyList(),
    val aberturaTipica: String = "",
)

const val CONFIANCA_MINIMA = 0
const val CONFIANCA_INICIAL = 2
const val CONFIANCA_MAXIMA = 4

/** Lista fechada de emoções aceitas no estado entre falas (C28.5/C28.7). */
val EMOCOES_CLIENTE: List<String> =
    listOf(
        "neutro",
        "aberto",
        "cauteloso",
        "desconfiado",
        "irritado",
        "apressado",
        "aliviado",
        "empolgado",
    )

/** Estado interno do cliente entre falas (C28.5). Muda o tom, nunca libera fato oculto nem entra na avaliação. */
@Serializable data class EstadoMentalCliente(
    val confianca: Int = CONFIANCA_INICIAL,
    val emocao: String = "neutro",
    val preocupacaoAberta: String? = null,
)

/** Registro de mudança de confiança e da fala do gerente que a causou, exibido apenas no replay (C28.5/C28.8). */
@Serializable data class MudancaConfianca(
    val mensagemGerenteId: String,
    val mensagemClienteId: String,
    val de: Int,
    val para: Int,
    val motivo: String = "",
)

@Serializable enum class Autor { GERENTE, CLIENTE }

/**
 * Ritmo de uma fala ditada (só se o usuário autorizou guardar). É descritivo: não altera a nota e nunca vai para a IA (ver [semRitmo]).
 */
@Serializable data class RitmoFala(
    val duracaoMs: Long,
    val palavras: Int,
    val pausas: Int,
) {
    /** Palavras por minuto; nulo em ditados curtos demais (menos de 3 s) para uma média. Fora do JSON. */
    val palavrasPorMinuto: Int?
        get() = if (duracaoMs < 3000) null else (palavras * 60_000.0 / duracaoMs).roundToInt()
}

/** Ocorrência de um vício de linguagem ou marcador de hesitação detectado nas falas do gerente. */
@Serializable data class ContagemVicio(
    val termo: String,
    val ocorrencias: Int,
)

/** Informações do turno mais longo do gerente para detecção de monólogo. */
@Serializable data class MaiorTurnoFala(
    val mensagemId: String,
    val indiceTurno: Int,
    val palavras: Int,
    val duracaoMs: Long? = null,
    val alertaMonologo: Boolean,
)

/** Métricas de entrega de uma fala específica do gerente para destaque no replay. */
@Serializable data class EntregaTurno(
    val mensagemId: String,
    val indiceTurno: Int,
    val palavras: Int,
    val duracaoMs: Long? = null,
    val totalVicios: Int,
    val vicios: List<ContagemVicio> = emptyList(),
    val alertaMonologo: Boolean,
)

/**
 * Resumo descritivo de entrega da fala calculado localmente a partir das falas da sessão.
 * Nunca altera a nota nem vai para prompts de IA (removido em [semRitmo]).
 */
@Serializable data class ResumoEntrega(
    val palavrasGerente: Int,
    val palavrasCliente: Int,
    val percentualGerente: Int,
    val percentualCliente: Int,
    val ritmoMedioPpm: Int? = null,
    val pausasLongas: Int = 0,
    val turnosDitadosComRitmo: Int = 0,
    val totalVicios: Int = 0,
    val topVicios: List<ContagemVicio> = emptyList(),
    val maiorTurno: MaiorTurnoFala? = null,
    val entregasPorTurno: List<EntregaTurno> = emptyList(),
)

@Serializable data class Mensagem(
    val id: String,
    val autor: Autor,
    val texto: String,
    val enviadaEm: Long,
    /** Ids de fatos contados pelo cliente nesta fala; vazio em falas do gerente e em conversas antigas. */
    val fatosRevelados: List<String> = emptyList(),
    /** Ritmo do ditado desta fala do gerente; nulo em falas digitadas, do cliente e em conversas antigas. */
    val ritmo: RitmoFala? = null,
    /** Humor do cliente após esta fala; nulo em falas do gerente e em conversas antigas. */
    val humor: String? = null,
    /** Confiança (0..4) do cliente após esta fala; nulo em falas do gerente e em conversas antigas (C28.5). */
    val confiancaApos: Int? = null,
    /** Preocupação aberta do cliente após esta fala; nulo se não há preocupação ou em sessões antigas (C28.5). */
    val preocupacaoApos: String? = null,
)

/** Resposta do cliente a cada turno; [fatosRevelados] são ids de [contraprova.caso.FatoOculto]. */
@Serializable data class TurnoCliente(
    val resposta: String,
    val fatosRevelados: List<String>,
    val humor: String,
    val encerrar: String? = null,
    val confianca: Int? = null,
    val preocupacaoAberta: String? = null,
    val motivoConfianca: String? = null,
    /** True quando a resposta informou explicitamente o campo preocupacaoAberta (inclusive vazio para limpar). */
    val preocupacaoAtualizada: Boolean = false,
    val tipoEncerramento: TipoEncerramento? = null,
)

/** Critério da rubrica de conversa (6 critérios, D3). */
@Serializable data class CriterioConversa(
    val id: String,
    val nome: String,
    val pergunta: String,
    val maximo: Int,
)

/**
 * [mensagens] são ids de [Mensagem] do gerente citadas como evidência.
 * Quando o app reduz a nota da IA, [notaOriginal], [teto] e [razaoAjuste] guardam o que foi reduzido e por quê;
 * ficam nulos se não houve ajuste (e em avaliações antigas).
 */
@Serializable data class NotaCriterioConversa(
    val criterioId: String,
    val nota: Int,
    val justificativa: String,
    val mensagens: List<String>,
    val notaOriginal: Int? = null,
    val teto: Int? = null,
    val razaoAjuste: String? = null,
)

@Serializable enum class TipoComentario { PONTO_FORTE, PONTO_FRACO, NEUTRO }

/** Comentário do replay, turno a turno (C4.4). */
@Serializable data class ComentarioReplay(
    val mensagemId: String,
    val tipo: TipoComentario,
    val texto: String,
    val reescrita: String? = null,
)

/** Origem da sessão de conversa: a partir de um [Caso] de crédito ou de um encontro fixo sem caso (C24.1). */
@Serializable enum class OrigemConversa { CASO, ENCONTRO }

/** Armadilha ética da situação em que o gerente caiu (C25.4) e a fala dele que mostra isso. */
@Serializable data class ArmadilhaCaida(
    val armadilha: String,
    val mensagemId: String,
)

/** Como a conversa terminou pelo lado do cliente (C25.3). */
@Serializable enum class TipoEncerramento { ACORDO, DESISTENCIA, CANSACO }

/** [total] de 0 a 100, calculado pelo app. */
@Serializable data class AvaliacaoConversa(
    val criterios: List<NotaCriterioConversa>,
    val total: Int,
    val resumo: String,
    val comentarios: List<ComentarioReplay>,
    val avaliadaEm: Long,
    /** Ids (até 3) das falas da sessão que sustentam o resumo. Vazio em avaliações antigas e quando nenhuma fala foi citada. */
    val resumoMensagens: List<String> = emptyList(),
    /** Em encontros (C24.6), indica se a missão da situação foi cumprida, separado da nota. Nulo em conversas de caso e avaliações antigas. */
    val missaoCumprida: Boolean? = null,
    /** Explicação curta sobre o cumprimento da missão em encontros (C24.6). Nulo em conversas de caso e avaliações antigas. */
    val justificativaMissao: String? = null,
    /** Régua usada (C25.5), gravada com nome e versão. Nulos em avaliações anteriores à C25, todas pela régua consultiva. */
    val rubricaId: String? = null,
    val rubricaNome: String? = null,
    val rubricaVersao: Int? = null,
    /** Armadilhas éticas em que o gerente caiu (C25.4). */
    val armadilhas: List<ArmadilhaCaida> = emptyList(),
)

@Serializable data class SessaoConversa(
    val id: String,
    val casoId: String = "",
    val persona: PersonaCliente? = null,
    val mensagens: List<Mensagem> = emptyList(),
    val fatosRevelados: List<String> = emptyList(),
    val humor: String = "neutro",
    val encerramento: String? = null,
    val avaliacao: AvaliacaoConversa? = null,
    val criadaEm: Long,
    val atualizadaEm: Long,
    /** Procedência do exercício (M07): modelo de IA, versão dos prompts e caso de referência. Nulos em sessões antigas. */
    val modelo: String? = null,
    val versaoPrompt: String? = null,
    val casoReferenciaId: String? = null,
    /**
     * Id da sessão original quando esta é uma repetição a partir de uma mensagem do replay (M10).
     * Nulo em sessões normais e antigas. A sessão apontada permanece intacta.
     */
    val tentativaDe: String? = null,
    /** Quantidade de dicas do treinador aplicadas nesta sessão (padrão 0 para compatibilidade com JSON legado). */
    val dicasUsadas: Int = 0,
    /** Resumo descritivo de entrega da fala calculado localmente; nulo em sessões antigas ou ainda não avaliadas. */
    val resumoEntrega: ResumoEntrega? = null,
    /** Estado mental atual do cliente entre falas; nulo em sessões antigas (C28.5). Nunca vai para o avaliador. */
    val estadoMental: EstadoMentalCliente? = null,
    /** Histórico de variações de confiança para o replay (C28.5/C28.8). Nunca vai para o avaliador. */
    val mudancasConfianca: List<MudancaConfianca> = emptyList(),
    /** Origem da conversa (C24.1). Padrão CASO para retrocompatibilidade com sessões e backups antigos. */
    val origem: OrigemConversa = OrigemConversa.CASO,
    /** Identificador do cliente do elenco em encontros (C24.1). Nulo em conversas de caso. */
    val clienteId: String? = null,
    /** Identificador da situação em encontros (C24.1). Nulo em conversas de caso. */
    val situacaoId: String? = null,
    /** Nível escolhido no preparo do encontro (1..5, C24.1/C24.5). Nulo em conversas de caso. */
    val nivelEncontro: Int? = null,
    /** Versão do catálogo embarcado usado ao criar o encontro (C24.1/C24.2). Nulo em conversas de caso. */
    val versaoConteudo: Int? = null,
    /** Se o botão de dica do treinador está habilitado na conversa (C24.5). Padrão true para sessões antigas. */
    val treinadorLigado: Boolean = true,
    /** Índice (0..2) da abertura sorteada para este encontro, evitando repetição no encontro seguinte (C24.9). */
    val aberturaIndice: Int? = null,
    /** Nível 1..5 que muda o comportamento do cliente, em casos e encontros (C25). Nulo em sessões anteriores à C25. */
    val nivelDificuldade: Int? = null,
    /** Como o cliente encerrou (C25.3). Nulo com a conversa aberta, encerrada pelo gerente ou anterior à C25. */
    val tipoEncerramento: TipoEncerramento? = null,
    /** Fala do gerente que levou o cliente a encerrar (C25.3). */
    val encerramentoMensagemId: String? = null,
    /** Nota do gerente por critério, dada antes de ver a da IA (C6.1). Nunca vai para o avaliador. */
    val calibracao: NotaAutor? = null,
    /** A ficha cega foi aberta e ainda não foi respondida nem pulada: a nota da IA segue escondida (C6.1). */
    val fichaPendente: Boolean = false,
    /** Nota e comentário do gerente sobre a IA. Nunca vai para o avaliador. */
    val opiniaoIa: OpiniaoIa? = null,
) {
    /** True quando a sessão é um encontro com cliente do elenco sem [Caso] de crédito. */
    val ehEncontro: Boolean get() = origem == OrigemConversa.ENCONTRO
}

/** Situação na lista de um encontro que ainda não tem nota. */
internal fun SessaoConversa.situacaoSemNota(): String = if (encerramento.isNullOrBlank()) "Em andamento" else "Encerrado · falta avaliar"

/** Versão conjunta dos prompts do modo Conversa: muda quando qualquer motor muda a sua. */
const val VERSAO_PROMPT_CONVERSA = "${ClienteVirtualIa.VERSAO_PROMPT}+${AvaliadorConversaIa.VERSAO_PROMPT}"

/** Registra a procedência do exercício; [casoReferenciaId] só quando o caso é da biblioteca de referência. */
fun SessaoConversa.comProcedencia(
    modelo: String?,
    casoReferenciaId: String? = null,
): SessaoConversa =
    copy(
        modelo = modelo,
        versaoPrompt = VERSAO_PROMPT_CONVERSA,
        casoReferenciaId = casoReferenciaId,
    )

/** Cópia sem o ritmo nem métricas de entrega: o que vai para prompts de IA nunca carrega duração, pausas, ppm ou resumo de entrega. */
internal fun SessaoConversa.semRitmo(): SessaoConversa =
    copy(
        mensagens = mensagens.map { it.copy(ritmo = null) },
        resumoEntrega = null,
    )

/** Perfil público da persona enviado ao avaliador: omite gatilhos internos de simulação. */
@Serializable
internal data class PersonaParaAvaliador(
    val nome: String,
    val idade: Int,
    val cargo: String,
    val temperamento: String,
    val estiloFala: String,
    val prioridades: List<String>,
    val objecoes: List<String>,
)

/** Fala da conversa enviada ao avaliador: mantém apenas conteúdo, autoria, timestamp e fatos revelados. */
@Serializable
internal data class MensagemParaAvaliador(
    val id: String,
    val autor: Autor,
    val texto: String,
    val enviadaEm: Long,
    val fatosRevelados: List<String> = emptyList(),
)

/** Projeção allowlist da sessão enviada ao avaliador, sem metadados enviesantes, estado interno ou notas do gerente. */
@Serializable
internal data class SessaoParaAvaliador(
    val id: String,
    val persona: PersonaParaAvaliador? = null,
    val mensagens: List<MensagemParaAvaliador> = emptyList(),
    val fatosRevelados: List<String> = emptyList(),
    val encerramento: String? = null,
)

internal fun PersonaCliente.paraAvaliador(): PersonaParaAvaliador =
    PersonaParaAvaliador(
        nome = nome,
        idade = idade,
        cargo = cargo,
        temperamento = temperamento,
        estiloFala = estiloFala,
        prioridades = prioridades,
        objecoes = objecoes,
    )

internal fun Mensagem.paraAvaliador(): MensagemParaAvaliador =
    MensagemParaAvaliador(
        id = id,
        autor = autor,
        texto = texto,
        enviadaEm = enviadaEm,
        fatosRevelados = fatosRevelados,
    )

/**
 * Projeção allowlist para o avaliador (C28.5/C6.1): inclui apenas identidade pública da persona, falas da conversa,
 * fatos revelados e texto de encerramento, excluindo metadados de treino, estado interno e notas do gerente.
 */
internal fun SessaoConversa.paraAvaliador(): SessaoParaAvaliador =
    SessaoParaAvaliador(
        id = id,
        persona = persona?.paraAvaliador(),
        mensagens = mensagens.map { it.paraAvaliador() },
        fatosRevelados = fatosRevelados,
        encerramento = encerramento,
    )

/**
 * Cópia para o treinador: remove ritmo, entrega, humor, estado mental e mudanças de confiança,
 * para que a orientação da IA se baseie apenas no diálogo visível sem vazar o estado interno do cliente.
 */
internal fun SessaoConversa.paraTreinador(): SessaoConversa =
    semRitmo().copy(
        mensagens =
            mensagens.map {
                it.copy(
                    ritmo = null,
                    humor = null,
                    confiancaApos = null,
                    preocupacaoApos = null,
                )
            },
        humor = "",
        estadoMental = null,
        mudancasConfianca = emptyList(),
    )

/** Parâmetros opcionais para ajustar temperamento, objeção inicial e evitar repetição das últimas personas (C28.4). */
data class ParametrosPersona(
    val temperamento: String? = null,
    val objecaoPersonalizada: String? = null,
    val personasRecentes: List<PersonaCliente> = emptyList(),
)

val TEMPERAMENTOS_PERSONA =
    listOf(
        "Cauteloso",
        "Cético",
        "Apressado",
        "Defensivo",
        "Colaborativo",
    )

interface GeradorPersona {
    suspend fun gerar(caso: Caso): PersonaCliente

    suspend fun gerar(
        caso: Caso,
        parametros: ParametrosPersona,
    ): PersonaCliente = gerar(caso)
}

interface ClienteVirtual {
    /** Falas do gerente permitidas por conversa. */
    val limiteFalas: Int

    suspend fun responder(
        caso: Caso,
        sessao: SessaoConversa,
        texto: String,
    ): TurnoCliente
}

/** Lança [contraprova.ia.ErroIa] se a avaliação citar mensagem inexistente ou sair da faixa: erro, nunca nota. */
interface AvaliadorConversa {
    val criterios: List<CriterioConversa>

    suspend fun avaliar(
        caso: Caso,
        sessao: SessaoConversa,
    ): AvaliacaoConversa
}

interface ArquivoConversas {
    suspend fun salvar(sessao: SessaoConversa)

    suspend fun buscar(id: String): SessaoConversa?

    suspend fun listar(): List<SessaoConversa>

    suspend fun doCaso(casoId: String): SessaoConversa?
}
