# Clientes com personalidade: o que aproveitar de três projetos

29/12/2026 · [Fase C28](../roadmap/app/C28-PERSONALIDADE.md) · [O que do Arena já está no app](ARENA-NO-APP-2026-12-29.md)

**Conclusão:** o cliente do app já fala como gente, mas ainda é raso. Ele tem um temperamento em uma linha, sabe tudo o que está no dossiê e muda de humor sem regra. O que falta é história, limite do que sabe, falas de exemplo e um estado que evolui com a conversa.

**Método:** leitura dos arquivos citados, nas versões abaixo, e do código do app em `c748cdd`. Nada foi executado: o efeito de cada ideia nas conversas é hipótese até ser medido na C28.

| Projeto | Versão lida | Licença | Uso |
|---|---|---|---|
| [TinyTroupe](https://github.com/microsoft/TinyTroupe/tree/8449140d1fef6be67660baff49eb4f68dead0782) | `8449140` | MIT | Ideias; se copiar trecho, manter o aviso |
| [eliza](https://github.com/elizaOS/eliza/tree/67b45a8fdd97b3123043c4f10437ffe9a4d9d763) | `67b45a8` | MIT | Idem |
| [character-card-spec-v2](https://github.com/malfoyslastname/character-card-spec-v2/tree/8083fb388615ccbce768e97cbbd49d2b3214632c) | `8083fb3` | Nenhuma declarada | Só ideias, sem copiar texto |

Nenhum vira dependência: TinyTroupe é Python, eliza é um servidor de agentes e o terceiro é um formato de arquivo.

## Como o cliente funciona hoje

| O que acontece | Onde | Efeito |
|---|---|---|
| A persona tem 9 campos, sem história, crenças nem pessoas em volta | `conversa/Conversa.kt`, `PersonaCliente` | Clientes diferentes tendem a se parecer |
| A voz vem de uma descrição e de uma frase de exemplo | `conversa/GeradorPersonaIa.kt` | Pouco material para imitar |
| O dossiê inteiro vai para o cliente, com DRE e balanço | `conversa/ClienteVirtualIa.kt` | O dono da padaria pode saber o EBITDA |
| Os fatos escondidos vão duas vezes: dentro do dossiê e na lista própria | Mesmo arquivo | Gasto repetido e mais chance de escapar |
| O humor é um texto livre que a IA escolhe a cada fala | `TurnoCliente.humor` | Pode ir de irritado a animado sem motivo |
| A persona aparece antes do histórico e não é lembrada depois | Mesmo prompt | Risco de perder a voz em conversa longa |
| A resposta só é conferida contra vazamento de fato | `problemaRevelacao` | Ninguém confere se ela combina com a pessoa |

## O que trazer

| Ideia | Origem | No app | Fatia |
|---|---|---|---|
| Ficha com crenças, hábitos, pessoas próximas e o que sabe fazer | TinyTroupe, [exemplo do Marcos](https://github.com/microsoft/TinyTroupe/blob/8449140d1fef6be67660baff49eb4f68dead0782/tinytroupe/examples/agents/Marcos.agent.json) | Ficha nova, só com o que muda a conversa | C28.1 |
| Imitar também o que a pessoa **não** sabe | TinyTroupe, [regras da persona](https://github.com/microsoft/TinyTroupe/blob/8449140d1fef6be67660baff49eb4f68dead0782/tinytroupe/agent/prompts/tiny_person.v3.mustache) | "Isso é com o meu contador" | C28.2 |
| Conversas de exemplo em vez de adjetivos | eliza (`messageExamples`) e character card (`mes_example`) | Três ou quatro trocas curtas por cliente | C28.3 |
| Fragmentos: pedaços de personalidade que se somam a qualquer pessoa | TinyTroupe, [cliente exigente](https://github.com/microsoft/TinyTroupe/blob/8449140d1fef6be67660baff49eb4f68dead0782/examples/fragments/picky_customer.agent.fragment.json) | "Cético" e "Apressado" ganham crença e comportamento, em vez de ser só uma palavra | C28.4 |
| Estado mental entre as falas: objetivo, atenção e emoção | TinyTroupe (`cognitive_state`) | Confiança, emoção e a preocupação em aberto | C28.5 |
| Lembrete depois do histórico | Character card (`post_history_instructions`) | Três linhas com voz, estado e limite | C28.6 |
| Conferir fidelidade, coerência e naturalidade | TinyTroupe, [proposições](https://github.com/microsoft/TinyTroupe/blob/8449140d1fef6be67660baff49eb4f68dead0782/tinytroupe/validation/propositions.py) | Regras locais em cada fala; IA avaliadora só no laboratório | C28.7, C21.6 |
| Várias aberturas para a mesma pessoa | Character card (`alternate_greetings`) | O encontro não começa sempre igual | C24.9 |
| Memória separada entre o que aconteceu e o que se concluiu, com origem e confiança | eliza ([tipos de memória](https://github.com/elizaOS/eliza/blob/67b45a8fdd97b3123043c4f10437ffe9a4d9d763/packages/core/src/types/long-term-memory.vibe)) e TinyTroupe | "Você ficou de me mandar a simulação" com a fala de origem | C26.2, C26.6 |
| Lembrança que só entra quando o assunto aparece | Character card (`character_book`) | Até 3 lembranças por fala, escolhidas pelo app | C26.7 |
| Notas do autor e versão, fora do que a IA lê | Character card (`creator_notes`, `character_version`) | No editor de clientes | C27.8 |

A tese do lembrete depois do histórico vem de uma observação da comunidade em 2023. Os modelos mudaram, então ela só entra se ganhar no teste.

## Exemplo

Texto ilustrativo, escrito para este estudo. Carlos é fictício, do elenco do Arena.

**Hoje:** "direto, desconfiado, sem paciência para rodeio".

**Ficha nova:**

- **História:** assumiu a padaria do pai. Abriu a segunda loja e quase fechou no primeiro ano.
- **Acredita que:** banco some quando a coisa aperta. Quem não sabe o número está escondendo.
- **Sabe:** quanto vende por dia, preço da farinha, taxa da maquininha. **Não sabe:** EBITDA, CET. Isso é com a Neide, a contadora.
- **Em volta:** a filha, que cuida da segunda loja e quer modernizar tudo.
- **Quando confia:** conta caso do balcão. **Quando desconfia:** responde curto e devolve pergunta.

| O gerente diz | Com pouca confiança | Depois de ser bem ouvido |
|---|---|---|
| "Qual é a sua margem EBITDA?" | "Minha o quê? Fala português." | "Isso aí a Neide que sabe. Eu sei que no fim do mês sobra pouco." |
| "Temos a melhor taxa do mercado." | "Todo mundo fala isso. Quanto é?" | "Tá, mas põe no papel. Já caí nessa uma vez." |

## Cuidados

- **Fato escondido continua mandando.** Confiança alta não revela nada sozinha. Só a pergunta certa revela, como hoje.
- **Nota independente.** O avaliador não recebe confiança nem emoção. Agradar o cliente não pode virar pontuação.
- **Pessoa, não estereótipo.** Idade, cidade, gênero e setor não justificam traço nenhum. Cada traço precisa de uma linha na história.
- **Difícil sem ofensa.** O fragmento de pessoa difícil do TinyTroupe manda insultar. Aqui o cliente pode ser seco e encerrar, nunca xingar.
- **Simulação não é prova.** O próprio TinyTroupe não se apresenta como previsão calibrada de gente real. O ganho é treino mais variado, não retrato de cliente.

## Não trazer

| Item | Motivo |
|---|---|
| Os projetos como biblioteca | Python e servidor, fora do app Android |
| Big Five e rotina do dia inteiro | Rótulo e texto que não mudam a conversa |
| Conferência por IA a cada fala | Mais custo e espera em toda resposta. Fica no laboratório |
| Importar personagens da internet | O formato permite trocar as instruções da IA, e o conteúdo não tem garantia de licença |
| Busca por vetores e grafo de relações | Seis clientes com poucas lembranças cabem em regra simples |
| Pensamento do cliente na tela durante a conversa | Entrega a resposta do exercício |
