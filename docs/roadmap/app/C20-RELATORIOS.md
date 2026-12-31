# C20 — Relatórios individuais em PDF

[Índice](../APP.md) · [Auditoria do Arena](../../reviews/AUDITORIA-NEGOTIATION-ARENA.md) · [Guia visual](../../../design/jornada/README.md)

**Em código · CP20 aberto** (geração em `relatorio/`, conferida por leitura em 29/12/2026 e [auditada em 31/12](../../reviews/C20.md); aceite no aparelho pendente) — CP8 para período fechado. Usar C13 e C15 conforme disponibilidade.

Guardar uma avaliação ou um resumo de desenvolvimento em arquivo legível, sob controle do usuário.

**Referência** — ExportadorPdf.exportar e ExportadorPdfTest. Reutilizar conteúdo e testes de paginação, não a dependência desktop.

## Percurso e entregas

- [ ] **C20.1 · Entrada** — Resultado ou Progresso → Exportar → Sessão ou período → escolher seções → prévia → escolher destino Android. Compartilhar somente em ação separada e explícita.
- [ ] **C20.2 · Primeira entrega** — Gerar primeiro relatório de sessão com data, empresa fictícia, rubrica, modelo, critérios, trechos e reescritas. Depois incluir progresso, denominadores, pontos recorrentes, plano e perguntas de prática.
- [ ] **C20.3 · Ampliação** — Manter sumário textual acessível, unidades e datas, cabeçalho repetido e páginas numeradas. Quebrar textos longos sem separar nota de sua evidência. Identificar sessões assistidas, amostra curta e intervalos sem dados.

## Estado local e recuperação

- [ ] **C20.4** — Gerar localmente a partir de uma leitura consistente. Não incluir diário, transcrição completa, credenciais ou identificadores de conta por padrão. Nunca exportar segredos ou áudio. Limpar temporários ao concluir ou cancelar.
- [ ] **C20.5** — Sem dados, indicar como começar. Ao cancelar o seletor ou faltar espaço, manter a prévia e informar que o arquivo não foi concluído. Não reenviar dados à IA para montar o PDF.

## Aceite CP20

- [ ] Conferir acentos, nomes longos, zero e muitas sessões, quebra de página, leitura offline e abertura em leitor externo. Comparar valores com o painel e testar cancelamento sem arquivo parcial no destino.
- [ ] Aplicar as cinco rodadas do guia visual em cada tela. Testar tema claro e OLED, TalkBack, fonte 200%, interrupção e retorno. Documentar o que exige aparelho ou provedor real.
- [ ] Registrar em docs/reviews/C20.md versão, dados fictícios, esperado, observado, evidências e decisão do autor. Aceite humano pendente.
