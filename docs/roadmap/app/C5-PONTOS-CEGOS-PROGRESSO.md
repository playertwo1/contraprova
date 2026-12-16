# C5 — Pontos cegos e progresso

**Estado:** Código pronto; falta o aceite CP5 no aparelho (Progresso com as 4 métricas da D9 com dados reais). **Checkpoint:** CP5. **Índice:** [APP](../APP.md).

**Resultado:** O autor vê o que esqueceu neste caso e ao longo do tempo, a meta da semana e o diário de uso real.

**Pré-requisito:** CP3 aprovado.

## Subfases
- [x] **C5.1** Mapa de pontos cegos do caso: perguntas não feitas e riscos não citados. (D6) — `ccdfd48`, `d06d1be`
- [x] **C5.2** Recorrentes: mesma pergunta-chave ou risco esquecido em ≥ 3 dos últimos 10 casos novos (repetido não conta). (D12) — `ccdfd48`, `d06d1be`
- [x] **C5.3** Início: meta da semana (3 sessões), caso do dia, atalhos para os dois modos, revisões pendentes. — `ccdfd48`, `d06d1be`
- [x] **C5.4** Revisão espaçada (1, 3, 7 dias) dos pontos cegos e dos erros da Conversa. — `ccdfd48`, `d06d1be`
- [x] **C5.5** Diário "levei para o trabalho" e histórico de casos com filtro por modo e setor. (D9) — `ccdfd48`, `d06d1be`

## Aceite (CP5)
- Teste de unidade da regra de recorrência (3 em 10, caso repetido ignorado).
- Tela de progresso mostra as 4 métricas da D9 com dados reais do aparelho.

## Experiência e validação · Transformar feedback em prática

[Índice](../APP.md) · [Guia de interface e pranchas](../../../design/jornada/README.md)

**Fluxo** — Resultado → Mapa → Revisão → Diário. Destacar um ponto aplicável e sua evidência. Distinguir ausência de mapa de ausência de erros. No diário, orientar a registrar apenas a pergunta aprendida, sem dados reais.

**Estados e recuperação** — Durante a gravação, proteger contra repetição de toque. Se a operação falhar, reter o texto. Ao concluir uma revisão, informar a próxima data e oferecer a seguinte.

**Roteiro de revalidação** — Testar 2 e 3 esquecimentos em dez casos novos, repetição e item não aplicável. Verificar datas 1/3/7, histórico após backup e vínculo com o caso original.

Aplicar a revisão de interface do guia. Registrar versão, evidências e pendências do autor no checkpoint correspondente.
