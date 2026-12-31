# Contraprova — ideia do app e o que entregar
Status: concluído · Início: 2026-12-08 · Sessões: 2026-12-08
Objetivo: academia pessoal que treina o usuário (gerente PJ) a raciocinar fora da caixa em análise de crédito empresarial, junto com a simulação de conversas com clientes do Negotiation Arena.
Por quê: "pensar de forma diferente, abrir minha mente para coisas que não vinham na minha cabeça, fazer eu ter que raciocinar fora da caixa" (usuário).
Sucesso: em 1 mês — ≥3 sessões/semana; pontos cegos recorrentes caindo em casos novos; ≥1 em 4 casos com "não tinha pensado nisso"; usos reais anotados no app.
Fora de escopo: integração com bancos, dados de clientes reais, ranking público, score regulatório, decisão de crédito operacional; ciclo completo conversa→análise na v1 (D7); restrição forçada (D6).
Combinado: sem limite de perguntas · ritmo normal · saída obrigatória: AGENTS.md, DESIGN.md, PRODUCT.md e roadmap.

## Contexto
- Proposta original em `docs/proposta.md` (Contraprova_Produto_MVP_Roadmap.docx): 30 casos sintéticos (5 setores × 6), dossiê, investigação com evidências liberadas por etapa, decisão (aprovar / com condições / negar / pedir mais), rubrica determinística de 100 pontos, revisão espaçada; Kotlin + Compose, Room, JSON local; IA opcional só para sugestões; sem conta e sem internet no MVP.
- Negotiation Arena já existe e está maduro: repositório `https://github.com/playertwo1/negotiation-arena`, clone local `C:\Users\notefael\projetos\NEGOTIAON`; Compose Multiplatform (desktop Windows + Android como cliente do servidor do PC via LAN/Tailscale), IA pelas CLIs Claude/Codex/Antigravity, personas com fatos ocultos, avaliação por rubrica com evidência citada, dois avaliadores, repetição espaçada (1, 3, 7 dias), plano adaptativo, PDF, backup; v2.1 (modo voz) em andamento; 126 testes — fonte: `NEGOTIAON/STATE.md`, `NEGOTIAON/README.md`, `NEGOTIAON/PROJECT.md:22,32`.
- O mecanismo da proposta (dossiê com fatos que só aparecem ao perguntar → decisão → rubrica com evidência) é parecido com o do Arena (persona com fatos ocultos → conversa → rubrica com evidência).

## Decisões
### D1 - Por que o Contraprova
- Pergunta: por que o app e como treina análise de crédito hoje (aberta).
- Decisão: o objetivo é abrir a cabeça e forçar raciocínio fora da caixa, pensando no que normalmente não viria à mente; e juntar com o Negotiation Arena (simular conversas com clientes).
- Por quê: palavras do usuário.
- Descartado: academia focada só em acertar gabarito de análise.

### D2 - Plataforma
- Pergunta: como juntar Contraprova e Arena (modo no Arena, app separado, app guarda-chuva)?
- Decisão: "hoje o app é para Windows, quero para Android" — o resultado deve ser um app Android.
- Por quê: uso no celular.
- Descartado: manter o foco no desktop Windows.

### D3 - Um app Android com os dois modos
- Pergunta: um app com os dois, dois apps, ou só o Contraprova agora?
- Decisão: um só app Android, rodando sozinho (sem PC), com dois modos — **Conversa** (Arena: cliente virtual) e **Análise** (Contraprova: dossiê, investigação, decisão) — reaproveitando o código comum do Arena (motor, rubrica, revisão espaçada) e trocando as CLIs por login de IA no celular.
- Por quê: treino completo, da conversa à decisão.
- Descartado: dois apps Android (manutenção dupla); só o Contraprova agora (perde a ligação com a conversa).
- Mão única: define a base de código e o que acontece com o Arena desktop.
- Revisar se: adaptar o Arena para rodar sem PC se mostrar mais caro que começar do zero.

### D4 - Repositório
- Pergunta: novo repo contraprova, evoluir o negotiation-arena, ou renomear o Arena? (mostrada sem recomendação, por ser mão única)
- Decisão: evoluir o repositório `negotiation-arena` (`C:\Users\notefael\projetos\NEGOTIAON`): ganha Android autônomo e o modo Análise; a pasta `C:\Users\notefael\projetos\contraprova` fica só com documentação.
- Por quê: mantém histórico, 126 testes e nada duplicado. (Claude concorda: seria a recomendação.)
- Descartado: novo repo contraprova (duplica código e perde histórico); renomear o Arena (ajustar links e releases).
- Mão única: o app passa a ter uma base só; o desktop Windows fica congelado na v2.1 (D13).
- Revisar se: manter o alvo Windows compilando passar a travar a evolução do Android.

