# C0 — Fundação

**Estado:** Concluída com pendência: C0.7 adiada pelo autor em 11/12/2026 (seguir sem prova no celular; fazer quando o aparelho estiver conectado). **Checkpoint:** CP0. **Índice:** [APP](../APP.md).

**Resultado:** Projeto Android novo roda no celular do autor e faz uma chamada real à IA com a chave de API, guardando dados localmente.

**Pré-requisito:** nenhum.

## Subfases
- [x] **C0.1** Criar o projeto Android em `app/` (Kotlin + Compose, só Android, `applicationId` `contraprova.android`, nome "Contraprova"), com Gradle wrapper e `assembleDebug` verde. (D14) — `9c05b83`
- [x] **C0.2** Criar `AGENTS.md` (comandos, regras, mapa do código) e `STATE.md` na raiz. — `9c05b83`
- [x] **C0.3** Copiar do Negotiation Arena (`commonMain/OpenAiResponses.kt`, `androidMain/arena/ia/ContaOpenAi.kt`) a montagem do pedido à Responses API, a leitura do stream e o cofre de chave no Android Keystore, com os testes de unidade. (D5, D14) — `6b0967d`
- [x] **C0.4** Banco Room inicial (caso, sessão, configuração), sem `allowMainThreadQueries`: consultas fora da thread principal desde o início. (D12) — `c44db4a`
- [x] **C0.5** Tela de conta: chave de API mascarada, salvar, sair; "Entrar com ChatGPT" desativado com "Em breve". (D5) — `6b0967d`
- [x] **C0.6** Modelo por papel nas Configurações (gerador, persona, contraprova, avaliador), com padrão válido na Responses API. (D12) — `c44db4a`
- [ ] **C0.7** Prova no aparelho: entrar com a conta ChatGPT e confirmar que uma chamada com JSON Schema estrito volta e é lida. Usa o login da C0.8; não registrar tokens ou conteúdo sensível.
- [x] **C0.8** Login com a conta ChatGPT (D15): fluxo oficial Sign in with ChatGPT para apps open-source/locais, credenciais no Android Keystore, refresh e inferência Responses API; chave de API secundária. — `1f93ea2`

## Aceite (CP0)
- `assembleDebug` e testes de unidade PASS.
- Login com ChatGPT abre no navegador; chamada real à IA no celular do autor registrada em `docs/reviews/C0.md` (data, modelo, tempo).
- Nenhuma chave em log, backup, captura ou repositório.

## Experiência e validação · Conta e recuperação

[Índice](../APP.md) · [Guia de interface e pranchas](../../../design/jornada/README.md)

**Fluxo** — Ajustes → Conta. Explicar a diferença entre conta ChatGPT e chave de API antes da escolha. Mostrar conexão, modelo e ação de teste sem exibir segredos.

**Estados e recuperação** — Cancelar a autorização externa e retornar ao mesmo ponto. Ao concluir, consumir o retorno uma vez mesmo após rotação. Se a cota acabar, manter o rascunho e indicar como trocar de opção.

**Roteiro de revalidação** — Concluir C0.7 no aparelho com chamada real fictícia. Verificar logout, backup sem credenciais e retorno do navegador em segundo plano. Registrar a decisão de acesso ao histórico após sair.

Aplicar a revisão de interface do guia. Registrar versão, evidências e pendências do autor no checkpoint correspondente.
