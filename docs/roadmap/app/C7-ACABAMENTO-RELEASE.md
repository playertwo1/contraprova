# C7 — Acabamento e release

**Estado:** Em andamento (CP6 pendente: autor pediu para seguir; a release v1.0.0 espera CP6 e aprovação do autor). **Checkpoint:** CP7. **Índice:** [APP](../APP.md).

**Resultado:** O app segue as telas de referência nos dois temas, trata os erros previstos, passa na revisão de acessibilidade e sai como v1.0.0.

**Pré-requisito:** CP6 aprovado.

A [v0.3.5](../../releases/v0.3.5.md) é uma prévia. Conferir a guarda do dossiê de 5311d22 na próxima candidata. A publicação de prévias mantém CP7 aberto.

## Subfases
- [x] **C7.1** Tema Compose com os tokens de `design/stitch/DESIGN-SYSTEM.md` (claro e escuro) e barra inferior Início, Casos, Progresso, Ajustes. (D11) — commit `8e97637`.
- [x] **C7.2** Erros: sem internet, cota ou saldo esgotado, avaliação inválida, dossiê que não validou (referência 21–23). (D12) Em 23/12/2026, falhas de leitura e gravação no aparelho deixaram de mostrar o texto da exceção; a tela usa a mensagem do app e o registro guarda só a operação e o tipo do erro. Quando uma sessão não reabre, a tela diz se faltou a análise, a conversa ou o caso, ou se a sessão é de outro caso.
- [x] **C7.3** Configurações: conta, modelos por papel, tema, backup (sem chave). — commit `8e97637`.
- [x] **C7.4** Acessibilidade: TalkBack lê tabelas e gráficos, fonte 200%, alvos ≥ 48 dp, contraste AA. Código e teste de contraste prontos; conferência com TalkBack no aparelho pendente. O autor dispensou a conferência com fonte 200% em 23/12/2026. Com o celular deitado, a conversa junta o cabeçalho em uma linha e põe os dois botões lado a lado: a área das mensagens passou de 46 dp para pelo menos 130 dp em 800×363 dp (teste instrumentado; falta ver no aparelho). O alto da análise avisa “Anotação ainda não salva” enquanto o texto digitado não é adicionado. Em 31/12/2026 ([revisão C7](../../reviews/C7.md)): revisão das telas nos dois temas no emulador, reforço de contraste na régua e subtítulos, anúncio de falas novas por ID de mensagem e de erros, validação estrita em "Testar a IA", confirmação ao sair da ficha preenchida e decisão D16 (resultados já avaliados abrem para leitura sem conta).
- [ ] **C7.5** APK de release assinado (chave fora do repositório) e GitHub Release `v1.0.0` com aprovação do autor. Em 31/12/2026: atualização a partir da v0.3.14 ensaiada no emulador ([C7](../../reviews/C7.md)) e [rascunho das notas](../../releases/v1.0.0-rascunho.md). Falta CP6.

## Aceite (CP7)
- Capturas das telas principais nos dois temas comparadas com `design/stitch/` e aprovadas pelo autor.
- Release instalada no celular do autor.

## Experiência e validação · Candidata à versão estável

[Índice](../APP.md) · [Guia de interface e pranchas](../../../design/jornada/README.md)

**Fluxo** — Percorrer instalação, conta, retomada, saída e retorno em ambos os temas. Conferir hierarquia dos títulos, foco após voltar, teclado, barras do sistema e navegação por gesto.

**Estados e recuperação** — Simular cota, desconexão, IA inválida e backup incompatível. Cada erro precisa explicar o que foi salvo e oferecer uma saída segura. Verificar a guarda de ações do dossiê na candidata.

**Roteiro de revalidação** — Registrar capturas dos fluxos críticos em tela compacta e fonte ampliada. Conferir atualização sobre a prévia com dados fictícios. Publicação depende de aprovação explícita.

Aplicar a revisão de interface do guia. Registrar versão, evidências e pendências do autor no checkpoint correspondente.
