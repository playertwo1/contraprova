package contraprova.calibracao

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import contraprova.ui.Apoio
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoTexto
import contraprova.ui.ChipEscolha
import contraprova.ui.Deslizante
import contraprova.ui.DialogoConfirmacao
import contraprova.ui.Escala
import contraprova.ui.Fileira
import contraprova.ui.Fio
import contraprova.ui.LinhaDado
import contraprova.ui.MARGEM_TELA
import contraprova.ui.Tela
import contraprova.ui.Titulo
import contraprova.ui.TopoTela
import kotlin.math.roundToInt

private const val SEM_NOTA = -1
const val AVISO_NOTA_NAO_GUARDADA = "Não foi possível guardar a sua nota."

/** Uma fala ou texto do exercício, para reler sem sair da ficha. */
data class TrechoReleitura(
    val rotulo: String,
    val texto: String,
)

/** Ficha preenchida antes de a nota da IA aparecer (C6.1). Exige nota em todos os critérios. */
@Composable
fun FichaCega(
    chave: String,
    subtitulo: String,
    criterios: List<CriterioFicha>,
    releitura: List<TrechoReleitura>,
    onSalvar: (notas: Map<String, Int>, comentario: String) -> Unit,
    onPular: () -> Unit,
    onVoltar: () -> Unit,
    aviso: String? = null,
) {
    var notas by rememberSaveable(chave) { mutableStateOf(List(criterios.size) { SEM_NOTA }) }
    var comentario by rememberSaveable(chave) { mutableStateOf("") }
    var relendo by rememberSaveable(chave) { mutableStateOf(false) }
    var confirmarSaida by rememberSaveable(chave) { mutableStateOf(false) }
    val faltam = notas.count { it == SEM_NOTA }
    val sair = { if (faltam < criterios.size || comentario.isNotBlank()) confirmarSaida = true else onVoltar() }

    fun definir(
        indice: Int,
        nota: Int,
    ) {
        notas = notas.toMutableList().also { it[indice] = nota }
    }

    BackHandler(onBack = sair)
    Tela(
        topo = { TopoTela("Sua nota primeiro", sair, subtitulo = subtitulo) },
        rodape = {
            aviso?.let { Text(it, style = Escala.corpo) }
            Botao(
                onClick = { onSalvar(criterios.mapIndexed { i, c -> c.id to notas[i] }.toMap(), comentario.trim()) },
                modifier = Modifier.fillMaxWidth(),
                enabled = faltam == 0,
            ) {
                Text(
                    when (faltam) {
                        0 -> "Ver a nota da IA"
                        1 -> "Falta 1 critério"
                        else -> "Faltam $faltam critérios"
                    },
                )
            }
            BotaoTexto(onClick = onPular, modifier = Modifier.fillMaxWidth()) { Text("Pular desta vez") }
        },
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA), Arrangement.spacedBy(14.dp)) {
            Text("Dê a nota que você acha justa. A da IA só aparece depois, para uma não influenciar a outra.", style = Escala.corpo)
            if (releitura.isNotEmpty()) {
                BotaoContorno(onClick = { relendo = !relendo }) { Text(if (relendo) "Fechar" else "Reler antes de dar a nota") }
                if (relendo) {
                    releitura.forEach { trecho ->
                        Column {
                            Apoio(trecho.rotulo)
                            Text(trecho.texto, style = Escala.corpo)
                        }
                    }
                }
            }
            criterios.forEachIndexed { indice, criterio ->
                val nota = notas[indice]
                Fio()
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Titulo(criterio.nome, Modifier.weight(1f), estilo = MaterialTheme.typography.titleMedium)
                    Text(if (nota == SEM_NOTA) "– de ${criterio.maximo}" else "$nota de ${criterio.maximo}", style = Escala.numero)
                }
                Apoio(criterio.pergunta)
                Deslizante(
                    valor = nota.coerceAtLeast(0).toFloat(),
                    onValor = { definir(indice, it.roundToInt()) },
                    // Tocar no zero não muda o valor da régua, mas é uma nota.
                    onFim = { if (notas[indice] == SEM_NOTA) definir(indice, 0) },
                    maximo = criterio.maximo,
                    modifier =
                        Modifier.semantics {
                            contentDescription = "Sua nota em ${criterio.nome}"
                            stateDescription = if (nota == SEM_NOTA) "sem nota" else "$nota de ${criterio.maximo}"
                        },
                )
            }
            Fio()
            OutlinedTextField(
                value = comentario,
                onValueChange = { comentario = it },
                label = { Text("Por que essa nota? (opcional)") },
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                minLines = 2,
            )
        }
    }
    if (confirmarSaida) {
        DialogoConfirmacao(
            titulo = "Sair sem guardar suas notas?",
            confirmar = "Sair",
            onConfirmar = {
                confirmarSaida = false
                onVoltar()
            },
            dispensar = "Continuar",
            onDispensar = { confirmarSaida = false },
        ) { Text("O que você preencheu se perde. A nota da IA continua escondida até você voltar.") }
    }
}

