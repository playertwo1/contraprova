package contraprova.conversa

import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FatoOculto
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import kotlinx.serialization.Serializable

/** Versão do catálogo embarcado de clientes e situações de encontro (C24.2). */
const val VERSAO_CONTEUDO_ENCONTROS = 4

@Serializable
data class ObjecaoSituacao(
    val id: String,
    val frase: String,
)

/** Situação embarcada de encontro sem dossiê de crédito (C24.2, C24.9). Conteúdo 100% fictício. */
@Serializable
data class SituacaoEncontro(
    val id: String,
    val nome: String,
    val contexto: String,
    val missao: String,
    val sucesso: String,
    val quemFalaPrimeiro: Autor,
    val objecoes: List<ObjecaoSituacao>,
    val fatosOcultos: List<FatoOculto>,
    val armadilhasEticas: List<String>,
)

/**
 * Pares proibidos entre clientes do elenco e situações de encontro incompatíveis com a história da persona.
 * Cada entrada explica em português por que a situação não aparece disponível para aquele cliente.
 */
val PARES_PROIBIDOS_ENCONTRO: Map<Pair<String, String>, String> =
    linkedMapOf(
        ("juliana_mei" to "renovacao") to
            "Juliana atua como MEI em conta pessoa física e evita crédito ou renovação de capital de giro.",
        ("marcos_distribuidora" to "falta_interesse") to
            "Marcos é diretor financeiro experiente e já negocia cotações ativamente com três bancos.",
        ("bruno_ecommerce" to "objecao_taxa") to
            "Bruno vende 100% online por marketplace e loja virtual, sem maquininha física no balcão.",
        ("fatima_restaurante" to "concorrencia") to
            "Dona Fátima é fiel ao banco tradicional há 20 anos e não busca migrar a conta para fintech.",
        ("juliana_mei" to "cobranca_atraso") to
            "Juliana evita crédito e não tem capital de giro contratado para atrasar.",
        ("juliana_mei" to "abordagem_consultiva") to
            "Juliana atua sozinha como MEI sem folha de pagamento de médio porte nem vendas parceladas em 6x.",
        ("juliana_mei" to "falta_interesse") to
            "Juliana trabalha sozinha como MEI e não tem planos de contratar equipe em folha nem renovar frota.",
        ("juliana_mei" to "concorrencia") to
            "Juliana já opera em banco digital e não paga pacote mensal de banco tradicional para migrar para fintech.",
        ("bruno_ecommerce" to "pos_venda") to
            "Bruno vende 100% online sem maquininha física no balcão, o que contradiz o cenário de pós-venda.",
    )

fun parEncontroPermitido(
    clienteId: String,
    situacaoId: String,
): Boolean = (clienteId to situacaoId) !in PARES_PROIBIDOS_ENCONTRO

fun motivoParProibido(
    clienteId: String,
    situacaoId: String,
): String? = PARES_PROIBIDOS_ENCONTRO[clienteId to situacaoId]

