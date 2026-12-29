# C27 — Dois na mesa e clientes criados por você

**Estado:** Condicional a CP8. **Checkpoint:** CP27. **Índice:** [APP](../APP.md).

**Resultado:** treinar com dois decisores que discordam e montar um cliente fictício parecido com a conversa de amanhã.

**Pré-requisito:** CP25 e CP28.

**Origem:** modo duelo de `Prompts.kt` e validação de conteúdo de `Modelos.kt` no Arena.

## Subfases
- [ ] **C27.1** Conversa com dois clientes: cada fala tem autor, e o gerente responde a um ou aos dois.
- [ ] **C27.2** Prioridades em conflito declaradas antes da conversa. A avaliação verifica se as duas pessoas foram atendidas.
- [ ] **C27.3** Em voz alta, uma voz para cada pessoa quando o aparelho tiver duas em português. Se não tiver, dizer o nome antes da fala.
- [ ] **C27.4** Criar cliente: nome, negócio, jeito, três objeções e o que ele esconde. Testar uma conversa antes de salvar.
- [ ] **C27.5** Criar situação com missão e critério de sucesso.
- [ ] **C27.6** Editar gera nova versão. Encontros antigos continuam com a versão em que foram jogados.
- [ ] **C27.7** Aviso contra dados reais no formulário e bloqueio de CPF e CNPJ.
- [ ] **C27.8** O editor usa a ficha da C28: escolher um jeito pronto, completar história e exemplos. As notas do autor ficam só na tela e nunca vão para a IA.
- [ ] **C27.9** Na mesa com dois, cada pessoa tem confiança e preocupação próprias. Convencer uma não convence a outra.

## Aceite (CP27)
- Dez trocas com dois decisores sem fala atribuída à pessoa errada.
- Cliente com menos de três objeções não é salvo, e a tela diz o que falta.
- Editar um cliente não altera nota nem replay de encontro anterior.
- Conteúdo criado entra e volta no backup.
