# Auditoria das fases sem aceite (31/12/2026)

**Fases:** C1–C5, C17, C19 e C21, mais a gravação do backup (C6A) · Base: `052ff3d`. Só dados fictícios.

Quatro leituras independentes (Grok, somente leitura) apontaram 19 achados. Cada um foi conferido no código: 14 corrigidos, 5 só registrados. Prompts, réguas, cliente e avaliador não mudaram, porque o autor está dando as 10 notas da C6.

## Corrigidos

| Fase | Achado | Correção |
|---|---|---|
| C5 | Concluir a análise, registrar a confiança ou opinar sobre a IA depois de abrir os pontos cegos invalidava o mapa: o caso saía das métricas e da recorrência, e reabrir chamava a IA de novo. | O mapa vale enquanto a avaliação for a mesma. Mapas já salvos voltam a contar sem refazer nada. |
| C17 | Com o celular deitado, o modo mãos livres enviava a fala em 2 segundos sem mostrar o texto. | A barra mostra a transcrição, com Editar e Cancelar. |
| C2 | A pergunta escrita enquanto a anterior era respondida sumia do campo. | O campo só limpa se ainda tiver a pergunta enviada. |
| C3 | Mover a confiança e tocar em Concluir perdia o valor. | Concluir grava o valor movido. |
| C3 | "Ver citação" não levava ao trecho quando a IA citava com aspas ou ponto. | Mesma comparação usada para aceitar a evidência. |
| C5 | Revisão agendada para o futuro contava como prática de hoje e desviava o treino do dia. | Vale a data da última resposta. |
| C5 | O treino do dia somava revisões como se fossem análises. | Conta só análises. |
| C5 | "Adiar para amanhã" confirmava sem mudar a data. | A opção só aparece quando a data muda. |
| C19 | Pedir outra sugestão logo depois de cancelar apagava o andamento da nova. | Só o pedido atual encerra a espera. |
| C19 | A sugestão escolhida voltava para a primeira ao recriar a tela. | Escolha preservada. |
| C19 | Dois toques em "Usar e editar" contavam duas dicas. | Conta uma por uso. |
| C24 | Encontro encerrado e sem nota aparecia como "Em andamento". | "Encerrado · falta avaliar". |
| C21 | Execução incompleta dizia "Sem divergências." | "A comparação não terminou." |
| C20 | PDF de encontro antigo dizia "Missão em aberto" sem ter julgado a missão. | O bloco some, como na tela. |

Fora das leituras, na gravação de arquivos (C6A e C20):

- Falha na exportação do backup deixava arquivo vazio ou pela metade; agora ele é apagado.
- Falha ao gerar o PDF, antes de gravar, apagava o arquivo antigo que seria substituído; agora ele fica.

## Decisão do autor

Respondidas em 31/12/2026: confirmação (D17) e caso pronto (D18) entraram no app; a fala de chegada (D19) espera as 10 notas.

- **Confirmar antes de fechar a decisão (C2).** O roteiro da fase pede confirmação; hoje "Concluir decisão" segue direto para a contraprova.
- **Fala de chegada nos encontros (C24).** Quando o gerente abre a conversa, o cartão cita uma frase do cliente que não entra na transcrição nem chega ao avaliador.
- **Caso de referência após três tentativas inválidas (C1).** O erro oferece só "Gerar outro"; os casos prontos ficam no Início.

## Registrados, sem mudança

- O ritmo da fala ditada se perde se o sistema encerrar o app durante a espera. É o desenho atual: ritmo só em memória até a fala ser gravada.
- Girar a tela no instante em que o diário grava pode repetir a nota. A janela é de milissegundos.
- Lido nas proteções de dados reais, fora das 19: "faz a conta: 12000" é tomado por número de conta e bloqueia o envio. Mexer nisso também muda a validação da fala do cliente; rever depois das notas.

## Verificação

- Testes novos: 10 unitários e 8 instrumentados, mais 1 verificação em teste existente. Com o código antigo no lugar, 16 deles falham.
- Sem falha prévia demonstrada: a opção de adiar e o texto "Encerrado · falta avaliar" (testadas só as regras), e a limpeza depois que a gravação já começou (leitura).
- `ktlintCheck`, `:app:lintDebug`, 1046 testes unitários e os dois APKs: PASS. Instrumentados no emulador API 36: 307 de 307.

## Não executado

Aparelho físico, voz real, TalkBack, seletor de arquivos real e IA real. Os aceites CP1–CP5, CP17, CP19 e CP21 continuam pendentes do autor.
