# C1 — Caso e dossiê

**Estado:** Não iniciada. **Checkpoint:** CP1. **Índice:** [APP](../APP.md).

**Resultado:** O app gera um caso com empresa fictícia e dossiê coerente, pronto para os dois modos.

**Pré-requisito:** CP0 aprovado.

## Subfases
- [ ] **C1.1** Modelo de dados do caso: empresa, setor, nível, pedido, DRE, balanço simplificado, fluxo, dívida, garantias, documentos faltantes, fatos ocultos e gatilhos. (D6)
- [ ] **C1.2** Gerador de caso por IA com sorteio 70% dia a dia / 30% incomum. (D10)
- [ ] **C1.3** Validação determinística: margem EBITDA, cobertura com fluxo e serviço do mesmo período, ativo = passivo + PL, prazos; tolerância 1%; falhou → regera (até 3 tentativas, depois erro). (D12)
- [ ] **C1.4** Telas Novo caso (gerando + escolha de modo) e Dossiê, com unidade e período em todo número (referência: `design/stitch/` 04–06).
- [ ] **C1.5** Botão "caso fraco" com motivo, gravado no caso. (pré-mortem)

## Aceite (CP1)
- 20 casos gerados: 100% passam na validação antes de aparecer; setores incomuns entre 20% e 40%.
- Testes de unidade da validação com dossiês que fecham e que não fecham.
