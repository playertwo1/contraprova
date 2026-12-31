# Contraprova · Plano de produto Android

**16/12/2026** · Prévia v0.3.8. A main inclui também a guarda de ações do dossiê (5311d22). [Estado e verificações](../../STATE.md).

Treinar o atendimento PJ do primeiro contato à defesa do parecer e acompanhar o que o gerente aprendeu em casos inéditos. [Guia de UX e 12 telas](../../design/jornada/README.md).

**Decisões:** [questionário D1–D15](../questionario/2026-12-08-contraprova.md) e [auditoria aprovada em 12/12](app/C6A-CONFIABILIDADE-TREINAMENTO.md). **Princípio:** preservar o treino e conferir a qualidade do feedback antes da calibração humana.

## Ordem de execução proposta

- **Correções** — [C6B](app/C6B-PROGRESSO.md) detalha os defeitos, testes e referências externas. Pode avançar em paralelo aos aceites antigos. Repetir os fluxos afetados na candidata corrigida.
- **Validação** — C0.7 → CP1–CP5 → CP6A. Guardar versão, aparelho e resultado por fluxo. C6B complementa CP6A e preserva as decisões D1–D15.
- **Calibração e lançamento** — CP6 → CP7. O acabamento pode continuar enquanto os aceites estão abertos.
- **Uso real** — CP8 mede D9 e orienta a execução das expansões. Gemini permanece opcional.

## Fases e evidências

| Fase | Resultado | Checkpoint | Estado | Documento |
|---|---|---|---|---|
| C0 | App Android com dados locais, login ChatGPT e chave de API alternativa. | CP0 | Concluída (C0.7 adiada) | [C0 — Fundação](app/C0-FUNDACAO.md) |
| C1 | O app gera um caso com empresa fictícia e dossiê coerente, pronto para os dois modos. | CP1 | Código pronto (aceite no aparelho pendente) | [C1 — Caso e dossiê](app/C1-CASO-DOSSIE.md) |
| C2 | O autor investiga o caso, registra hipóteses e decide, sem perder nada ao sair do app. | CP2 | Código pronto (aceite no aparelho pendente) | [C2 — Investigação e decisão](app/C2-INVESTIGACAO-DECISAO.md) |
| C3 | Depois da decisão, a IA defende o lado oposto e revela um fato novo; o autor sustenta ou revisa e recebe nota de 100 pontos com evidência. | CP3 | Código pronto (aceite no aparelho pendente) | [C3 — Contraprova e nota](app/C3-CONTRAPROVA-NOTA.md) |
| C4 | O mesmo caso pode ser treinado como conversa com o cliente virtual, avaliada por 6 critérios com citação das mensagens. | CP4 | Código pronto (aceite no aparelho pendente) | [C4 — Conversa](app/C4-CONVERSA.md) |
| C5 | O autor vê o que esqueceu neste caso e ao longo do tempo, a meta da semana e o diário de uso real. | CP5 | Código pronto (aceite no aparelho pendente) | [C5 — Pontos cegos e progresso](app/C5-PONTOS-CEGOS-PROGRESSO.md) |
| C6A | Sessões e backups preservados, avaliação verificável, métricas D9 e treino adaptativo. | CP6A | Código pronto, aceite pendente | [C6A — Confiabilidade e treinamento adaptativo](app/C6A-CONFIABILIDADE-TREINAMENTO.md) |
| C6B | Preservar revisões e isolar o ciclo real. | Revalidar CP6A | Código pronto (aceite no aparelho pendente) | [C6B — Progresso](app/C6B-PROGRESSO.md) |
| C6 | Personagens, casos e contraprova foram conferidos pelo autor e estão bons para virar hábito. (pré-mortem) | CP6 | Em andamento (ferramentas no app; notas do autor pendentes) | [C6 — Calibração](app/C6-CALIBRACAO.md) |
| C7 | O app segue as telas de referência nos dois temas, trata os erros previstos, passa na revisão de acessibilidade e sai como v1.0.0. | CP7 | Em andamento | [C7 — Acabamento e release](app/C7-ACABAMENTO-RELEASE.md) |
| C8 | 1 mês de uso medido contra as metas e triagem do que doeu. | CP8 | Não iniciada | [C8 — Uso real](app/C8-USO-REAL.md) |
| C9 | Gemini disponível como segundo provedor de IA, por papel. | CP9 | Condicional a CP8 | [C9 — Gemini](app/C9-GEMINI.md) |

## Expansão após CP8

A inclusão das sete fases foi aprovada para planejamento em 16/12/2026. Os respectivos aceites continuam abertos. A ordem abaixo define dependências, sem previsão de datas.

- **Atendimento** — C10 abre a jornada integrada. C11 e C12 podem avançar independentemente depois dela.
- **Aprendizado** — C13 pode começar após CP8 sem esperar o comitê. C14 retoma decisões de C10. C15 usa C13 e só oferece atividades já disponíveis. C16 depende de C13, C15 e amostra suficiente.
- **Provedores** — C9 é uma trilha independente. Nenhuma expansão exige Gemini.

