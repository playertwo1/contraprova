# C6B — Preservar o progresso e medir o treino real

[Índice](../APP.md) · [C6A](C6A-CONFIABILIDADE-TREINAMENTO.md) · [C8](C8-USO-REAL.md)

Planejada em 16/12/2026 sobre 5311d22. Uso individual no Android, dados fictícios e histórico local. Revalidar CP6A após as correções. Os experimentos não bloqueiam a release.

**22/12/2026** — correções em código e verificadas em emulador; [resultados](../../reviews/C6B.md). Os itens marcados não incluem aceite no aparelho; CP6A segue pendente. A projeção de IDs no painel foi medida e não adotada.

## 1. Corrigir a medição D9

Dois testes temporários chamaram metricasD9 com as mesmas funções de montagem de [CicloD9Test](../../../app/src/test/java/contraprova/progresso/CicloD9Test.kt). Ciclo de 23/11 a 20/12/2026 em São Paulo, consulta em 22/12. Recriar como regressões permanentes antes da correção.

- [x] **B1 · Calibração contamina o ciclo real. Reproduzido.** [recorrenciaAte](../../../app/src/main/java/contraprova/progresso/Regras.kt#L211) usa todo o histórico anterior ao corte. Dez análises de casos distintos com mapas sem esquecimentos em 01/11 e nenhuma no ciclo deram **10 casos elegíveis, esperado 0**. Isso permite atingir a meta sem prática nova. Preservar o histórico geral e limitar a amostra de CP8 às primeiras análises elegíveis do ciclo, com mapa disponível antes do corte. Validar amostra insuficiente com zero e nove casos e a regra de 3 em 10 com dez.
- [x] **B2 · Repetição ocupa o lugar da primeira análise. Reproduzido.** [calcularCiclo](../../../app/src/main/java/contraprova/progresso/Regras.kt#L236) filtra primeiras sessões nas semanas, mas envia todos os mapas à recorrência. Duas análises do mesmo caso em 24/11, separadas por 100 ms, com mapa só na segunda, deram **1 caso com mapa elegível, esperado 0**. Filtrar por ID da primeira sessão antes de deduplicar por caso. Conferir um novo, uma repetição e nenhum mapa elegível. Um mapa tardio não deve mudar a semana já fechada.
- [x] **B3 · Início e encerramento. Inspeção.** [O painel](../../../app/src/main/java/contraprova/progresso/TelasProgresso.kt#L102) promete início na primeira análise concluída. [O serviço](../../../app/src/main/java/contraprova/progresso/ServicoProgressoPadrao.kt#L111) também inicia ao salvar tempo ou avaliar conversa e só mostra o ciclo mais recente. Propor “Iniciar quatro semanas” após CP7, data local confirmada e consulta dos ciclos anteriores. [O resumo](../../../app/src/main/java/contraprova/progresso/ResumoCiclo.kt#L29) marca hábito não atingido enquanto ainda faltam semanas. Mostrar “em andamento” enquanto for alcançável. Testar treino livre, início real, reinício do processo, importação antiga e leitura do resumo original no dia 29.

## 2. Preservar respostas e agendamentos

- [x] **B4 · Duas gravações podem se sobrescrever. Risco por inspeção.** [A tela](../../../app/src/main/java/contraprova/progresso/TelasProgresso.kt#L77) trava por item. [O serviço](../../../app/src/main/java/contraprova/progresso/ServicoProgressoPadrao.kt#L58) lê e grava a lista inteira com [REPLACE](../../../app/src/main/java/contraprova/dados/Daos.kt#L62). Se A e B leem a mesma lista, B pode restaurar a resposta antiga de A. Atualizar só o item em transação e inserir só novos agendamentos. Intercalar duas respostas com leituras sincronizadas e conferir ambas após reabrir Room. Toque duplo no mesmo item deve avançar uma vez.
- [x] **B5 · Mapa sem revisões. Risco por inspeção.** [O serviço](../../../app/src/main/java/contraprova/progresso/ServicoProgressoPadrao.kt#L83) salva o mapa antes da agenda. Se houver interrupção, [a reabertura](../../../app/src/main/java/contraprova/progresso/TelasProgresso.kt#L36) reutiliza o mapa e pula o agendamento. Gerar com IA fora da transação, persistir mapa e agenda juntos e reconciliar mapas antigos ao abrir. Injetar falha após o mapa e abrir duas vezes. Exigir uma sequência por ponto sem reiniciar as concluídas.

## 3. Otimizar com medidas

- [x] [Diário e mapa](../../../app/src/main/java/contraprova/progresso/ServicoProgressoPadrao.kt#L72) — inserir só a nova entrada e consultar o mapa pela sessão conferindo a versão. Hoje uma anotação regrava o diário e abrir um mapa decodifica todos. Testar com 10, 100 e 1.000 registros fictícios. Verificar uma escrita e uma leitura pontual e preservar a mesclagem de backup.
- [x] [Painel](../../../app/src/main/java/contraprova/progresso/ServicoProgressoPadrao.kt#L38) — já evita consulta por caso, mas carrega casos completos para extrair IDs. Medir duração e memória antes e depois de consultar apenas IDs válidos. Preservar descarte de registros inválidos e comparar o resumo inteiro. Adiar cache e índices até medir.

## 4. Experimentos externos

| Referência | Aplicação no Contraprova | Critério |
|---|---|---|
| [Promptfoo](https://github.com/promptfoo/promptfoo/blob/main/site/docs/configuration/expected-outputs/index.md) combina verificações objetivas e julgamento por critérios. | Em C6, ampliar o laboratório Kotlin com duas respostas que diferem em uma evidência. Verificar se a citação existe e depois se sustenta a nota. | Comparar com a nota cega do autor. Bloquear citação inventada mesmo que a média melhore. |
| [ParleyLab](https://github.com/IEEE-VIT/ParleyLab) separa estratégia de negociação e geração da fala. | Em C6, ensaiar duas personas com o mesmo limite e estilos diferentes. Definir quais concessões exigem contrapartida. | Conferir no replay se o tom muda mantendo os limites. Começar com roteiro fixo. |
| [Virtual Standardized Patient](https://github.com/igembitsky/virtual-standardized-patient) encadeia entrevista, exame e diagnóstico. | Após CP8, testar Conversa → Análise com links para falas e distinção entre declaração, documento e inferência. | Comparar dois casos equivalentes. Rejeitar se o parecer revelar fato oculto ou perder a origem da evidência. |
| [FSRS](https://github.com/open-spaced-repetition/fsrs-rs) calcula intervalos com estado de memória e retenção desejada. | Após C8, simular uma agenda alternativa com histórico fictício e comparar carga diária com 1/3/7. | Simulação estima carga. Ganho de retenção exige teste prospectivo com perguntas inéditas. Manter a agenda atual até haver evidência. |

## Saída

Registrar versão e resultado por item. Rodar suíte unitária, testes Room de concorrência e restauração e roteiro no aparelho com morte de processo, fonte a 200% e repetição em ambos os modos. CP6A depende do aceite do autor.

## Experiência e validação · Revalidar integridade

[Índice](../APP.md) · [Guia de interface e pranchas](../../../design/jornada/README.md)

**Fluxo** — Progresso → Iniciar quatro semanas → confirmar data. Separar treino livre, ciclo ativo e ciclos encerrados. Usar rótulos Em andamento, Amostra insuficiente, Atingida e Não atingida.

**Estados e recuperação** — Sem mapas elegíveis, dizer quantos ainda faltam. Uma falha de escrita mantém a revisão visível e permite reenviar. Na troca de ciclo, oferecer o resumo anterior.

**Roteiro de revalidação** — Promover B1 e B2 a regressões permanentes. Reproduzir B4 e B5 com Room. Documentar o resultado de B3 no dia 29. Anexar comparações de custo antes de adotar otimizações.

Aplicar a revisão de interface do guia. Registrar versão, evidências e pendências do autor no checkpoint correspondente.

## B6 · Histórico dos exercícios rápidos

[Achado da auditoria](../../reviews/AUDITORIA-NEGOTIATION-ARENA.md). O arquivo treino-rapido.json não integra o backup v3. Escopo adicional de preservação de dados. Executar separadamente de B1–B5.

- [x] Criar exercício fictício, exportar e importar em instalação de teste vazia. Mostrar que o registro não volta na versão atual. Conferir também a rotação das próximas perguntas.
- [x] Definir seção versionada, validar IDs, tipos, datas e referências antes de importar. Apresentar contagens e conflitos na prévia. Backups v1–v3 sem a seção não apagam exercícios locais.
- [x] Preferir uma única transação Room para importação e histórico. Se migrar o arquivo, copiar de forma idempotente, verificar integridade e preservar o original. Tratar registro inválido sem apagar os válidos. Não incluir credenciais.
- [x] Interromper a migração, importar duas vezes, simular falha no meio e comparar histórico, agenda e D9. Exercício curto continua fora das métricas oficiais. Cobrir leitura do formato antigo e reversão sem perda.
