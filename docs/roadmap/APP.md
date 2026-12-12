# Etapa: App Contraprova (Android)

**Estado:** v0.2.0 publicada para testes. C6A implementada em código; aceite CP6A pendente no aparelho. C0.7 e aceites CP1–CP5 pendentes no aparelho. Atualizado em 12/12/2026.

**Objetivo:** um app Android novo, neste repositório, com os modos Análise e Conversa sobre casos gerados por IA, rodando sozinho no celular; depois de 1 mês, as 4 metas da D9.

**Decisões:** [questionário D1–D15](../questionario/2026-12-08-contraprova.md) e [auditoria aprovada em 12/12](app/C6A-CONFIABILIDADE-TREINAMENTO.md). **Princípio:** preservar o treino e conferir a qualidade do feedback antes da calibração humana.

Este arquivo é só um índice. Para trabalhar numa fase, leia apenas o documento dela.

| Fase | Resultado | Checkpoint | Estado | Documento |
|---|---|---|---|---|
| C0 | App Android com dados locais, login ChatGPT e chave de API alternativa. | CP0 | Concluída (C0.7 adiada) | [C0 — Fundação](app/C0-FUNDACAO.md) |
| C1 | O app gera um caso com empresa fictícia e dossiê coerente, pronto para os dois modos. | CP1 | Código pronto (aceite no aparelho pendente) | [C1 — Caso e dossiê](app/C1-CASO-DOSSIE.md) |
| C2 | O autor investiga o caso, registra hipóteses e decide, sem perder nada ao sair do app. | CP2 | Código pronto (aceite no aparelho pendente) | [C2 — Investigação e decisão](app/C2-INVESTIGACAO-DECISAO.md) |
| C3 | Depois da decisão, a IA defende o lado oposto e revela um fato novo; o autor sustenta ou revisa e recebe nota de 100 pontos com evidência. | CP3 | Código pronto (aceite no aparelho pendente) | [C3 — Contraprova e nota](app/C3-CONTRAPROVA-NOTA.md) |
| C4 | O mesmo caso pode ser treinado como conversa com o cliente virtual, avaliada por 6 critérios com citação das mensagens. | CP4 | Código pronto (aceite no aparelho pendente) | [C4 — Conversa](app/C4-CONVERSA.md) |
| C5 | O autor vê o que esqueceu neste caso e ao longo do tempo, a meta da semana e o diário de uso real. | CP5 | Código pronto (aceite no aparelho pendente) | [C5 — Pontos cegos e progresso](app/C5-PONTOS-CEGOS-PROGRESSO.md) |
| C6A | Sessões e backups preservados, avaliação verificável, métricas D9 e treino adaptativo. | CP6A | Código pronto, aceite pendente | [C6A — Confiabilidade e treinamento adaptativo](app/C6A-CONFIABILIDADE-TREINAMENTO.md) |
| C6 | Personagens, casos e contraprova foram conferidos pelo autor e estão bons para virar hábito. (pré-mortem) | CP6 | Não iniciada | [C6 — Calibração](app/C6-CALIBRACAO.md) |
| C7 | O app segue as telas de referência nos dois temas, trata os erros previstos, passa na revisão de acessibilidade e sai como v1.0.0. | CP7 | Em andamento | [C7 — Acabamento e release](app/C7-ACABAMENTO-RELEASE.md) |
| C8 | 1 mês de uso medido contra as metas e triagem do que doeu. | CP8 | Não iniciada | [C8 — Uso real](app/C8-USO-REAL.md) |
| C9 | Gemini disponível como segundo provedor de IA, por papel. | CP9 | Condicional a CP8 | [C9 — Gemini](app/C9-GEMINI.md) |

## Regras da etapa
- Checkpoints em ordem (a C4 pode andar junto com C2–C3), cada um com aprovação do autor.
- Conteúdo sempre fictício; chave de API só no Android Keystore.
- O Negotiation Arena fica congelado como está; dele só se copiam peças, sem editar aquele repositório (D14).
- Commit do marco direto na `main`; push só quando o autor pedir.
