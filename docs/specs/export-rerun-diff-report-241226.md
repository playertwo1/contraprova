# feat(lab): exportar comparativo antes/depois das execuções repetidas em Markdown/CSV

**C4 · contraprova · 24/12/2026**

## Escopo
- Estender “repetir só o que falhou” (`76ebb22`) com um botão de exportação do relatório do laboratório em Markdown e CSV. Comparar execução original e repetição por identificador estável de caso; incluir FAIL→PASS e FAIL→FAIL dentre os reexecutados. Não duplicar casos já aprovados nem inventar resultado para casos ausentes.
## Fora de escopo
- Não alterar execução, reexecutar durante a exportação, mudar resultados salvos nem exportar prompts ou dados sensíveis por padrão.
## Aceite
- Testes unitários para FAIL→PASS, FAIL→FAIL, casos previamente aprovados, rerun vazio, duplicatas, vírgulas, aspas, quebras de linha e células interpretáveis como fórmula; conferir ambos os formatos com dados sintéticos.
- APK release superior a v0.3.5 e à última versão publicada, com changelog.

## Entrega
- Antes de editar, verificar o estado atual na branch principal e ler a orientação existente no repo. Mapear arquivos, evitar duplicar mudanças já presentes e executar testes, lint e build pertinentes.
- Documentar comandos, SHA, versões e PASS / FAIL / NOT RUN. Para mudança funcional com APK/EXE, manter identidade/assinatura existentes, incrementar a versão e documentar o changelog; não publicar binário sem as validações requeridas.

Esta PR contém somente a especificação. Implementação, testes, build e release: NOT RUN nesta etapa.
