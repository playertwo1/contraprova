# C0 — Fundação

**Estado:** Em andamento (falta C0.7, prova no aparelho). **Checkpoint:** CP0. **Índice:** [APP](../APP.md).

**Resultado:** Projeto Android novo roda no celular do autor e faz uma chamada real à IA com a chave de API, guardando dados localmente.

**Pré-requisito:** nenhum.

## Subfases
- [x] **C0.1** Criar o projeto Android em `app/` (Kotlin + Compose, só Android, `applicationId` `contraprova.android`, nome "Contraprova"), com Gradle wrapper e `assembleDebug` verde. (D14) — `9c05b83`
- [x] **C0.2** Criar `AGENTS.md` (comandos, regras, mapa do código) e `STATE.md` na raiz. — `9c05b83`
- [x] **C0.3** Copiar do Negotiation Arena (`commonMain/OpenAiResponses.kt`, `androidMain/arena/ia/ContaOpenAi.kt`) a montagem do pedido à Responses API, a leitura do stream e o cofre de chave no Android Keystore, com os testes de unidade. (D5, D14) — `6b0967d`
- [x] **C0.4** Banco Room inicial (caso, sessão, configuração), sem `allowMainThreadQueries`: consultas fora da thread principal desde o início. (D12) — `c44db4a`
- [x] **C0.5** Tela de conta: chave de API mascarada, salvar, sair; "Entrar com ChatGPT" desativado com "Em breve". (D5) — `6b0967d`
- [x] **C0.6** Modelo por papel nas Configurações (gerador, persona, contraprova, avaliador), com padrão válido na Responses API. (D12) — `c44db4a`
- [ ] **C0.7** Prova no aparelho: uma chamada com JSON Schema estrito volta e é lida.

## Aceite (CP0)
- `assembleDebug` e testes de unidade PASS.
- Chamada real à IA no celular do autor registrada em `docs/reviews/C0.md` (data, modelo, tempo).
- Nenhuma chave em log, backup, captura ou repositório.