/** As duas notas lado a lado, depois da ficha. */
@Composable
fun BlocoComparacaoAutor(
    comparacao: List<ComparacaoCriterio>,
    modifier: Modifier = Modifier,
) {
    if (comparacao.isEmpty()) return
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        Titulo("Sua nota e a da IA", estilo = MaterialTheme.typography.titleLarge)
        Apoio("No total, você deu ${comparacao.sumOf { it.autor }} e a IA deu ${comparacao.sumOf { it.ia }}.")
        comparacao.forEach { LinhaDado(it.nome, textoComparacao(it)) }
    }
}

internal fun textoComparacao(c: ComparacaoCriterio): String {
    val distancia =
        when {
            c.diferenca == 0 -> "iguais"
            c.dentroDaTolerancia -> "perto"
            c.diferenca > 0 -> "IA ${c.diferenca} acima"
            else -> "IA ${-c.diferenca} abaixo"
        }
    return "Você ${c.autor}, IA ${c.ia}: $distancia"
}

/** Nota de 1 a 5 e comentário sobre a IA, no fim do resultado. Pode ser refeita. */
@Composable
fun BlocoOpiniaoIa(
    chave: String,
    perguntas: List<PerguntaIa>,
    salva: OpiniaoIa?,
    onSalvar: (notas: Map<String, Int>, comentario: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var notas by rememberSaveable(chave) { mutableStateOf(perguntas.map { salva?.notas?.get(it.id) ?: SEM_NOTA }) }
    var comentario by rememberSaveable(chave) { mutableStateOf(salva?.comentario.orEmpty()) }
    val respondidas = perguntas.mapIndexedNotNull { i, p -> notas[i].takeIf { it != SEM_NOTA }?.let { p.id to it } }.toMap()
    val temConteudo = respondidas.isNotEmpty() || comentario.isNotBlank()
    val mudou = respondidas != salva?.notas.orEmpty() || comentario.trim() != salva?.comentario.orEmpty()
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        Fio()
        Titulo("Sua nota para a IA", estilo = MaterialTheme.typography.titleLarge)
        Apoio("De 1, ruim, a $NOTA_MAXIMA_IA, ótimo. Serve para melhorar o app e não muda a sua pontuação.")
        perguntas.forEachIndexed { indice, pergunta ->
            Text(pergunta.texto, style = Escala.corpo)
            Fileira(Modifier.selectableGroup()) {
                (1..NOTA_MAXIMA_IA).forEach { nota ->
                    ChipEscolha(
                        "$nota",
                        notas[indice] == nota,
                        { notas = notas.toMutableList().also { it[indice] = nota } },
                        Modifier.semantics { contentDescription = "${pergunta.texto} Nota $nota de $NOTA_MAXIMA_IA" },
                    )
                }
            }
        }
        OutlinedTextField(
            value = comentario,
            onValueChange = { comentario = it },
            label = { Text("Comentário (opcional)") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )
        Botao(
            onClick = { onSalvar(respondidas, comentario.trim()) },
            modifier = Modifier.fillMaxWidth(),
            enabled = temConteudo && mudou,
        ) { Text(if (salva != null && !mudou) "Nota guardada" else "Guardar minha nota") }
    }
}

/** Conteúdo de Ajustes → Calibração: situação de cada régua diante do CP6. */
@Composable
internal fun ConteudoCalibracao(grupos: List<GrupoCalibracao>) {
    Column(Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 14.dp), Arrangement.spacedBy(8.dp)) {
        if (grupos.isEmpty()) {
            Text("Ainda não há notas suas para comparar.", style = Escala.corpo)
            Apoio("Ligue a opção acima e termine uma análise ou conversa. São $SESSOES_POR_REGUA de cada tipo, em pelo menos três dias.")
        }
        grupos.forEachIndexed { indice, grupo ->
            if (indice > 0) Fio()
            Titulo(grupo.regua, estilo = MaterialTheme.typography.titleLarge)
            Apoio(
                listOfNotNull(
                    "${grupo.sessoes} de $SESSOES_POR_REGUA sessões",
                    if (grupo.dias == 1) "1 dia" else "${grupo.dias} dias",
                    grupo.modeloAvaliador,
                    grupo.versaoAvaliador,
                ).joinToString(" · "),
            )
            grupo.criterios.forEach { LinhaDado(it.nome, textoResumoCriterio(it)) }
        }
    }
}

internal fun textoResumoCriterio(r: ResumoCriterio): String {
    val media = "%.1f".format(java.util.Locale.forLanguageTag("pt-BR"), r.erroMedio)
    val lado =
        when {
            r.sempreNoMesmoSentido && r.iaAcima > 0 -> ", IA sempre acima"
            r.sempreNoMesmoSentido -> ", IA sempre abaixo"
            else -> ""
        }
    return "${if (r.dentroDaTolerancia) "Perto" else "Longe"}: $media de diferença, até ${r.tolerancia} é aceitável$lado"
}
