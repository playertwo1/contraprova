# C21 — Laboratório de estratégias e regressões de IA

[Índice](../APP.md) · [Auditoria do Arena](../../reviews/AUDITORIA-NEGOTIATION-ARENA.md) · [Guia visual](../../../design/jornada/README.md)

**Em andamento · CP21 aberto** — Ampliar o laboratório de C6A. Aplicar a base de regressões já em C6. Comparações avançadas usam C12, C18 e C19 quando disponíveis.

Detectar pioras na negociação e na explicação das notas antes de alterar modelos ou prompts.

**Referência** — RedeDeSegurancaTest, CalibracaoE2eTest, content/conversas_modelo e laboratório Kotlin existente.

## Percurso e entregas

- [ ] **C21.1 · Entrada** — Área de diagnóstico separada do treino → escolher conjunto, versão de referência e candidata → revisar custo → executar → abrir divergências. Primeira entrega pode ser executada nos testes locais. Em 24/12/2026 entrou no app, em Ajustes → Laboratório de IA, só com respostas simuladas e sem login: escolha dos pares, versão candidata, custo, execução e divergências por critério. Em 31/12/2026 entrou a escolha da versão de referência (impedindo comparar versões iguais). Faltam a execução com IA real autorizada e o aceite visual do autor.
- [x] **C21.2 · Primeira entrega** — Adicionar pares fictícios bom/fraco do mesmo cenário, variando só uma fala. Cobrir pergunta genérica e específica, objeção, promessa indevida, encerramento, devolutiva e concessão sem contrapartida.
- [ ] **C21.3 · Ampliação** — Validar deterministicamente estrutura, IDs, autoria, origem, revelações e limites antes de julgar qualidade. Comparar por critério com observações humanas cegas. Exibir esperado, obtido e turno que explica a diferença. Em 24/12/2026 a validação e o relatório de divergências dos pares entraram nos testes locais (`DivergenciaPares`), com IA simulada. O turno só aparece se a avaliação o citou. Em 31/12/2026 a observação humana cega e a comparação de concordância ("Você e a IA") entraram na tela do Laboratório com IA simulada, ocultando a escolha da IA nos pares não observados e preservando o bloqueio após revelação. Faltam as observações humanas reais do autor e chamadas reais autorizadas.

- [ ] **C21.6 · Personalidade** — Mesma pergunta para os 6 clientes, e a mesma conversa de 12 falas repetida com um deles. Uma IA avaliadora aponta, com citação, quebra de personagem, contradição e fala artificial. Ela só roda no laboratório e com chamada real autorizada. Serve à [C28](C28-PERSONALIDADE.md); o aceite final é do autor.

## Estado local e recuperação

- [x] **C21.4** — Fixar cenário, versão, modelo, rubrica e parâmetros disponíveis. Separar execução simulada de chamada real autorizada. Não misturar experimentos com treino, agenda, histórico oficial ou D9. Manter amostra reservada fora do ajuste. Em 24/12/2026 entrou nos testes locais: cada tentativa guarda rubrica, parâmetros, reserva e a impressão do cenário; chamada real exige autorização registrada; um cenário não pode estar no ajuste e na reserva, nem mudar de conteúdo mantendo o id; `compararVersoes` marca como incompleta a comparação entre condições diferentes. `IsolamentoLaboratorioTest` impede o laboratório de usar a gravação do app. Ainda não foi usado com IA real, e a escolha dos cenários reservados está aberta.
- [x] **C21.5** — Se um provedor falhar, marcar execução incompleta. Permitir repetir o caso sem apagar a execução original. Não promover candidato com vazamento, evidência inventada exibida ou violação de contrato, mesmo se a média subir. Em 23/12/2026 a decisão entrou nos testes locais (`compararVersoes`): recusa por violação ou média menor e marca como incompleta a execução com falha do provedor, cenário faltando ou número de notas diferente. O registro (`RegistroExecucoes`, também só nos testes locais) guarda cada tentativa em arquivo próprio, com cenário, versão, modelo, notas e modo simulado ou real. Só repete cenário cujo provedor falhou, sem alterar a tentativa original. Ainda não foi usado com IA real.

## Aceite CP21

- [ ] Rodar o par com provedor falso em CI, injetar regressão e verificar falha (feito em `ParesNegociacaoTest`, com IA simulada). Medir dispersão em chamadas reais separadas quando autorizadas. Registrar custo, tempo, diferenças e decisão humana de manter ou reverter.
- [ ] Aplicar as cinco rodadas do guia visual em cada tela. Testar tema claro e OLED, TalkBack, fonte 200%, interrupção e retorno. Documentar o que exige aparelho ou provedor real.
- [ ] Registrar em docs/reviews/C21.md versão, dados fictícios, esperado, observado, evidências e decisão do autor. Aceite humano pendente.
