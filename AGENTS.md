# AGENTS.md

## Fontes de verdade
- `docs/roadmap/APP.md` e `STATE.md`.
- `docs/questionario/2026-12-08-contraprova.md` (decisões D1–D16).
- `design/stitch/` e os artefatos aprovados em `design/`.

## Comandos Android
- Instalar Git hooks (Linux/macOS/Git Bash): `bash scripts/install-hooks.sh` (ou `git config core.hooksPath .githooks`)
- Formatação Kotlin (verificação / correção): `./gradlew ktlintCheck` / `./gradlew ktlintFormat` (Windows: `gradlew.bat ktlintCheck`)
- Android Lint: `./gradlew :app:lintDebug` (Windows: `gradlew.bat :app:lintDebug`)
- Testes unitários: `./gradlew :app:testDebugUnitTest` (Windows: `gradlew.bat :app:testDebugUnitTest`)
- APK debug: `./gradlew :app:assembleDebug` (Windows: `gradlew.bat :app:assembleDebug`)
- Testes instrumentados: `./gradlew :app:assembleDebugAndroidTest` (Windows: `gradlew.bat :app:assembleDebugAndroidTest`)
- Instrumentados em aparelho físico: gere com `./gradlew -PappTeste :app:assembleDebug :app:assembleDebugAndroidTest`, que instala `contraprova.android.teste` ao lado do app publicado. Nunca instale o debug comum no celular: ele exige desinstalar o app e os testes limpam conta e dados.
- Testes Python dos scripts: `python3 -m unittest discover -s scripts -p "test_*.py" -v` (Windows: `python -m unittest discover -s scripts -p "test_*.py" -v`)
- Verificação completa (paridade com CI): `python3 -m unittest discover -s scripts -p "test_*.py" -v && ./gradlew --no-daemon ktlintCheck :app:lintDebug :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest`

## Release e verificação em CI
- O workflow `.github/workflows/release.yml` valida os segredos de assinatura (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) antes de decodificar o keystore, executa `:app:testDebugUnitTest` e `:app:assembleRelease`, verifica a assinatura do APK com `apksigner verify --verbose`, gera `SHA256SUMS.txt`, publica ambos no artefato `contraprova-release`, gera atestação de proveniência SLSA via `actions/attest-build-provenance` e remove o keystore temporário em `$RUNNER_TEMP` com `if: always()`.

## Mapa de pacotes
- `contraprova`: `App.kt`, `MainActivity.kt` e montagem em `Dependencias`.
- `contraprova.ia`: `Conta`, `EstadoConta`, `ProvedorIa`, `Papel` e `ErroIa`.
- `contraprova.dados`: `ConfigApp`, `MODELOS_PADRAO` e `RepositorioConfig`.
- `contraprova.conta`: `TelaConta`.
- `contraprova.abertura`: abertura e primeiros passos.
- `contraprova.clientes`: elenco, situações e preparo do encontro.
- `contraprova.conversa`: conversa, replay e avaliação; `Dificuldade.kt` (níveis) e `Rubricas.kt` (réguas).
- `contraprova.config`: `TelaConfiguracoes`.
- `contraprova.diagnostico`: `TelaTesteIa`.
- `contraprova.ui`: tema, tintas, tipografia, movimento e componentes de tela. Use-os antes de criar estilo novo; vermelho é o outro lado, nunca erro.
- `contraprova.calibracao`: nota do gerente antes da IA, comparação, resumo por régua e nota para a IA. Nada daqui entra no prompt da IA avaliadora.
- `contraprova.registro`: registro de uso local e pacote de envio. Nunca guarde nele prompt, resposta, chave ou mensagem de exceção; arquivos enviados pelo autor não vão para o repositório.
- `contraprova.laboratorio`: `TelaLaboratorio` e o núcleo simulado da C21; não usa a gravação do app (`IsolamentoLaboratorioTest`).

## Regras
- Use somente conteúdo fictício; nunca use dados de clientes reais.
- Guarde chaves somente no Android Keystore. Nunca registre chaves em logs, backups ou no repositório.
- Room nunca consulta na thread principal; não use `allowMainThreadQueries`.
- Escreva commits na `main`, em português e no imperativo.
- Faça push somente quando o autor pedir.
