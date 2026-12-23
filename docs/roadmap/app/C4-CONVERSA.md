# C4 — Conversa

**Estado:** Código pronto; falta o aceite CP4 no aparelho (uma conversa completa avaliada com citações válidas). **Checkpoint:** CP4. **Índice:** [APP](../APP.md).

**Resultado:** O mesmo caso pode ser treinado como conversa com o cliente virtual, avaliada por 6 critérios com citação das mensagens.

**Pré-requisito:** CP1 aprovado (pode andar junto com C2–C3).

## Subfases
- [x] **C4.1** Copiar do Negotiation Arena o motor de conversa: turnos, fatos ocultos liberados por boas perguntas, limite de falas, avaliação por 6 critérios com validação de citações. (D3, D14) — `4ce6ba7`, `4048dc1`
- [x] **C4.2** Gerar a persona a partir do caso da C1 (temperamento, fatos ocultos coerentes com o dossiê). (D7) — `4ce6ba7`, `4048dc1`
- [x] **C4.3** Telas Escolher persona, Conversa e Resultado da Conversa (referência: `design/stitch/` 13, 14, 16). — `4ce6ba7`, `4048dc1`
- [x] **C4.4** Replay comentado turno a turno (referência 17). — `4ce6ba7`, `4048dc1`

## Aceite (CP4)
- Uma conversa completa no celular, avaliada com citações válidas.
- Teste: avaliação que cita mensagem inexistente vira erro, sem nota.

## Experiência e validação · Conversar com uma persona

[Índice](../APP.md) · [Guia de interface e pranchas](../../../design/jornada/README.md)

**Fluxo** — Dossiê → Persona → Conversa → Resultado → Replay. Mostrar a fala atual e o limite de 12, deixar o campo acima do teclado e identificar interlocutor sem depender do avatar.

**Estados e recuperação** — Em envio incerto, reter a mensagem e impedir duplicação. Preservar personalidade e concessões na retomada. Na última fala, indicar que a próxima etapa é a avaliação.

**Roteiro de revalidação** — Usar duas personas com limite igual e estilos distintos. Verificar seis critérios, link para fala, objeção e reescrita. Reabrir o replay sem reagendar uma revisão concluída.

Aplicar a revisão de interface do guia. Registrar versão, evidências e pendências do autor no checkpoint correspondente.

## Paridade com o Arena · feedback

- [x] Separar desfecho, resumo com fonte, ponto forte comprovado e oportunidade de melhoria. Não inventar elogio quando não houver evidência. Para cada crítica indicar fala do gerente, motivo e reescrita. Reservar falas do cliente para contexto.
- [x] Testar uma fala válida, lista mista filtrada, só cliente, ID ausente e comentário sem fonte. Manter as seis dimensões e o teto de descoberta. Distinguir recusa do cliente de mau desempenho.
- [x] Reproduzir em Android o percurso de preparação, pergunta, objeção, fechamento e replay do Maestro do Arena com dados fictícios e provedor simulado. Registrar separadamente o CP4 real.

**Progresso em 23/12/2026:** o resultado separa Desfecho, Ponto forte e O que melhorar, com a fala citada; comentários de mérito em fala do cliente são descartados; o avaliador (v4) não trata recusa como mau desempenho. O resumo mostra em “Baseado em” até três falas da sessão indicadas pelo avaliador; ids inexistentes são descartados e avaliações antigas continuam abrindo sem fonte.

**Percurso no Android (23/12/2026):** `PercursoConversaTest` vai do dossiê ao replay na MainActivity, com motores reais e provedor simulado: PASS no emulador API 36, na suíte instrumentada completa (130 testes, 0 falhas). CP4 com IA real: NOT_RUN.

**Fala mais humana:** cliente virtual v5, treinador v3 e avaliador v6 usam padrões do [humanizer](https://github.com/blader/humanizer) (MIT) adaptados para fala em pt-BR; as sugestões rápidas offline foram reescritas no mesmo tom. Comparação de falas feita só com modelo substituto; com a IA da OpenAI: NOT_RUN.
