# C3 — Contraprova e nota

**Estado:** Código pronto; falta o aceite CP3 no aparelho (5 casos jogados, registro em `docs/reviews/C3.md`). **Checkpoint:** CP3. **Índice:** [APP](../APP.md).

**Resultado:** Depois da decisão, a IA defende o lado oposto e revela um fato novo; o autor sustenta ou revisa e recebe nota de 100 pontos com evidência.

**Pré-requisito:** CP2 aprovado.

## Subfases
- [x] **C3.1** Contraprova: tese oposta com os mesmos dados + fato ou desfecho não considerado. (D6) — `c5fb89b`, `3cf6ef1`
- [x] **C3.2** "Sustento" / "Reviso" com argumento obrigatório; toque único "Não tinha pensado nisso", contado por caso. (D12) — `c5fb89b`, `3cf6ef1`
- [x] **C3.3** Avaliador da rubrica 30/25/20/15/10: cada critério cita evidência; falha de validação mostra erro, não nota. (D8) — `c5fb89b`, `3cf6ef1`
- [x] **C3.4** Resultado com Observado · Inferência · Desconhecido e desfechos alternativos; nunca "a decisão certa". (D8, D12) — `c5fb89b`, `3cf6ef1`

## Aceite (CP3)
- Teste: avaliação sem evidência ou com critério fora da faixa vira erro, sem nota.
- 5 casos jogados pelo autor; registro em `docs/reviews/C3.md` com quantos tiveram "não tinha pensado nisso".
