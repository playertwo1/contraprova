# C6A — evidências dos oito aceites (23/12/2026)

[Fase](../roadmap/app/C6A-CONFIABILIDADE-TREINAMENTO.md) · Só dados fictícios e IA simulada. O aceite CP6A é do autor e continua aberto.

## Por aceite

| Subfase | O que está demonstrado | Testes principais | Situação |
|---|---|---|---|
| C6A.1 Sessões | Dois casos não trocam de conversa; falha de avaliação permite tentar de novo; edição cancelada preserva a nota; recriar a Activity mantém o caso. | `RetomadaDoisCasosTest`, `TelaAnaliseComposeTest`, `RecriacaoActivityTest`, `TelaResultadoConversaComposeTest` | PASS no emulador; aparelho NOT_RUN |
| C6A.2 Backup | Todos os tipos vão e voltam; o banco da v0.2.0 migra; falha no meio da importação não altera o banco; arquivo inválido ou senha errada, pela tela, não grava nada; o formato não tem campo de conta ou chave. | `RestauracaoBackupTest`, `MigracaoBancoTest`, `ImportacaoInvalidaComposeTest`, `BackupTest`, `CifraBackupTest` | PASS |
| C6A.3 Riscos | Empresas com riscos distintos; risco irrelevante não penaliza; evidência do gerente reconhecida; revelação múltipla rejeitada; redução automática explicada. | `MapeadorPontosCegosIaTest`, `RevelacaoFalasTest`, `AjusteIncertezaTest` | PASS com IA simulada |
| C6A.4 Referência | Os 12 casos passam na validação e carregam sem rede; decisões opostas bem fundamentadas são aceitas. | `CasosReferenciaTest`, `LaboratorioAnaliseTest` | PASS; revisão dos objetivos pelo autor NOT_RUN |
| C6A.5 Laboratório | Formato inválido vira erro, sem nota; citação inexistente é recusada; pergunta genérica não revela fato. | `LaboratorioAnaliseTest`, `LaboratorioConversaTest`, `FeedbackFonteTest` | PASS simulado; metas de 5% e 90% com IA real NOT_RUN |
| C6A.6 Medição | Ciclo que atravessa meses, limites de 10 e 20 minutos, repetição e as quatro metas D9; reabrir não reagenda revisão concluída. | `CicloD9Test`, `RegrasProgressoTest`, `RetomadaDoisCasosTest` | PASS; não fecha o CP8 |
| C6A.7 Treino | Concentração recorrente recomenda treino de risco com justificativa e sem resposta; exercício rápido fica fora da D9. | `TreinoAdaptativoTest` | PASS |
| C6A.8 Revisão ativa | Critério e evidência se ligam; a repetição não altera a original; as notas são comparadas; o intervalo cresce com a facilidade. | `PercursoConversaTest`, `FeedbackTest`, `CitacoesResultadoTest`, `RevisaoAtivaTest` | PASS no emulador; a resposta da revisão foi dada pelo serviço, não pela tela |

## Antes e depois

| Defeito | Antes | Depois |
|---|---|---|
| Recriar a Activity voltava ao Início | `RecriacaoActivityTest` falhava | PASS |
| O ditado tardio recolocava no campo a fala já enviada | `TelaConversaTest` falhava | PASS |
| Texto técnico nas Configurações; lista de referência sem "Tentar de novo" | 3 testes instrumentados falhavam | PASS |
| B1–B6 da progressão | Ver [C6B](C6B.md) | PASS |

As correções B01–B12 de 12/12/2026 não têm registro da falha anterior. Para três delas, o defeito foi recolocado de propósito em uma cópia temporária do app:

| Defeito recolocado | Resultado |
|---|---|
| Abrir a conversa mais recente, sem conferir o caso (B03) | `abrirCadaCasoMostraSomenteASuaConversa` falhou |
| Reagendar revisão concluída (B12) | `reabrirResultadoNaoDuplicaNemReabreRevisaoConcluida` falhou, com 2 revisões em vez de 1 |
| Aceitar versão de backup desconhecida | `versaoIncompativelNaoGravaNada` falhou |

## Execuções

| Verificação | Resultado |
|---|---|
| `ktlintCheck`, `testDebugUnitTest`, `lintDebug` e os dois APKs | PASS — 458 testes unitários, 0 falhas |
| Instrumentados, emulador API 36 | PASS — 137 testes, 0 falhas, em duas execuções do mesmo APK |
| `SementeRetomadaTest` | Ignorado de propósito; só prepara a verificação manual |

A primeira execução instrumentada parou no limite de tempo, com a máquina ocupada, depois de 22 classes completas (127 testes) sem falha. A classe restante, `EstadosTelaComposeTest` (10 testes), rodou em seguida. O CI só compila esses testes.

Depois dessa suíte entrou `repetirPeloReplayComparaPreservaAOriginalEAgendaARevisao` (C6A.8). `PercursoConversaTest`, com 2 testes, passou em 3 de 3 execuções. A suíte completa, repetida depois com a correção das mensagens de erro da C7, passou de uma vez: 138 testes, 0 falhas, e a semente ignorada.

## Decisão do autor em 23/12/2026

A repetição pelo replay leva os fatos que o cliente contou até a fala escolhida, inclusive, e nenhum dos posteriores. Cada fala do cliente passou a guardar os fatos que contou. Conversas antigas não têm essa marca e continuam começando sem fatos. PASS em 467 testes unitários e em 47 instrumentados de conversa, retomada e backup; a suíte instrumentada completa não foi repetida.

## Pendências do CP6A

- Aparelho físico, TalkBack, voz real e IA real: NOT_RUN.
- C0.7 e CP1–CP5, na ordem prevista, com o autor.
- O teste de senha errada falhou uma vez, na primeira execução, por passar de 20 segundos. A espera subiu para 60; a causa provável, não confirmada, é o custo de decifrar no emulador.
