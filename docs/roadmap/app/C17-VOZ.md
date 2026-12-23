# C17 — Atendimento por voz

[Índice](../APP.md) · [Auditoria do Arena](../../reviews/AUDITORIA-NEGOTIATION-ARENA.md) · [Guia visual](../../../design/jornada/README.md)

**Em andamento · CP17 aberto** — CP4 e C6B. C17.1 e C17.2 estão em código ([evidências](../../reviews/C17.md)); a marcação não inclui aceite no aparelho. Independente de C10 e do segundo provedor.

Conversar com as mãos livres ou ditar uma resposta e revisá-la antes do envio. A mesma transcrição alimenta o replay.

**Referência** — Voz.kt, Whisper.kt e ModoVozTest. O checkpoint de voz do desktop ficou pendente no STATE do Arena.

## Percurso e entregas

- [x] **C17.1 · Entrada** — Conversa → microfone → explicação de uso → consentimento → permissão do sistema. Informar se o reconhecimento disponível é local ou remoto e permitir continuar por texto.
- [x] **C17.2 · Primeira entrega** — Começar com ditado por toque, transcrição editável, cancelar, enviar uma única vez e ouvir a resposta. Ao interromper o cliente, parar a síntese antes de abrir o microfone. Acrescentar modo contínuo só depois de validar esse ciclo.
- [ ] **C17.3 · Ampliação** — Usar recursos Android, avaliar disponibilidade de pt-BR, suporte offline e custo antes de escolher motor. Não portar executáveis Whisper, processos ou downloads Windows. Medir tempo até a transcrição, consumo e custo por sessão comparável.

## Estado local e recuperação

- [x] **C17.4** — Persistir texto confirmado e, se autorizado, duração, pausas e palavras por minuto. Excluir áudio temporário em sucesso, cancelamento e erro. Limpar resíduos na próxima abertura. Sem áudio em logs ou backups. Revogar impede nova captação.
- [ ] **C17.5** — Permissão negada, telefonema, fone desconectado, ruído, segundo plano e ausência de motor devem preservar o rascunho e oferecer teclado. Indicador textual Gravando, botão Parar acessível e legenda durante síntese.

## Aceite CP17

- [ ] Testar com microfone e fones reais. Cancelar antes do envio, corrigir número transcrito e verificar uma só mensagem. Auditar resíduos após falha e revogação. Ritmo é descritivo e não altera nota.
- [ ] Aplicar as cinco rodadas do guia visual em cada tela. Testar tema claro e OLED, TalkBack, fonte 200%, interrupção e retorno. Documentar o que exige aparelho ou provedor real.
- [ ] Registrar em docs/reviews/C17.md versão, dados fictícios, esperado, observado, evidências e decisão do autor. Aceite humano pendente.
