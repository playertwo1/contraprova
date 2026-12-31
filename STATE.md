# Estado em 30/12/2026

[Roadmap](docs/roadmap/APP.md) · [Fase C23](docs/roadmap/app/C23-TELAS.md) · [Resultados da C23](docs/reviews/C23.md) · [Fase C28](docs/roadmap/app/C28-PERSONALIDADE.md)

- **Base** — `main` com a v0.3.14 (`versionCode` 17), linguagem "Duas tintas" (C22) e todas as telas redesenhadas + marca a lápis nos números (C23.1–C23.8), mesclada com `origin/main` (PRs #81–#83). A C22 espera medição em aparelho físico (C22.6) e a C23 espera aceite visual e rodada instrumentada integral. Próxima fase em execução: [C28](docs/roadmap/app/C28-PERSONALIDADE.md) (clientes com personalidade), seguida de C24, C25 e só então C6, C7 e C8.
- **Verificação** — Em 30/12: `ktlintCheck`, `:app:lintDebug`, **867 testes unitários (0 falhas)** e os dois APKs (`assembleDebug` e `assembleDebugAndroidTest`): PASS. Instrumentados no emulador API 36: rodada parcial (`contraprova.dados` 21/21, `TelaContaComposeTest`, `EstadosTelaComposeTest` e `dossie200` PASS após corrigir `SideEffect` → `DisposableEffect` no `ContraprovaTema`); emulador encerrou durante a execução completa em bloco ([resultados C23](docs/reviews/C23.md)). Voz real, TalkBack, IA real e aparelho físico: NOT_RUN.
- **Falha intermitente aberta** — `PercursoConversaTest.repetirPeloReplay…`: a fala é enviada e contada, mas às vezes a lista não rola até a resposta. Repetida isolada, passou 6 de 6. O código da rolagem não mudou.
- **Aparelho físico** — o pacote de teste `contraprova.android.teste` pode ainda estar instalado no Galaxy SM-S938B; falta conferir e remover.
- **Laboratório (C21)** — C21.1 no app, em Ajustes → Laboratório de IA, só com respostas simuladas. C21.2, C21.4 e C21.5 prontas e C21.3 parcial nos testes locais. Faltam o aceite visual, as observações humanas cegas, a escolha dos cenários reservados e chamadas reais autorizadas.
- **Em aberto** — aceites da C6A no aparelho ([evidências](docs/reviews/C6A.md)), C0.7 com login e chamada real, CP1–CP5, CP6A e decisão sobre acesso ao histórico após logout. C7.1–C7.4 em código, validação visual e acessibilidade pendentes.
- **Depois** — C6 com o autor, CP7 e aprovação para v1.0.0, quatro semanas de C8 e expansão C10–C21. Gemini segue condicional.

## Planejamento de 16/12/2026

A [auditoria do Negotiation Arena](docs/reviews/AUDITORIA-NEGOTIATION-ARENA.md) mapeou 28 capacidades por inspeção. B6, devolutiva em C10 e C17–C21 entraram no planejamento. As doze expansões estão no [índice](docs/roadmap/APP.md). As [12 telas conceituais](design/jornada/README.md) aguardam avaliação visual. Nenhuma nova fase foi implementada nesta revisão.

## Histórico de implementação em 12/12/2026
- **Implementado** · Login ChatGPT (D15), chave de API alternativa, Responses por papel, aviso de cota, Room e backup. Casos 70/30 com validação e até três tentativas, dossiê e marcação de caso fraco. Análise com contraprova e nota de 100. Conversa com persona, 12 falas, seis critérios e replay. Mapa com catálogo fixo, recorrência em 3 de 10 casos novos, revisões 1/3/7 dias, diário, histórico e navegação inferior. O painel usa períodos diferentes e ainda não comprova o CP8.
- **C6A em código (12/12/2026)** · As oito subfases da [C6A](docs/roadmap/app/C6A-CONFIABILIDADE-TREINAMENTO.md) estão implementadas na `main`: sessões restauradas por ID, backup v3 validado e transacional (Room v3), avaliação por riscos pertinentes, 12 casos de referência, laboratório de IA com 16 cenários, ciclo D9 persistido, treino adaptativo, exercícios rápidos, feedback navegável e revisão ativa. 273 testes unitários e 21 instrumentados (emulador API 36) passam; CI roda a cada push.
