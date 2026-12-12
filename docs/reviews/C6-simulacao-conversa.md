# Simulação C6: motor do modo Conversa

Data: 11/12/2026

**Simulação com IA no papel do gerente. Não conta para o CP6.**

## Como foi feito

- 20 casos fictícios foram gerados e validados com `validarCaso`. Todos ficaram na faixa de cobertura sorteada.
- Cada caso teve sua persona.
- Os testes foram às cegas. O gerente via só o dossiê sem os fatos ocultos, a persona sem o campo `naoAceita` e a conversa. O cliente seguia as regras de `ClienteVirtualIa`.
- Os papéis foram divididos assim:
  - c01–c10: gerente Haiku, cliente gpt-6-luna;
  - c11–c20: gerente gpt-6-luna, cliente Haiku.
- O limite foi de 8 falas do gerente por conversa.
- No fim, cada gerente deu a si mesmo uma nota nos seis critérios.
- Dois avaliadores cegos, Grok build-fast e gpt-6.1-terra, avaliaram cada conversa lendo só o caso e a conversa. Todas as 40 avaliações passaram em `problemasAvaliacaoConversa`.

## Resultados

| Medida | Valor |
|---|---|
| Nota média (média dos dois avaliadores) | 82,2 (mín. 75,5, máx. 90,5, desvio 4,0) |
| Diferença entre avaliadores | média de 2,9 pontos, máxima de 9 |
| Autoavaliação comparada aos avaliadores | +0,7 em média. O gerente Haiku se deu nota de 73 a 79 e o gpt-6-luna, de 81 a 95. |
| Correlação entre fatos descobertos e nota | 0,13 |
| Correlação entre número de falas e nota | 0,13 |

- **Fatos ocultos revelados**
  - Cliente gpt-6-luna: 18 de 20, com 2 de 2 em 8 dos 10 casos.
  - Cliente Haiku: 7 de 30, sendo 0 em 4 casos.
- **Conversas de c11 a c14**: o gerente encerrou com 3 falas e 0 fatos descobertos. Mesmo assim, essas conversas receberam 13–15/20 em descoberta, a mesma nota de conversas com 7 falas e 2 de 2 fatos.
- **Incidente do simulador**: em c15–c19, o gerente gravou a 3ª fala na pasta errada, falando de outra empresa.
  - Os dois avaliadores perceberam: escuta 7–9 e próximo passo 1–4.
  - A fala foi descartada e refeita, e as notas acima já usam as conversas corrigidas.
  - O caso mostra que o avaliador detecta quando o gerente perde o contexto.

## Problemas encontrados

1. **O cliente revela fatos por conta própria.** O gpt-6-luna respondia à pergunta e emendava "tem outro ponto…" com um fato de outro gatilho. Chegou a revelar 2 fatos num mesmo turno. O Haiku, ao contrário, segurava fatos mesmo diante de perguntas do mesmo assunto. O código só filtrava ids que não existiam ou que já tinham sido revelados.
2. **O avaliador comprime as notas e não premia a descoberta.** Toda conversa ficou entre 75 e 91. Descobrir ou não os fatos ocultos quase não mudou a nota.

## Mudanças

1. **Cliente virtual**
   - Aceita no máximo 1 fato novo por turno.
   - O prompt proíbe revelar fato por iniciativa própria. Só pode revelar o fato cujo gatilho seja do mesmo assunto da fala atual do gerente.
   - O prompt traz um exemplo em que o fato deve ser revelado e outro em que não deve.
2. **Avaliador**
   - O prompt informa quais fatos ocultos foram revelados e diz que descoberta mede sobretudo se o gerente trouxe esses fatos à tona.
   - O prompt traz faixas de referência para a nota total e pede o uso da escala inteira.
   - Depois da validação, o app aplica um teto em descoberta: `tetoDescoberta = 8 + 12 × revelados / total`. Assim, 0 de 3 dá teto 8 e 2 de 2 dá teto 20.
   - Se a nota passar do teto, o app a reduz ao teto e recalcula o total, sem rejeitar a avaliação.

Conteúdo de caso fictício; nenhuma informação de cliente real foi usada.
