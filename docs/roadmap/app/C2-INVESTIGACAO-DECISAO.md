# C2 — Investigação e decisão

**Estado:** Código pronto; falta o aceite CP2 no aparelho (matar o app e reabrir; um caso em até 15 min). **Checkpoint:** CP2. **Índice:** [APP](../APP.md).

**Resultado:** O autor investiga o caso, registra hipóteses e decide, sem perder nada ao sair do app.

**Pré-requisito:** CP1 aprovado.

## Subfases
- [x] **C2.1** Investigação: perguntas livres ou sugeridas liberam evidências; fato oculto só sai com a pergunta certa. (D6) — `e585aa6`, `5561d72`
- [x] **C2.2** Hipóteses e contradições citáveis depois. — `e585aa6`, `5561d72`
- [x] **C2.3** Decisão: 4 opções, justificativa obrigatória, condições (quando "com condições") e confiança 0–100%. — `e585aa6`, `5561d72`
- [x] **C2.4** Rascunho salvo a cada etapa; Back do Android volta uma etapa sem perder dados. — `e585aa6`, `5561d72`
- [x] **C2.5** Aviso antes de começar se a cota ou o saldo estiverem baixos. (Riscos) — `e585aa6`, `5561d72`
- [x] **C2.6** Confirmação antes de fechar a decisão, com a opção e a confiança escolhidas. (D17)

## Aceite (CP2)
- Matar o app no meio da investigação e reabrir: estado igual.
- Um caso analisado pelo autor do dossiê à decisão em até 15 min.

## Experiência e validação · Investigar sem perder o raciocínio

[Índice](../APP.md) · [Guia de interface e pranchas](../../../design/jornada/README.md)

**Fluxo** — Dossiê → Investigar → Hipóteses → Decidir. Alternar pergunta e fonte mantendo rascunho, posição e seleção. Separar fato, inferência e pendência em texto.

**Estados e recuperação** — Salvar a resposta antes de mudar de tela. Ao falhar, manter a pergunta editável e indicar a última gravação confirmada. Solicitar confirmação antes de fixar a decisão.

**Roteiro de revalidação** — Interromper com teclado aberto e hipótese parcial. Restaurar por ID e conferir que uma resposta tardia não migra para outro caso. Revisitar a fonte sem perder a justificativa.

Aplicar a revisão de interface do guia. Registrar versão, evidências e pendências do autor no checkpoint correspondente.
