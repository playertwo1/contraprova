# Contraprova · Jornada e referências Android

[Roadmap](../../docs/roadmap/APP.md) · [Sistema visual](../stitch/DESIGN-SYSTEM.md) · [Telas claras existentes](../stitch/png/claro) · [Telas escuras existentes](../stitch/png/escuro)

Quatro pranchas conceituais de 16/12/2026. São propostas para avaliação visual. Os temas ilustram alternativas da mesma interface. O aplicativo deve respeitar a preferência de tema durante toda a jornada. As regras e textos abaixo prevalecem sobre detalhes ilustrativos das imagens.

## Onde encontrar cada tarefa

| Destino | Primeiro conteúdo | Ações seguintes |
|---|---|---|
| Início | Retomar uma sessão aberta, com empresa e etapa | Sem sessão, oferecer treino do dia e acesso a Novo caso. Sem histórico, explicar a prática fictícia. |
| Casos | Em andamento e concluídos | Filtrar por modo, abrir dossiê, replay, defesa ou evolução conforme o estado. |
| Progresso | Semana atual, cobertura e próxima revisão | Plano, biblioteca, diário, ciclos anteriores e detalhes das metas. |
| Ajustes | Conta e conexão | Modelos por papel, tema, backup e diagnóstico. |

Manter quatro destinos. Comitê, replay e evolução pertencem ao caso. A barra inferior aparece nos destinos principais. Em uma tarefa, Voltar retorna à origem preservando rolagem e rascunho. Confirmar descarte apenas quando houver perda efetiva. Na retomada, oferecer continuar ou consultar o histórico sem iniciar uma nova chamada.

## 1 · Do início à contraprova

![Início com retomada, dossiê da Oficina Ipê e contraprova com fato novo](01-base.png)

C0–C3 e C7. A barra de retomada representa etapas conhecidas. Se a duração for incerta, escrever “Investigação em andamento”. No dossiê distinguir valor declarado e comprovado. No fluxo básico, retirar os avatares de comitê da contraprova e oferecer Sustentar e Revisar com igual destaque antes de confirmar. O pedido de mais quinze dias permanece uma solicitação até haver confirmação.

## 2 · Da conversa à defesa

![Conversa com anexo, parecer com origem das evidências e rodada de risco](02-atendimento.png)

C4, C6, C10 e C11. O cliente declara prazo de 60 dias. “Ver fala 03” abre a mensagem e devolve o foco ao parecer ao voltar. Notas de maio não comprovam sozinhas o recebimento. Permitir explicitar a lacuna. O comitê usa avatar, nome e papel, com “Rodada 2 de 3” anunciado ao leitor de tela. A ação de defesa aparece somente após gravar o parecer.

## 3 · Aprender com outra tentativa

![Alternativas de conversa, histórico de dificuldade e mudança de prazo após seis meses](03-evolucao.png)

C12–C14. O balão anterior à bifurcação deve mostrar o contexto do cliente. Rotular as duas perguntas como falas do gerente. Com fonte ampliada, empilhar as versões e repetir o nome de cada caminho. Na evolução, deixar a interpretação em branco. Exemplo de resposta neutra “O prazo passou de 60 para 75 dias. Preciso confirmar a causa”. Só comparar médias se houver fontes comparáveis nos dois períodos. Substituir o retrato duplicado por datas quando faltar espaço.

## 4 · Planejar e medir

![Agenda semanal, pergunta de revisão e ciclo com sete mapas disponíveis](04-plano.png)

C5, C6A, C6B, C8, C15 e C16. A agenda mostra um recorte. Abrir a semana completa inclui os exercícios curtos. A revisão começa com uma pergunta, aceita rascunho e só revela a explicação depois da tentativa. O gráfico precisa de equivalentes textuais por semana, inclusive “Ainda não começou”. Para 7 de 10, escrever “Faltam 3 casos novos com mapa”. Separar sessões realizadas de atividades planejadas.

## Estados comuns

