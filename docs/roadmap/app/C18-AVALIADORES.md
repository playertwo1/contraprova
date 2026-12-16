# C18 — Autoavaliação e duas avaliações independentes

[Índice](../APP.md) · [Auditoria do Arena](../../reviews/AUDITORIA-NEGOTIATION-ARENA.md) · [Guia visual](../../../design/jornada/README.md)

**Planejada · CP18 aberto** — CP6 e rubrica versionada. C9 só é necessário se o segundo modelo depender dele.

Entender onde o gerente e dois avaliadores discordam sem substituir a avaliação oficial.

**Referência** — Motor.avaliarSegundo, minhaNota, DoisAvaliadoresTest e CalibracaoE2eTest.

## Percurso e entregas

- [ ] **C18.1 · Entrada** — Resultado → Minha nota opcional antes da revelação → Ver avaliação → Solicitar segunda opinião com modelo, destino e custo adicional indicados.
- [ ] **C18.2 · Primeira entrega** — Guardar nota pessoal por critério ou escolha de pular. Congelar conversa, rubrica, versão de prompt e conjunto de evidências. Executar segunda avaliação sem enviar primeira nota, comentários ou autoavaliação.
- [ ] **C18.3 · Ampliação** — Comparar por critério com faixas e fontes navegáveis. Exibir diferença em pontos e percentual do máximo na mesma escala. Aplicar tolerância definida em C6, nunca copiar automaticamente o limiar de um ponto do Arena.

## Estado local e recuperação

- [ ] **C18.4** — Separar avaliação oficial, pessoal e secundária por sessão e versão. Não calcular média automática. Se o mesmo modelo for repetido, identificar como repetição. Apenas a oficial gera progresso e revisões.
- [ ] **C18.5** — Em falha parcial manter a primeira visível, permitir tentar apenas a segunda. Se faltarem evidências ou as rubricas forem incompatíveis, impedir a comparação e explicar. Em largura compacta empilhar cartões por critério.

## Aceite CP18

- [ ] Testar concordância, divergência, segunda IA indisponível, citações mistas, mesma IA duas vezes e restauração de sessão antiga. Conferir que uma segunda opinião não altera D9 nem a agenda.
- [ ] Aplicar as cinco rodadas do guia visual em cada tela. Testar tema claro e OLED, TalkBack, fonte 200%, interrupção e retorno. Documentar o que exige aparelho ou provedor real.
- [ ] Registrar em docs/reviews/C18.md versão, dados fictícios, esperado, observado, evidências e decisão do autor. Aceite humano pendente.
