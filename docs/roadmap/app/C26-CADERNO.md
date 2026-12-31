# C26 — Caderno do cliente

**Estado:** Condicional a CP8. **Checkpoint:** CP26. **Índice:** [APP](../APP.md).

**Resultado:** voltar ao mesmo cliente continua uma relação, e dá para ver se você evoluiu com ele.

**Pré-requisito:** CP24 e CP28. CP25 para comparar por nível.

## Subfases
- [ ] **C26.1** Guardar na ficha os fatos que o cliente contou, com o encontro e a fala de origem.
- [ ] **C26.2** O cliente lembra do que foi combinado no encontro anterior. Enviar à IA só um resumo curto e já revelado.
- [ ] **C26.3** Combinar um retorno: a promessa feita na conversa vira lembrete dentro do app, sem criar evento no calendário.
- [ ] **C26.4** Comparar por mesmo cliente, situação, nível e rubrica. Com menos de 3 encontros, mostrar os pontos sem falar em tendência.
- [ ] **C26.5** Permitir recomeçar a relação do zero sem apagar os encontros anteriores.
- [ ] **C26.6** Separar o que aconteceu ("prometeu a simulação") do que o cliente concluiu ("ele cumpre o que fala"). Toda lembrança aponta a fala de origem; sem fala, não é guardada.
- [ ] **C26.7** O app escolhe até 3 lembranças pelo assunto da fala atual. O resto fica fora do prompt.
- [ ] **C26.8** A confiança do fim de um encontro influencia o começo do próximo. Promessa não cumprida pesa contra.

## Aceite (CP26)
- No segundo encontro, o cliente cita corretamente algo do primeiro e não inventa acordo, em 5 de 5 tentativas.
- Conversas assistidas e repetições aparecem marcadas e fora da comparação.
- Uma lembrança de outro cliente nunca aparece na conversa.
- Cada fato da ficha abre a fala de onde veio.
