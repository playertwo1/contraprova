# C6A — Confiabilidade e treinamento adaptativo

**Estado:** Código pronto, aceite do autor pendente. Escopo aprovado em 12/12/2026. **Checkpoint:** CP6A. **Índice:** [APP](../APP.md).

**Resultado:** o gerente retoma o trabalho sem perda, confere a origem do feedback e pratica novamente as dificuldades observadas. O painel mede as quatro metas da [D9](../../questionario/2026-12-08-contraprova.md#d9---sucesso-em-1-mês) no mesmo ciclo.

**Pré-requisito:** código C0–C5 da [v0.2.0](../../releases/v0.2.0.md). As correções podem começar com C0.7 e CP1–CP5 pendentes. Preservar a ordem de aceite dos checkpoints. CP6A antecede a [calibração humana](C6-CALIBRACAO.md).

## Entregas planejadas

| Versão | Escopo | Esforço estimado |
|---|---|---|
| v0.3.0 | C6A.1–2 · sessões, recuperação e backup | 5–9 dias |
| v0.4.0 | C6A.3–6 · avaliação, casos de referência, testes de IA e métricas | 12–20 dias |
| v0.5.0 | C6A.7–8 · treino adaptativo e revisão ativa | 8–13 dias |
| v1.0.0 | C7.5 após CP6 e aprovação do autor | Fora da estimativa da C6A |

Estimativa de 25–42 dias de desenvolvimento e regressão, sem o tempo de uso humano. Os esforços individuais se sobrepõem aos das subfases. As versões são marcos planejados. A aprovação do escopo não autoriza publicações.

## Origem e evidências

Auditoria do commit [45cb11f](https://github.com/playertwo1/contraprova/tree/45cb11f). Naquela revisão, 95 testes unitários passaram e os APKs debug e de testes compilaram. A leitura de JSON inválido como backup foi reproduzida nas classes compiladas. Os demais achados vieram da leitura dos fluxos e precisam de testes de regressão. Login real, instrumentação e validação visual ficaram pendentes.

Cada item mantém o ID da auditoria, prioridade e esforço. B identifica bug ou risco, F identifica correção menor e M identifica melhoria. Os caminhos Kotlin partem de [contraprova](../../../app/src/main/java/contraprova/). As linhas indicam a revisão auditada. Registrar evidência junto de cada conclusão.

## Subfases

### C6A.1 — Integridade das sessões

**Alta · 3–5 dias · v0.3.0 · D6–D8 e D12**

- [x] **M01 · Alta · 2–4 dias** `NavegacaoViewModel` (rota e IDs no SavedStateHandle, restauração só da rota ativa, consulta atrasada ignorada, caso e sessão conferidos), `AnaliseViewModel` e `ConversaViewModel` com StateFlow. Usuário desconectado sempre abre Conta. Testes em NavegacaoViewModelTest.kt e ConversaViewModelTest.kt. Falta conferir no aparelho a retomada após encerrar o processo.
- [x] **B01 · Alta · 4–8h** O mapa recebe a sessão atualizada e guarda `sessaoAtualizadaEm`. Mapas de versão antiga ou legados são recalculados e saem das métricas. Teste instrumentado `sessaoConcluidaSemAvaliacaoSeRecuperaEAbreMapaComUltimaVersaoSalva`. progresso/Progresso.kt e ServicoProgressoPadrao.kt.
- [x] **B02 · Alta · 2–4h** O retorno do resultado volta ao dossiê, e concluir só fica habilitado com avaliação presente e sem carregamento. Teste instrumentado `falhaDaAvaliacaoNaoHabilitaConcluirEReabrirTentaDeNovo`. analise/TelaResultado.kt e TelaAnalise.kt.
- [x] **B03 · Alta · 2–4h** O atalho Conversar seleciona o caso, confere casoId ao abrir sessão e verifica o vínculo nas três rotas. Teste unitário de IDs iguais e diferentes em EstadoConversaTest.kt. B03 revisado no diff delegado e integrado ao checkout principal em 12/12/2026.
- [x] **B04 · Alta · 2–4h** A anotação original permanece durante a edição; salvar substitui pelo ID e cancelar preserva a nota. analise/TelaAnalise.kt. Teste instrumentado `cancelarEdicaoPreservaNotaOriginalEEditarESalvarSubstituiMesmoId`.
- [x] **B10 · Média · 2–4h** O aviso guarda uma ação tipada (modo e caso), consumida uma vez e limpa ao dispensar. Teste instrumentado `dispensarConversaEIniciarAnaliseUsaSomenteAcaoNova` em NavegacaoAvisoTest.kt.
- [x] **B11 · Média · 4–8h** Cancelar ou falhar a resposta reverte só em memória, restaura o texto e não grava nada; envio duplicado é ignorado. ConversaViewModelTest.kt (8 testes) e TelaConversaTest.kt `cancelarDevolveOTextoEsemGravarNada`.
- [x] **F04 · Média · 2–4h** `rate_limit_exceeded` e 429 sem código viram falha temporária, `insufficient_quota` vira saldo, e só `subscription_sharing_usage_limit_exceeded` aciona o aviso de cota. O aviso é limpo após sucesso. OpenAiResponsesTest.kt (15 testes).
- [x] **F07 · Baixa · 1h** Um único atalho “Revisões pendentes (n)” com contador. App.kt.
- [x] **F08 · Baixa · 1–2h** HISTORICO e CONFIGURACOES removidas; estados salvos antigos são convertidos para CASOS e AJUSTES. NavegacaoViewModel.kt.
- [x] **F09 · Baixa · 1–2h** “Continuar análise” é recalculado a cada troca de rota ou caso. App.kt.
- [x] **M02 · Alta · 2–4 dias** Criar testes de interface com IA simulada e dados descartáveis para B01–B04, B10–B12 e backup inválido. Cobrir encerramento do processo, troca de tema e fonte a 200%. A cobertura instrumentada inicial está em [BancoContraprovaTest.kt](../../../app/src/androidTest/java/contraprova/dados/BancoContraprovaTest.kt).

**Aceite:** retomar a investigação após encerrar o processo, sem trocar empresas nem perder registros confirmados. Comprovar recuperação após erro de avaliação e edição cancelada. Completar os cenários de M02 conforme as demais subfases forem entregues.

**Progresso em 12/12/2026:** suíte com 113 testes unitários sem falhas, APKs debug e de testes compilados, e 13 testes instrumentados aprovados no emulador golfinho_api36 (API 36). Pendentes: retomada após encerrar o processo, tema e fonte a 200% no aparelho (M02). A C6A.1 e o CP6A continuam abertos.

**Progresso em 22/12/2026 (emulador, API 36):** retomada após encerrar o processo na Análise (Investigar e Hipóteses), troca de tema dentro da tela e fonte a 200% nas telas principais: PASS. Recriar a Activity (tema do sistema, fonte ou rotação) com um caso aberto voltava ao Início; correção feita, com regressão em `RecriacaoActivityTest`: PASS em 23/12/2026, na suíte instrumentada completa (113 testes, 0 falhas). Aparelho físico e TalkBack: NOT_RUN.

**Progresso em 23/12/2026:** M02 concluído no emulador, com dois casos sem troca de conversa, revisão concluída que não volta, backup inválido pela tela e nova tentativa após falha na avaliação da conversa. Resultados em [C6A](../../reviews/C6A.md).

### C6A.2 — Backup seguro e recuperação

**Alta · 2–4 dias · v0.3.0 · D12 e C7.3**

- [x] **B05 · Alta · 4–8h** Exigir identificador de formato, versão e estrutura mínima. Manter leitura dos backups legítimos da v0.2.0. Recusar `{}`, `{"qualquer":true}` e versões incompatíveis antes de salvar preferências. dados/Backup.kt:13–20 e config/TelaConfiguracoes.kt:84–95. Evidência: BackupTest.
- [x] **B06 · Alta · 1–2 dias** Validar relações entre casos, sessões, mapas e revisões. Exibir prévia de conflitos e preservar dados mais recentes. Restaurar tudo em uma transação Room. dados/Daos.kt:12–28 e progresso/ServicoProgressoPadrao.kt:20–30. Evidência: ImportacaoBackupTest e RestauracaoBackupTest (falha injetada em 6 etapas, banco igual).
- [x] **M04 · Média · 2–4 dias** Migrar gradualmente mapas, revisões, diário e ciclos para registros individuais. Preservar documentos ilegíveis para recuperação e impedir que uma falha de leitura vire uma coleção vazia sobrescrita. progresso/ArquivoProgressoRoom.kt:11–21. Evidência: MigracaoBancoTest (Room v1→v2).
- [x] **M06 · Média · 1–3 dias** Limitar tamanho antes da leitura integral, avisar sobre diário e anotações, oferecer backup cifrado e registrar falhas sem conteúdo sensível. Decidir e documentar se o histórico pode abrir em leitura após logout. App.kt:55–56 e config/TelaConfiguracoes.kt:75–95. Cifra AES-GCM/PBKDF2 em CifraBackupTest. Abrir histórico após logout segue como decisão do autor.

**Aceite:** exportar e restaurar dados fictícios de todos os tipos, testar migração da v0.2.0 e injetar falha no meio da importação. Verificar que banco e configurações originais permanecem iguais em caso de erro. Nenhuma credencial em backup ou log.

### C6A.3 — Avaliação baseada em riscos pertinentes

**Alta · 3–5 dias · v0.4.0 · D6, D8, D10 e D12**

- [x] **B08 · Alta · 1–3 dias** Entregar o contexto do dossiê ao mapeador e usar somente textos do gerente como evidência de cobertura. Classificar cada ponto em investigado, esquecido, não aplicável ou informação insuficiente. Separar riscos observados de inferências. Apenas esquecimentos aplicáveis entram na recorrência. progresso/MapeadorPontosCegosIa.kt:19–38 e Catalogo.kt:3. Referência em [Virtual Standardized Patient](https://github.com/igembitsky/virtual-standardized-patient). Evidência: MapeadorPontosCegosIaTest.
- [x] **B09 · Média · 1–2 dias** Rejeitar e regenerar com limite uma fala que declare múltiplos fatos. Testar divergência entre texto e IDs, gatilho indireto e pergunta genérica. Avaliar separar autorização do fato e redação da fala para evitar revelações indevidas. conversa/ClienteVirtualIa.kt:23–47 e analise/InvestigadorIa.kt:18–38. Evidência: RevelacaoFalasTest (até 3 tentativas).
- [x] **F01 · Média · 2–4h** Mostrar a nota original, o teto e a razão do ajuste de descoberta. Recalcular o total e impedir justificativa contraditória. conversa/AvaliadorConversaIa.kt:46–47 e analise/AvaliadorIa.kt:42–50. Evidência: AjusteDescobertaTest e AjusteIncertezaTest.
- [x] **F02 · Média · 2–4h** Recusar carência negativa e substituir o limite fixo de 2026 por ano de referência injetável. caso/ValidacaoCaso.kt:45–52. Evidência: ValidacaoCasoTest.
- [x] **F03 · Média · 2–4h** Conferir setor e nível devolvidos pela IA contra o sorteio e a escolha do usuário antes de salvar. caso/GeradorCasoIa.kt:54–70. Evidência: GeradorCasoIaTest.
- [x] **F05 · Média · 2–4h** Preservar erros de rede, autenticação e cota. Propagar cancelamentos e reservar o erro de formato para resposta inválida. progresso/MapeadorPontosCegosIa.kt:30–34. Evidência: MapeadorPontosCegosIaTest.

**Aceite:** comparar empresas com riscos aplicáveis distintos. Não penalizar risco irrelevante, reconhecer evidência do gerente, rejeitar revelações múltiplas declaradas e explicar toda redução automática de nota.

### C6A.4 — Biblioteca de casos de referência

**Alta · 3–5 dias · v0.4.0 · D6 e D10**

- [x] **M13 · Alta · 3–5 dias** Criar 12 casos fictícios revisados, distribuídos entre situações saudáveis, limítrofes e frágeis. Separar o arquivo de referência do comportamento da persona, como no [Virtual Standardized Patient](https://github.com/igembitsky/virtual-standardized-patient). Origem na necessidade de repetir a calibração com cenários comparáveis. 12 casos em assets/casos-referencia com CasosReferenciaTest; tela Casos de referência.
- [x] Definir objetivo, dados públicos, fatos condicionais, gatilhos, perguntas essenciais, riscos aplicáveis, rubrica e decisões alternativas defensáveis para cada caso.
- [x] Cobrir capital de giro, concentração comercial, expansão, frota financiada, garantias, dependência do fundador, sazonalidade e renovação de contratos. Variar setor e dificuldade nos demais cenários.
- [x] Permitir estudar o dossiê localmente e usar os mesmos casos nas regressões. Manter conversa e avaliação dependentes do provedor e proteger as respostas durante o exercício.

**Aceite:** os 12 casos passam pela validação financeira, abrem sem rede e têm objetivos revisados. Duas decisões opostas bem sustentadas podem receber notas altas no mesmo cenário.

### C6A.5 — Laboratório de avaliação da IA

**Alta · 3–5 dias · v0.4.0 · D8, D12 e D15**

- [x] **M03 · Alta · 2–4 dias** Criar testes Kotlin com respostas fixas e verificações por cenário inspiradas no [Promptfoo](https://github.com/promptfoo/promptfoo) e em suas [asserções](https://github.com/promptfoo/promptfoo/blob/main/site/docs/configuration/expected-outputs/index.md). Usar como base as simulações de [10 análises](../../reviews/C6-simulacao.md) e [20 conversas](../../reviews/C6-simulacao-conversa.md). Evidência: app/src/test/java/contraprova/laboratorio (16 cenários, 122/122 verificações) e relatório em app/build/laboratorio/.
- [x] Cobrir caixa forte com dívida baixa, lucro sem caixa, concentração perguntada diretamente e por sinônimo, pergunta genérica, promessa antecipada de aprovação, excesso de confiança com documentos ausentes, decisões opostas fundamentadas e citação inexistente.
- [x] **M07 · Média · 1–2 dias** Versionar prompts por papel e registrar modelo, versão e cenário por exercício. Comparar antes e depois por critério, com contagens, denominadores, falhas de formato, revelações espontâneas, fatos indevidamente retidos e citações inválidas. Origem nos ajustes dos motores relatados nas simulações. VERSAO_PROMPT por motor; modelo, versão e caso de referência gravados ao criar sessão (treino/Procedencia.kt).
- [x] **M08 · Média · 4–8h** Executar testes determinísticos a cada mudança, sem credenciais de IA ou assinatura. Separar calibração real deliberada quando mudar modelo ou prompt. O [workflow atual](../../../.github/workflows/release.yml) roda por tag ou disparo manual. .github/workflows/ci.yml.
- [x] **F11 · Baixa · 1–2h** Reduzir a permissão do workflow de artefatos para `contents: read` enquanto não publicar releases. Conferir compilação e armazenamento do APK. release.yml com contents: read.

**Aceite:** registrar zero casos inconsistentes exibidos, avaliações inválidas exibidas como nota, citações inexistentes aceitas e perdas de sessão nos testes controlados. Revisar a amostra e confirmar com o autor as metas iniciais de no máximo 5% de revelações espontâneas e pelo menos 90% de reconhecimento de perguntas adequadas antes de usá-las como corte formal. Informar resultados simulados e reais separadamente.

### C6A.6 — Progresso e medição confiáveis

**Alta · 3–5 dias · v0.4.0 · D9 e D12**

- [x] **B07 · Alta · 2–4 dias** Persistir início, fim e quatro semanas do mesmo ciclo. Contar sessões de 10–20 minutos ativos, descontar períodos prolongados em segundo plano e registrar a regra de pausa. Comparar recorrência nas semanas 1 e 4 mantendo a regra de 3 dos últimos 10 casos novos. Separar repetições e informar casos sem mapa. progresso/Regras.kt:37–77 e TelasProgresso.kt:44–46. Ciclo persistido (Room v3), TempoAtivo.kt e ResumoCiclo.kt; CicloD9Test com limites 9:59/10:00/20:00/20:01.
- [x] Medir no mesmo ciclo a proporção de contraprovas marcadas uma vez por caso e as aplicações registradas no diário. Exibir totais, denominadores, duração média e cobertura dos mapas por semana. Distinguir amostra insuficiente de zero esquecimentos e gerar resumo final para o [CP8](C8-USO-REAL.md).
- [x] **B12 · Média · 4–8h** Garantir uma sequência de revisões por avaliação e comentário mesmo após conclusão e reabertura. conversa/TelaResultadoConversa.kt:22–23, progresso/ServicoProgressoPadrao.kt:63–70 e Regras.kt:23–31. Uma sequência por avaliação (sessaoId:pontoId) e por mensagemId; RegrasProgressoTest.
- [x] **M11 · Alta · 2–3 dias** Registrar confiança antes e depois da contraprova. Mostrar mudanças diante de evidências, lacunas e nota por critério. Tratar a diferença como indicador exploratório, sem atribuir probabilidade de acerto à nota da IA. analise/TelaAnalise.kt:141–145 e AvaliadorIa.kt:42–50. confiancaAntes/confiancaDepois na análise; ConfiancaTest.
- [x] **M05 · Média · 1–2 dias** Buscar estados e IDs em lote, conferir índices e usar LazyColumn. Comparar contagem de consultas e tempo com 100 casos fictícios. App.kt:133–138 e progresso/TelaHistorico.kt:14. Leituras em lote, índices na migração 2→3 e LazyColumn; ConsultasEmLoteTest (100 casos).
- [x] **F06 · Média · 2–4h** Tornar todos os filtros de setor acessíveis com quebra ou rolagem, inclusive com fonte a 200%. progresso/TelaHistorico.kt:14–15. Filtros de setor em FlowRow.

**Aceite:** simular um ciclo que atravessa meses, com sessões nos limites de duração, pausas, repetições e mapas ausentes. Conferir as quatro metas D9 com cálculo independente. Reabrir conversa antiga sem reagendar revisão concluída. A simulação não fecha o CP8.

### C6A.7 — Treinamento adaptativo

**Média · 4–6 dias · v0.5.0 · D1, D6 e D9**

- [x] **M09 · Alta · 3–5 dias** Criar perfil de capacidade de pagamento, evidências, investigação, risco, comunicação, negociação, julgamento e incerteza. Usar frequência, gravidade, tempo desde a prática, desempenho e dificuldade para recomendar o exercício do dia. Origem em progresso/Regras.kt:12–21 e caso/GeradorCasoIa.kt:43–58. treino/Perfil.kt e Recomendacao.kt; cartão Treino de hoje; TreinoAdaptativoTest.
- [x] Explicar a competência escolhida sem antecipar fatos do novo caso. Permitir treino livre ou recomendado e variar setores.
- [x] **M12 · Média · 2–4 dias** Oferecer exercícios de cinco minutos sobre inconsistências financeiras, próxima pergunta, documentos ausentes, risco adicional, reescrita, fato versus inferência e defesa da posição oposta. Referências em [MockMate](https://github.com/JunhaoLiXD/mockmate) e [AnkiDroid](https://github.com/ankidroid/Anki-Android). Sete tipos em treino/Exercicios.kt com os casos de referência, fora da D9.

**Aceite:** um perfil fictício com dificuldade recorrente em concentração de clientes recebe treino pertinente com justificativa e sem revelar a resposta. Exercícios rápidos ficam fora da meta de sessões completas e repetições não contam como casos novos.

### C6A.8 — Feedback e revisão ativa

**Média · 4–7 dias · v0.5.0 · D7–D9 e D12**

- [x] **M14 · Média · 2–3 dias** Navegar nos dois sentidos entre critério e pergunta, hipótese, mensagem ou decisão citada. Mostrar o que ficou incerto, por que importa e uma pergunta alternativa. Origem em conversa/AvaliadorConversaIa.kt:64–74 e [MockMate](https://github.com/JunhaoLiXD/mockmate). Critério ↔ evidência nas duas telas de resultado; CitacoesResultadoTest e FeedbackTest.
- [x] **M10 · Média · 3–5 dias** Retomar a partir de uma mensagem do replay em uma tentativa separada. Preservar o original, comparar abordagens e excluir a repetição dos casos novos. Origem em conversa/TelaReplay.kt e TelaResultadoConversa.kt:28–30. Repetir a partir do replay com tentativaDe; original intacta e fora dos casos novos. A repetição leva os fatos contados até a fala escolhida.
- [x] **M15 · Média · 2–4 dias** Transformar esquecimentos em perguntas antes de exibir explicações. Registrar “Não lembrei”, “Lembrei parcialmente”, “Acertei” ou “Foi fácil”, ajustar o próximo intervalo e acompanhar retenção. Origem em progresso/TelasProgresso.kt:39–41 e [AnkiDroid](https://github.com/ankidroid/Anki-Android). Pergunta antes da explicação, quatro respostas, intervalo por dificuldade e retenção; RevisaoAtivaTest.

**Aceite:** localizar um erro pela evidência, praticar outra abordagem, comparar resultados e recuperar o conhecimento em revisão posterior. Demonstrar que o intervalo responde à dificuldade e a sessão original permanece íntegra.

## Aceite (CP6A)

- [ ] Demonstrar os oito aceites e anexar evidências dos testes de regressão, incluindo resultados antes e depois das correções, sem usar dados reais de clientes. Evidências automatizadas em [docs/reviews/C6A.md](../../reviews/C6A.md); faltam a demonstração no aparelho e o aceite do autor.
- [x] Executar `gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest`. Registrar separadamente a execução instrumentada, a retomada no aparelho e as chamadas reais. Compilar o APK de testes não comprova sua execução. Em 12/12/2026: 273 testes unitários e `connectedDebugAndroidTest` com 21 testes no emulador golfinho_api36, sem falhas. Retomada no aparelho e chamadas reais pendentes.
- [x] **F10 · Baixa · 1–2h** Manter [STATE.md](../../../STATE.md) e o [índice](../APP.md) sincronizados com cada marco, versões publicadas, simulações e pendências. A atualização inicial registra o plano. No fechamento, conferir evidências e registrar o aceite do autor antes da C6.
- [ ] Confirmar C0.7 e CP1–CP5 com o autor na ordem prevista. Preservar a calibração humana da C6, a revisão dos dois temas, TalkBack e fonte a 200% da C7 e o mês real da C8.

## Limites e decisões posteriores

- Usar somente conteúdo fictício e chaves protegidas pelo Android Keystore. Preservar dados existentes nas migrações. As referências externas orientam o comportamento, sem incorporação automática de código ou dependências.
- Deixar Gemini e o ciclo completo Conversa → Análise para a triagem após CP8. Voz, servidor próprio e gamificação extensa ficam fora da C6A. Manter fora do produto ranking público, integrações bancárias, dados reais de clientes e decisão operacional de crédito.
- A disponibilidade do modelo padrão depende da prova real de C0.7. A licença do repositório permanece uma decisão do autor.

## Experiência e validação · Confiabilidade transversal

[Índice](../APP.md) · [Guia de interface e pranchas](../../../design/jornada/README.md)

**Fluxo** — Início → Retomar deve identificar empresa e etapa. Treino rápido explica o motivo da escolha sem antecipar a solução. No resultado, disponibilizar a fonte de cada crítica.

**Estados e recuperação** — Testar restauração de sessões, importação com prévia, rollback de falha e retomada com modelo indisponível. Preservar os casos de referência e o laboratório como dados de teste separados da medição real.

**Roteiro de revalidação** — Reexecutar os cenários de C6B antes de fechar CP6A. Conferir morte do processo, rotação, fonte a 200%, histórico após logout e backup anterior em instalação de teste.

Aplicar a revisão de interface do guia. Registrar versão, evidências e pendências do autor no checkpoint correspondente.
