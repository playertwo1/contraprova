# C7 — Acabamento e release

**Estado:** Em andamento (CP6 pendente: autor pediu para seguir; a release v1.0.0 espera CP6 e aprovação do autor). **Checkpoint:** CP7. **Índice:** [APP](../APP.md).

**Resultado:** O app segue as telas de referência nos dois temas, trata os erros previstos, passa na revisão de acessibilidade e sai como v1.0.0.

**Pré-requisito:** CP6 aprovado.

A [v0.2.0](../../releases/v0.2.0.md) foi publicada para testes. As versões v0.3.0 a v0.5.0 estão planejadas na [C6A](C6A-CONFIABILIDADE-TREINAMENTO.md). A publicação dessas versões não fecha o CP7.

## Subfases
- [x] **C7.1** Tema Compose com os tokens de `design/stitch/DESIGN-SYSTEM.md` (claro e escuro) e barra inferior Início, Casos, Progresso, Ajustes. (D11) — commit `8e97637`.
- [x] **C7.2** Erros: sem internet, cota ou saldo esgotado, avaliação inválida, dossiê que não validou (referência 21–23). (D12)
- [x] **C7.3** Configurações: conta, modelos por papel, tema, backup (sem chave). — commit `8e97637`.
- [x] **C7.4** Acessibilidade: TalkBack lê tabelas e gráficos, fonte 200%, alvos ≥ 48 dp, contraste AA. Código e teste de contraste prontos; conferência com TalkBack e fonte 200% no aparelho pendente.
- [ ] **C7.5** APK de release assinado (chave fora do repositório) e GitHub Release `v1.0.0` com aprovação do autor.

## Aceite (CP7)
- Capturas das telas principais nos dois temas comparadas com `design/stitch/` e aprovadas pelo autor.
- Release instalada no celular do autor.
