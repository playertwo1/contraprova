# C28 — Clientes com personalidade

**Estado:** Em código (aceite com IA real e teste cego do autor pendentes). **Checkpoint:** CP28. **Índice:** [APP](../APP.md) · [Resultados](../../reviews/C28.md).

**Resultado:** cada cliente tem história, limites e um jeito que se reconhece sem ver o nome, e reage ao que o gerente fez ao longo da conversa.

**Pré-requisito:** C23 em código. Ordem aprovada pelo autor em 29/12/2026: C23 → C28 → C24. Vale já para as conversas que nascem de um caso; a C24 usa a mesma ficha.

**Origem:** [estudo de TinyTroupe, eliza e character card](../../reviews/PERSONALIDADE-CLIENTES-2026-12-29.md). Ideias adaptadas, sem dependência nova.

## Subfases
- [x] **C28.1** Ficha nova, com campos opcionais: história, crenças, o que sabe e não sabe, pessoas em volta, e como age quando confia e quando desconfia. Conversa e backup antigos abrem sem mudança.
- [x] **C28.2** Limitar o que o cliente sabe. O prompt recebe só a parte do dossiê que cabe ao cargo dele e deixa de levar os fatos escondidos duas vezes. Teste: nenhum fato escondido pode cair no que ele "não sabe".
- [x] **C28.3** Escrever as fichas dos 6 clientes do elenco, para teste no laboratório; a [C24](C24-CLIENTES.md) as leva para o app. Cada uma tem de 3 a 4 trocas de exemplo, para ensinar a voz. O app recusa resposta que copie um exemplo, e um teste impede exemplo com fato escondido.
- [x] **C28.4** Trocar cada temperamento de uma palavra (Cauteloso, Cético, Apressado, Defensivo, Colaborativo) por um jeito com crença e comportamento. O gerador usa o jeito e evita repetir nome, crença e abertura das 5 últimas personas.
- [x] **C28.5** Estado entre as falas: confiança de 0 a 4, emoção de uma lista fechada e a preocupação em aberto. A IA propõe; o app limita a um passo por fala e guarda qual fala causou a mudança. O estado muda o tom, nunca libera fato.
- [x] **C28.6** Repetir voz, estado e limites em até 3 linhas depois do histórico. Comparar com e sem no laboratório; se não melhorar, retirar.
- [x] **C28.7** Conferir cada fala com regras locais: começo igual ao da anterior, frase repetida, exemplo copiado e emoção fora da lista. Usar o limite atual de 3 tentativas, sem chamada extra para avaliar.
- [x] **C28.8** Mostrar no replay onde a confiança subiu ou caiu e por causa de qual fala. Durante a conversa, a tela continua mostrando só o humor.

## Aceite (CP28)
- O autor lê 12 falas sem nome, de 6 clientes, e acerta o dono de pelo menos 9.
- Perguntado duas vezes sobre o mesmo ponto na mesma conversa, o cliente não se contradiz, em 5 de 5 tentativas com IA real.
- Pergunta técnica fora do que ele sabe não gera número inventado, em 5 de 5.
- Pressão derruba a confiança e escuta recupera aos poucos, com a fala certa apontada no replay.
- Todos os testes de fato escondido continuam passando. Nenhum fato sai só por confiança alta.
- O avaliador não recebe o estado, e a mesma conversa mantém a nota dentro da variação medida na C6.0.
- Tokens e tempo por fala medidos contra a versão atual (`cliente-virtual-v5`). Se passar de 25% a mais em qualquer um, cortar campos antes de aprovar.
- Nenhum cliente ofende, e nenhum traço se apoia em idade, cidade, gênero ou setor.
