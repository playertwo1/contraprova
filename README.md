# Contraprova

**Treine análise de crédito PJ e conversas com clientes usando casos empresariais fictícios gerados por IA.** O Contraprova é um aplicativo Android de prática individual; não é uma ferramenta para aprovar crédito real.

[![Baixar APK v0.3.14](https://img.shields.io/badge/⬇_Baixar_APK-v0.3.14-2563EB?style=for-the-badge)](https://github.com/playertwo1/contraprova/releases/latest)

[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com/about/versions/oreo)
[![Kotlin](https://img.shields.io/badge/Kotlin-Compose-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Versão 0.3.14](https://img.shields.io/badge/vers%C3%A3o-0.3.14-blue)](https://github.com/playertwo1/contraprova/releases/tag/v0.3.14)

> A versão disponível é uma prévia de teste e ainda não foi validada em aparelho pelo autor. Para usar os recursos de IA, entre com sua conta do ChatGPT ou configure uma chave da API OpenAI.

## Sumário

- [O que é](#o-que-é)
- [O que você pode praticar](#o-que-você-pode-praticar)
- [Fluxo de uso](#fluxo-de-uso)
- [Referências visuais](#referências-visuais)
- [Requisitos](#requisitos)
- [Instalar e começar](#instalar-e-começar)
- [Compilar do código-fonte](#compilar-do-código-fonte)
- [Privacidade e uso responsável](#privacidade-e-uso-responsável)
- [Estado do projeto](#estado-do-projeto)
- [Contribuir](#contribuir)
- [Licença e créditos](#licença-e-créditos)
- [Perguntas frequentes](#perguntas-frequentes)

## O que é

O Contraprova é uma academia pessoal para gerentes PJ e pessoas que querem exercitar o raciocínio na análise de crédito empresarial. Ele propõe casos fictícios com informações a investigar, pede que você justifique uma decisão e apresenta uma contraprova que desafia seu ponto de vista. Também permite praticar uma conversa simulada com a pessoa cliente daquele caso.

A proposta é ajudar a perceber riscos, perguntas e interpretações que poderiam passar despercebidos no piloto automático. A avaliação considera a qualidade do raciocínio e as evidências apresentadas; não há uma única decisão correta predefinida. O app é para treino educacional e não substitui políticas de crédito, análise profissional ou aprovação institucional.

## O que você pode praticar

- **Análise:** examine o dossiê de uma empresa fictícia, investigue fatos, registre hipóteses e contradições e escolha uma decisão.
- **Contraprova:** receba argumentos em favor da posição oposta, responda se mantém ou revisa sua decisão e veja uma avaliação em cinco critérios, totalizando 100 pontos, com evidências da sua resposta.
- **Conversa:** escolha uma persona de cliente virtual, conduza uma conversa escrita (ou ditada, com leitura em voz alta) e consulte a avaliação por seis critérios e o replay comentado.
- **Pontos cegos e progresso:** acompanhe perguntas ou riscos esquecidos, revisões espaçadas, meta semanal, histórico e diário de aprendizados aplicados no trabalho.
- **Casos fictícios variados:** os casos são gerados por IA, passam por validações do dossiê e combinam setores comuns e menos usuais.
- **Dados locais:** casos e sessões salvos podem ser consultados offline. Gerar casos, conversar e obter avaliações exige internet e acesso ao provedor de IA.

O app também oferece temas claro e escuro, configurações de modelos por papel e importação/exportação de backup. O backup inclui sessões e configurações, mas não inclui credenciais.

## Fluxo de uso

```mermaid
flowchart TD
    A[Entrar com ChatGPT ou chave de API] --> B[Gerar um caso fictício]
    B --> C{Escolher uma prática}
    C --> D[Análise do dossiê]
    D --> E[Investigar e registrar hipóteses]
    E --> F[Decidir e justificar]
    F --> G[Contraprova e avaliação]
    C --> H[Conversa com cliente virtual]
    H --> I[Avaliação e replay]
    G --> J[Progresso e pontos cegos]
    I --> J
```

## Referências visuais

As imagens abaixo são **telas de referência do Google Stitch**, não capturas do aplicativo em execução. Consulte também as [24 telas claras e escuras](design/stitch/README.md).

<p align="center">
  <img src="design/stitch/png/claro/03-inicio.png" alt="Referência clara da tela inicial do Contraprova" width="250">
  <img src="design/stitch/png/claro/06-dossie.png" alt="Referência clara do dossiê de uma empresa fictícia" width="250">
  <img src="design/stitch/png/claro/10-contraprova.png" alt="Referência clara da etapa de contraprova" width="250">
</p>

## Requisitos

- Celular ou tablet Android **8.0 (API 26) ou posterior**.
- Conexão à internet e uma **conta do ChatGPT** ou uma **chave da API OpenAI** para gerar casos, conversar e receber avaliações.
- O APK é distribuído pela página de releases do GitHub.

## Instalar e começar

1. Abra a [página de releases](https://github.com/playertwo1/contraprova/releases/latest) e baixe `contraprova-v0.3.14.apk` (ou o APK da versão mais recente).
2. No Android, permita a instalação de aplicativos para o navegador ou gerenciador de arquivos usado para abrir o APK, caso o sistema solicite.
3. Instale e abra **Contraprova**.
4. O app abre sem login; quando um recurso de IA precisar, na tela Conta escolha **Entrar com ChatGPT** (o navegador abre o login da OpenAI e volta ao app) ou **Usar chave de API**. Credenciais e tokens ficam cifrados com o Android Keystore.
5. Gere um caso fictício e escolha começar pela análise ou pela conversa.

> Com chave de API, o uso pode gerar cobrança pela OpenAI conforme a conta e os modelos utilizados; confira as condições da sua conta antes de usar.

## Compilar do código-fonte

O projeto usa Kotlin, Jetpack Compose, AndroidX Room e Gradle Wrapper. Para compilar no Windows, com Android SDK instalado e configurado:

```powershell
.\gradlew.bat :app:assembleDebug
```

O APK de depuração é gerado em `app/build/outputs/apk/debug/app-debug.apk`. Para executar os testes unitários:

```powershell
.\gradlew.bat :app:testDebugUnitTest
```

Para instalar no dispositivo conectado via Android Debug Bridge:

```powershell
.\gradlew.bat :app:installDebug
```

O workflow de release também compila um APK release assinado usando secrets de assinatura configurados no GitHub Actions. Builds locais release exigem a configuração dessas credenciais; não grave keystores nem senhas no repositório.

## Privacidade e uso responsável

- Use somente empresas e situações fictícias. **Não insira dados bancários, informações pessoais ou dados de clientes reais.**
- A chave da API e os tokens do login ChatGPT são cifrados com uma chave mantida no Android Keystore e não entram nos backups do app.
- O manifesto desativa o backup automático do Android. O backup exportado pelo app pode conter casos e sessões: armazene o arquivo com cuidado.
- Recursos de IA enviam as solicitações necessárias ao provedor OpenAI pela internet. Consulte os termos e a política de privacidade do provedor para entender o tratamento dessas solicitações.
- As notas e respostas de IA são material de treino, não recomendação ou decisão de crédito operacional.

## Estado do projeto

A versão publicada é **v0.3.14**, versão de teste. O código dos modos Análise e Conversa, progresso e persistência local está presente. Ainda estão pendentes a validação da versão no aparelho pelo autor e a calibração do conteúdo. Veja o [roadmap](docs/roadmap/APP.md), o [estado atual](STATE.md) e as [notas da versão 0.3.14](https://github.com/playertwo1/contraprova/releases/tag/v0.3.14).

### Componentes principais

```mermaid
flowchart LR
    UI[Interface Android<br/>Kotlin e Jetpack Compose] --> DOM[Casos, análise,<br/>conversa e progresso]
    DOM --> IA[Provedor OpenAI<br/>Responses API]
    DOM --> DB[(Room<br/>dados locais)]
    AUTH[Login ChatGPT ou chave de API<br/>cifrados no Android Keystore] --> IA
    PREF[Configurações e backup] --> DB
```

## Contribuir

Relatos de problema e propostas são bem-vindos por issue ou pull request. Ao contribuir, mantenha casos e exemplos inteiramente fictícios e não inclua credenciais, keystores ou dados reais.

## Licença e créditos

Não foi encontrado um arquivo de licença no repositório. Até que uma licença seja definida, não presuma que o código possa ser reutilizado ou redistribuído. As telas da seção acima são referências visuais criadas no Google Stitch e mantidas em [`design/stitch/`](design/stitch/README.md).

## Perguntas frequentes

### O APK está disponível para qualquer pessoa?

Sim. O repositório é público e o APK fica na [página de releases](https://github.com/playertwo1/contraprova/releases/latest).

### Posso entrar com minha conta ChatGPT?

Sim. Em **Entrar com ChatGPT**, o app abre o login oficial da OpenAI no navegador e recebe o retorno localmente. Se preferir, use uma chave da API OpenAI.

### O app funciona sem internet?

Você pode abrir casos e resultados que já foram salvos. Gerar casos, conduzir conversas e solicitar contraprovas ou avaliações requer internet e acesso à API.

### Posso usar casos reais do meu trabalho?

Não. O app é destinado a conteúdo fictício. Não insira dados de clientes ou informações bancárias reais.
