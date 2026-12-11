# Jornada real de 15 minutos no celular

Cenário: gerente PJ em um intervalo entre visitas ou na fila de espera, usando o app com uma mão no Android (retrato 412×915), em sessão curta de treino deliberado.

---

## Minuto 0–1 · Entrada rápida (`02-inicio.html` → `03-novo-caso.html`)
- **O que o usuário faz:** Abre o app, vê na hora `2 / 3 sessões na semana` e o caso do dia (*Distribuidora Horizonte Ltda.*, setor do dia a dia, ~15 min). Toca em **Treinar Análise**.
- **O que pensa:** *"Tenho só 15 minutos antes da próxima reunião, quero um caso direto sem ficar configurando um monte de coisa."*
- **Onde pode travar:** Ter de preencher formulário longo antes de começar.
- **Como a tela ajuda:** O caso do dia já vem pronto (70% rotina / 30% incomum automático, sem perguntar toda hora); o botão de gerar outro é opcional no topo. Um toque abre o dossiê.

## Minuto 1–5 · Leitura do dossiê (`04-dossie.html`)
- **O que o usuário faz:** Lê o card de pedido (`R$ 300 mil`), olha os 4 KPIs (`Receita R$ 4.800 mil`, `EBITDA R$ 480 mil`, `Dívida R$ 900 mil`, `PMR 62 dias`) e bate o olho no gráfico `Lucro × Caixa × Dívida (12m)`: vê `480` de EBITDA contra apenas `80` de caixa disponível e `300` de serviço da dívida. Alterna rapidamente para a aba **DRE** ou **Garantias & Faltas**.
- **O que pensa:** *"Peraí, o lucro parece bom, mas o caixa não fecha. Deixa eu ver o que está faltando."*
- **Onde pode travar:** Tabela financeira apertada no celular, números sem unidade ou confusão entre período do fluxo e da dívida.
- **Como a tela ajuda:** Todo card fixa unidade (`R$ mil`) e período (`12m Out/25–Set/26`), tabelas usam rolagem horizontal limpa com fonte monoespaçada alinhada à direita, e o gráfico traz o valor impresso em cima de cada barra.

## Minuto 5–9 · Investigação e hipóteses (`05-investigacao.html`)
- **O que o usuário faz:** Toca nas perguntas prontas para liberar evidências ocultas (descobre que a *Rede Regional Mercados* concentra 38% da receita com prazo de 75 dias e que existe um parcelamento estadual de `R$ 8 mil/mês`). Digita uma nota curta no campo de hipóteses.
- **O que pensa:** *"Aha! Então o PMR explodiu por causa de um cliente só. E se tiver mais coisa escondida?"*
- **Onde pode travar:** Digitar textão no celular em movimento ou esquecer um número do dossiê.
- **Como a tela ajuda:** Perguntas são alvos grandes de um toque (`≥ 48 dp`) que liberam evidências na hora; há um chip no topo direito (`Dossiê`) para consultar os números e voltar pelo Back do Android sem perder as notas.

## Minuto 9–11 · Decisão e confiança (`06-decisao.html`)
- **O que o usuário faz:** Escolhe **Aprovar com condições**, marca os chips `Fluxo projetado 12m` e `Aging de recebíveis`, desliza confiança para `70%` e escreve 3 linhas citando o `0,27×` de cobertura.
- **O que pensa:** *"Com essas travas acho que dá para operar, mas não tenho 100% de certeza porque faltam 3 documentos."*
- **Onde pode travar:** Tentar avançar sem perceber excesso de confiança quando faltam documentos.
- **Como a tela ajuda:** O slider mostra aviso suave se passar de `85%` com lacunas abertas, e a justificativa já aceita texto curto (2–3 frases).

## Minuto 11–13 · Contraprova da IA (`07-contraprova.html`)
- **O que o usuário faz:** Lê a argumentação oposta da IA (serviço total sobe para `R$ 564 mil/ano`, acima do EBITDA de `R$ 480 mil`) e o fato novo revelado (*Rede Regional pediu recuperação extrajudicial, expondo R$ 314 mil*). Toca em **Reviso decisão**, escreve duas frases e marca **"Não tinha pensado nisso"**.
- **O que pensa:** *"Caramba, eu não tinha cruzado que 38% em um cliente equivale a quase todo o Patrimônio Líquido."*
- **Onde pode travar:** Sentir que "errou" por ter mudado de opinião.
- **Como a tela ajuda:** O texto explícito informa que revisar a tese com base no fato novo **conta pontos** em *Justificativa* e *Incerteza*, reforçando o treino de mente aberta.

## Minuto 13–15 · Resultado, Pontos Cegos e Saída (`08-resultado.html` → `09-pontos-cegos.html`)
- **O que o usuário faz:** Confere a nota (`76 / 100`) com citação exata do que respondeu em cada critério (`30/25/20/15/10`), vê a separação `Observado × Inferência × Desconhecido`, passa para o **Mapa de Pontos Cegos**, vê que esqueceu de perguntar sobre *cláusula de vencimento antecipado* e que o padrão *concentração de clientes* caiu para `4 / 6` casos. Deixa agendada a revisão `D+1` e fecha o app.
- **O que pensa:** *"Fechou certinho. Na próxima visita real vou perguntar logo se um cliente passa de 25% do faturamento."*
- **Onde pode travar:** Receber uma nota seca sem saber por que tirou aquilo ou ficar com sensação de gabarito único.
- **Como a tela ajuda:** Banner explícito reforça que mais de uma decisão é defensável, toda nota cita a própria fala/resposta do usuário e o botão final já permite registrar *"Levei para o trabalho"* quando aplicar na vida real.
