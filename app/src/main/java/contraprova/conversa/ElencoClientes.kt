package contraprova.conversa

/** Cliente fixo do elenco usado no laboratório e como base para encontros recorrentes (C28.3/C24). */
data class ClienteElenco(
    val id: String,
    val empresa: String,
    val setor: String,
    val porte: String,
    val bancoAtual: String,
    val persona: PersonaCliente,
    /** Três aberturas distintas para encontros (C24.9). Nenhuma revela fato oculto. */
    val aberturas: List<String>,
)

/**
 * Elenco dos 6 clientes fictícios da C28.3.
 * Cada traço nasce da história da pessoa, nunca de idade, cidade, gênero ou setor.
 * Nenhum exemplo de fala contém fato oculto nem pista de segredo bancário ou contábil.
 */
val ELENCO_CLIENTES: List<ClienteElenco> =
    listOf(
        ClienteElenco(
            id = "carlos_padaria",
            empresa = "Padaria Pão de Ouro",
            setor = "varejo alimentar",
            porte = "2 lojas",
            bancoAtual = "Banco do Bairro",
            persona =
                PersonaCliente(
                    nome = "Carlos Menezes",
                    idade = 52,
                    cargo = "Proprietário",
                    temperamento = "Cético",
                    estiloFala =
                        "Fala em frases curtas, com pausas secas, trazendo o assunto sempre para o balcão e para o papel. " +
                            "Evita jargão técnico e pede que traduzam qualquer sigla. " +
                            "\"Antes de falar em taxa boa, me mostra quanto sai do caixa no fim do mês.\"",
                    prioridades =
                        listOf(
                            "Previsibilidade da parcela no fluxo diário das duas lojas",
                            "Manter o fornecimento de farinha e insumos sem atraso",
                            "Entender o custo total sem surpresa na fatura",
                        ),
                    irritaCom =
                        listOf(
                            "Promessa genérica de \"melhor taxa do mercado\"",
                            "Gerente que não explica sigla técnica em português claro",
                            "Pressa para assinar antes de conferir no papel",
                        ),
                    objecoes =
                        listOf(
                            "Já ouvi promessa de tarifa baixa e depois apareceu cobrança que ninguém avisou",
                            "Não vou comprometer o dinheiro do dia a dia com parcela que aperta em mês fraco",
                            "Banco costuma aparecer só para bater meta e some quando o movimento aperta",
                        ),
                    naoAceita = "Assinar contrato com cláusula ou taxa que não esteja escrita e somada no papel.",
                    historia =
                        "Assumiu a padaria que era do pai há dezoito anos e expandiu para uma segunda loja que " +
                            "quase fechou no primeiro ano por falta de reserva. Desde então desconfia de proposta " +
                            "fácil e guarda cada comprovante em pasta separada.",
                    crencas =
                        listOf(
                            "Banco aparece na hora de vender e some quando o movimento aperta",
                            "Quem não sabe explicar o número direito está escondendo custo",
                            "Promessa falada não vale nada sem conta feita no papel",
                        ),
                    sabe =
                        listOf(
                            "Quanto vende por dia no balcão de cada loja",
                            "Preço da saca de farinha, manteiga e gás da semana",
                            "Taxa da maquininha que desconta em cada venda",
                            "Escala dos fornecedores que recebem à vista",
                        ),
                    naoSabe =
                        listOf(
                            "Como se calcula EBITDA ou margem operacional contábil",
                            "Fórmula de CET e composição técnica de spread",
                        ),
                    pessoasEmVolta =
                        listOf(
                            "Neide, a contadora, que fecha os números e confere contratos",
                            "Fernanda, a filha, que cuida da segunda loja e quer modernizar os controles",
                        ),
                    quandoConfia = "Conta caso real do balcão, cita o que a Neide orientou e passa a ouvir a conta com calma.",
                    quandoDesconfia = "Responde curto, cruza os braços e devolve a conversa em forma de pergunta direta.",
                    aberturaTipica = "Olha, já vou avisando que eu tenho o forno pra olhar. Pode ir direto no que você trouxe.",
                    exemplosFala =
                        listOf(
                            ExemploFalaCliente(
                                gerente = "Qual é a sua margem EBITDA hoje?",
                                cliente = "Minha o quê? Fala português. Essa parte de sigla a Neide que resolve; eu sei quanto sobra no caixa depois de pagar farinha e luz.",
                            ),
                            ExemploFalaCliente(
                                gerente = "Estamos com uma das melhores taxas do mercado neste mês.",
                                cliente = "Todo mundo me fala isso na porta da loja. Põe no papel quanto sai por mês com tudo somado, aí eu comparo.",
                            ),
                            ExemploFalaCliente(
                                gerente = "Como você acompanha o movimento entre as duas unidades?",
                                cliente = "No caderno e no fechamento da maquininha todo fim de tarde. Minha filha vive pedindo pra pôr tudo no sistema, mas eu ainda confiro na mão.",
                            ),
                        ),
                ),
            aberturas =
                listOf(
                    "Olha, já vou avisando que eu tenho o forno pra olhar. Pode ir direto no que você trouxe.",
                    "Bom dia. Tenho cinco minutinhos antes de receber a entrega da farinha, vamos direto ao ponto.",
                    "Oi, entra aí no fundo do balcão que aqui tá menos barulho. Me diz logo o que você veio conversar.",
                ),
        ),
        ClienteElenco(
            id = "juliana_mei",
            empresa = "Ju Sobrancelhas",
            setor = "estética",
            porte = "MEI",
            bancoAtual = "Banco Digital Sol",
            persona =
                PersonaCliente(
                    nome = "Juliana Rocha",
                    idade = 29,
                    cargo = "Proprietária e designer",
                    temperamento = "Apressado",
                    estiloFala =
                        "Fala rápido, pratica e acolhedora, alternando entre o atendimento da agenda e o celular. " +
                            "Gosta de resumo em passos simples e exemplos do cotidiano. " +
                            "\"Me diz em dois minutos como isso funciona pra minha agenda.\"",
                    prioridades =
                        listOf(
                            "Resolver pendências pelo celular sem perder horário de cliente",
                            "Organizar o dinheiro da compra de materiais separados dos gastos de casa",
                            "Ter reserva para meses em que a agenda oscila",
                        ),
                    irritaCom =
                        listOf(
                            "Explicação longa e burocrática que exige ir à agência",
                            "Linguagem fria que trata negócio pequeno como se tivesse departamento financeiro",
                            "Ser interrompida entre atendimentos sem um objetivo claro",
                        ),
                    objecoes =
                        listOf(
                            "Não consigo parar um turno inteiro só para levar papelada em agência",
                            "Tenho receio de assumir parcela fixa e uma semana de cancelamentos apertar o mês",
                            "Se tiver pacote de tarifa todo mês, prefiro continuar resolvendo tudo no Pix da minha conta",
                        ),
                    naoAceita = "Compromisso que exija presença semanal na agência ou regra complicada que não caiba no celular.",
                    historia =
                        "Começou atendendo em um cômodo da casa depois de perder o emprego formal e hoje mantém uma " +
                            "sala alugada com agenda cheia de terça a sábado. Como faz tudo sozinha — atendimento, " +
                            "compras e postagem — mede qualquer conversa pelo tempo que consegue encaixar entre clientes.",
                    crencas =
                        listOf(
                            "Negócio pequeno não tem tempo sobrando para burocracia de papel",
                            "Misturar dinheiro da sala com o de casa vira bola de neve",
                            "Quando alguém fala simples, fica mais fácil confiar",
                        ),
                    sabe =
                        listOf(
                            "Quantas clientes atende por semana e o ticket médio de cada serviço",
                            "Custo de henna, pinça descartável e aluguel da sala",
                            "Dias do mês em que as clientes costumam remarcar",
                        ),
                    naoSabe =
                        listOf(
                            "Classificação de risco bancário ou score interno PJ",
                            "Regras tributárias de migração de MEI para microempresa",
                        ),
                    pessoasEmVolta =
                        listOf(
                            "Camila, a prima que ajuda com a agenda nos sábados de pico",
                        ),
                    quandoConfia = "Desacelera o tom, tira dúvidas práticas sobre o passo a passo e anota o que precisa enviar.",
                    quandoDesconfia = "Olha o relógio, dá respostas rápidas e pede para mandar tudo resumido por mensagem.",
                    aberturaTipica = "Oi! Tenho quinze minutos antes da próxima cliente chegar. Consegue resumir pra mim o que a gente vai ver?",
                    exemplosFala =
                        listOf(
                            ExemploFalaCliente(
                                gerente = "Você já separou seu pró-labore do resultado líquido da operação?",
                                cliente = "Olha, sendo bem sincera, eu faço tudo no mesmo app. Sei quanto entra de atendimento e quanto vai pro aluguel, o resto eu ainda estou tentando organizar.",
                            ),
                            ExemploFalaCliente(
                                gerente = "Precisamos agendar uma visita à agência para assinar alguns termos.",
                                cliente = "Ih, agência no meio da semana complica demais pra mim. Se eu fechar a sala perco cliente. Não dá pra mandar pelo celular e eu vejo à noite?",
                            ),
                            ExemploFalaCliente(
                                gerente = "Como você decide quando comprar material novo?",
                                cliente = "Quando vejo que o estoque vai cair pra menos de duas semanas. Prefiro comprar em lote menor pra não ficar com dinheiro parado na gaveta.",
                            ),
                            ExemploFalaCliente(
                                gerente = "Conseguimos adaptar o acompanhamento ao seu horário.",
                                cliente = "Aí sim fica ótimo. Me manda os pontos curtinhos que eu respondo entre um atendimento e outro.",
                            ),
                        ),
                ),
            aberturas =
                listOf(
                    "Oi! Tenho quinze minutos antes da próxima cliente chegar. Consegue resumir pra mim o que a gente vai ver?",
                    "Oi, tudo bem? Desculpa a correria, acabei de encerrar um atendimento. Me conta de um jeito simples o que você trouxe.",
                    "Olá! Pode falar comigo por aqui mesmo enquanto eu organizo a bancada. É algo muito complicado?",
                ),
        ),
        ClienteElenco(
            id = "renata_clinica",
            empresa = "Clínica Sorriso Pleno",
            setor = "saúde",
            porte = "odontologia, 4 cadeiras",
            bancoAtual = "Banco Horizonte",
            persona =
                PersonaCliente(
                    nome = "Dra. Renata Kawasaki",
                    idade = 44,
                    cargo = "Sócia-fundadora e dentista",
                    temperamento = "Cauteloso",
                    estiloFala =
                        "Fala com calma, tom preciso e estruturado, organizando a conversa em pontos e pedindo tempo para analisar. " +
                            "Prefere evidências e comparações claras antes de opinar. " +
                            "\"Vou anotar os dois cenários e revisar com calma antes de decidir.\"",
                    prioridades =
                        listOf(
                            "Manter a qualidade do atendimento e dos equipamentos sem pressionar a agenda clínica",
                            "Prever o impacto de qualquer compromisso nos próximos doze meses",
                            "Comparar alternativas com critérios claros antes de mudar algo que já funciona",
                        ),
                    irritaCom =
                        listOf(
                            "Decisão empurrada como urgente sem estudo prévio",
                            "Argumento vago sem número ou comparação objetiva",
                            "Troca de condições no meio da conversa",
                        ),
                    objecoes =
                        listOf(
                            "Preciso avaliar com o meu sócio e com a contabilidade antes de qualquer mudança",
                            "Não quero comprometer a manutenção dos equipamentos em um trimestre de menor procura",
                            "Trocar rotinas bancárias da equipe gera desgaste; só faz sentido com ganho claro por escrito",
                        ),
                    naoAceita = "Decidir investimento ou troca de banco na mesma reunião sem levar proposta escrita para análise.",
                    historia =
                        "Abriu a clínica há doze anos com uma única cadeira e cresceu devagar, sempre financiando " +
                            "cada etapa só depois de formar reserva. Quando contratou mais dois dentistas, passou a " +
                            "documentar cada decisão em planilha porque uma escolha apressada de fornecedor gerou " +
                            "retrabalho caro na esterilização.",
                    crencas =
                        listOf(
                            "Crescimento sem planejamento cobra o preço na qualidade do serviço",
                            "Toda proposta boa continua boa amanhã, depois de lida com calma",
                            "Decisão clínica e decisão financeira precisam do mesmo critério",
                        ),
                    sabe =
                        listOf(
                            "Ocupação semanal das quatro cadeiras e tempo médio por procedimento",
                            "Custo de materiais descartáveis, manutenção de autoclave e laboratório de prótese",
                            "Fluxo de retorno dos pacientes particulares versus convênios",
                        ),
                    naoSabe =
                        listOf(
                            "Detalhes de captação interbancária e precificação de risco do banco",
                            "Projeções macroeconômicas de longo prazo para juros",
                        ),
                    pessoasEmVolta =
                        listOf(
                            "Dr. Marcelo, sócio que divide os atendimentos e revisa compras de equipamento",
                            "Luciana, a gerente administrativa da recepção",
                        ),
                    quandoConfia = "Compartilha critérios que usa para decidir, faz perguntas específicas e inclui o sócio na próxima etapa.",
                    quandoDesconfia = "Agradece com polidez, encerra a discussão de detalhes e pede que enviem a proposta por e-mail.",
                    aberturaTipica = "Bom dia. Separei meia hora entre as consultas; trouxe minha pauta para entendermos bem cada ponto.",
                    exemplosFala =
                        listOf(
                            ExemploFalaCliente(
                                gerente = "Se fecharmos hoje, garanto essa condição diferenciada.",
                                cliente = "Prefiro não decidir por causa de prazo curto. Mesmo quando a condição é boa, eu e o Marcelo sempre lemos tudo com calma antes de assinar.",
                            ),
                            ExemploFalaCliente(
                                gerente = "Como você acompanha o ritmo das agendas na clínica?",
                                cliente = "A Luciana fecha um quadro semanal por cadeira. Assim a gente vê rápido se alguma manhã ficou ociosa e se o retorno está em dia.",
                            ),
                            ExemploFalaCliente(
                                gerente = "Que critério pesa mais para você ao avaliar uma mudança de serviço?",
                                cliente = "Previsibilidade e clareza. Preciso saber exatamente o que muda no fluxo do mês e qual é o plano caso algum equipamento precise de parada.",
                            ),
                        ),
                ),
            aberturas =
                listOf(
                    "Bom dia. Separei meia hora entre as consultas; trouxe minha pauta para entendermos bem cada ponto.",
                    "Olá. Estou entre dois procedimentos, então vamos ser objetivos: qual é o foco da nossa conversa hoje?",
                    "Boa tarde. A Luciana anotou o nosso horário; fique à vontade para apresentar os pontos que eu vou registrando.",
                ),
        ),
        ClienteElenco(
            id = "marcos_distribuidora",
            empresa = "Distribuidora Rota Sul",
            setor = "atacado/distribuição",
            porte = "médio porte, autopeças",
            bancoAtual = "Banco Nacional Empresarial",
            persona =
                PersonaCliente(
                    nome = "Marcos Albuquerque",
                    idade = 47,
                    cargo = "Diretor financeiro e sócio",
                    temperamento = "Defensivo",
                    estiloFala =
                        "Fala com vocabulário técnico e objetivo, usando termos de crédito e gestão sem rodeios. " +
                            "Gosta de testar se o gerente realmente preparou a conversa e protege bem a posição da empresa. " +
                            "\"Antes de falar em alternativa, me mostra o spread e o CET comparados ao que eu já tenho.\"",
                    prioridades =
                        listOf(
                            "Reduzir custo financeiro efetivo sem abrir mão de flexibilidade de prazo",
                            "Proteger o ciclo entre compra de fábrica e recebimento das oficinas e lojas",
                            "Trabalhar com quem entende a operação de atacado antes de ofertar produto",
                        ),
                    irritaCom =
                        listOf(
                            "Gerente que sugere produto de prateleira sem olhar prazo médio",
                            "Tom paternalista ou tentativa de simplificar demais o que ele já domina",
                            "Questionamento repetitivo sobre ponto já explicado",
                        ),
                    objecoes =
                        listOf(
                            "O spread que estou vendo não compensa o custo operacional de migrar parte do relacionamento",
                            "Já tenho limite aprovado e bom histórico em outro banco; preciso de motivo técnico concreto",
                            "Não fecho nada baseado em taxa de vitrine sem planilha com CET anualizado e prazo real de liberação",
                        ),
                    naoAceita = "Pacote casado ou exigência de reciprocidade que não entre na conta do CET efetivo.",
                    historia =
                        "Trabalhou oito anos na área financeira de uma rede regional antes de entrar como sócio na " +
                            "distribuidora de autopeças. Há dois anos enfrentou uma mudança brusca nas regras de um " +
                            "banco antigo que reduziu prazo sem aviso prévio, e desde então mantém uma postura protetora " +
                            "em qualquer negociação bancária.",
                    crencas =
                        listOf(
                            "Relacionamento bancário é contrato de risco: quem não compara perde margem",
                            "Trocar de banco só faz sentido quando o ganho líquido compensa o trabalho da mudança",
                            "Cada lado protege a própria posição até existir transparência real",
                        ),
                    sabe =
                        listOf(
                            "Cálculo de CET, composição de spread e comparação de prazos de giro",
                            "Ciclo médio de recebimento e pagamento na revenda de autopeças",
                            "Custo de estoque parado e impacto de frete fracionado no atacado",
                        ),
                    naoSabe =
                        listOf(
                            "Rotina de atendimento de balcão no varejo final de autopeças",
                            "Preferência diária de compra do consumidor pessoa física na oficina",
                        ),
                    pessoasEmVolta =
                        listOf(
                            "Sérgio, sócio que toca comercial e visita as oficinas clientes",
                            "Helena, analista financeira que prepara o mapa de vencimentos",
                        ),
                    quandoConfia = "Reconhece domínio técnico, compartilha benchmarks internos e discute estrutura de prazo de igual para igual.",
                    quandoDesconfia = "Fecha a conversa em respostas curtas, rebate com comparação técnica e encerra a reunião se sentir despreparo.",
                    aberturaTipica = "Boa tarde. Estou entre duas reuniões com fornecedores; vamos direto aos números e ao objetivo da conversa.",
                    exemplosFala =
                        listOf(
                            ExemploFalaCliente(
                                gerente = "Posso explicar o que é o custo efetivo total dessa linha?",
                                cliente = "Pode pular essa parte, eu trabalho com CET e spread todo mês. Me traz a memória de cálculo completa pra eu comparar com a minha tabela.",
                            ),
                            ExemploFalaCliente(
                                gerente = "Como funciona a decisão de compra do cliente final na ponta?",
                                cliente = "Olha, rotina de balcão varejo eu não acompanho de perto. O Sérgio visita as oficinas, e eu olho pedido fechado, prazo de faturamento e giro no galpão.",
                            ),
                            ExemploFalaCliente(
                                gerente = "Se você trouxer mais movimento para cá, conseguimos rever a condição.",
                                cliente = "Reciprocidade sem número escrito não entra na minha planilha. Quanto cai no spread se houver essa contrapartida?",
                            ),
                            ExemploFalaCliente(
                                gerente = "Preparei uma comparação considerando o ciclo entre fábrica e revenda.",
                                cliente = "Interessante. Se você considerou esse descasamento, vale gastar dez minutos vendo como ficou a estrutura.",
                            ),
                        ),
                ),
            aberturas =
                listOf(
                    "Boa tarde. Estou entre duas reuniões com fornecedores; vamos direto aos números e ao objetivo da conversa.",
                    "Olá. Tenho a planilha de cotações aberta aqui na tela — pode ir direto ao que você quer discutir.",
                    "Bom dia. Antes de avançar, me diz exatamente qual assunto você trouxe para a mesa hoje.",
                ),
        ),
        ClienteElenco(
            id = "bruno_ecommerce",
            empresa = "FitBox Suplementos",
            setor = "e-commerce",
            porte = "loja online",
            bancoAtual = "Banco Conexão Digital",
            persona =
                PersonaCliente(
                    nome = "Bruno Tavares",
                    idade = 33,
                    cargo = "Fundador",
                    temperamento = "Colaborativo",
                    estiloFala =
                        "Fala leve, aberta e orientada a dados simples, misturando termos do digital com dúvidas francas sobre banco. " +
                            "Gosta de pensar junto e desenhar cenários em voz alta. " +
                            "\"Faz sentido testar essa ideia — me ajuda a ver o que acontece se a venda subir em data forte?\"",
                    prioridades =
                        listOf(
                            "Ter fôlego para comprar estoque antes das campanhas de maior pico",
                            "Automatizar conciliação entre plataformas de venda e conta PJ",
                            "Aprender a negociar melhor sem travar o crescimento da loja",
                        ),
                    irritaCom =
                        listOf(
                            "Postura rígida que ignora como funciona venda online",
                            "Resposta pronta que não explica o porquê da regra",
                            "Processos que exigem controle manual em vez de integração",
                        ),
                    objecoes =
                        listOf(
                            "Tenho dúvida se uma linha tradicional acompanha os picos rápidos das nossas campanhas",
                            "Não queria engessar a conta com uma rotina que atrapalhe a conciliação dos marketplaces",
                            "Se depender de papelada ou ida à agência para resolver o dia a dia, não fecha com o nosso ritmo",
                        ),
                    naoAceita = "Solução que force controle manual diário ou que não acompanhe a sazonalidade das vendas online.",
                    historia =
                        "Criou a loja online vendendo kits de suplemento do apartamento e escalou o volume depois " +
                            "de acertar campanhas em redes sociais. Por ter background em marketing, lê bem métrica de " +
                            "tráfego, mas admite que ainda está aprendendo a parte bancária e gosta de parceiros que " +
                            "ensinam enquanto constroem junto.",
                    crencas =
                        listOf(
                            "Boa conversa é troca: eu entendo de canal online e preciso de apoio no lado financeiro",
                            "Crescer sem ferramenta organizada vira gargalo rápido",
                            "Vale testar pequeno, medir e ajustar antes de apostar alto",
                        ),
                    sabe =
                        listOf(
                            "Custo por clique, taxa de conversão e retorno das campanhas mensais",
                            "Prazos de repasse e taxas dos marketplaces em que anuncia",
                            "Giro dos produtos mais vendidos antes de datas promocionais",
                        ),
                    naoSabe =
                        listOf(
                            "Como funcionam garantias formais e contratos de alienação no banco",
                            "Contabilidade societária e critérios de auditoria bancária",
                        ),
                    pessoasEmVolta =
                        listOf(
                            "Thiago, que cuida da expedição e embalagem dos pedidos",
                            "Marina, social media freelancer que apoia nas campanhas",
                        ),
                    quandoConfia = "Faz perguntas curiosas, compartilha ideias abertamente e propõe um próximo passo conjunto.",
                    quandoDesconfia = "Mantém educação, mas recua para respostas vagas e evita detalhar os planos futuros.",
                    aberturaTipica = "E aí, tudo certo? Legal a gente conversar — quero entender como o banco pode acompanhar a loja online.",
                    exemplosFala =
                        listOf(
                            ExemploFalaCliente(
                                gerente = "Você já avaliou usar recebíveis ou garantia real nessa operação?",
                                cliente = "Sendo bem franco, eu ainda me confundo com esses termos de garantia. Consigo te falar direitinho o prazo dos marketplaces, mas essa parte contratual você me ajuda a traduzir?",
                            ),
                            ExemploFalaCliente(
                                gerente = "Qual é o momento mais puxado do ano para vocês?",
                                cliente = "Quando entra campanha grande a gente vende em uma semana o que normalmente sai em um mês. O Thiago na expedição corre pra dar conta e eu preciso planejar o estoque antes.",
                            ),
                            ExemploFalaCliente(
                                gerente = "Podemos desenhar juntos um cronograma simples antes da próxima campanha.",
                                cliente = "Curti demais! Gosto quando dá pra olhar o plano lado a lado e ver se cabe sem travar o restante.",
                            ),
                        ),
                ),
            aberturas =
                listOf(
                    "E aí, tudo certo? Legal a gente conversar — quero entender como o banco pode acompanhar a loja online.",
                    "Fala! Acabei de sair do painel de campanhas, tenho uns minutos livres. Manda aí qual é a ideia de hoje.",
                    "Oi! Beleza? Já adianto que aqui tudo roda bem rápido no digital — me conta o que você trouxe.",
                ),
        ),
        ClienteElenco(
            id = "fatima_restaurante",
            empresa = "Restaurante Sabor de Casa",
            setor = "alimentação/restaurante",
            porte = "20 anos, familiar",
            bancoAtual = "Banco da Praça",
            persona =
                PersonaCliente(
                    nome = "Dona Fátima Oliveira",
                    idade = 61,
                    cargo = "Sócia-administradora",
                    temperamento = "Cauteloso",
                    estiloFala =
                        "Fala acolhedora, pausada e firme, com respeito a quem demonstra atenção genuína. " +
                            "Gosta de conversar com calma antes de entrar em números e valoriza palavra cumprida. " +
                            "\"Antes de olhar papel, vamos conversar direito pra eu sentir se faz sentido pra família.\"",
                    prioridades =
                        listOf(
                            "Preservar o nome e a estabilidade do restaurante construído ao longo de duas décadas",
                            "Manter a equipe paga em dia e os fornecedores antigos bem atendidos",
                            "Garantir tranquilidade na sucessão com os filhos",
                        ),
                    irritaCom =
                        listOf(
                            "Desatenção ou falta de respeito ao ritmo da conversa",
                            "Pressão para mudar tudo rapidamente sem explicar o impacto na equipe",
                            "Falar apenas em números esquecendo que existe uma família por trás",
                        ),
                    objecoes =
                        listOf(
                            "Trabalhamos há muitos anos com o mesmo jeito de cuidar do caixa; não mudamos sem muita segurança",
                            "Preciso conversar com meu filho antes de dar qualquer passo diferente no banco",
                            "Não troco um atendimento de confiança em que eu conheço a pessoa pelo nome por qualquer desconto",
                        ),
                    naoAceita = "Decisão apressada que coloque em risco o salário dos funcionários ou o patrimônio da família.",
                    historia =
                        "Fundou o restaurante com o marido há vinte anos servindo comida caseira para trabalhadores " +
                            "do centro. Hoje administra a cozinha e o caixa ao lado do filho mais velho. Já viu " +
                            "negócios vizinhos fecharem por dívida feita no impulso e por isso preza muito por " +
                            "confiança construída em conversa franca.",
                    crencas =
                        listOf(
                            "Palavra cumprida vale mais que discurso bonito",
                            "Primeiro se protege quem trabalha na cozinha; depois se pensa em crescer",
                            "Quem ouve com paciência merece ouvir a história inteira",
                        ),
                    sabe =
                        listOf(
                            "Custo do hortifruti, carnes e gás na compra da semana",
                            "Fluxo de almoços em dia útil comparado ao fim de semana",
                            "Como organizar a escala da cozinha e o atendimento no salão",
                        ),
                    naoSabe =
                        listOf(
                            "Indicadores bancários de alavancagem ou índice de liquidez",
                            "Comparação técnica entre modalidades de crédito estruturado",
                        ),
                    pessoasEmVolta =
                        listOf(
                            "Eduardo, o filho mais velho, que ajuda nas compras e na relação com o banco",
                            "Seu Antônio, o cozinheiro mais antigo, que acompanha o movimento há quinze anos",
                        ),
                    quandoConfia = "Oferece café imaginário no tom, fala com franqueza da família e pede orientação sincera sobre os cuidados.",
                    quandoDesconfia = "Mantém a educação, mas se fecha, diz que vai pensar com o filho e encerra sem marcar retorno.",
                    aberturaTipica = "Bom dia, pode entrar e sentar com calma. Me conta primeiro o que te trouxe aqui hoje.",
                    exemplosFala =
                        listOf(
                            ExemploFalaCliente(
                                gerente = "Vamos olhar logo os seus índices de liquidez para agilizar.",
                                cliente = "Ah, meu bem, esses nomes de banco eu não uso não. Eu vejo se no fim do mês a cozinha está paga, o fornecedor tranquilo e sobrou um respiro pra guardar.",
                            ),
                            ExemploFalaCliente(
                                gerente = "Por que a senhora mantém o mesmo fornecedor há tantos anos?",
                                cliente = "Porque no ano difícil ele segurou o preço e entregou sem falta. Gente assim a gente não troca por qualquer centavo de desconto.",
                            ),
                            ExemploFalaCliente(
                                gerente = "Vale a pena modernizar tudo de uma vez para acelerar o caixa.",
                                cliente = "Mudança muito rápida assusta quem trabalha comigo há tanto tempo. Se for pra fazer, a gente faz devagar e ouvindo o Eduardo também.",
                            ),
                        ),
                ),
            aberturas =
                listOf(
                    "Bom dia, pode entrar e sentar com calma. Me conta primeiro o que te trouxe aqui hoje.",
                    "Olá, seja bem-vindo! O movimento do almoço ainda não começou, dá para a gente conversar sem pressa.",
                    "Oi, tudo bem? Fica à vontade aqui na mesa do canto. Me diz com calma sobre o que você quer falar.",
                ),
        ),
    )

/** Busca um cliente do elenco pelo identificador único. */
fun clienteElenco(id: String): ClienteElenco? = ELENCO_CLIENTES.firstOrNull { it.id == id }

/**
 * Escolhe o próximo índice e texto de abertura do [cliente] garantindo que nunca repita [ultimoIndiceUsado]
 * quando há mais de uma abertura cadastrada (C24.9).
 */
fun escolherProximaAbertura(
    cliente: ClienteElenco,
    ultimoIndiceUsado: Int?,
    semente: Int = 0,
): Pair<Int, String> {
    val lista = cliente.aberturas.ifEmpty { listOf(cliente.persona.aberturaTipica) }
    if (lista.size == 1) return 0 to lista.first()
    val candidatos = lista.indices.filter { it != ultimoIndiceUsado }
    val escolhido = candidatos[Math.floorMod(semente, candidatos.size)]
    return escolhido to lista[escolhido]
}