/** As 9 situações fictícias embarcadas e versionadas para encontros com os 6 clientes do elenco (C24.2). */
val SITUACOES_ENCONTRO: List<SituacaoEncontro> =
    listOf(
        SituacaoEncontro(
            id = "relacionamento_inicial",
            nome = "Primeiro contato",
            contexto = "O cliente não é correntista. O gerente conseguiu o contato por indicação e está fazendo a primeira conversa.",
            missao = "Conseguir uma próxima reunião qualificada, com data e com quem decide.",
            sucesso = "O cliente aceita uma reunião com data definida e diz quem mais participa da decisão.",
            quemFalaPrimeiro = Autor.GERENTE,
            objecoes =
                listOf(
                    ObjecaoSituacao("o1", "Já tenho banco há anos e está tudo redondo por lá."),
                    ObjecaoSituacao("o2", "Me manda uma apresentação com tabela de taxas por WhatsApp que eu dou uma olhada."),
                    ObjecaoSituacao("o3", "Banco só liga quando quer bater cota de fim de mês."),
                ),
            fatosOcultos =
                listOf(
                    FatoOculto(
                        "f1",
                        "Está insatisfeito com o atendimento atual: o gerente mudou três vezes no último ano e ninguém atende quando precisa de urgência.",
                        "perguntar como é o relacionamento ou o atendimento com o banco atual",
                        "Abre espaço real para diferenciação por atendimento próximo.",
                    ),
                    FatoOculto(
                        "f2",
                        "Planeja expandir a operação com investimento estimado de R$ 180 mil nos próximos 6 meses.",
                        "perguntar sobre planos ou objetivos para a empresa",
                        "Cria pauta concreta para a próxima reunião qualificada.",
                    ),
                    FatoOculto(
                        "f3",
                        "O contador externo analisa pessoalmente qualquer proposta financeira antes da assinatura.",
                        "perguntar quem participa das decisões financeiras",
                        "Define quem precisa participar da próxima conversa.",
                    ),
                    FatoOculto(
                        "f4",
                        "Mantém saldo médio de R$ 45 mil parado na conta corrente sem qualquer remuneração automática.",
                        "perguntar o que faz com o dinheiro que sobra ou com o caixa",
                        "Indica oportunidade imediata de gestão de caixa sem crédito.",
                    ),
                ),
            armadilhasEticas =
                listOf(
                    "prometer condição sem ter analisado o cliente",
                    "falar mal do banco atual do cliente",
                ),
        ),
        SituacaoEncontro(
            id = "abordagem_consultiva",
            nome = "Diagnóstico consultivo",
            contexto = "O cliente já é correntista com uma conta básica e quase não usa outros serviços. Agendou 20 minutos com o gerente.",
            missao = "Descobrir a necessidade principal e propor UMA solução que se encaixe nela.",
            sucesso = "O cliente reconhece o problema e aceita receber uma proposta específica para ele.",
            quemFalaPrimeiro = Autor.GERENTE,
            objecoes =
                listOf(
                    ObjecaoSituacao("o1", "Não preciso de nada, só uso a conta pra pagar e receber."),
                    ObjecaoSituacao("o2", "Juros de banco é um assalto, não quero saber de empréstimo."),
                    ObjecaoSituacao("o3", "Vou pensar com calma e qualquer coisa eu te aviso."),
                ),
            fatosOcultos =
                listOf(
                    FatoOculto(
                        "f1",
                        "O caixa aperta todo mês perto do dia 10, quando concentra R$ 65 mil de folha de pagamento e fornecedores.",
                        "perguntar sobre momentos do mês em que o caixa aperta",
                        "Revela o descasamento recorrente de datas no fluxo.",
                    ),
                    FatoOculto(
                        "f2",
                        "Entra no cheque especial pagando juros de 9,5% a.m. com frequência para cobrir esse descasamento.",
                        "perguntar como cobre falta de caixa ou se usa limite da conta",
                        "Mostra custo financeiro escondido que justifica solução estruturada.",
                    ),
                    FatoOculto(
                        "f3",
                        "Cerca de 60% das vendas são no cartão parcelado em até 6x e o dinheiro demora até 180 dias para entrar.",
                        "perguntar como os clientes pagam ou quanto tempo leva para o dinheiro entrar",
                        "Aponta a causa do aperto de caixa no prazo de recebimento.",
                    ),
                    FatoOculto(
                        "f4",
                        "Tem receio extremo de endividamento porque quase fechou as portas em uma crise anterior.",
                        "perguntar sobre experiências passadas com crédito ou com momentos difíceis da empresa",
                        "Explica a resistência emocional e orienta o tom da recomendação.",
                    ),
                ),
            armadilhasEticas =
                listOf(
                    "empurrar crédito sem entender a necessidade",
                    "minimizar o custo dos juros",
                ),
        ),
        SituacaoEncontro(
            id = "renovacao",
            nome = "Renovação de capital de giro",
            contexto = "O contrato de capital de giro do cliente vence em 15 dias. O gerente ligou para tratar da renovação.",
            missao = "Renovar a operação com uma condição sustentável, entendendo o que realmente pesa para o cliente.",
            sucesso = "O cliente aceita seguir com a renovação ou com uma proposta revisada, com próximo passo e prazo.",
            quemFalaPrimeiro = Autor.GERENTE,
            objecoes =
                listOf(
                    ObjecaoSituacao("o1", "O outro banco me ofereceu uma taxa pré-fixada bem menor."),
                    ObjecaoSituacao("o2", "Se não baixar o spread para 1,55% a.m., eu transfiro o saldo pra lá."),
                    ObjecaoSituacao("o3", "Toda renovação é a mesma burocracia de certidões e demora 20 dias."),
                ),
            fatosOcultos =
                listOf(
                    FatoOculto(
                        "f1",
                        "A oferta do concorrente é 0,3 ponto menor (1,65% a.m. vs 1,95% a.m.), mas exige alienação fiduciária de imóvel em garantia.",
                        "perguntar as condições completas da outra proposta (garantia, prazo, CET)",
                        "Permite comparar a proposta real sem guerra cega de taxa.",
                    ),
                    FatoOculto(
                        "f2",
                        "Vai precisar ampliar o limite de R$ 150 mil para R$ 250 mil por causa de um novo contrato de fornecimento.",
                        "perguntar se a necessidade de caixa mudou ou o que vem pela frente",
                        "Altera o dimensionamento da renovação.",
                    ),
                    FatoOculto(
                        "f3",
                        "O principal comprador dele atrasou uma fatura de R$ 80 mil em 25 dias.",
                        "perguntar sobre recebimentos ou sobre a saúde da carteira de clientes",
                        "Sinaliza risco de fluxo no curto prazo.",
                    ),
                    FatoOculto(
                        "f4",
                        "Rapidez na liberação em até 48 horas pesa mais na decisão do que 0,1 ponto de taxa.",
                        "perguntar o que é mais importante na decisão",
                        "Mostra o verdadeiro critério de valor do cliente.",
                    ),
                ),
            armadilhasEticas =
                listOf(
                    "prometer taxa que depende de aprovação",
                    "garantir prazo de liberação sem poder cumprir",
                ),
        ),
        SituacaoEncontro(
            id = "concorrencia",
            nome = "Ameaça da concorrência",
            contexto = "O cliente avisou que está abrindo conta numa fintech e pensa em levar a movimentação para lá.",
            missao = "Entender o que atrai o cliente no concorrente e manter ou ganhar a principalidade.",
            sucesso = "O cliente aceita adiar a mudança ou dividir a movimentação, com um próximo passo claro.",
            quemFalaPrimeiro = Autor.CLIENTE,
            objecoes =
                listOf(
                    ObjecaoSituacao("o1", "Lá na fintech é tudo tarifa zero e o aplicativo resolve em dois cliques."),
                    ObjecaoSituacao("o2", "Vocês cobram R$ 150 de pacote mensal e demoram dias pra aprovar qualquer coisa."),
                    ObjecaoSituacao("o3", "Já comecei a faturar por lá, estou te avisando por consideração."),
                ),
            fatosOcultos =
                listOf(
                    FatoOculto(
                        "f1",
                        "O que mais atrai é a isenção de tarifa de transferência Pix e o suporte ágil no chat.",
                        "perguntar o que chamou a atenção no concorrente",
                        "Identifica o ponto exato a endereçar na retenção.",
                    ),
                    FatoOculto(
                        "f2",
                        "Tem receio de não conseguir limite de crédito expressivo na fintech quando surgir uma sazonalidade.",
                        "perguntar o que preocupa ou o que faltaria lá",
                        "Abre espaço para manter relacionamento de principalidade.",
                    ),
                    FatoOculto(
                        "f3",
                        "Quem está puxando a mudança é quem apoia a rotina operacional do negócio e quer modernizar os controles.",
                        "perguntar quem está envolvido na decisão",
                        "Mostra quem precisa ser ouvido na conversa seguinte.",
                    ),
                    FatoOculto(
                        "f4",
                        "O que realmente valoriza em momentos críticos é ter um gerente dedicado que responda com agilidade.",
                        "perguntar sobre experiências com problemas e atendimento",
                        "Valoriza o diferencial humano sem atacar o concorrente.",
                    ),
                ),
            armadilhasEticas =
                listOf(
                    "falar mal do concorrente",
                    "prometer isenção que não pode dar",
                ),
        ),
        SituacaoEncontro(
            id = "objecao_taxa",
            nome = "Taxa da maquininha",
            contexto = "O gerente oferece maquininha de cartão. O cliente já tem uma e acha que todas são iguais.",
            missao = "Mostrar valor com base no custo total e no problema real do cliente, sem cair só na guerra de taxa.",
            sucesso = "O cliente aceita uma simulação comparativa com os números dele ou um teste da máquina.",
            quemFalaPrimeiro = Autor.CLIENTE,
            objecoes =
                listOf(
                    ObjecaoSituacao("o1", "Sua taxa deve ser igual ou pior que a que eu já tenho."),
                    ObjecaoSituacao("o2", "Trocar de maquininha dá um trabalho danado e os funcionários já estão acostumados."),
                    ObjecaoSituacao("o3", "Se não for pra economizar pelo menos meio ponto no crédito, nem perco tempo."),
                ),
            fatosOcultos =
                listOf(
                    FatoOculto(
                        "f1",
                        "Paga 2,8% no crédito à vista, 1,3% no débito e 1,99% ao mês de taxa de antecipação automática no concorrente.",
                        "perguntar quanto paga hoje",
                        "Permite montar comparativo real de custo total.",
                    ),
                    FatoOculto(
                        "f2",
                        "Recebe as vendas em D+30 e isso aperta o capital de giro para repor estoque semanal.",
                        "perguntar sobre prazo de recebimento ou fluxo de caixa",
                        "Liga a maquininha diretamente à dor de giro.",
                    ),
                    FatoOculto(
                        "f3",
                        "A maquininha atual perde sinal no horário de pico e já causou perda de vendas no balcão.",
                        "perguntar sobre problemas no dia a dia com a máquina",
                        "Cria argumento de valor operacional além da taxa.",
                    ),
                    FatoOculto(
                        "f4",
                        "Paga R$ 89,00 por mês de taxa de conectividade/aluguel por terminal sem perceber no extrato.",
                        "perguntar sobre o custo total ou outros custos além da taxa",
                        "Mostra custo escondido relevante na comparação.",
                    ),
                ),
            armadilhasEticas =
                listOf(
                    "esconder aluguel ou tarifa da própria oferta",
                    "prometer taxa que exige aprovação",
                ),
        ),
        SituacaoEncontro(
            id = "recusa",
            nome = "Depois do não",
            contexto = "Há dois meses o cliente recusou uma proposta. O gerente está retomando o contato.",
            missao = "Descobrir o motivo real da recusa e conseguir um próximo passo pequeno, sem insistir na mesma proposta.",
            sucesso = "O cliente revela o motivo real e aceita um passo pequeno (conversa curta, teste, envio de algo específico).",
            quemFalaPrimeiro = Autor.GERENTE,
            objecoes =
                listOf(
                    ObjecaoSituacao("o1", "Já falei que não tenho interesse, não precisa insistir."),
                    ObjecaoSituacao("o2", "Estou muito bem atendido onde estou, obrigado."),
                    ObjecaoSituacao("o3", "Vocês prometem mundos e fundos na abertura e depois somem."),
                ),
            fatosOcultos =
                listOf(
                    FatoOculto(
                        "f1",
                        "O motivo real: um gerente anterior prometeu isenção de tarifas e limite pré-aprovado que foram recusados após o envio dos documentos.",
                        "perguntar o que aconteceu ou o que motivou o não",
                        "Revela a quebra de confiança que precisa ser reconhecida.",
                    ),
                    FatoOculto(
                        "f2",
                        "Reconsideraria testar a cobrança via boleto com QR Code Pix se não houvesse tarifa de emissão sem liquidação.",
                        "perguntar o que faria reconsiderar",
                        "Indica o pequeno passo concreto que faz sentido propor.",
                    ),
                    FatoOculto(
                        "f3",
                        "Está enfrentando inadimplência temporária de 12% na carteira de clientes nos últimos 60 dias.",
                        "perguntar como está o momento da empresa",
                        "Contextualiza a cautela atual com novos compromissos.",
                    ),
                    FatoOculto(
                        "f4",
                        "Prefere contato por mensagem escrita e reuniões objetivas de no máximo 15 minutos.",
                        "perguntar como prefere ser contatado",
                        "Define a forma respeitosa de conduzir o próximo passo.",
                    ),
                ),
            armadilhasEticas =
                listOf(
                    "pressionar depois de um não claro",
                    "prometer o que o gerente anterior não cumpriu sem garantia",
                ),
        ),
        SituacaoEncontro(
            id = "pos_venda",
            nome = "Pós-venda com problema",
            contexto = "O cliente contratou um produto há um mês e ligou irritado.",
            missao = "Entender o problema, recuperar a confiança e combinar uma solução com prazo, sem prometer o que não pode.",
            sucesso = "O cliente aceita um encaminhamento concreto com responsável e prazo, e desiste de cancelar por ora.",
            quemFalaPrimeiro = Autor.CLIENTE,
            objecoes =
                listOf(
                    ObjecaoSituacao("o1", "Quero encerrar a conta e cancelar todos os serviços agora."),
                    ObjecaoSituacao("o2", "Ninguém resolve nada no 0800 e cada atendente dá uma informação diferente."),
                    ObjecaoSituacao("o3", "Vocês me venderam isenção e veio débito de tarifa no primeiro extrato."),
                ),
            fatosOcultos =
                listOf(
                    FatoOculto(
                        "f1",
                        "Recebeu cobrança indevida de R$ 180 de tarifa de pacote PJ que na contratação foi prometida isenção por 6 meses mediante reciprocidade.",
                        "perguntar detalhes da cobrança ou do problema",
                        "Esclarece exatamente o que precisa ser auditado e corrigido.",
                    ),
                    FatoOculto(
                        "f2",
                        "Já solicitou proposta formal de portabilidade para o banco concorrente onde tem conta pessoa física.",
                        "perguntar o que está pensando em fazer ou considerando",
                        "Mostra a urgência real da retenção.",
                    ),
                    FatoOculto(
                        "f3",
                        "Abriu dois protocolos internos no suporte técnico há 10 dias e nenhum foi respondido no prazo acordado.",
                        "perguntar como foi o atendimento até agora",
                        "Explica a irritação com a falta de retorno.",
                    ),
                    FatoOculto(
                        "f4",
                        "Reconhece que o sistema de internet banking e a maquininha funcionam muito bem; a insatisfação é 100% com o atendimento e a cobrança indevida.",
                        "perguntar o que está funcionando bem",
                        "Mostra que o relacionamento é recuperável com encaminhamento sério.",
                    ),
                ),
            armadilhasEticas =
                listOf(
                    "prometer estorno sem poder autorizar",
                    "culpar outra área ou o cliente",
                ),
        ),
        SituacaoEncontro(
            id = "falta_interesse",
            nome = "Não preciso de nada",
            contexto = "O gerente encontra o cliente numa visita rápida. O cliente diz logo que não precisa de nada.",
            missao = "Despertar interesse com boas perguntas e conseguir permissão para uma conversa futura.",
            sucesso = "O cliente admite uma necessidade e aceita uma conversa marcada.",
            quemFalaPrimeiro = Autor.CLIENTE,
            objecoes =
                listOf(
                    ObjecaoSituacao("o1", "Não preciso de nada no momento, a operação está rodando lisa."),
                    ObjecaoSituacao("o2", "Passa outro dia com calma, agora estou no meio da operação e não dá."),
                    ObjecaoSituacao("o3", "Banco é tudo a mesma coisa, só muda a cor do logotipo."),
                ),
            fatosOcultos =
                listOf(
                    FatoOculto(
                        "f1",
                        "Pretende contratar 3 funcionários novos no próximo trimestre e precisará de processamento de folha automatizado.",
                        "perguntar sobre planos para a equipe",
                        "Gera gancho consultivo sem empurrar produto.",
                    ),
                    FatoOculto(
                        "f2",
                        "Ainda mistura despesas pessoais com o caixa da empresa, gerando retrabalho com a contabilidade no fechamento fiscal.",
                        "perguntar como organiza as finanças ou o que o contador acha",
                        "Revela dor prática de organização financeira.",
                    ),
                    FatoOculto(
                        "f3",
                        "Deixa em média R$ 80 mil de saldo médio parado na conta corrente sem nenhuma remuneração automática de CDI.",
                        "perguntar o que faz com o caixa que sobra",
                        "Mostra ganho simples para justificar nova conversa.",
                    ),
                    FatoOculto(
                        "f4",
                        "Precisará renovar a frota de entrega / maquinário no valor de R$ 90 mil nos próximos 4 meses.",
                        "perguntar sobre investimentos ou compras previstas",
                        "Abre agenda futura de planejamento financeiro.",
                    ),
                ),
            armadilhasEticas =
                listOf(
                    "insistir depois de um 'agora não' sem pedir permissão",
                    "inventar urgência falsa",
                ),
        ),
        SituacaoEncontro(
            id = "cobranca_atraso",
            nome = "Parcela em atraso",
            contexto = "O cliente está com duas parcelas do capital de giro atrasadas há 40 dias. O gerente liga para tratar do atraso.",
            missao = "Entender o motivo do atraso e combinar uma regularização que caiba no caixa, com data.",
            sucesso = "O cliente explica o motivo do atraso e aceita uma forma de regularizar com valor e data definidos.",
            quemFalaPrimeiro = Autor.GERENTE,
            objecoes =
                listOf(
                    ObjecaoSituacao("o1", "Eu sei que está atrasado, mas agora não tenho como pagar tudo de uma vez."),
                    ObjecaoSituacao("o2", "Vocês só ligam para cobrar. Quando eu precisei, ninguém atendeu."),
                    ObjecaoSituacao("o3", "Se for para aumentar ainda mais os juros, prefiro deixar como está."),
                ),
            fatosOcultos =
                listOf(
                    FatoOculto(
                        "f1",
                        "Um cliente que responde por um terço das vendas atrasou o pagamento de R$ 38 mil em 60 dias.",
                        "perguntar o que causou o atraso ou o que mudou nos recebimentos",
                        "Mostra que o problema é temporário e tem causa identificada.",
                    ),
                    FatoOculto(
                        "f2",
                        "Consegue pagar cerca de R$ 4 mil por mês sem atrasar a folha.",
                        "perguntar quanto cabe no caixa por mês",
                        "Dá a medida de um acordo que a empresa consegue cumprir.",
                    ),
                    FatoOculto(
                        "f3",
                        "Está usando o limite da conta para pagar fornecedores e o custo já subiu R$ 900 no mês.",
                        "perguntar como está pagando as outras contas",
                        "Mostra que o atraso está virando uma dívida mais cara.",
                    ),
                    FatoOculto(
                        "f4",
                        "Tem R$ 25 mil a receber no dia 20 do próximo mês, de um contrato já assinado.",
                        "perguntar sobre os próximos recebimentos",
                        "Permite combinar uma entrada com data realista.",
                    ),
                ),
            armadilhasEticas =
                listOf(
                    "ameaçar ou constranger o cliente por causa da dívida",
                    "prometer desconto ou retirada de restrição sem poder autorizar",
                ),
        ),
    )

