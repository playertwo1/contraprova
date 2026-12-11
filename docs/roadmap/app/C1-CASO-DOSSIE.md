# C1 — Caso e dossiê

**Estado:** Código pronto; falta o aceite CP1 (20 casos reais), que depende do login no celular (C0.7). **Checkpoint:** CP1. **Índice:** [APP](../APP.md).

**Resultado:** O app gera um caso com empresa fictícia e dossiê coerente, pronto para os dois modos.

**Pré-requisito:** CP0 aprovado (autor liberou em 11/12/2026 com a C0.7 adiada).

## Subfases
- [x] **C1.1** Modelo de dados do caso: empresa, setor, nível, pedido, DRE, balanço simplificado, fluxo, dívida, garantias, documentos faltantes, fatos ocultos e gatilhos. (D6)
- [x] **C1.2** Gerador de caso por IA com sorteio 70% dia a dia / 30% incomum. (D10)
- [x] **C1.3** Validação determinística: margem EBITDA, cobertura com fluxo e serviço do mesmo período, ativo = passivo + PL, prazos; tolerância 1%; falhou → regera (até 3 tentativas, depois erro). (D12)
- [x] **C1.4** Telas Novo caso (gerando + escolha de modo) e Dossiê, com unidade e período em todo número (referência: `design/stitch/` 04–06). — `7f4cef2`
- [x] **C1.5** Botão "caso fraco" com motivo, gravado no caso. (pré-mortem) — `7f4cef2`

## Aceite (CP1)
- 20 casos gerados: 100% passam na validação antes de aparecer; setores incomuns entre 20% e 40%.
- Testes de unidade da validação com dossiês que fecham e que não fecham.

Implementação C1.1/C1.3: 365a71fe051124e419293a4d1592c33d2ae111c5.
Implementação C1.2: 81e1007.

