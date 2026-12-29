package contraprova

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.caso.Caso
import contraprova.progresso.ResumoInicio
import contraprova.progresso.ResumoSequencia
import contraprova.progresso.ServicoProgresso
import contraprova.progresso.textoDiasSeguidos
import contraprova.progresso.textoMetaSemanal
import contraprova.treino.CartaoTreinoDeHoje
import contraprova.treino.RecomendacaoDia
import contraprova.treino.calcularPerfil
import contraprova.treino.recomendarOuPadrao
import contraprova.ui.Apoio
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoTexto
import contraprova.ui.Cartao
import contraprova.ui.Espacamento
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.Etiqueta
import contraprova.ui.Fileira
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalTintas
import contraprova.ui.PainelErroLocal
import contraprova.ui.Raios
import contraprova.ui.Titulo
import contraprova.ui.executarEstadoTela
import contraprova.ui.pagina

internal fun casoDestaqueInicio(resumo: ResumoInicio): Caso? = resumo.casoDoDia ?: resumo.casos.firstOrNull()

internal fun rotuloEntradaRevisoes(resumo: ResumoInicio): String? =
    when {
        resumo.revisoesPendentes > 0 -> "Revisões pendentes (${resumo.revisoesPendentes})"
        resumo.revisoesProximas > 0 -> "Revisões · ${resumo.revisoesProximas} próximas"
        resumo.revisoesSuspensas > 0 -> "Revisões · ${resumo.revisoesSuspensas} suspensas"
        else -> null
    }

@Composable
private fun CartaoBannerOffline(onAbrirConta: () -> Unit) {
    val tintas = LocalTintas.current
    Cartao(cor = tintas.azulClaro, espaco = 12.dp) {
        Etiqueta(
            "Modo offline",
            modifier = Modifier.semantics { heading() },
            cor = tintas.papel,
            corTexto = tintas.azulTexto,
        )
        Apoio("Conecte uma conta para gerar novos casos e conversar com clientes")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            BotaoContorno(onClick = onAbrirConta) {
                Text("Conectar conta de IA")
            }
        }
    }
}

@Composable
internal fun TelaInicio(
    progresso: ServicoProgresso,
    avisoRestauracao: String? = null,
    onDispensarAvisoRestauracao: () -> Unit = {},
    erroAcao: String? = null,
    onDispensarErroAcao: () -> Unit = {},
    onResumoCarregado: (RecomendacaoDia) -> Unit = {},
    onAbrirTreino: () -> Unit = {},
    onAbrirExerciciosRapidos: () -> Unit = {},
    onAbrirCaso: (Caso) -> Unit = {},
    onConversar: (Caso) -> Unit = {},
    onNovoCaso: () -> Unit = {},
    onAbrirRevisoes: () -> Unit = {},
    onAbrirCasosReferencia: () -> Unit = {},
    onAbrirProgresso: () -> Unit = {},
    conectada: Boolean = true,
    onAbrirConta: () -> Unit = {},
) {
    var estadoTela by remember {
        mutableStateOf<EstadoTela<Pair<ResumoInicio, RecomendacaoDia>>>(EstadoTela.Carregando)
    }
    var tentativa by remember { mutableStateOf(0) }

    LaunchedEffect(tentativa) {
        estadoTela = EstadoTela.Carregando
        estadoTela =
            executarEstadoTela("Não foi possível carregar o resumo inicial.") {
                val resumo = progresso.resumoInicio()
                val recomendacao = recomendarOuPadrao { calcularPerfil(resumo.sessoes, resumo.conversas, resumo.mapas, resumo.revisoes) }
                onResumoCarregado(recomendacao)
                resumo to recomendacao
            }
    }

    Column(
        Modifier.pagina(Espacamento.xxl),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Titulo("Início")
        avisoRestauracao?.let { aviso ->
            PainelErroLocal(
                titulo = "Não foi possível restaurar a sessão",
                mensagem = aviso,
                onDispensar = onDispensarAvisoRestauracao,
            )
        }
        erroAcao?.let { mensagem ->
            PainelErroLocal(
                titulo = "Não foi possível abrir a sessão",
                mensagem = mensagem,
                onDispensar = onDispensarErroAcao,
            )
        }
        when (val atual = estadoTela) {
            is EstadoTela.Carregando -> {
                EstadoCarregamento(
                    "Carregando seu resumo…",
                    Modifier.fillMaxWidth().padding(vertical = 32.dp),
                )
            }

            is EstadoTela.Erro -> {
                PainelErroLocal(
                    titulo = atual.titulo,
                    mensagem = atual.mensagem,
                    onTentarDeNovo = { tentativa++ },
                )
            }

            is EstadoTela.Sucesso -> {
                val (resumo, recomendacao) = atual.dados
                val metricas = resumo.metricas
                val recentes = resumo.casos
                val casoDestaque = casoDestaqueInicio(resumo)
                val inicioOfflineVazio = !conectada && recentes.isEmpty()
                if (!conectada) {
                    CartaoBannerOffline(onAbrirConta = onAbrirConta)
                }
                Text(
                    "${textoMetaSemanal(
                        metricas.sessoesNaSemana,
                        metricas.metaSemanal,
                    )} nesta semana",
                    style = MaterialTheme.typography.titleLarge,
                )
                ResumoSequenciaInicio(
                    sequencia = metricas.sequencia,
                    onAbrirProgresso = onAbrirProgresso,
                )
                if (inicioOfflineVazio) {
                    CartaoPraticaOffline(onAbrirCasosReferencia, onAbrirExerciciosRapidos)
                } else {
                    CartaoTreinoDeHoje(
                        recomendacao,
                        onAbrir = onAbrirTreino,
                        onRapidos = onAbrirExerciciosRapidos,
                    )
                    Botao(onClick = onNovoCaso, modifier = Modifier.fillMaxWidth()) {
                        Text("Novo caso")
                    }
                }
                rotuloEntradaRevisoes(resumo)?.let { rotulo ->
                    BotaoTexto(onAbrirRevisoes) { Text(rotulo) }
                }
                if (!inicioOfflineVazio) {
                    SecaoCasosRecentes(casoDestaque, recentes, onAbrirCaso, onConversar, onAbrirCasosReferencia)
                }
            }
        }
    }
}

