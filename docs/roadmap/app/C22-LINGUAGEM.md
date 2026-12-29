# C22 — Linguagem visual "Duas tintas"

**Estado:** Em código; falta a medição da C22.6 em aparelho físico e o aceite do autor. [Resultados](../../reviews/C22.md). **Checkpoint:** CP22. **Índice:** [APP](../APP.md).

**Resultado:** o app tem cor, letra, componentes e movimento próprios, sem mudar o que cada tela faz.

**Pré-requisito:** aprovação das [telas e do mapa](../../../design/v2/README.md).

## Subfases
- [x] **C22.1** Autor aprova direção, mapa, telas e animações. Aprovado sem recusas em 29/12/2026.
- [x] **C22.2** Trocar os tokens em `ui/Tema.kt`: azul é o gerente, vermelho é o outro lado, preto (branco no escuro) é fato. Teste de contraste AA para todos os pares nos dois temas.
- [x] **C22.3** Embutir a Archivo variável (licença OFL no repositório), com escala de texto e `FontVariation` para peso e largura.
- [x] **C22.4** Criar os componentes: símbolo, capa do caso, fala, traço a lápis, faixa de fato, campo, botão e barra de quatro destinos.
- [x] **C22.5** Criar a base de movimento: molas com nome, háptico e alternativa para quem desliga animações no sistema.
- [ ] **C22.6** Medir no aparelho o custo de variar peso e largura arrastando a confiança. Se perder quadros, usar degraus de 5 em 5 com cache.
- [x] **C22.7** Trocar ícone do app (com versão monocromática) e tela de abertura.

## Aceite (CP22)
- `ktlintCheck`, lint, testes unitários e APKs passam. Nenhum teste de comportamento foi alterado para acomodar o visual.
- 100% dos pares de texto e fundo com contraste mínimo de 4,5:1 (3:1 para texto grande).
- Nenhuma cor escrita direto em tela: só tokens.
- Com animações desligadas no sistema, nenhuma informação se perde.
- Medição de quadros da C22.6 registrada, com aparelho e versão.
