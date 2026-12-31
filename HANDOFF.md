# Continuar daqui (31/12/2026)

Leia também [STATE.md](STATE.md) e o [roadmap](docs/roadmap/APP.md).

## Onde paramos

As três decisões que faltavam foram tomadas pelo autor em 31/12/2026:

- **D17, feita:** "Concluir decisão" pede confirmação (C2.6).
- **D18, feita:** se a IA falhar três vezes ao gerar um caso, o app também oferece um caso pronto (C1.6).
- **D19, adiada:** a fala de chegada do cliente entra na conversa e no pedido ao avaliador só depois das 10 notas (C24.10).

A atualização da v0.3.14 para o build de release da `main` foi ensaiada no emulador, sem perda de dados ([detalhes e limites](docs/reviews/C7.md)). Há um [rascunho das notas da v1.0.0](docs/releases/v1.0.0-rascunho.md), com a lista do que falta antes de publicar.

## Verificação

- 1.046 testes unitários e 311 no emulador (API 36), sem falhas.
- **Depois disso mudou só uma frase do diálogo de confirmação**, de "Negar, com 70% de confiança." para "Negar. Confiança de 70%.", e a linha do teste que a confere. Esse teste de tela não foi repetido no emulador; o CI só o compila.
- Não testado: aparelho físico, TalkBack, voz real e IA real.

## Próximo passo

1. Rodar `contraprova.analise.TelaAnaliseComposeTest` no emulador, por causa da frase acima.
2. Publicar um app de teste novo. O atual, [`teste-fases`](https://github.com/playertwo1/contraprova/releases/tag/teste-fases), **ainda não tem D17 e D18**. Compilar com `-PappTeste`, tag fora do padrão `v*`, `--prerelease --latest=false`.

As notas já dadas na `teste-c7-2`, `teste-c20` ou `teste-fases` continuam valendo: avaliador e cliente não mudaram.

## Depende do autor

- 5 conversas e 5 análises, em pelo menos 3 dias, com "Dar minha nota antes da IA", e o envio do registro de uso (C6.1). Ler o registro com `scripts/analisar_registro.py`.
- Sim para 12 avaliações com IA real (C6.0), que gastam a cota dele.
- No celular: exportar backup, exportar e compartilhar PDF, mãos livres com o aparelho deitado.

## Depois das 10 notas

1. Comparar as notas e ajustar o que passar da tolerância (C6.2 a C6.4).
2. Fala de chegada nos encontros (C24.10).
3. "faz a conta: 12000" é tomado por número de conta e bloqueia o envio (`DetectorDadosReais.kt`).
4. CP6, v1.0.0 com autorização do autor (C7.5) e as quatro semanas de uso (C8).

## Cuidados

- **Não mexer em prompts, réguas, cliente ou avaliador** até as 10 notas.
- A `main` no GitHub só aceita PR com o check `test`. Criar uma tag `v*` publica a versão assinada: pedir autorização antes.
- O celular do autor pode aparecer no `adb`: usar sempre `-s emulator-5554` e nunca instalar o debug comum nele.
- Emulador `controlegithub_api36` com `-memory 2048 -cores 2`. Dois ao mesmo tempo não cabem na memória. Se aparecer "System UI não responde" ao ligar, os testes que recolhem o teclado falham por falta de foco: `adb -s emulator-5554 shell am crash com.android.systemui` e repetir.
- O último `app/build` é o debug comum, sem `-PappTeste`.
