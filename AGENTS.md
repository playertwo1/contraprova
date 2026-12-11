# AGENTS.md

## Fontes de verdade
- `docs/roadmap/APP.md` e `STATE.md`.
- `docs/questionario/2026-12-08-contraprova.md` (decisões D1–D14).
- `design/stitch/` e os artefatos aprovados em `design/`.

## Comandos Android
- Testes unitários: `gradlew.bat :app:testDebugUnitTest`
- APK debug: `gradlew.bat :app:assembleDebug`
- Testes instrumentados: `gradlew.bat :app:assembleDebugAndroidTest`

## Mapa de pacotes
- `contraprova`: `App.kt`, `MainActivity.kt` e montagem em `Dependencias`.
- `contraprova.ia`: `Conta`, `EstadoConta`, `ProvedorIa`, `Papel` e `ErroIa`.
- `contraprova.dados`: `ConfigApp`, `MODELOS_PADRAO` e `RepositorioConfig`.
- `contraprova.conta`: `TelaConta`.
- `contraprova.config`: `TelaConfiguracoes`.
- `contraprova.diagnostico`: `TelaTesteIa`.

## Regras
- Use somente conteúdo fictício; nunca use dados de clientes reais.
- Guarde chaves somente no Android Keystore. Nunca registre chaves em logs, backups ou no repositório.
- Room nunca consulta na thread principal; não use `allowMainThreadQueries`.
- Escreva commits na `main`, em português e no imperativo.
- Faça push somente quando o autor pedir.
