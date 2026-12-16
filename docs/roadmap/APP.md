# Contraprova · Plano de produto Android

**16/12/2026** · Prévia v0.3.5. A main inclui também a guarda de ações do dossiê (5311d22). [Estado e verificações](../../STATE.md).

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
| C6B | Preservar revisões e isolar o ciclo real. | Revalidar CP6A | Planejada | [C6B — Progresso](app/C6B-PROGRESSO.md) |
| C6 | Personagens, casos e contraprova foram conferidos pelo autor e estão bons para virar hábito. (pré-mortem) | CP6 | Não iniciada | [C6 — Calibração](app/C6-CALIBRACAO.md) |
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
| C10 | Levar a conversa ao parecer com origem verificável para cada evidência. | CP10 | Planejada | [Atendimento completo](app/C10-ATENDIMENTO.md) |
| C11 | Defender uma decisão fictícia sob perspectivas diferentes e identificar o que ainda exige comprovação. | CP11 | Planejada | [Comitê de crédito virtual](app/C11-COMITE.md) |
| C12 | Experimentar outra abordagem e observar que informação ela permitiu obter. | CP12 | Planejada | [Replay com caminhos alternativos](app/C12-REPLAY.md) |
| C13 | Transformar um padrão de dificuldade em uma pergunta praticável com exemplos do próprio histórico fictício. | CP13 | Planejada | [Biblioteca de erros pessoais](app/C13-BIBLIOTECA.md) |
| C14 | Revisitar uma empresa e separar a qualidade do raciocínio original do desfecho posterior. | CP14 | Planejada | [Evolução temporal das empresas](app/C14-EVOLUCAO.md) |
| C15 | Organizar a semana pelo tempo disponível e pelas competências que mais precisam de prática. | CP15 | Planejada | [Plano individual de desenvolvimento](app/C15-PLANO.md) |
| C16 | Ajustar o intervalo de revisão à dificuldade observada sem sobrecarregar a semana. | CP16 | Planejada | [Revisão adaptativa avançada](app/C16-RETENCAO.md) |

## Regras da etapa
- Até CP8, checkpoints em ordem (C4 pode andar junto com C2–C3). Depois, seguir as dependências acima, cada um com aprovação do autor.
- Conteúdo sempre fictício; chave de API só no Android Keystore.
- O Negotiation Arena fica congelado como está; dele só se copiam peças, sem editar aquele repositório (D14).
- Commit do marco direto na `main`; push só quando o autor pedir.
