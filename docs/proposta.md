# Contraprova — proposta original

> Extraído de Contraprova_Produto_MVP_Roadmap.docx. Texto original abaixo.

PRODUTO 01  /  ANDROID • EDUCAÇÃO PROFISSIONAL
Contraprova
Academia de análise de crédito empresarial
Proposta: transformar a análise de crédito em prática deliberada, com casos fictícios, evidências incompletas e decisões justificadas. O aluno aprende a investigar antes de recomendar uma operação, e não a memorizar uma resposta certa.
## 01. Onde queremos chegar
Uma academia pessoal de raciocínio de risco para profissionais PJ: trilhas por setor e complexidade, evolução por competência, biblioteca de erros e revisões espaçadas. O app deve ser útil em sessões de 10–20 minutos, sem depender de informações internas de bancos.
## 02. Problema e diferencial
A rotina comercial costuma expor o gerente a casos fragmentados e feedback tardio. O Contraprova permite treinar leitura financeira, questionamento, capacidade de pagamento e incerteza de forma segura. Não substitui políticas de crédito, aprovação formal ou treinamento institucional.
## 03. MVP proposto
•  30 casos sintéticos — 5 setores × 6 casos, distribuídos entre básico, intermediário e avançado; lançamento inicial com 5 casos piloto.
•  Dossiê — DRE, balanço simplificado, fluxo de caixa, dívida, pedido, garantias e documentos faltantes.
•  Investigação — selecionar perguntas, liberar evidências por etapas, registrar hipóteses e contradições.
•  Decisão — aprovar, aprovar com condições, negar ou solicitar mais informações; justificar e declarar confiança.
•  Feedback — rubrica por competência, desfechos alternativos, revisão de erros e histórico local.
## Fora do MVP
Integração com bancos, dados de clientes reais, ranking público, cálculo de score regulatório, IA obrigatória e decisões de crédito operacionais.

# 04. Motor de aprendizagem
## Ciclo de cada caso
Caso do dia → Dossiê → Evidências e hipóteses → Recomendação → Feedback → Revisão. O jogador pode pedir dados extras antes de concluir; recusar-se a decidir sem dados essenciais é uma resposta válida.
## Rubrica de 100 pontos
Competência	Peso	Critério
Capacidade de pagamento	30	Fluxo disponível, dívida e cenários
Evidências e consistência	25	Identifica lacunas e contradições
Risco e mitigação	20	Concentração, garantias, condições
Justificativa da decisão	15	Coerência entre dados e ação
Incerteza e confiança	10	Reconhece limites, evita certeza falsa
A pontuação é baseada em critérios explícitos, não no desfecho futuro isolado. Mais de uma decisão pode receber boa nota. O feedback deve separar dados observados, inferências e informações desconhecidas.
## Exemplo de caso (fictício)
Distribuidora Horizonte: receita anual de R$ 4,8 mi, margem EBITDA de 10%, dívida financeira de R$ 900 mil, serviço anual da dívida de R$ 300 mil. Solicita R$ 300 mil para estoque. O prazo médio de recebimento passou de 35 para 62 dias. Não há fluxo de caixa projetado nem posição de estoques atualizada.
O aluno deve diferenciar lucro operacional de caixa disponível e perguntar sobre concentração, sazonalidade, estoque e dívida. O índice de cobertura só pode ser calculado com fluxo disponível e serviço da dívida do mesmo período. Uma recomendação condicionada à documentação pode ser adequada; garantias não substituem capacidade de pagamento.
## Controle de qualidade
Cada caso possui gabarito rubricado, justificativas alternativas, evidências liberáveis, versão e desfechos simulados. Revisão humana antes da publicação; nenhum dado bancário ou pessoal real deve ser incluído.

# 05. Experiência, arquitetura e roadmap
## Navegação Android — retrato
Tela	Ação principal
Início / trilhas	Retomar caso ou escolher competência
Dossiê	Alternar demonstrações e abrir detalhes
Investigação	Pedir evidências e registrar hipóteses
Decisão	Recomendação, confiança e justificativa
Resultado / progresso	Comparar argumentos e revisar erros
Usar cartões de dados com unidades e períodos explícitos; tabelas roláveis, gráficos acompanhados de valores e filtros; alvos de toque de pelo menos 48 dp. Salvar rascunho a cada etapa; botão voltar preserva a análise.
## Arquitetura proposta
Kotlin + Jetpack Compose, Room para progresso e tentativas, casos versionados em JSON local, motor de rubrica determinístico e testes unitários. IA opcional somente para sugestões de feedback, sem alterar nota oficial ou receber dados de clientes. Sem conta e sem internet no MVP.
## Roadmap por entregas
Etapa	Entrega / gate
P0 • Fundação	Schema, rubrica e 5 casos revisados
P1 • Vertical slice	Um caso completo com persistência e feedback
P2 • MVP	30 casos, 5 trilhas, histórico e revisão
P3 • Validação	Piloto, consistência de notas, UX e acessibilidade
P4 • Expansão	Novos setores, cenários ramificados e editor de casos
Critérios de aceite: mesmos dados e escolhas geram a mesma nota; toda nota mostra suas razões; retomada sem perda; casos offline; nenhuma informação pessoal real. Meta inicial de teste: concluir 5 casos e reduzir erros recorrentes em casos novos, não em repetição decorada.

# 06. Referências — caso e investigação
Início e dossiê: resumo, pedido e indicadores; entrar na análise.	Investigação: alertas, evidências, hipóteses e perguntas.
Referência conceitual gerada para orientar composição, hierarquia e identidade visual. Números e textos da imagem são ilustrativos; prevalecem as regras escritas neste documento.

# 07. Referência — decisão e feedback

Decisão e feedback: apresentar opções, registrar justificativa, comparar alternativas e mostrar desfechos hipotéticos. A tela final não deve declarar uma única escolha certa quando existirem alternativas defensáveis.
Referência conceitual gerada para orientar composição, hierarquia e identidade visual. Números e textos da imagem são ilustrativos; prevalecem as regras escritas neste documento.