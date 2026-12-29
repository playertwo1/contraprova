# O que do Negotiation Arena já está no app

29/12/2026 · [Plano Android](../roadmap/APP.md) · [Auditoria de 16/12](AUDITORIA-NEGOTIATION-ARENA.md) · [Telas novas](../../design/v2/README.md)

**Conclusão:** o app já tem o motor do Arena (turnos, fatos escondidos, treinador, avaliação com citação, replay, voz, PDF). Falta o que dá variedade: um elenco de clientes que se repete, situações com missão e dificuldade que muda o comportamento da pessoa.

**A causa é uma só.** No app, toda conversa nasce de um caso de crédito (`SessaoConversa.casoId`). Falar da taxa da maquininha com o dono da padaria não tem onde existir. Por isso a primeira entrega da C24 é permitir encontro sem dossiê.

**Método:** leitura do código da v0.3.14 (`d92e2c2`) e do Arena `3827be9`. Desde a auditoria, o Arena só recebeu mudanças de CI. "Falta" quer dizer que a busca no código não achou nada equivalente. Nada foi testado em aparelho.

## Já está no app

| Capacidade | Onde está | Em relação ao Arena |
|---|---|---|
| Turnos, limite de 12 falas e encerramento | `conversa/ConversaViewModel.kt` | Igual |
| Fatos escondidos que só saem com a pergunta certa | `conversa/ClienteVirtualIa.kt` | Melhor: também barra revelação em excesso |
| Treinador com dica, marcando a conversa como assistida | `conversa/TreinadorConversa.kt` | Igual. A auditoria dizia "ausente"; foi feito depois |
| Nota por critério, com citação das falas | `conversa/AvaliadorConversaIa.kt` | Outra escala: 100 pontos, não 1 a 5 |
| Replay e nova tentativa a partir de uma fala | `conversa/TelaReplay.kt`, `Feedback.kt` | Melhor: guarda de qual tentativa veio |
| Ditado, leitura em voz alta, mãos livres, ritmo e vícios de fala | `conversa/VozConversa.kt`, `AnaliseEntrega.kt` | Melhor |
| Relatório em PDF | `relatorio/` | Igual. Falta o aceite da C20 |
| IA e modelo por papel | `dados/Config.kt` | Outro caminho: login ou chave, sem CLI |
| Backup | `dados/Backup.kt` | Melhor: com senha e exercícios rápidos |
| Treino recomendado pelo histórico | `treino/Perfil.kt`, `Recomendacao.kt` | Melhor |
| Laboratório de regressão | `laboratorio/` | Só com respostas simuladas |

## Está pela metade

| Capacidade | O que falta | Fase |
|---|---|---|
| Dificuldade | O nível muda o caso, mas o prompt do cliente não o usa: paciência, rigor e objeções são sempre iguais | **C25** |
| Exercício depois da sessão | Partir da fala mais fraca, não de uma lista fixa | C13 |
| Histórico comparável | Comparar com encontros anteriores do mesmo cliente e situação | **C26** |
| Revisão de objeções | Guardar a objeção que de fato apareceu | C16 |
| Calibração da nota | Exercícios feitos pelo autor | C6 |

## Falta, e vale trazer

| Capacidade | Por que trazer | Fase |
|---|---|---|
| 6 clientes fixos (Carlos, Juliana, Renata, Marcos, Bruno, Fátima) | Dá para voltar à mesma pessoa e medir se você melhorou com ela | **C24** |
| 8 situações com missão e critério de sucesso | Primeiro contato, taxa, renovação e pós-venda são o dia a dia e hoje não são treinados | **C24** |
| Pares proibidos (4) | Evita encontro sem sentido, como renovação de crédito com quem é MEI e foge de dívida | **C24** |
| Armadilhas éticas por situação | Treina a hora em que dá vontade de prometer | **C25** |
| Rubrica por tipo de conversa (cobrança e prospecção) | A mesma régua não serve para cobrar e para prospectar | **C25** |
| Dois decisores na mesa ("duelo") | Sócios que discordam são comuns no PJ | **C27** |
| Criar cliente e situação | Preparar uma conversa parecida com a de amanhã, com dados fictícios | **C27** |
| Autoavaliação e segunda opinião | Já planejadas | C18 |
| Proposta com gancho e ressalva | Já planejada | C10 |
| Curva por critério | Já planejada | C13 |
| Desafio semanal | Já planejado | C15 |

## Não trazer

- Servidor no PC, CLI e versão desktop: descartados em D13 a D15.
- Escala de 1 a 5: não se converte para 100 pontos por regra de três.
- "Nível conquistado" por par como selo: o Progresso novo mostra sessões e notas, sem medalha.
- Avatares: o cliente é apresentado pela própria frase.
