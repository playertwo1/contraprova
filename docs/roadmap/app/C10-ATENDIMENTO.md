# C10 — Atendimento completo

[Índice](../APP.md) · [Guia de UX](../../../design/jornada/README.md) · [Prancha 2](../../../design/jornada/02-atendimento.png)

**Planejada · CP10 aberto**

**Dependências** — CP8 e revalidação de C6B. Independente de Gemini.

Levar a conversa ao parecer com origem verificável para cada evidência.

## Percurso no Android

Casos → Novo caso → Atendimento completo. Manter Análise e Conversa disponíveis separadamente.

- [ ] **C10.1 · Entrada** — Apresentar pedido e persona. Conversar, pedir documentos e negociar condições. Guardar o que foi revelado por turno e registrar recusas sem revelar a resposta esperada.
- [ ] **C10.2 · Interação principal** — Reunir evidências em Declarações, Documentos e Minhas hipóteses. Tocar em Ver fala 03 abre a origem. Voltar restaura o cursor do parecer. Destacar divergências só quando ambas as fontes forem conhecidas.
- [ ] **C10.3 · Fechamento** — Redigir parecer, citar fatos e apontar incertezas. Salvar decisão antes de revelar a contraprova. Após resposta, mostrar notas distintas de atendimento e análise e uma pergunta a praticar.

## Persistência e recuperação

- [ ] **C10.4** — Vincular IDs de caso, conversa, análise e versão do dossiê. Cada citação guarda tipo, origem e trecho. Fornecer à análise apenas o material liberado. Uma jornada não duplica caso novo nem minutos sobrepostos.
- [ ] **C10.5** — Se faltar documento, permitir registrar pendência e seguir. Se a IA falhar na transição, reabrir a seleção salva sem repetir a conversa.

## Exercício de referência

O cliente declara 60 dias. Sem pedir as notas, o parecer só pode citar a fala. Ao pedir as notas, surge uma segunda fonte, sem transformar declaração em prova de pagamento.

## Aceite CP10

- [ ] Interromper em cada transição e restaurar após backup. Conferir que fatos ocultos não aparecem em busca, acessibilidade ou resumo. Comparar dois casos equivalentes com e sem investigação.
- [ ] Percentual de afirmações com origem válida e quantidade de citações quebradas. Qualquer vazamento ou referência inexistente impede aceite.
- [ ] Aplicar a [revisão de interface](../../../design/jornada/README.md#revisão-de-interface) em ambos os temas. Registrar versão, evidência, falhas e decisão do autor em docs/reviews/C10.md.
