# Proposal: Fase 6 — CI

## Why

A CI actual compila e testa, mas não protege a release: o
`release.yml` publica uma tag sem correr testes/lint, sem conferir
que a tag ("v0.1.0") bate certo com o `versionName` do APK, e sem
checksum para o utilizador verificar o download. Falta também o gate
de i18n (`tools/i18n_coverage.py` sai hoje com exit 1 por 4 chaves
órfãs em pt-PT, uma das quais é um bug real: uma mensagem de validação
em `AddPlaylistScreen` sem `t()`), e não há Dependabot.

## What Changes

Sem mudança de comportamento da app (só CI + 1 `t()` + limpeza do JSON):

1. **build.yml:** `concurrency` com `cancel-in-progress` (pushes
   seguidos à main cancelam a corrida anterior) e passo
   "Check i18n coverage" (`python3 tools/i18n_coverage.py`) logo a
   seguir ao checkout — falha rápido e barato, antes do Gradle.
2. **release.yml:** dois gates antes de `assembleRelease` —
   (a) a tag tem de ser igual ao `versionName` (extraído de
   `app/build.gradle.kts`, comparação com `github.ref_name` sem o
   `v`), (b) `./gradlew test` + `./gradlew lintDebug` verdes.
   Depois do `apksigner verify`, gerar `LibreTV-<ver>.apk.sha256`
   (asset da release) e acrescentar a linha `SHA-256: <hash>` ao
   corpo da release (D19).
3. **Dependabot** (`.github/dependabot.yml`, D20): Gradle +
   GitHub Actions, semanal, sem grupos.
4. **i18n limpo para o gate passar exit 0:** apagar do `pt-PT.json`
   as 3 órfãs verdadeiras (`Backups include your playlist logins —
   keep the file private.` curta, substituída na Fase 4 pela versão
   longa; `Choose an M3U file first.` e `Code`, do PhoneLink removido
   na Fase 1) e embrulhar em `t()` a mensagem
   `Enter an address starting with http:// or https://` em
   `AddPlaylistScreen.kt:207` (a tradução já existe; hoje aparece
   sempre em inglês).
5. **gradle.properties:** tentar `org.gradle.configuration-cache=true`
   (AGP 8.13 suporta); só fica se `./gradlew test` + `assembleDebug`
   correrem verdes localmente, senão reverte-se e fica registado.

Fora de âmbito: instrumentados (não há), matriz de dispositivos,
publishing automático para lojas, assinatura/Play Console.
