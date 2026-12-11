# Contraprova

Documentação de produto, decisões de arquitetura e protótipo visual do **Contraprova** (repositório privado `playertwo1/contraprova`).

Este repositório contém **apenas documentação e protótipo HTML**. Não há código do aplicativo aqui: a implementação planejada será feita no repositório privado [playertwo1/negotiation-arena](https://github.com/playertwo1/negotiation-arena) (decisão D4), evoluindo o Negotiation Arena para rodar de forma autônoma no Android.

## O que é e para quem

O Contraprova é uma academia pessoal planejada para treinar gerentes PJ a raciocinar fora da caixa em análise de crédito empresarial, combinada à simulação de conversas com clientes do Negotiation Arena. O objetivo é operar em um único aplicativo Android (sem depender de PC), em sessões de 10 a 20 minutos, para ampliar a percepção de riscos e evitar decisões no piloto automático.

## Como funciona (planejado)

O aplicativo unificará dois modos sobre a mesma empresa fictícia gerada na sessão (70% de setores do dia a dia e 30% de setores incomuns):

- **Modo Conversa:** simulação de conversa com cliente virtual (baseado no Negotiation Arena), com persona e fatos ocultos revelados conforme a condução do diálogo.
- **Modo Análise:** investigação de dossiê financeiro validado, tomada de decisão, contraprova gerada por IA, avaliação por rubrica e mapa de pontos cegos.

Gerar casos, conversar e receber contraprova ou nota exigem conexão com a internet e login em provedor de IA no celular; casos e resultados já salvos ficam disponíveis offline.

### Ciclo do modo Análise

```mermaid
flowchart LR
    A["Caso gerado e dossiê validado"] --> B["Investigação (perguntas e evidências)"]
    B --> C["Decisão e justificativa"]
    C --> D["Contraprova da IA (sustentar ou revisar)"]
    D --> E["Nota na rubrica e pontos cegos"]
```

- **Investigação e decisão:** o dossiê apresenta dados iniciais e fatos ocultos liberados apenas quando o usuário faz a pergunta certa. Mais de uma decisão pode receber nota alta, pois a avaliação mede a qualidade do raciocínio.
- **Contraprova:** após a decisão, a IA defende a posição oposta usando os mesmos dados e revela um fato ou desfecho não considerado. O usuário decide se sustenta ou revisa a posição com argumentos e pode marcar com um toque quando o ponto não havia sido pensado.
- **Rubrica de 100 pontos:** avaliada por IA com citação de evidências da resposta do usuário (separando dado observado, inferência e desconhecido):
  - Capacidade de pagamento: **30**
  - Evidências e consistência: **25**
  - Risco e mitigação: **20**
  - Justificativa: **15**
  - Incerteza e confiança: **10**
- **Pontos cegos:** registra perguntas não feitas e riscos não citados, destacando como recorrentes os itens esquecidos em 3 ou mais dos últimos 10 casos novos.

## Estado atual

- **O que existe:** proposta original ([docs/proposta.md](docs/proposta.md)), questionário de decisões D1–D13 ([docs/questionario/2026-12-08-contraprova.md](docs/questionario/2026-12-08-contraprova.md)), 15 telas HTML em `design/telas/`, 4 documentos de UX em `design/ux/`, índice navegável ([design/index.html](design/index.html)), briefing ([design/BRIEF-telas-ux.md](design/BRIEF-telas-ux.md)) e prompts de tela ([design/STITCH-PROMPTS.md](design/STITCH-PROMPTS.md)). As telas e a UX foram aprovadas em 08/12/2026. O Negotiation Arena encontra-se na versão v2.2.0 e o alvo desktop Windows está congelado.
- **Fase A0 iniciada (11/12/2026):** o autor aprovou a etapa. A0.1 (inventário) e A0.2 (login) estão registradas em [docs/reviews/A0.md](https://github.com/playertwo1/negotiation-arena/blob/main/docs/reviews/A0.md) no Negotiation Arena:
  - **A0.1:** levar o Arena para rodar sozinho no Android parece barato. O `Motor` só depende de interfaces e o Android já usa a mesma UI. Falta trocar as CLIs por login, o SQLite por persistência local e tirar o pareamento com o PC. A A0.4 precisa incluir também configurações e conteúdo do autor.
  - **A0.2:** login "Sign in with ChatGPT" (plano Plus/Pro) com chave de API da OpenAI como reserva, atrás da interface `Llm`. Uso do plano em app Android ainda não documentado pela OpenAI; a A0.3 começa com uma prova no aparelho.
- **O que falta:** A0.3 a A0.6 e as fases A1 a A8. Ainda não existem aplicativo Android autônomo, modo Análise funcional, geração de casos nem contraprova por IA.

## Como abrir o protótipo

Abra o arquivo [design/index.html](design/index.html) com um duplo clique no navegador. Não requer servidor local nem instalação.

## Estrutura de pastas

- `docs/questionario/2026-12-08-contraprova.md` — fonte da verdade das decisões D1–D13 (prevalece sobre a proposta original).
- `docs/proposta.md` — contexto histórico da proposta inicial.
- `design/index.html` — vitrine e navegação principal do protótipo HTML.
- `design/telas/` — 15 telas HTML de referência (fluxos de login, início, caso, dossiê, investigação, decisão, contraprova, resultado, pontos cegos, conversa, progresso, configurações, erros e temas claro/escuro).
- `design/ux/` — fluxos ([fluxos.html](design/ux/fluxos.html)), jornada ([jornada.md](design/ux/jornada.md)), estados e interações ([estados-e-interacoes.md](design/ux/estados-e-interacoes.md)) e acessibilidade ([acessibilidade.md](design/ux/acessibilidade.md)).
- `design/stitch/` — 24 telas de referência do app em claro e escuro, geradas no Google Stitch ([README.md](design/stitch/README.md)).
- `design/assets/` — folhas de estilo e script compartilhados do protótipo.
- `design/BRIEF-telas-ux.md` e `design/STITCH-PROMPTS.md` — especificações visuais e prompts de geração das telas.

## Fases planejadas (etapa Android)

As fases abaixo serão implementadas no repositório `negotiation-arena`:

| Fase | Escopo planejado | Situação |
| :--- | :--- | :--- |
| **A0** | Conversa completa no celular sem PC | Em andamento (A0.1 e A0.2 feitas) |
| **A1** | Caso e dossiê validado | Não iniciada |
| **A2** | Investigação e decisão | Não iniciada |
| **A3** | Contraprova e nota | Não iniciada |
| **A4** | Pontos cegos e progresso | Não iniciada |
| **A5** | Calibração | Não iniciada |
| **A6** | Acabamento e release v3.0.0 | Não iniciada |
| **A7** | Um mês de uso real | Não iniciada |
| **A8** | Gemini como segundo provedor | Não iniciada (condicional a A7) |

## Documentação de referência

- Decisões e escopo vigente: [docs/questionario/2026-12-08-contraprova.md](docs/questionario/2026-12-08-contraprova.md)
- Proposta original (histórico): [docs/proposta.md](docs/proposta.md)
- Protótipo navegável: [design/index.html](design/index.html)
- Briefing de telas e UX: [design/BRIEF-telas-ux.md](design/BRIEF-telas-ux.md)
- Prompts de telas: [design/STITCH-PROMPTS.md](design/STITCH-PROMPTS.md)
- Fluxos de UX: [design/ux/fluxos.html](design/ux/fluxos.html)
- Jornada do usuário: [design/ux/jornada.md](design/ux/jornada.md)
- Estados e interações: [design/ux/estados-e-interacoes.md](design/ux/estados-e-interacoes.md)
- Acessibilidade: [design/ux/acessibilidade.md](design/ux/acessibilidade.md)

## Avisos

- Todos os casos e empresas utilizados são fictícios.
- O aplicativo tem finalidade exclusivamente educacional e de treino pessoal; não substitui políticas de crédito, aprovação formal ou treinamento institucional.
- Não devem ser inseridos dados bancários ou informações reais de clientes.