@Composable
private fun CartaoPraticaOffline(
    onAbrirCasosReferencia: () -> Unit,
    onAbrirExerciciosRapidos: () -> Unit,
) {
    Cartao(recuo = 20.dp, espaco = 10.dp) {
        Titulo("Pratique offline antes de conectar", estilo = MaterialTheme.typography.titleLarge)
        Text(
            "Explore 12 casos de referência com dossiê completo ou faça exercícios rápidos de 5 minutos sem precisar conectar ChatGPT ou chave de API.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Botao(
            onClick = onAbrirCasosReferencia,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Explorar 12 casos de referência")
        }
        BotaoContorno(
            onClick = onAbrirExerciciosRapidos,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Fazer exercício de 5 minutos")
        }
    }
}

@Composable
private fun SecaoCasosRecentes(
    casoDestaque: Caso?,
    recentes: List<Caso>,
    onAbrirCaso: (Caso) -> Unit,
    onConversar: (Caso) -> Unit,
    onAbrirCasosReferencia: () -> Unit,
) {
    Titulo("Casos recentes", estilo = MaterialTheme.typography.titleLarge)
    if (casoDestaque == null) {
        Text(
            "Seus casos gerados aparecerão aqui.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Cartao(recuo = 20.dp, espaco = 12.dp) {
            Text(
                "${casoDestaque.empresa.nomeFantasia} · ${casoDestaque.empresa.setor}",
                style = MaterialTheme.typography.titleMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Botao(onClick = { onAbrirCaso(casoDestaque) }) {
                    Text("Abrir caso")
                }
                BotaoContorno(onClick = { onConversar(casoDestaque) }) {
                    Text("Conversar")
                }
            }
        }
        recentes
            .filter { it.id != casoDestaque.id }
            .forEach { caso ->
                BotaoTexto(onClick = { onAbrirCaso(caso) }) {
                    Text("${caso.empresa.nomeFantasia} · ${caso.empresa.setor}")
                }
            }
    }
    BotaoContorno(
        onClick = onAbrirCasosReferencia,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("Casos de referência")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ResumoSequenciaInicio(
    sequencia: ResumoSequencia,
    onAbrirProgresso: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val tintas = LocalTintas.current
    val textoDias = textoDiasSeguidos(sequencia.diasConsecutivos)
    val textoProtecao =
        when {
            sequencia.protecaoUsadaNaSemana -> "Proteção usada"
            sequencia.protecaoPendenteHoje -> "Proteção pendente"
            else -> "Proteção disponível"
        }
    val descricaoCompleta =
        when {
            sequencia.protecaoUsadaNaSemana -> "Sequência atual: $textoDias. Proteção semanal usada nesta semana."
            sequencia.protecaoPendenteHoje -> "Sequência atual: $textoDias. Pratique hoje para ativar a proteção semanal."
            else -> "Sequência atual: $textoDias. Proteção semanal disponível."
        }
    val protecaoDisponivel = !sequencia.protecaoUsadaNaSemana && !sequencia.protecaoPendenteHoje

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(Raios.papel))
                .clickable(
                    role = Role.Button,
                    onClickLabel = "Abrir progresso",
                    onClick = onAbrirProgresso,
                ).padding(vertical = 4.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = descricaoCompleta
                },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Fileira(Modifier.weight(1f)) {
            Etiqueta(textoDias, corTexto = tintas.tinta)
            Etiqueta(
                textoProtecao,
                cor = if (protecaoDisponivel) tintas.azulClaro else tintas.fio,
                corTexto = if (protecaoDisponivel) tintas.azulTexto else tintas.tinta,
            )
        }
        Icon(
            imageVector = IconesContraprova.SetaDireita,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}
