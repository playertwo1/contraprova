# Contraprova v2 · Duas tintas

**Estado:** aprovada pelo autor em 29/12/2026. A implementação começa na [C22](../../docs/roadmap/app/C22-LINGUAGEM.md).

Abra `index.html` no navegador: mapa, protótipo clicável, animações, sistema e fases. Para ver só imagens:

- **Mapa do app, da abertura a todas as telas:** [claro](mapa.png) · [escuro](mapa-escuro.png)
- **Pranchas:** [abrir](pranchas/abrir.png) · [destinos](pranchas/destinos.png) · [criar](pranchas/criar.png) · [análise](pranchas/analise.png) · [conversa](pranchas/conversa.png) · [memória](pranchas/memoria.png) · [sistema](pranchas/sistema.png) · [escuro](pranchas/escuro.png)
- **Cada tela:** `telas/claro` e `telas/escuro`, 50 em cada, 824×1830
- **Animações:** `movimento/`, 18 vídeos

## A ideia

Na gravura, contraprova é a impressão espelhada tirada de uma prova ainda úmida ([Counterproof](https://en.wikipedia.org/wiki/Counterproof)). O app faz isso com a sua decisão: a folha vira e o argumento contrário sai impresso do outro lado.

| Elemento | Regra |
|---|---|
| Azul | Você: pergunta, decisão, botão, nota |
| Vermelho | O outro lado: cliente, contraditor, o que faltou ver. Nunca erro |
| Preto (branco no escuro) | Fato, onde as duas tintas se cruzam |
| Capa do caso | Quadrado = caixa gerado no ano. Disco = parcelas do ano com o pedido. Mesma escala de área |
| Peso da letra | Confiança na decisão, de 0 a 100% |
| Letra do cliente | Peso e largura próprios. Sem rosto gerado |
| Traço a lápis | Só onde alguém marcaria no papel |
| Erro | Símbolo fora de registro, com o que foi salvo escrito primeiro |
| Forma | Papel com canto reto; o que se toca é arredondado |

Tokens em `base.css`. Fonte Archivo variável, licença OFL em `fontes/OFL.txt`.

## Movimento

Cada animação de `movimento.js` é uma função do tempo e usa a equação de `spring(dampingRatio, stiffness)` do Compose. O motivo, os números, a API do Compose e a versão sem animação estão na aba Movimento.

**A medir no aparelho:** variar peso e largura da fonte a cada quadro pode custar caro no Android. A [C22.6](../../docs/roadmap/app/C22-LINGUAGEM.md) mede isso antes de adotar.

## O que é novo

39 telas existem no app e mudam de desenho. 11 são novas: abertura, primeira decisão e resposta (C23); clientes, ficha e preparo (C24); dois na mesa e criar cliente (C27); sua nota antes (C18); comitê (C11); voltar ao cliente (C10). Circular um número do dossiê é uma função nova dentro de uma tela que já existe.

[O que do Negotiation Arena já está no app](../../docs/reviews/ARENA-NO-APP-2026-12-29.md) · [Fases](../../docs/roadmap/APP.md#interface-nova-e-clientes--proposta-de-29122026)

## Referências

- Lápis de revisão: [Blue pencil](https://en.wikipedia.org/wiki/Blue_pencil_(editing))
- Fonte variável que responde ao toque: [Google Fonts Knowledge](https://fonts.google.com/knowledge/using_variable_fonts_on_the_web/interactive_animations_with_variable_fonts)
- Movimento por molas: [MotionScheme](https://developer.android.com/reference/kotlin/androidx/compose/material3/MotionScheme)
- Elementos compartilhados em Compose: [Androidify](https://android-developers.googleblog.com/2025/05/androidify-building-delightful-ui-with-compose.html)

## Refazer as imagens

`python captura.py`, `python pranchas.py` e `python movimento.py`. Precisam de Playwright com Chrome, Pillow e ffmpeg. Todo o conteúdo é fictício.
