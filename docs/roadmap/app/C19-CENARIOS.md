# C19 — Biblioteca de cenários e modo treinador

[Índice](../APP.md) · [Auditoria do Arena](../../reviews/AUDITORIA-NEGOTIATION-ARENA.md) · [Guia visual](../../../design/jornada/README.md)

**Planejada · CP19 aberto** — CP4 e CP6. Compartilhar a origem das falas com C10 quando disponível.

> **29/12/2026** — O treinador já está em código (`conversa/TreinadorConversa.kt`). Pela [sequência aprovada](../APP.md#interface-nova-e-clientes--proposta-de-29122026), catálogo e pares vão para [C24](C24-CLIENTES.md), níveis e rubricas para [C25](C25-DIFICULDADE.md), dois decisores e editor para [C27](C27-MESA-AUTORIA.md). Esta fase encerra como dividida.

Treinar a mesma competência com personagens, interesses e níveis de resistência distintos.

**Referência** — ConteudoV2Test, VariedadeTest, Motor.mesclarConteudo, obterDicaTreinador, Prompts e content/.

## Percurso e entregas

- [ ] **C19.1 · Entrada** — Casos → Biblioteca → objetivo, setor, dificuldade e modo livre ou assistido. Mostrar só a premissa, duração e número de interlocutores antes do início.
- [ ] **C19.2 · Primeira entrega** — Criar catálogo versionado de casos fictícios, personas, cenários, rubricas e pares permitidos. Variar objeções, concessões, informações ocultas e precisão dos gatilhos por nível. Garantir exemplos de atendimento, negociação e investigação.
- [ ] **C19.3 · Ampliação** — Adicionar treinador sob demanda com dica curta baseada só nas falas visíveis, critério e próxima ação. Em seguida, duelo de dois interlocutores com prioridades divergentes e autor explícito. Por último, editor local com prévia, validação e duplicação de cenário.

## Estado local e recuperação

- [ ] **C19.4** — Guardar IDs e versão da seleção, falante por turno, dicas usadas e restrições. Edição cria versão nova, sem invalidar sessões antigas. Incluir conteúdo de autoria no backup. Manter modo assistido separado nos relatórios e fora da amostra autônoma.
- [ ] **C19.5** — Sem combinação válida, explicar o filtro e permitir limpá-lo. Sem rede, deixar ler a premissa ou uma dica local genérica identificada. Não mostrar fatos ocultos na prévia, na dica nem na descrição acessível.

## Aceite CP19

- [ ] Testar par proibido, dificuldade crescente, duas pessoas com objeções distintas, dica que tenta antecipar resposta, edição após sessão e importação duplicada. Repetir exercício sem dica para medir transferência.
- [ ] Aplicar as cinco rodadas do guia visual em cada tela. Testar tema claro e OLED, TalkBack, fonte 200%, interrupção e retorno. Documentar o que exige aparelho ou provedor real.
- [ ] Registrar em docs/reviews/C19.md versão, dados fictícios, esperado, observado, evidências e decisão do autor. Aceite humano pendente.
