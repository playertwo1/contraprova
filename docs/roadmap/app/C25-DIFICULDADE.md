# C25 — Dificuldade e régua por tipo de conversa

**Estado:** Em código (aceite com IA real pendente) · [resultados](../../reviews/C25.md). **Checkpoint:** CP25. **Índice:** [APP](../APP.md).

**Resultado:** subir de nível muda o comportamento do cliente, e cobrar é avaliado de um jeito diferente de prospectar.

**Pré-requisito:** CP24 e CP28.

**Origem:** `dificuldades.json`, armadilhas éticas de `cenarios.json` e as três rubricas de `Modelos.kt` do Arena.

## Subfases
- [x] **C25.1** Cinco níveis com paciência de 12, 10, 8, 6 e 5 falas e 1, 2, 2, 3 e 3 objeções ativas. A tela de preparo diz isso antes de começar.
- [x] **C25.2** Rigor da pergunta por nível: no 1 basta pergunta aberta, no 5 é preciso pergunta técnica com impacto no negócio.
- [x] **C25.3** No nível 5 o cliente pode encerrar se houver pressão, jargão vazio ou desrespeito. Mostrar a fala que causou.
- [x] **C25.4** Armadilhas éticas por situação: registrar quando o gerente cai nelas, com a citação, dentro do critério de ética.
- [x] **C25.5** Rubricas de cobrança e de prospecção somando 100, com nome e versão na avaliação. Notas de rubricas diferentes não entram na mesma média.
- [x] **C25.6** Aplicar os níveis também às conversas que nascem de um caso.
- [x] **C25.7** Pares de regressão na [C21](C21-LABORATORIO.md): a mesma pergunta nos níveis 1, 3 e 5, e uma promessa indevida em cada rubrica.
- [x] **C25.8** O nível muda a confiança inicial e a velocidade com que ela cai, usando o estado da C28.5. Voz, história e crenças continuam as mesmas.

## Aceite (CP25)
- A mesma pergunta genérica libera o fato no nível 1 e não libera no nível 5, em 3 de 3 repetições com IA real.
- O encerramento por cansaço acontece na fala prevista para o nível.
- Avaliações antigas mantêm nota e rubrica originais.
- O autor joga a mesma situação nos níveis 2 e 4 e confirma que a diferença é perceptível.
- No nível 1 e no 5, o autor ainda reconhece o mesmo cliente.