### D5 - Documentos de saída e IA no celular
- Pergunta: não feita.
- Decisão: AGENTS.md, DESIGN.md, PRODUCT.md e o roadmap do app unificado são **atualizações dos arquivos que já existem** no `negotiation-arena` (novas fases no `ROADMAP.md`), não arquivos novos na pasta contraprova. IA no celular segue o Tradutor PJ (D8/D16 de lá): login OAuth do ChatGPT/Codex primeiro, Gemini/Antigravity depois, atrás de uma interface `Llm` que já existe no Arena.
- Por quê: decorre de D3/D4 e das escolhas já feitas no Tradutor PJ.
- Descartado: CLIs no celular (não rodam no Android); docs duplicados em dois lugares.
- Decidido por: Claude, padrão (vete se errado).

### D6 - Mecanismos de "fora da caixa" no modo Análise
- Pergunta: quais mecanismos entram (contraprova da IA, casos gerados com surpresa, mapa de pontos cegos, restrição forçada)?
- Decisão: entram (1) **contraprova da IA**: depois da decisão, a IA defende a posição oposta com os mesmos dados e revela fato/desfecho não considerado; o usuário sustenta ou revisa, e isso conta na nota; (2) **casos gerados com surpresa**: IA cria casos sem fim, setores incomuns, fatos ocultos liberados só pela pergunta certa; (3) **mapa de pontos cegos**: perguntas não feitas e riscos não citados, com acompanhamento dos esquecimentos recorrentes.
- Por quê: atacam diretamente o porquê (D1).
- Descartado (para depois): restrição forçada ("aprove sem garantia").
- Fato novo vs. proposta: a proposta previa 30 casos fixos revisados e IA opcional; agora a IA é central e os casos são gerados.

### D7 - Ligação entre Conversa e Análise
- Pergunta: mesma empresa com modos soltos, ciclo completo na v1, ou modos independentes?
- Decisão: na v1, cada caso gerado tem uma empresa que pode ser treinada nos dois modos, e o usuário escolhe qual; o ciclo completo (conversa → dossiê do que descobriu → análise → contraprova → devolutiva ao cliente) entra numa fase seguinte.
- Por quê: entrega mais rápida.
- Descartado: ciclo completo na v1 (longo de construir e de jogar); modos sem nada em comum (perde a integração).

### D8 - Nota e feedback do modo Análise
- Pergunta: não feita.
- Decisão: rubrica de 100 pontos da proposta (capacidade de pagamento 30, evidências e consistência 25, risco e mitigação 20, justificativa 15, incerteza e confiança 10), avaliada pela IA no estilo do Arena: cada critério cita evidência da resposta do usuário e, se a validação falhar, mostra erro em vez de nota. A resposta à contraprova (sustentar/revisar com argumento) entra como evidência em "justificativa" e "incerteza". Feedback separa dado observado, inferência e desconhecido; mais de uma decisão pode tirar nota boa. Sessões de 10–20 min.
- Por quê: decorre da proposta + D6 + o avaliador que já existe no Arena.
- Descartado: motor de nota determinístico (casos agora são gerados, sem gabarito fixo).
- Decidido por: Claude, padrão (vete se errado).

### D9 - Sucesso em 1 mês
- Pergunta: o que precisa ter acontecido em um mês?
- Decisão: (1) hábito: ≥3 sessões de 10–20 min por semana no celular; (2) pontos cegos caindo: esquecimentos recorrentes aparecem menos em casos **novos**; (3) contraprova muda: em ≥1 de cada 4 casos o usuário marca "não tinha pensado nisso"; (4) levou para o trabalho: anota no app quando usou na rotina real uma pergunta ou risco aprendido.
- Por quê: escolha do usuário (todas as quatro).
- Descartado: nenhuma.

### D10 - Origem das empresas dos casos
- Pergunta: mistura 70/30, só o dia a dia, ou escolher a cada sessão?
- Decisão: 70% setores do dia a dia do usuário (comércio, serviços, agro, pequena indústria de cidade do interior) e 30% setores incomuns. Tudo fictício.
- Por quê: realismo + "fora da caixa".
- Descartado: só o dia a dia (sem surpresa); escolher a cada sessão (um toque a mais).

