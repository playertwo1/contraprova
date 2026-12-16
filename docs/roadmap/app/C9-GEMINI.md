# C9 — Gemini

**Estado:** Condicional a CP8. **Checkpoint:** CP9. **Índice:** [APP](../APP.md).

**Resultado:** Gemini disponível como segundo provedor de IA, por papel.

**Pré-requisito:** CP8 aprovado e triagem C8 = "entra".

## Subfases
- [ ] **C9.1** Implementar o provedor Gemini atrás da mesma interface de IA. (D5)
- [ ] **C9.2** Escolha de provedor por papel nas Configurações.
- [ ] **C9.3** Erro de termos de uso ou acesso negado desliga o provedor e avisa, sem perder rascunhos.

## Aceite (CP9)
- Um caso completo com persona no Gemini e avaliador na OpenAI, salvo e avaliado.

## Experiência e validação · Provedor por papel

[Índice](../APP.md) · [Guia de interface e pranchas](../../../design/jornada/README.md)

**Fluxo** — Ajustes → Modelos → Papel → Provedor. Informar destino dos dados fictícios antes de testar. Mostrar modelo ativo e última verificação por papel.

**Estados e recuperação** — Validar antes de substituir a configuração funcional. Sem autorização, manter o rascunho e permitir retorno explícito ao provedor anterior. Evitar troca silenciosa e envio duplicado.

**Roteiro de revalidação** — Simular falhas por papel, testar configuração mista e comparar critérios no mesmo conjunto de casos. Conferir chaves no Keystore, ausência em backup e leitura do histórico sem o segundo provedor.

Aplicar a revisão de interface do guia. Registrar versão, evidências e pendências do autor no checkpoint correspondente.