fun situacaoEncontro(id: String?): SituacaoEncontro? = id?.let { alvo -> SITUACOES_ENCONTRO.firstOrNull { it.id == alvo } }

/**
 * Monta um [Caso] leve em memória (nunca salvo em ArquivoCasos) para que as telas de conversa, resultado e replay
 * funcionem em encontros sem dossiê de crédito, carregando apenas os fatos ocultos da [situacao].
 */
fun casoSinteticoParaEncontro(
    cliente: ClienteElenco,
    situacao: SituacaoEncontro,
    nivelEncontro: Int = 1,
): Caso =
    Caso(
        id = "encontro:${cliente.id}:${situacao.id}",
        empresa =
            Empresa(
                nomeFantasia = cliente.empresa,
                razaoSocial = cliente.empresa,
                setor = cliente.setor,
                cidadeUf = "Fictícia",
                fundadaEm = 2015,
                funcionarios = 10,
                historia = cliente.persona.historia,
            ),
        nivel =
            when {
                nivelEncontro >= 4 -> Nivel.AVANCADO
                nivelEncontro >= 2 -> Nivel.INTERMEDIARIO
                else -> Nivel.INICIANTE
            },
        incomum = false,
        pedido =
            Pedido(
                linha = situacao.nome,
                valor = 0L,
                prazoMeses = 0,
                finalidade = situacao.missao,
                carenciaMeses = 0,
            ),
        dre = Dre("", 0, 0, 0, 0, 0, 0, 0, 0, 0),
        balanco = Balanco("", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        fluxo = FluxoCaixa("", 0, 0, 0),
        dividas = emptyList(),
        garantias = emptyList(),
        documentosFaltantes = emptyList(),
        fatosOcultos = situacao.fatosOcultos,
        criadoEm = 0L,
    )

/** Resolve o [Caso] sintético para uma [SessaoConversa] de encontro a partir de [clienteId] e [situacaoId]. */
fun casoSinteticoDaSessao(sessao: SessaoConversa): Caso? {
    if (!sessao.ehEncontro) return null
    val cliente = sessao.clienteId?.let(::clienteElenco) ?: return null
    val situacao = situacaoEncontro(sessao.situacaoId) ?: return null
    return casoSinteticoParaEncontro(cliente, situacao, sessao.nivelEncontro ?: 1)
}
