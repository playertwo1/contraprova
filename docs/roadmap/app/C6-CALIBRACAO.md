# C6 — Calibração

**Estado:** Em andamento: ferramentas no app; rodadas e notas do autor pendentes. **Checkpoint:** CP6. **Índice:** [APP](../APP.md).

**Resultado:** Personagens, casos e contraprova foram conferidos pelo autor e estão bons para virar hábito. (pré-mortem)

**Pré-requisito:** CP4, CP5 e [CP6A](C6A-CONFIABILIDADE-TREINAMENTO.md) aprovados. As simulações de [Análise](../../reviews/C6-simulacao.md) e [Conversa](../../reviews/C6-simulacao-conversa.md) servem de referência para as regressões. O aceite exige os exercícios do autor.

**Referência de método:** [melanieyes/grading-tool](https://github.com/melanieyes/grading-tool) (`docs/CALIBRATION.md`). Aproveitamos o erro normalizado pelo máximo, o sentido do erro, o foco de revisão com casos concordantes e a melhor versão guardada. Não copiamos o loop automático de reescrita: com 10 casos ele aprenderia o estilo de um só avaliador, e o próprio projeto alerta para esse viés.

## Apoio no app
- [x] **Ficha cega** — Ajustes → Calibração → "Dar minha nota antes da IA". A nota do autor por critério é pedida antes da nota da IA, com opção de pular. A sessão guarda a nota, o comentário, a versão da régua e o modelo.
- [x] **Resumo** — Ajustes → Calibração mostra, por régua, versão e modelo, o erro médio por critério, a tolerância e o sentido do erro a partir de 5 sessões. Atende à conta da C6.2.
- [x] **Nota para a IA** — no fim do resultado de cada conversa e análise, de 1 a 5, com comentário opcional.
- [x] **Registro de uso** — Ajustes → Registro de uso guarda no aparelho telas, chamadas de IA, falhas e anotações. "Enviar registro" gera o arquivo para análise. Não leva conta, chaves, diário nem ritmo da voz.

As notas do autor nunca entram no pedido enviado à IA avaliadora.

## Subfases
- [ ] **C6.0** Antes da nota do autor, rodar o avaliador 3 vezes no mesmo caso, em 2 casos de cada modo. Se um critério variar mais que a tolerância, tratar como instabilidade do papel (modelo ou prompt), não como divergência com o autor. Registrar em `docs/reviews/C6.md`.
- [ ] **C6.1** 10 casos jogados e notados pelo autor (5 Análise, 5 Conversa), em pelo menos 3 dias. Outra IA no papel do autor não conta. O autor dá a nota por critério antes de ver a nota da IA.
- [ ] **C6.2** Comparar nota da IA × nota do autor por critério em [`docs/reviews/C6.md`](../../reviews/C6.md): diferença em pontos e em % do máximo, sentido (IA acima ou abaixo) e MAE normalizado por critério.
- [ ] **C6.3** Para cada critério fora da tolerância, caso fraco ou persona genérica, ajustar prompt ou modelo do papel e versionar o prompt. O ajuste segue o foco de revisão abaixo.
- [ ] **C6.4** Medir de novo depois do ajuste, nos mesmos casos. Se a versão nova piorar o MAE normalizado ou mudar a nota de um caso concordante, voltar à melhor versão registrada.

## Foco de revisão (C6.3)
Cada ajuste de prompt do avaliador parte de um registro com:
1. **Sentido do erro por critério.** IA acima, abaixo ou nos dois sentidos, com a média de cada lado. Erro só para um lado pede descrição de nota cheia, parcial e baixa mais rígida ou mais generosa. Erro nos dois sentidos indica critério ambíguo: reescrever a pergunta do critério.
2. **Até 3 casos discordantes** com o trecho do autor ou as mensagens citadas, a justificativa da IA e o comentário do autor.
3. **Até 2 casos concordantes** do mesmo critério. A versão nova precisa manter a nota deles.
4. **Diagnóstico separado.** Rubrica frouxa ou rígida (corrige no prompt) ou leitura errada de um caso isolado (não muda o prompt; registra como ruído).

Limite de 3 rodadas de ajuste por papel. Depois disso, a decisão sobre modelo ou critério é do autor.

## Aceite (CP6)
- **Tolerância por critério:** diferença ≤ 10% do máximo do critério, arredondada para baixo em pontos inteiros.
  - Análise: Capacidade de pagamento ≤ 3, Evidências ≤ 2, Risco ≤ 2, Justificativa ≤ 1, Incerteza ≤ 1.
  - Conversa: Descoberta ≤ 2, Escuta ≤ 2, Clareza, Objeções, Ética e Próximo passo ≤ 1.
- Dentro da tolerância, na média dos casos, em 4 de 5 critérios da Análise e 5 de 6 da Conversa, ou ajuste registrado com nova medição.
- Nenhum critério com erro sempre no mesmo sentido em todos os 5 casos do modo.
- No máximo 2 dos últimos 10 casos marcados "caso fraco".

## Experiência e validação · Calibração sem induzir a nota

[Índice](../APP.md) · [Guia de interface e pranchas](../../../design/jornada/README.md)

**Fluxo** — Avaliar primeiro em ficha cega por critério. Revelar a nota do modelo só depois do registro humano. Na comparação, abrir a evidência que explica cada divergência.

**Estados e recuperação** — Congelar a versão de caso, prompt e modelo. Se faltar avaliação humana, manter o item pendente. Usar pares que diferem em uma evidência e testar se o critério certo responde à mudança.

**Roteiro de revalidação** — Aplicar as tolerâncias existentes sobre cinco análises e cinco conversas em ao menos três dias. Separar instabilidade entre repetições de divergência com o autor. Guardar a melhor versão e motivos de rejeição.

Aplicar a revisão de interface do guia. Registrar versão, evidências e pendências do autor no checkpoint correspondente.

## Controle de regressão de negociação

Usar a primeira entrega de [C21](C21-LABORATORIO.md) na preparação de CP6. Não esperar a interface avançada. Separar exemplo bom e fraco com uma única intervenção diferente. A nota humana fica oculta ao avaliador. Comparar o sentido do erro por critério antes de rever o prompt. Não transportar o limite de um ponto da escala 1–5 para a rubrica Android.
