# Simulação C6 — motor de casos e avaliação

Data: 11/12/2026

**simulação com IA no papel do autor — não conta para o CP6**

## Problemas observados

No teste às cegas de 10 casos, a cobertura com o pedido (`fluxo.geracaoOperacional / fluxo.servicoDividaComPedido`) ficou abaixo de 1,0 em 8 casos, e 9 de 10 decisões foram “negar” ou “pedir mais informações”. O teste informou ainda liberação de apenas 3 de 12 fatos ocultos com um modelo e 7 de 15 com outro. Nas 20 avaliações, as notas totais ficaram entre 73 e 90; analistas com confiança de 96–99% e 4–5 documentos faltando receberam 6/10 em Incerteza.

## Mudanças

1. O gerador sorteia uma situação de crédito por caso, com pesos 40/40/20 e faixa de cobertura própria, e mantém a situação nas tentativas seguintes. Cobertura fora da faixa reprova a resposta e entra no feedback da próxima tentativa. O prompt direciona a dificuldade para fatos ocultos e pontos a investigar, sem depender de números obviamente ruins.
2. O investigador libera fatos quando a pergunta aborda o mesmo assunto do gatilho, inclusive com sinônimos ou formulação indireta; perguntas genéricas ou de assunto vizinho não liberam. Quando libera, a resposta deve revelar o fato naturalmente.
3. O avaliador recebe faixas de referência por critério e instrução para usar a escala inteira. Se a confiança final for ao menos 90% com três ou mais documentos faltando, o app limita Incerteza a 4/10, explica o ajuste no comentário e recalcula o total.

Conteúdo de caso fictício; nenhuma informação de cliente real foi usada.