### D11 - Visual: decidir vendo
- Pergunta: manter o visual do Arena, identidade nova, ou ver telas antes?
- Decisão: o agy faz imagens de referência de todas as telas + UX do app unificado para o usuário aprovar vendo. Base de partida: o `DESIGN.md` do Arena (claro "Apple Pro" e escuro "OLED Studio") adaptado ao celular, com os dois temas — Claude, padrão como ponto de partida.
- Por quê: gosto se decide vendo, como no Tradutor PJ.
- Descartado: decidir o visual só por pergunta.

### D12 - Ajustes após revisão independente
- Pergunta: não feita (lacunas levantadas por revisão de subagente).
- Decisão:
  - **Internet:** revoga o "sem conta e sem internet" da proposta: gerar caso, conversar e receber contraprova/nota exigem internet e login de IA (D5); casos e resultados já salvos abrem offline.
  - **"Acerto" (D1 × D8):** a nota mede a qualidade do raciocínio (dados usados, lacunas vistas, coerência), não uma resposta esperada; decisões diferentes podem tirar nota alta.
  - **"Não tinha pensado nisso" (D9):** um toque por caso, na tela da contraprova; conta por caso.
  - **Ponto cego recorrente (D6/D9):** a mesma pergunta-chave ou risco esquecido em ≥3 dos últimos 10 casos **novos** (caso repetido não conta).
  - **Validação do dossiê (Riscos):** margem EBITDA = EBITDA ÷ receita; cobertura = fluxo disponível ÷ serviço da dívida do mesmo período; ativo = passivo + PL; prazos coerentes com receita e contas a receber; tolerância de 1%. Falhou → regera o caso.
  - **Persistência no Android:** segue a interface `Repositorio` do Arena com implementação Android; a biblioteca exata (Room ou SQLDelight) fica para o plano técnico.
  - **Modelos por papel:** nomes concretos ficam para o plano técnico, conforme os modelos que o login do ChatGPT liberar.
- Por quê: fecham lacunas sem mudar o que o usuário decidiu.
- Decidido por: Claude, padrão (vete se errado).

### D13 - Windows congelado
- Pergunta: ainda vai usar o Arena no Windows?
- Decisão: congelar o Windows na v2.1 (continua instalado e funcionando); o código novo não precisa compilar para desktop.
- Por quê: bem menos trabalho na migração para Android.
- Descartado: manter os dois (cada fase custa o dobro de teste); decidir depois.
- Mão única: o modo Análise não chega ao PC; reativar o desktop depois exige reconciliar o código.
- Revisar se: o usuário sentir falta de treinar no PC.

### D14 - App novo no repositório contraprova (revisa D3 e D4)
- Pergunta: seguir evoluindo o Negotiation Arena ou fazer o app no contraprova? Com quais modos e de que base?
- Decisão: o app nasce neste repositório (`contraprova`), com os modos **Análise e Conversa**, como projeto Android novo e enxuto, copiando do Negotiation Arena só as peças já testadas (chave de API no Keystore, Responses API, Room, motor de conversa). O Negotiation Arena fica congelado como está.
- Por quê: decisão do autor em 11/12/2026, depois da fase A0 no Arena.
- Descartado: evoluir o Arena (D4); cópia do Arena inteiro (traz desktop, servidor do PC e código que o Contraprova não usa); só o modo Análise.
- Mão única: duas bases de código; melhorias no motor de conversa não voltam sozinhas para o Arena.
- Revisar se: copiar o motor de conversa custar mais que reescrevê-lo.
- Roadmap: [docs/roadmap/APP.md](../roadmap/APP.md) (C0–C9).

### D15 - Login com a conta ChatGPT pelo fluxo para apps locais (revisa D5)
- Pergunta: usar chave de API ou entrar com a conta ChatGPT para usar o plano no app pessoal?
- Decisão: implementar Sign in with ChatGPT pelo fluxo oficial de clientes open-source e locais; chave de API permanece como alternativa secundária. O autor decidiu em 11/12/2026.
- Por quê: evitar custo por uso da chave de API e usar o plano ChatGPT no app Android local.
- Descartado: OAuth do cliente do Codex (não autorizado pela OpenAI para outros apps); Sign in with ChatGPT com cadastro e domínio (trabalho do autor); chave de API como principal (custo por uso).
- Risco: a OpenAI não diz claramente se o uso do plano vale para app privado no celular.
- Revisar se: o login ou o uso do plano for recusado no aparelho.

