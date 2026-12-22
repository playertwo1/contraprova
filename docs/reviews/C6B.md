# C6B — resultados da correção (22/12/2026)

[Fase](../roadmap/app/C6B-PROGRESSO.md) · Base: `f199145` (v0.3.7 e PRs #7–#24). Só dados fictícios.

## Diagnóstico sobre a base

B1, B2, B3, B5 e B6 estavam abertos. B4 estava resolvido em parte pela PR #14 (gravação por item); faltavam a transação e a proteção contra o toque repetido.

## Por item

| Item | Correção | Falha observada antes | Teste automatizado |
|---|---|---|---|
| B1 | A amostra de recorrência só usa casos novos avaliados dentro do ciclo, com mapa anterior ao corte. | 10 casos elegíveis, esperado 0 | PASS |
| B2 | Filtro pela sessão antes de deduplicar por caso. | 1 caso elegível, esperado 0 | PASS |
| B3 | O ciclo só começa em “Iniciar quatro semanas”, com confirmação da data. Ciclos antigos aparecem como automáticos. Metas ainda alcançáveis ficam “em andamento”. | Treino livre criava ciclo | PASS |
| B4 | Ler, transformar e gravar um item numa transação; item concluído ou não vencido é ignorado. | Toque duplo avançava 2 etapas | PASS |
| B5 | IA fora da transação; mapa e revisões gravados juntos; reabrir um mapa completa o que falta. | Mapa gravado sem revisões; sequências duplicadas | PASS |
| B6 | Room 4 e backup v4 com os exercícios rápidos; o arquivo antigo é copiado e preservado; v1–v3 não apagam os locais. | Backup sem a seção | PASS |

Achados da auditoria, corrigidos com teste que falhava antes:

- Um erro de leitura do arquivo antigo produzia um backup sem os exercícios, informado como sucesso. Agora a exportação falha.
- A reconciliação de B5 fazia cada abertura de mapa ler todas as revisões. Uma checagem em SQL restaurou a leitura pontual.

## Execuções

| Verificação | Resultado |
|---|---|
| `testDebugUnitTest` | PASS — 414 testes, 0 falhas (base: 379) |
| `assembleDebug` e `assembleDebugAndroidTest` | PASS |
| Instrumentados, emulador API 36 | FAIL — 99 testes, 4 falhas, nenhuma nos testes novos |
| Concorrência, migração 3→4, restauração e Compose do ciclo | PASS (emulador) |
| Aparelho físico, morte de processo, fonte a 200%, TalkBack | NOT_RUN |
| Repetição nos dois modos no aparelho e aceite CP6A do autor | NOT_RUN |

As 99 execuções incluem a medição abaixo, que não ficou no repositório.

### Falhas instrumentadas que restam

| Teste | Situação |
|---|---|
| `OfflineOnboardingComposeTest#telaInicioNaoInterceptaBotaoVoltarDoSistema` | Também falha em `f199145` |
| `TelaAnaliseComposeTest#dossieNoCabecalhoAbreFolhaEPreservaRascunhoNaEtapaHipoteses` | Também falha em `f199145` |
| `TelaContaComposeTest#formularioChaveDeApiPermiteRolagemEmTelaCompacta` | Também falha em `f199145` |
| `FormularioDecisaoComposeTest#telaContraprovaExibeSemanticaTalkBack…` | Intermitente (2 de 4 passaram); arquivos não alterados; não repetido na base |

## Custo com 10, 100 e 1.000 registros

Room em memória no emulador, mediana de 7 execuções. Serve para comparar ordens de grandeza, não como tempo de aparelho.

| Operação | 10 | 100 | 1.000 |
|---|---|---|---|
| Painel (`metricas`) | 16 ms | 56 ms | 356 ms |
| — carregar casos completos | 8 ms | 30 ms | 244 ms |
| — só IDs em SQL | <1 ms | 1 ms | 4 ms |
| Abrir mapa, antes da checagem em SQL | 10 ms | 8 ms | 90 ms |
| Abrir mapa | 1 ms | 2 ms | 3 ms |
| Anotar no diário | 2 ms | 2 ms | 3 ms |
| Responder revisão | 2 ms | 1 ms | 2 ms |

Diário e mapa já tinham escrita e leitura pontuais (PR #14). **Projeção de IDs no painel: não adotada.** Carregar os casos é cerca de 70% do tempo com 1.000 registros, mas um caso só é descartado como inválido ao ser decodificado; consultar apenas IDs mudaria o resultado. No volume de uso individual o ganho é pequeno. Reavaliar se o painel ficar lento no aparelho.

## Limitações conhecidas

- Reavaliar uma análise gera um mapa com data nova, que pode deixar de contar numa semana já fechada.
- Uma revisão antiga cuja referência é só o ponto impede a reconciliação daquele ponto em qualquer sessão.
- Registros ilegíveis do arquivo antigo de exercícios ficam só no arquivo, fora do banco e do backup.
- Um backup com exercício de um caso de referência que o app não tenha é recusado inteiro.
- Backup v4 não abre em versões anteriores do app.
