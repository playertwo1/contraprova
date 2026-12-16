# C14 — Evolução temporal das empresas

[Índice](../APP.md) · [Guia de UX](../../../design/jornada/README.md) · [Prancha 3](../../../design/jornada/03-evolucao.png)

**Planejada · CP14 aberto**

**Dependências** — CP10. Reutiliza a origem de evidências e o histórico de decisões.

Revisitar uma empresa e separar a qualidade do raciocínio original do desfecho posterior.

## Percurso no Android

Casos → Empresa concluída → Seis meses depois. Explicar que o tempo e os acontecimentos são simulados.

- [ ] **C14.1 · Entrada** — Antes de revelar o futuro, recuperar a decisão e pedir uma previsão curta sobre sinais a acompanhar. Preservar a versão inicial mesmo se o usuário pular a previsão.
- [ ] **C14.2 · Interação principal** — Apresentar contratos, faturamento, dívidas e comportamento alterados. Para cada dado mostrar período, unidade, origem e valor anterior. Permitir ver apenas alterações.
- [ ] **C14.3 · Fechamento** — Pedir nova interpretação e decisão. No retorno distinguir sinais conhecidos, inferências e eventos imprevisíveis. Mostrar o parecer anterior em leitura e oferecer nova defesa.

## Persistência e recuperação

- [ ] **C14.4** — Guardar cenário derivado, data simulada, caso de origem e mudanças justificadas. Validar consistência de saldos e datas. Separar tempo simulado de calendário de revisão e contar como acompanhamento.
- [ ] **C14.5** — Se uma mudança contradizer o ponto inicial, rejeitar a continuação e preservar o original. Mostrar dado ausente explicitamente. Não gerar outros futuros a cada reabertura.

## Exercício de referência

Prazo médio passa de 60 para 75 dias. Perguntar o que mudou e qual fonte verificar. A sequência temporal sozinha não demonstra causa.

## Aceite CP14

- [ ] Cruzar decisão bem e mal sustentada com desfecho favorável e adverso. Nos quatro cenários preservar a primeira nota. Reabrir offline e conferir os mesmos eventos.
- [ ] Precisão ao identificar sinais prévios e eventos novos. Reprovar se o resultado futuro contaminar a avaliação feita no passado.
- [ ] Aplicar a [revisão de interface](../../../design/jornada/README.md#revisão-de-interface) em ambos os temas. Registrar versão, evidência, falhas e decisão do autor em docs/reviews/C14.md.
