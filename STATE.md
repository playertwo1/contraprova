# Estado em 24/12/2026

[Roadmap](docs/roadmap/APP.md) · [Fase C6B](docs/roadmap/app/C6B-PROGRESSO.md) · [Resultados da C6B](docs/reviews/C6B.md)

- **Base** — `main` com a 0.3.9 preparada (`versionCode` 12, notas em `docs/releases/v0.3.9.md`), aguardando autorização para publicar a tag e a release. A v0.3.8 (`8a8b66e`) segue como última versão publicada e traz a consolidação dos PRs #31–#36 (#37: revisão, IA, voz, acessibilidade, exportação em PDF da C20 e arquivos de sessão no Room) e preparação da 0.3.8 (#39). O conteúdo do #37 passou nos testes, mas não teve revisão de código à parte. Aceite CP6A pendente.
- **Verificação** — Com a tela da C21.1: ktlint, lint, 600 testes unitários e os dois APKs: PASS. Instrumentados no emulador API 36: OK (183 tests), sendo 182 executados e 1 pulado de propósito (`SementeRetomadaTest`, ferramenta manual). O CI só compila os instrumentados. Aparelho físico, voz real, TalkBack e IA real: NOT_RUN.
- **Falha intermitente aberta** — `PercursoConversaTest.repetirPeloReplay…` falhou em 1 de 5 execuções em 24/12/2026: depois de "Enviar", a resposta simulada não apareceu em 20 s. Causa desconhecida (toque perdido ou lista que não rolou). O teste agora mostra a tela no momento da falha.
- **Laboratório (C21)** — C21.1 no app, em Ajustes → Laboratório de IA, só com respostas simuladas. C21.2, C21.4 e C21.5 prontas e C21.3 parcial nos testes locais. Faltam o aceite visual, as observações humanas cegas, a escolha dos cenários reservados e chamadas reais autorizadas.
- **Em aberto** — aceites da C6A no aparelho ([evidências](docs/reviews/C6A.md)), C0.7 com login e chamada real, CP1–CP5, CP6A e decisão sobre acesso ao histórico após logout. C7.1–C7.4 em código, validação visual e acessibilidade pendentes.
- **Depois** — C6 com o autor, CP7 e aprovação para v1.0.0, quatro semanas de C8 e expansão C10–C21. Gemini segue condicional.

## Planejamento de 16/12/2026

A [auditoria do Negotiation Arena](docs/reviews/AUDITORIA-NEGOTIATION-ARENA.md) mapeou 28 capacidades por inspeção. B6, devolutiva em C10 e C17–C21 entraram no planejamento. As doze expansões estão no [índice](docs/roadmap/APP.md). As [12 telas conceituais](design/jornada/README.md) aguardam avaliação visual. Nenhuma nova fase foi implementada nesta revisão.

## Histórico de implementação em 12/12/2026
- **Implementado** · Login ChatGPT (D15), chave de API alternativa, Responses por papel, aviso de cota, Room e backup. Casos 70/30 com validação e até três tentativas, dossiê e marcação de caso fraco. Análise com contraprova e nota de 100. Conversa com persona, 12 falas, seis critérios e replay. Mapa com catálogo fixo, recorrência em 3 de 10 casos novos, revisões 1/3/7 dias, diário, histórico e navegação inferior. O painel usa períodos diferentes e ainda não comprova o CP8.
- **C6A em código (12/12/2026)** · As oito subfases da [C6A](docs/roadmap/app/C6A-CONFIABILIDADE-TREINAMENTO.md) estão implementadas na `main`: sessões restauradas por ID, backup v3 validado e transacional (Room v3), avaliação por riscos pertinentes, 12 casos de referência, laboratório de IA com 16 cenários, ciclo D9 persistido, treino adaptativo, exercícios rápidos, feedback navegável e revisão ativa. 273 testes unitários e 21 instrumentados (emulador API 36) passam; CI roda a cada push.
