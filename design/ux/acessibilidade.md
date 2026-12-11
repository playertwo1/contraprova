# Acessibilidade Android (Material 3 · Apple Pro & OLED Studio)

Diretrizes obrigatórias para o protótipo e para a futura implementação em Jetpack Compose no Android.

---

## 1. Alvos de toque ≥ 48 dp e ergonomia com uma mão
- **Tamanho mínimo:** todo botão primário/secundário, chip selecionável, item de lista interativo, botão de ícone na Top App Bar, aba horizontal e item da Bottom Navigation tem **mínimo `48 × 48 dp`** (`min-height: 48px` no protótipo de referência `412 × 915 px`).
- **Espaçamento entre alvos:** mínimo `8 dp` entre chips, botões lado a lado e opções de decisão (`06-decisao`) para evitar toques acidentais com o polegar.
- **Zona do polegar (uso com uma mão):**
  - A ação principal de avanço em todas as etapas (`Avançar para Investigação`, `Ir para Decisão`, `Enfrentar Contraprova`, `Enviar` no chat) fica ancorada na **barra inferior fixa (`.sticky-cta`)**, alcançável pelo polegar sem esticar a mão até o topo.
  - Abas de seção do Dossiê (`04`) ficam logo abaixo da barra superior, mas em formato de cápsulas largas (`48 dp` de altura) com rolagem lateral contida.

## 2. Fonte dinâmica do sistema (`sp` / escalonamento Android)
- Toda tipografia na implementação Compose deve usar `sp` respeitando a escala de acessibilidade do Android (até `200%`) sem truncar texto crítico.
- **Regras de adaptação ao aumentar a fonte:**
  - Cards de KPI em 2 colunas (`kpi-grid`) colapsam para **1 coluna** quando `fontScale >= 1.3`.
  - Botões lado a lado em `.sticky-cta-row` empilham verticalmente quando o rótulo não couber em uma linha com `fontScale >= 1.3`.
  - Nenhum container de card tem altura fixa em `dp`/`px`: a altura acompanha o conteúdo e o corpo principal (`.phone-scroll`) rola verticalmente.

## 3. TalkBack: tabelas financeiras e gráficos falados
- **Tabelas (`DRE`, `Balanço`, `Fluxo`):**
  - Nunca usar layout visual de colunas desconexas para simular tabela; marcar cabeçalhos semânticos (`Linha`, `Valor em R$ mil`, `% da Receita`) para o TalkBack anunciar `"EBITDA 12 meses: 480 mil reais, 10,0% da receita"`.
- **Gráficos SVG (`04-dossie`, `09-pontos-cegos`, `12-progresso`):**
  - Todo gráfico possui `role="img"` e `aria-label` (em Compose, `contentDescription` no container do gráfico e elementos decorativos marcados como `invisibleToUser`) lendo **todos os valores e o mesmo período** em português natural. Exemplo na tela `04`:
    `"Gráfico de barras em R$ mil nos últimos 12 meses: EBITDA 480, Fluxo disponível após capital de giro 80, Serviço anual da dívida atual 300. Cobertura histórica de 0,27 vezes."`
- **Stepper de progresso (`1/5` a `5/5`):**
  - Os segmentos visuais são agrupados em um único nó acessível anunciando `"Etapa 2 de 5: Investigação"`, evitando que o TalkBack leia 5 barras vazias separadamente.
- **Estado nunca depende apenas de cor:**
  - Badges de sucesso, erro e alerta combinam **cor + rótulo textual explícito** (`Evidência liberada`, `Lacuna`, `Fato novo revelado`).

## 4. Contraste AA verificado nos dois temas (`DESIGN.md`)

| Par de leitura | Tema Claro (Apple Pro) | Tema Escuro (OLED Studio) | Regra aplicada |
|---|---|---|---|
| Texto principal sobre canvas/superfície | `#0F172A` sobre `#F8FAFC` / `#FFFFFF` (**≥ 17:1**) | `#F1F5F9` sobre `#000000` / `#0A0D10` (**≥ 17:1**) | AAA para leitura prolongada de dossiês |
| Texto secundário | `#64748B` / `#475569` sobre `#FFFFFF` (**4,76:1 / 7,5:1**) | `#94A3B8` sobre `#0A0D10` (**7,60:1**) | AA garantido em rótulos e legendas |
| Botão primário | Texto `#FFFFFF` sobre `#2563EB` (**5,17:1**) | Texto `#000000` sobre `#06B6D4` (**8,65:1**) | AA+ em todos os CTAs |
| Estado positivo em texto pequeno | **`#047857`** sobre `#FFFFFF` / `#ECFDF5` (**≥ 5,0:1**) | `#34D399` sobre `#0A0D10` (**10,6:1**) | Cumpre regra de `DESIGN.md`: **não** usar `#10B981` em texto pequeno no claro (2,54:1) |
| Estado erro/atenção | `#BE123C` / `#92400E` sobre fundo tonal claro (**≥ 6,0:1**) | `#FB7185` / `#FCD34D` sobre superfície escura (**≥ 7,0:1**) | Leitura clara em alertas e contraprova |