| Situação | Resposta da interface | Recuperação |
|---|---|---|
| Aguardando IA | Explicar a etapa e manter o texto visível | Impedir envio duplicado, permitir sair e retomar do último estado confirmado. |
| Sem conexão ou cota | Dizer se a resposta foi salva e o que falta | Tentar a etapa novamente, consultar material local ou abrir Ajustes. |
| Fonte indisponível | Manter o trecho conhecido e indicar a lacuna | Voltar ao parecer. Não criar referência substituta. |
| Alteração não gravada | Exibir “Ainda não foi salvo” junto ao campo | Reter o texto, oferecer tentar de novo e confirmar saída com perda. |
| Backup anterior | Mostrar prévia, conflitos e itens compatíveis | Cancelar sem modificar o banco. Após importar, confirmar vínculos e ciclos. |
| Sem dados | Diferenciar ausência de treino, falta de mapa e amostra curta | Oferecer uma única ação adequada ao estado. |

## Revisão de interface

Aplicar em cada fase e anexar evidências ao respectivo checkpoint. Usar só empresas fictícias. Os itens permanecem pendentes até verificação na implementação.

1. **Critique** — pedir ao autor que identifique a tarefa, a fonte e a próxima ação sem instrução. Registrar o primeiro desvio e se conseguiu voltar sem perder trabalho.
2. **Layout** — testar largura compacta de 320 dp, tela comum e janela ampla. Alvos de 48 dp ou maiores. Respeitar barras do sistema e teclado. Se o rodapé cobrir conteúdo, colocar a ação ao fim da rolagem. Em telas amplas, manter lista e detalhe lado a lado com uma seleção única.
3. **Typeset** — testar fonte 100% e 200%, TalkBack, contraste e ordem de leitura. Títulos descritivos, texto fluido, valores tabulares com unidade e período. Quebrar linhas em vez de cortar evidências. Usar rótulo além da cor.
4. **Animate** — transições curtas para orientar mudança de etapa. Após abrir uma evidência, realçar o trecho uma vez e mover o foco. Com animações desativadas, mostrar imediatamente o mesmo destino. Evitar avanço automático durante a leitura.
5. **Polish** — revisar estados vazio, erro, espera, sucesso, retomada e toque duplo. Fundo claro #F8FAFC, ação #2563EB, OLED #000000 e ação #06B6D4 com texto escuro. Reservar âmbar, verde e rosa para estados semânticos.

## Evidência mínima por fluxo

Registrar fase, versão, aparelho, largura, tema, fonte, cenário fictício, ação, resultado esperado e observado, captura e decisão do autor. Marcar PASS, FAIL ou NOT_RUN. Separar teste automatizado, teste com serviço real e avaliação humana.

## Negociação · complementos da auditoria

[Auditoria e matriz de migração](../../docs/reviews/AUDITORIA-NEGOTIATION-ARENA.md). Especificações de interação adicionais às quatro pranchas. As telas abaixo ainda aguardam protótipo e validação.

| Fase | Entrada e interação | Estado crítico |
|---|---|---|
| C10 | Após decidir, oferecer “Voltar ao cliente”. Recapitular apenas condições já comunicadas. Retornar ao parecer por ação separada. | Em desacordo, oferecer registrar pendência ou rever a proposta. Exibir avaliação só ao concluir ou encerrar parcialmente. |
| C17 | Microfone junto ao campo de texto, estado de gravação anunciado, cronômetro, Parar e Cancelar. Mostrar texto editável antes de Enviar. | Recusar permissão mantém o teclado e o rascunho. A síntese para antes de capturar uma fala. |
| C18 | Minha nota opcional antes de revelar a avaliação. Mostrar os dois pareceres agrupados pelo critério e evidência. | Uma avaliação incompleta mantém a outra legível. Identificar qual custa nova chamada. |
| C19 | Biblioteca em Casos, filtros de objetivo e dificuldade. Alternar treino livre e assistido antes de começar. Identificar os dois clientes pelo nome em cada turno. | Dica recolhível conserva o campo de resposta. Avisar que houve assistência sem revelar fatos ocultos. |
| C20 | Prévia em Progresso ou Resultado com período, seções e quantidade de páginas. Ação principal Salvar PDF. | Compartilhar só após ação explícita. Permitir voltar da prévia sem iniciar nova exportação. |
| C21 | Diagnóstico em Ajustes, separado das metas. Mostrar referência, candidata, conjunto e custo previsto. | Filtro por divergência abre o turno correspondente. Execuções parciais têm estado próprio e não entram como sucesso. |
