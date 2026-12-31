# C24 — Clientes: elenco e encontros

**Estado:** Em código (aceite manual com IA real no aparelho pendente). **Checkpoint:** CP24. **Índice:** [APP](../APP.md) · [Resultados](../../reviews/C24.md).

**Resultado:** o autor escolhe um possível cliente, escolhe o assunto e conversa, sem precisar gerar um caso de crédito.

**Pré-requisito:** C22 em código. Aba Clientes da C23.2. [C28](C28-PERSONALIDADE.md) em código.

**Origem:** `personas.json`, `cenarios.json` e `PARES_PROIBIDOS` do Negotiation Arena, copiados sem editar aquele repositório (D14). [Comparativo](../../reviews/ARENA-NO-APP-2026-12-29.md).

## Subfases
- [x] **C24.1** Permitir sessão de conversa sem `Caso`: origem "caso" ou "encontro", com cliente, situação, nível e versão do conteúdo. Migração do Room testada com banco da versão anterior.
- [x] **C24.2** Trazer 6 clientes e 8 situações como conteúdo embarcado e versionado. Conferir por teste: ids únicos, 3 objeções, fatos com gatilho e missão preenchida. Os clientes usam as fichas já escritas na C28.3.
- [x] **C24.3** Aplicar os 4 pares proibidos e explicar na tela por que a situação não aparece para aquele cliente.
- [x] **C24.4** Tela Clientes e ficha: jeito, o que pesa, o que irrita e encontros anteriores. Fato ainda não revelado nunca aparece, nem no texto lido pelo TalkBack.
- [x] **C24.5** Preparar encontro: situação com missão, nível e treinador ligado ou não.
- [x] **C24.6** Cliente virtual responde a partir da persona e da situação. A avaliação mostra se a missão foi cumprida, separada da nota.
- [x] **C24.7** Contar encontro para a meta semanal (D9), como conversa com duração medida, e deixá-lo fora do indicador de pontos cegos. Decidido pelo autor em 29/12/2026.
- [x] **C24.8** Incluir encontros no histórico, no replay, no PDF e no backup.
- [x] **C24.9** Três aberturas por cliente. A situação diz quem fala primeiro, e a abertura do encontro anterior não se repete. Nenhuma abertura entrega fato escondido.
- [ ] **C24.10** Fala de chegada na transcrição e no pedido ao avaliador quando o gerente abre o encontro. Só depois das 10 notas da C6.1. (D19)

## Aceite (CP24)
- Um encontro completo com cada um dos 6 clientes, em pelo menos 4 situações, feito pelo autor.
- Fechar o app no meio e retomar no mesmo turno, sem mensagem repetida.
- Backup antigo importa sem erro. Backup novo restaura encontros sem duplicar.
- Nenhum fato escondido aparece em ficha, busca ou preparação.
- Esta fase não muda as conversas ligadas a casos.
- Dois encontros seguidos com o mesmo cliente começam de formas diferentes.
