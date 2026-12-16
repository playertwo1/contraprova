# C16 — Revisão adaptativa avançada

[Índice](../APP.md) · [Guia de UX](../../../design/jornada/README.md) · [Prancha 4](../../../design/jornada/04-plano.png)

**Planejada · CP16 aberto**

**Dependências** — CP13, CP15 e histórico de respostas suficiente para comparar agendas.

Ajustar o intervalo de revisão à dificuldade observada sem sobrecarregar a semana.

## Percurso no Android

Progresso → Revisões → Agenda. Manter a agenda atual como padrão e mostrar prévia antes de ativar o piloto.

- [ ] **C16.1 · Entrada** — Registrar pergunta, data prevista e real, resposta e dificuldade. Solicitar recuperação ativa antes de revelar exemplo ou explicação. Permitir encerrar e continuar depois.
- [ ] **C16.2 · Interação principal** — Simular a agenda atual e uma candidata inspirada em FSRS sobre o mesmo histórico fictício. Comparar carga diária, atrasos e intervalos. Documentar o mapeamento entre as respostas atuais e a escala candidata.
- [ ] **C16.3 · Fechamento** — Se a simulação for viável, oferecer piloto reversível. Mostrar por que a próxima revisão mudou. Permitir voltar à agenda anterior preservando todo o histórico.

## Persistência e recuperação

- [ ] **C16.4** — Versionar o algoritmo e manter eventos de revisão separados das previsões. Garantir uma próxima data por item. Importar backups anteriores com a regra original e manter itens concluídos encerrados.
- [ ] **C16.5** — Histórico curto mantém 1/3/7. Se faltar parâmetro ou houver data inválida, preservar o último agendamento válido. Limitar a carga conforme o plano e mostrar pendências deslocadas.

## Exercício de referência

Comparar dois itens com a mesma idade e respostas distintas. Mostrar o motivo do intervalo escolhido para cada um, sem tratar autoconfiança como acerto comprovado.

## Aceite CP16

- [ ] Testar atraso, toque duplo, virada de dia, troca e reversão de agenda e importação. Em piloto prospectivo usar perguntas inéditas equivalentes, mesma janela e orçamento de minutos.
- [ ] Retenção em perguntas inéditas por minuto e carga semanal. Definir mínimo de observações e tolerância de carga antes do piloto. Sem ganho confiável, manter o método vigente.
- [ ] Aplicar a [revisão de interface](../../../design/jornada/README.md#revisão-de-interface) em ambos os temas. Registrar versão, evidência, falhas e decisão do autor em docs/reviews/C16.md.

## Objeções reais da conversa fictícia

- [ ] Guardar mensagem, tipo de objeção, critério associado e tentativa do gerente. Usar o vínculo explícito antes de recorrer à classificação textual. Não agendar toda objeção possível da persona.
- [ ] Na revisão mostrar o contexto, pedir nova fala e só depois revelar a reescrita. Testar duas objeções parecidas em mensagens distintas e reabertura da mesma mensagem sem duplicação.