### D16 - Resultados depois de sair da conta
- Pergunta: depois de sair da conta de IA, análises e conversas já avaliadas continuam abrindo para leitura?
- Decisão: sim. Resultado, mapa e replay de sessão avaliada abrem sem conta. Perguntar, conversar, avaliar ou repetir uma fala continua pedindo a conta. O autor decidiu em 31/12/2026.
- Por quê: os dados já estão no aparelho e a leitura não chama a IA.
- Risco: quem pega o celular desbloqueado lê os resultados mesmo sem conta conectada.

### D17 - Confirmar antes de fechar a decisão
- Pergunta: "Concluir decisão" pede confirmação antes da contraprova?
- Decisão: sim, com a opção e a confiança à vista. Se houver uma condição digitada e não adicionada, o aviso que já existia vale como confirmação. O autor decidiu em 31/12/2026.
- Por quê: a decisão original fica registrada e não é mais editada; o roteiro da C2 já pedia.

### D18 - Caso pronto quando a geração falha três vezes
- Pergunta: depois de três tentativas inválidas, o app oferece um caso de referência?
- Decisão: sim, como segunda opção, ao lado de "Gerar outro". O gerente escolhe na lista de casos prontos. O autor decidiu em 31/12/2026.
- Por quê: ninguém fica sem treino porque a IA errou os números.

### D19 - Fala de chegada nos encontros
- Pergunta: quando o gerente abre o encontro, a frase do cliente mostrada no cartão entra na transcrição e chega ao avaliador?
- Decisão: sim, mas só depois das 10 notas da C6 (C24.10). O autor decidiu em 31/12/2026.
- Por quê: muda o que a IA lê; fazer agora deixaria as notas sem comparação entre si.

## Decidir vendo
- Visual e UX do app unificado (Conversa + Análise) — aprovado quando: o usuário aprovar as telas em `C:\Users\notefael\projetos\contraprova\design\telas\`.

## Riscos
- **Pré-mortem do usuário:** casos pouco úteis ou conversas fracas por falta de um modelo melhor nos agentes que fazem as personagens — sinal de alerta: personas genéricas, contraprova óbvia, casos sem surpresa real. Mitigação (Claude): modelo escolhido **por papel** (persona, gerador de caso, contraprova, avaliador) nas Configurações, usando o mais forte disponível para persona e contraprova; reaproveitar a calibração do Arena (10 treinos com nota humana) para casos e contraprova antes de dar a v1 por pronta; botão "caso fraco" que registra o motivo.
- (Claude) Caso gerado com números incoerentes (DRE não fecha com fluxo e dívida) — sinal de alerta: margem, cobertura ou prazos que não batem. Mitigação: validação determinística do dossiê antes de mostrar; se falhar, regera.
- (Claude) Levar o Arena para rodar sozinho no Android custar mais que o previsto (hoje o Android é cliente do PC; Ktor, SQLite e PDFBox são JVM desktop) — sinal de alerta: a 1ª fase sem nenhum caso jogável no celular.
- (Claude) Cota da assinatura acabar no meio da sessão — mitigação: rascunho salvo a cada etapa e aviso antes de começar se a cota estiver baixa.

## Suposições (confirmar)
- "Para Android" (D2) = Android rodando sozinho, sem o PC — confirmado na prática por D3.

## Em aberto
- Escolha da biblioteca de persistência Android e dos modelos por papel · bloqueia: não · decidir quando: plano técnico.

## Próximos passos
- Telas e UX aprovadas pelo autor (2026-12-08): `C:\Users\notefael\projetos\contraprova\design\` e `design/STITCH-PROMPTS.md`.
- Docs atualizados no `negotiation-arena` (2026-12-08): `PRODUCT.md`, `DESIGN.md` (seção Android e modo Análise), `AGENTS.md`, `ROADMAP.md` e a etapa `docs/roadmap/ANDROID.md` (A0–A8).
- Próximo: autor aprova a etapa; depois skill `plano` para a A0.
- 2026-12-11 (D14): o app passa a nascer neste repositório; próximo passo é a fase C0 de [docs/roadmap/APP.md](../roadmap/APP.md).
