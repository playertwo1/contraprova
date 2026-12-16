# C12 — Replay com caminhos alternativos

[Índice](../APP.md) · [Guia de UX](../../../design/jornada/README.md) · [Prancha 3](../../../design/jornada/03-evolucao.png)

**Planejada · CP12 aberto**

**Dependências** — CP10 e replay de C4. Pode avançar junto de C11.

Experimentar outra abordagem e observar que informação ela permitiu obter.

## Percurso no Android

Casos → Conversa concluída → Replay → selecionar uma fala do gerente → Tentar outra resposta.

- [ ] **C12.1 · Entrada** — Exibir até o turno escolhido, identificar autor e deixar explícito que a original continuará disponível. Criar uma alternativa com o mesmo estado anterior à fala substituída.
- [ ] **C12.2 · Interação principal** — Escrever outra pergunta e continuar com a mesma persona e limites. Mostrar no topo “Alternativa” e permitir retornar ao original sem descartar o rascunho.
- [ ] **C12.3 · Fechamento** — Comparar informações descobertas, objeções, concessões, qualidade da pergunta e fontes para a decisão. Em tela estreita, alternar Original e Alternativa mantendo o mesmo critério visível.

## Persistência e recuperação

- [ ] **C12.4** — Salvar ID da conversa original, turno de corte e novos eventos. Compartilhar apenas o prefixo imutável. Reconstruir fatos liberados até o corte. Marcar como repetição nas métricas e manter a nota oficial.
- [ ] **C12.5** — Sem rede, permitir consultar as duas versões existentes. Se a geração falhar, conservar a nova pergunta e não criar uma segunda alternativa no retry.

## Exercício de referência

Trocar “Qual é o prazo?” por “Posso conferir as notas?”. Mostrar quais documentos surgiram em cada caminho e quais objeções ficaram abertas.

## Aceite CP12

- [ ] Ramificar antes de uma revelação. Garantir que o novo cliente não conhece os turnos posteriores. Restaurar backup e comparar o conteúdo original antes e depois.
- [ ] Comparações concluídas e evidências novas por tentativa. Bloquear qualquer modificação no original ou promoção de repetição a caso novo.
- [ ] Aplicar a [revisão de interface](../../../design/jornada/README.md#revisão-de-interface) em ambos os temas. Registrar versão, evidência, falhas e decisão do autor em docs/reviews/C12.md.

## Evoluir a repetição já disponível

- [ ] Preservar “Continuar depois desta fala” com o prefixo inclusivo de Feedback.kt. Acrescentar “Trocar minha pergunta” só em fala do gerente, cortando antes dela. Mostrar o último contexto do cliente e o texto original separado do editor.
- [ ] Registrar eventos de revelação, humor e concessões por turno para novas sessões. Restaurar apenas eventos anteriores ao corte. Não copiar fatos futuros. Sessões antigas sem eventos oferecem repetição simples com aviso ou reinício integral.
- [ ] Provar em teste que o caminho A conserva fatos conhecidos e o B não herda a resposta substituída. Comparar pela mesma versão de rubrica e marcar diferenças de modelo. Preservar a semântica dos testes de repetição existentes.