| Fase | Resultado | Checkpoint | Estado | Documento |
|---|---|---|---|---|
| C10 | Atender, fundamentar o parecer, responder à contraprova e voltar ao cliente. | CP10 | Planejada | [Atendimento completo](app/C10-ATENDIMENTO.md) |
| C11 | Defender uma decisão fictícia sob perspectivas diferentes e identificar o que ainda exige comprovação. | CP11 | Planejada | [Comitê de crédito virtual](app/C11-COMITE.md) |
| C12 | Experimentar outra abordagem e observar que informação ela permitiu obter. | CP12 | Planejada | [Replay com caminhos alternativos](app/C12-REPLAY.md) |
| C13 | Transformar um padrão de dificuldade em uma pergunta praticável com exemplos do próprio histórico fictício. | CP13 | Planejada | [Biblioteca de erros pessoais](app/C13-BIBLIOTECA.md) |
| C14 | Revisitar uma empresa e separar a qualidade do raciocínio original do desfecho posterior. | CP14 | Planejada | [Evolução temporal das empresas](app/C14-EVOLUCAO.md) |
| C15 | Organizar a semana pelo tempo disponível e pelas competências que mais precisam de prática. | CP15 | Planejada | [Plano individual de desenvolvimento](app/C15-PLANO.md) |
| C16 | Ajustar o intervalo de revisão à dificuldade observada sem sobrecarregar a semana. | CP16 | Planejada | [Revisão adaptativa avançada](app/C16-RETENCAO.md) |

## Negociação e capacidades complementares

[Auditoria e matriz de migração](../reviews/AUDITORIA-NEGOTIATION-ARENA.md). C4 inclui feedback com fonte. C6B inclui B6. C10 termina com a devolutiva ao cliente. C12 preserva repetição simples. C13 recupera comparações por persona. C15 e C16 incluem desafio semanal e revisão de objeções.

**Sequência** — Usar as regressões de C21 em C6. Para o produto, priorizar C10 e C19 após CP8. C17 depende do fluxo por texto, C18 da calibração e C20 de dados confiáveis. A interface avançada de C21 reaproveita os módulos disponíveis. O número da fase não estabelece dependência linear.

| Fase | Resultado | Checkpoint | Estado | Documento |
|---|---|---|---|---|
| C17 | Conversar com as mãos livres ou ditar uma resposta e revisá-la antes do envio. A mesma transcrição alimenta o replay. | CP17 | Em andamento | [Atendimento por voz](app/C17-VOZ.md) |
| C18 | Entender onde o gerente e dois avaliadores discordam sem substituir a avaliação oficial. | CP18 | Planejada | [Autoavaliação e duas avaliações independentes](app/C18-AVALIADORES.md) |
| C19 | Treinar a mesma competência com personagens, interesses e níveis de resistência distintos. | CP19 | Treinador em código; o restante passou para C24, C25 e C27 | [Biblioteca de cenários e modo treinador](app/C19-CENARIOS.md) |
| C20 | Guardar uma avaliação ou um resumo de desenvolvimento em arquivo legível, sob controle do usuário. | CP20 | Em código (aceite no aparelho pendente) | [Relatórios individuais em PDF](app/C20-RELATORIOS.md) |
| C21 | Detectar pioras na negociação e na explicação das notas antes de alterar modelos ou prompts. | CP21 | Em andamento | [Laboratório de estratégias e regressões de IA](app/C21-LABORATORIO.md) |

## Interface nova e clientes · proposta de 29/12/2026

Aprovada pelo autor em 29/12/2026: telas e direção, ordem, Clientes na barra no lugar de Ajustes e encontro contando como sessão da semana, fora do indicador de pontos cegos. [Telas, mapa e animações](../../design/v2/README.md) · [O que do Arena já está no app](../reviews/ARENA-NO-APP-2026-12-29.md).

**Sequência aprovada** — C22 → C23 → C28 → C24 → C25 antes de C6, C7 e C8. Assim a calibração, a v1.0.0 e o mês de uso real medem o app que vai ficar. C26 e C27 depois de CP8.

**C28 incluída** — [C28](app/C28-PERSONALIDADE.md) entre C23 e C24, a partir do [estudo de personalidade](../reviews/PERSONALIDADE-CLIENTES-2026-12-29.md) pedido pelo autor em 29/12/2026. Fazer antes da C24 evita escrever os 6 clientes duas vezes. Posição aprovada pelo autor em 29/12/2026.

| Fase | Resultado | Checkpoint | Estado | Documento |
|---|---|---|---|---|
| C22 | Cor, letra, componentes e movimento próprios, sem mudar o que cada tela faz. | CP22 | Em código (medição no aparelho e aceite pendentes) | [Linguagem visual](app/C22-LINGUAGEM.md) |
| C23 | Todas as telas redesenhadas, da abertura aos erros. | CP23 | Em código (aceite visual e rodada completa em aparelho pendentes) | [Telas redesenhadas](app/C23-TELAS.md) |
| C28 | Cada cliente tem história, limites e jeito próprios, e reage ao que o gerente fez. | CP28 | Em código (aceite com IA real e teste cego pendentes) | [Clientes com personalidade](app/C28-PERSONALIDADE.md) |
| C24 | Conversar com possíveis clientes fixos, em situações com missão, sem gerar caso. | CP24 | Em código (aceite manual com IA real pendente) | [Clientes e encontros](app/C24-CLIENTES.md) |
| C25 | O nível muda o cliente, e cada tipo de conversa tem sua régua. | CP25 | Em código (aceite com IA real pendente) | [Dificuldade e rubricas](app/C25-DIFICULDADE.md) |
| C26 | O cliente lembra de você e dá para comparar encontros. | CP26 | Condicional a CP8 | [Caderno do cliente](app/C26-CADERNO.md) |
| C27 | Dois decisores na mesa e clientes criados pelo autor. | CP27 | Condicional a CP8 | [Mesa e autoria](app/C27-MESA-AUTORIA.md) |

## Regras da etapa
- Até CP8, checkpoints em ordem (C4 pode andar junto com C2–C3), com C22 a C25 e C28 antes de C6. Depois, seguir as dependências acima, cada um com aprovação do autor.
- Conteúdo sempre fictício; chave de API só no Android Keystore.
- O Negotiation Arena fica congelado como está; dele só se copiam peças, sem editar aquele repositório (D14).
- Commit do marco direto na `main`; push só quando o autor pedir.
