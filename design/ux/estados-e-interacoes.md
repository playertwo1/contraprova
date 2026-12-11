# Estados, Interações, Navegação e Microcopy

## 1. Estados obrigatórios em todas as telas

| Estado | Onde acontece | Comportamento visual e funcional | Microcopy padrão |
|---|---|---|---|
| **Vazio** | `02-inicio` (sem revisões pendentes), `09-pontos-cegos` (0 esquecimentos), `12-progresso` (diário vazio) | Card discreto explicando o que aparece ali depois da primeira sessão, com um único CTA para iniciar um caso. Nunca deixa tela em branco. | `"Nenhuma revisão vencida hoje. Conclua um caso para agendar D+1, D+3 e D+7."` |
| **Carregando** | `03-novo-caso` (gerando empresa), `07-contraprova`, `08-resultado`, `10-conversa` (resposta da persona) | Skeleton do card + texto explícito do que a IA está fazendo + botão **Cancelar** (`≥ 48 dp`) para interromper chamada demorada sem perder o rascunho. | `"Gerando contraprova com base na sua decisão..."` / `"Cancelar"` |
| **Erro (rede / cota)** | `14-erros` (sem internet ou limite ChatGPT) | Card de alerta com cor + ícone + texto. Nunca apaga o texto digitado. Permite revisar dossiê offline ou tentar de novo. | `"Sem conexão no momento. Seu rascunho continua salvo neste aparelho."` |
| **Erro (validação da IA)** | `14-erros` (regra *The Evidence Before Score Rule*) | Se a IA retornar nota sem citação de evidência ou JSON inválido, **nunca exibe nota inventada**. Mostra erro técnico resumido, preserva respostas/conversa e oferece **Reavaliar agora**. | `"Avaliação recusada pelo validador: critério sem evidência citada. Nenhuma nota foi exibida."` |
| **Sucesso** | `05-investigacao` (evidência liberada), `08-resultado`, `12-progresso` (nota salva), `13-configuracoes` (backup JSON) | Confirmação inline discreta (badge ou card tonal + texto curto), sem pop-ups bloqueantes no meio da análise. | `"Evidência liberada"`, `"Rascunho salvo"`, `"Registro salvo no diário"` |

---

## 2. Gestos, Botão Voltar do Android e Rascunho Contínuo

1. **Rascunho salvo a cada etapa (`autosave` local em Room/SQLite):**
   - Ao sair de `04-dossie` → `05-investigacao` → `06-decisao` → `07-contraprova` (ou no meio de `10-conversa`), cada pergunta tocada, hipótese digitada, slider movido e justificativa escrita é gravada imediatamente no rascunho local da sessão.
   - Se o app fechar por falta de bateria ou troca de aplicativo no Android, `02-inicio` oferece um card **"Retomar análise em andamento"** direto na etapa onde parou.
2. **Comportamento do botão Voltar do sistema (Android Back):**
   - Entre etapas do fluxo (`06` → `05` → `04`), o Voltar **nunca descarta** dados digitados: volta à etapa anterior preservando tudo para consulta ou edição.
   - Na etapa `04-dossie` ou durante `10-conversa` ativa, o Voltar retorna a `02-inicio` mantendo o rascunho ativo (com snackbar discreta `"Rascunho mantido no Início"`), sem diálogo destrutivo a menos que o usuário toque explicitamente em *"Descartar caso"*.
   - Em `08-resultado` e `09-pontos-cegos` (sessão concluída), o Voltar retorna para `02-inicio` (não reabre a contraprova para evitar alterar decisão após ver a nota).
3. **Gestos de toque e rolagem:**
   - Tabelas financeiras (`DRE`, `Balanço`, `Fluxo`) usam rolagem horizontal contida (`.table-scroll`) sem interferir no gesto de voltar pelas bordas laterais do Android (margem interna de `16 px` nas laterais do quadro).
   - Nenhuma ação crítica depende de *swipe* oculto ou *long-press*: tudo tem botão ou card clicável explícito (`≥ 48 dp`).

---

## 3. Microcopy definitivo (tom direto, sóbrio e sem "única certa")

- **Aviso de dados fictícios (rodapé/entrada):**
  `"Uso pessoal de treino. Todos os casos, empresas e números são fictícios e ilustrativos. Não insira CPF, CNPJ ou dados reais."`
- **Abertura da Contraprova (`07`):**
  `"Veja a tese oposta com os mesmos números e um fato que ainda não estava no dossiê. Revisar sua decisão com bom argumento também pontua."`
- **Marcador de aprendizado (`07`):**
  `"Não tinha pensado nisso"` — subtítulo: `"Ajuda a medir quando a contraprova abriu um ângulo novo."`
- **Banner do Resultado (`08`):**
  `"Sem gabarito único: mais de uma decisão recebe boa nota quando fundamentada em caixa, riscos e lacunas."`
- **Falha de validação (`14`):**
  `"A avaliação voltou sem citações verificáveis da sua resposta. Para manter a confiança da nota, exibimos este erro em vez de inventar pontuação."`
- **Diário de aplicação real (`12`):**
  `"Anote apenas a pergunta ou risco aplicado na rotina — nunca nomes de clientes ou valores reais."`
