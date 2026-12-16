# C11 — Comitê de crédito virtual

[Índice](../APP.md) · [Guia de UX](../../../design/jornada/README.md) · [Prancha 2](../../../design/jornada/02-atendimento.png)

**Planejada · CP11 aberto**

**Dependências** — CP10. Parecer já registrado.

Defender uma decisão fictícia sob perspectivas diferentes e identificar o que ainda exige comprovação.

## Percurso no Android

Resultado → Defender no comitê. Escolher sessão curta de três rodadas ou completa de cinco. Mostrar duração estimada e permitir sair entre perguntas.

- [ ] **C11.1 · Entrada** — Selecionar papéis distintos. Comercial questiona relacionamento, Risco procura fragilidades, Financeiro pede sustentação numérica, Gestão regional examina clareza e Contraditor testa hipótese alternativa.
- [ ] **C11.2 · Interação principal** — Uma pergunta por tela, com nome e papel em texto. Citar evidência abre a mesma seleção do parecer. Aceitar “Ainda não sei” acompanhado de próximo passo. Preservar a resposta ao voltar.
- [ ] **C11.3 · Fechamento** — Resumir por papel com pergunta, trecho da resposta, lacuna e exemplo de melhoria. Separar defesa original e decisão revisada. Encaminhar uma lacuna para treino.

## Persistência e recuperação

- [ ] **C11.4** — Congelar a versão do parecer e os fatos conhecidos antes da defesa. Persistir ordem, ID da rodada, pergunta e resposta. Evitar que cada papel reavalie o caso inteiro. Manter nota de defesa separada da rubrica original.
- [ ] **C11.5** — Pergunta repetida ou fato ausente invalida a rodada. Permitir gerar outra ou encerrar como parcial sem atribuir zero. Retentar apenas a rodada pendente.

## Exercício de referência

Risco pergunta qual documento sustenta o prazo. O gerente cita só uma declaração. O retorno distingue a fala da documentação sem inventar comprovantes.

## Aceite CP11

- [ ] Executar os cinco papéis sobre o mesmo parecer. Reabrir na segunda rodada, repetir envio e conferir pergunta única. Comparar defesa fundamentada e defesa sem fonte com avaliação cega.
- [ ] Rodadas repetidas, citações válidas, tempo e chamadas por defesa. Reprovar se uma revisão alterar a nota original.
- [ ] Aplicar a [revisão de interface](../../../design/jornada/README.md#revisão-de-interface) em ambos os temas. Registrar versão, evidência, falhas e decisão do autor em docs/reviews/C11.md.
