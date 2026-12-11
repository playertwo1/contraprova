# Brief — telas de referência + UX do app unificado (Arena + Contraprova), Android

## Objetivo
Protótipo navegável em HTML estático de **todas as telas** do app Android que junta o **Negotiation Arena** (modo **Conversa**: cliente virtual) e o **Contraprova** (modo **Análise**: análise de crédito PJ), mais a documentação de UX, para o dono aprovar antes do código.

## Leia antes (somente leitura, não altere nada lá)
- `C:\Users\notefael\projetos\contraprova\docs\questionario\2026-12-08-contraprova.md` — decisões D1–D11 (fonte da verdade).
- `C:\Users\notefael\projetos\contraprova\docs\proposta.md` — dossiê, rubrica, exemplo "Distribuidora Horizonte".
- `C:\Users\notefael\projetos\NEGOTIAON\DESIGN.md` — sistema visual de partida (claro "Apple Pro", escuro "OLED Studio").
- `C:\Users\notefael\projetos\NEGOTIAON\PRODUCT.md` e `README.md` — como o modo Conversa funciona hoje.

## O app em 6 linhas
Academia pessoal de um gerente PJ para **pensar fora da caixa**. Cada caso gerado por IA traz uma empresa fictícia (70% setores do dia a dia de cidade do interior, 30% incomuns) que pode ser treinada em dois modos, escolhidos pelo usuário. **Conversa:** negociar por texto/voz com o cliente virtual que esconde fatos. **Análise:** dossiê → investigação (perguntas liberam evidências) → decisão (aprovar / aprovar com condições / negar / pedir mais, com justificativa e confiança) → **Contraprova** (a IA defende a posição oposta e revela um fato ou desfecho não considerado; o usuário sustenta ou revisa) → resultado (rubrica de 100 pontos com evidência, separando observado / inferência / desconhecido) + **mapa de pontos cegos**. Sessões de 10–20 min. Login de IA pelo ChatGPT (Gemini "em breve").

## Telas obrigatórias (uma página cada, em `design\telas\`)
1. `01-login.html` — entrar com ChatGPT; Gemini "em breve".
2. `02-inicio.html` — sequência da semana (meta 3 sessões), caso do dia, atalho para os dois modos, revisões espaçadas pendentes.
3. `03-novo-caso.html` — gerando caso (empresa, setor, nível); escolha do modo Conversa ou Análise.
4. `04-dossie.html` — cartões com unidades e período: pedido, DRE, balanço simplificado, fluxo de caixa, dívida, garantias, documentos faltantes; tabelas roláveis; gráficos com valores.
5. `05-investigacao.html` — lista de perguntas; evidências que se liberam; registrar hipóteses e contradições; alertas.
6. `06-decisao.html` — 4 decisões, justificativa, slider de confiança, condições.
7. `07-contraprova.html` — a IA argumenta o oposto e revela o fato novo; botões "Sustento" / "Reviso" com argumento; marcar "não tinha pensado nisso".
8. `08-resultado.html` — nota 100 por competência (30/25/20/15/10) com evidências citadas; observado × inferência × desconhecido; desfechos alternativos; nenhuma tela declara "a única certa".
9. `09-pontos-cegos.html` — perguntas não feitas e riscos não citados neste caso + esquecimentos recorrentes ao longo do tempo.
10. `10-conversa.html` — modo Conversa no celular (chat com persona, voz, treinador opcional).
11. `11-conversa-resultado.html` — avaliação dos 6 critérios do Arena com citação das mensagens.
12. `12-progresso.html` — evolução, hábito, diário "levei para o trabalho".
13. `13-configuracoes.html` — conta de IA, tema, backup.
14. `14-erros.html` — sem internet, cota esgotada, falha de validação da avaliação (mostra erro em vez de nota).
15. `15-claro-escuro.html` — dossiê e contraprova lado a lado nos dois temas.
Mais `index.html` com links e uma linha por tela.

## UX (em `design\ux\`)
- `fluxos.html` — mapa navegável (SVG/HTML puro) dos fluxos: primeiro uso; caso no modo Análise ponta a ponta; caso no modo Conversa; revisão espaçada; erros. Cada nó abre a tela.
- `jornada.md` — sessão real de 15 min no celular (ex.: na fila, no intervalo): passo a passo, o que o usuário pensa, onde pode travar e como a tela ajuda.
- `estados-e-interacoes.md` — estados (vazio, carregando, erro, sucesso), gestos, voltar do Android preservando a análise, rascunho salvo a cada etapa, microcopy definitivo.
- `acessibilidade.md` — alvos ≥ 48 dp, fonte dinâmica, TalkBack (tabelas e gráficos falados), contraste AA nos dois temas, uma mão.

## Estilo e restrições
- Partir do `DESIGN.md` do Arena, adaptado ao celular; claro e escuro com botão global de alternar (fora do quadro do celular, `localStorage`) e `prefers-color-scheme`.
- Quadro de celular Android retrato 412 × 915 px, Material 3, português do Brasil, alvos ≥ 48 dp.
- Todos os dados fictícios, marcados como ilustrativos; nenhum CPF/CNPJ, marca ou cor de banco real.
- HTML/CSS/JS puros, autocontidos, sem CDN, abrem com duplo clique. **Não usar `vh`/`dvh`/`svh`**; alturas fixas em px.
- Escrever só em `C:\Users\notefael\projetos\contraprova\design\`. Não alterar `NEGOTIAON`. Não fazer commit.

## Critério de aceite
- `index.html` + 15 telas + 4 arquivos de UX existem e abrem sem erro de console nos dois temas.
- Navegação pelos botões principais segue o fluxo do modo Análise de ponta a ponta (02 → 03 → 04 → 05 → 06 → 07 → 08 → 09).
- Números do dossiê coerentes entre si (ex.: margem EBITDA = EBITDA ÷ receita; cobertura do serviço da dívida só com fluxo e serviço do mesmo período).
- No fim, liste os arquivos criados e o que ficou de fora.
