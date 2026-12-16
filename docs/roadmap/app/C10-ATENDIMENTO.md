# C10 — Atendimento completo

[Índice](../APP.md) · [Guia de UX](../../../design/jornada/README.md) · [Prancha 2](../../../design/jornada/02-atendimento.png)

**Planejada · CP10 aberto**

**Dependências** — CP8 e revalidação de C6B. Independente de Gemini.

Levar a conversa ao parecer com origem verificável para cada evidência.

## Percurso no Android

Casos → Novo caso → Atendimento completo. Manter Análise e Conversa disponíveis separadamente.

- [ ] **C10.1 · Entrada** — Apresentar pedido e persona. Conversar, pedir documentos e negociar condições. Guardar o que foi revelado por turno e registrar recusas sem revelar a resposta esperada.
- [ ] **C10.2 · Interação principal** — Reunir evidências em Declarações, Documentos e Minhas hipóteses. Tocar em Ver fala 03 abre a origem. Voltar restaura o cursor do parecer. Destacar divergências só quando ambas as fontes forem conhecidas.
- [ ] **C10.3 · Decisão** — Redigir parecer, citar fatos e apontar incertezas. Salvar decisão antes de revelar a contraprova. Após responder, registrar a decisão vigente. Reservar as notas para o fim da devolutiva.

## Persistência e recuperação

- [ ] **C10.4** — Vincular IDs de caso, conversa, análise e versão do dossiê. Cada citação guarda tipo, origem e trecho. Fornecer à análise apenas o material liberado. Uma jornada não duplica caso novo nem minutos sobrepostos.
- [ ] **C10.5** — Se faltar documento, permitir registrar pendência e seguir. Se a IA falhar na transição, reabrir a seleção salva sem repetir a conversa.

## Devolutiva ao cliente · D7

- [ ] **C10.6 · Voltar ao atendimento** — Após a contraprova, mostrar a decisão vigente e abrir “Conversar com o cliente”. Se houver defesa interna, oferecer retornar com a versão revista. O comitê não é requisito. Mesmo cliente, histórico de falas e condições já comunicadas. Nunca enviar ao cliente notas privadas, raciocínio do comitê, rubrica ou fatos ainda não revelados.
- [ ] **C10.7 · Comunicar e negociar** — O gerente explica decisão, motivo, condição e próximo passo. Permitir pedir documentos, propor alternativa com ressalva ou explicar uma negativa sem prometer aprovação. A persona reage conforme as prioridades anteriores. Uma concessão só vale se compatível com a decisão. Nova informação relevante permite voltar ao parecer e criar nova versão.
- [ ] **C10.8 · Fechar** — Registrar acordo, pendência, recusa ou encerramento sem resposta. Avaliar comunicação separadamente de análise e investigação. Mostrar evidência, objeção, reescrita e alternativa comercial ligada a um fato conhecido com ressalva. Não premiar aceite do cliente por si só.
- [ ] **C10.9 · Retomar** — Guardar etapa, decisão vinculada, mensagem pendente e desfecho. Pausar sem perder rascunho. Se a resposta falhar, reenviar só o turno afetado. Não criar um caso novo, outra nota oficial ou duas sequências de revisão pelo mesmo fato.

**Teste CP10** — A Oficina Ipê pede extensão de prazo. O gerente pede comprovação e explica a pendência. O cliente contesta a exigência. Exercitar concordância e recusa, inclusive interrupção e reabertura. Verificar continuidade da persona, ausência de informação privada e um próximo passo claro em ambos os caminhos.

## Exercício de referência

O cliente declara 60 dias. Sem pedir as notas, o parecer só pode citar a fala. Ao pedir as notas, surge uma segunda fonte, sem transformar declaração em prova de pagamento.

## Aceite CP10

- [ ] Interromper em cada transição e restaurar após backup. Conferir que fatos ocultos não aparecem em busca, acessibilidade ou resumo. Comparar dois casos equivalentes com e sem investigação.
- [ ] Percentual de afirmações com origem válida e quantidade de citações quebradas. Qualquer vazamento ou referência inexistente impede aceite.
- [ ] Aplicar a [revisão de interface](../../../design/jornada/README.md#revisão-de-interface) em ambos os temas. Registrar versão, evidência, falhas e decisão do autor em docs/reviews/C10.md.
