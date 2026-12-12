# Tasks: Fase 6 — CI

- [x] 1. i18n limpo (gate pode passar)
  - [x] 1.1 `AddPlaylistScreen.kt:207`: embrulhar `Enter an address starting with http:// or https://` em `t()`
  - [x] 1.2 Apagar as 3 órfãs verdadeiras do `pt-PT.json` (curta dos backups, `Choose an M3U file first.`, `Code`); `python3 tools/i18n_coverage.py` → exit 0
- [x] 2. build.yml
  - [x] 2.1 `concurrency` com `cancel-in-progress: true`
  - [x] 2.2 Passo "Check i18n coverage" logo após o checkout (gate real, sem `|| true`)
- [x] 3. release.yml
  - [x] 3.1 Gate tag == versionName (antes dos secrets; `::error::` + exit 1 se diferente)
  - [x] 3.2 `./gradlew test` + `./gradlew lintDebug` antes do `assembleRelease`
  - [x] 3.3 SHA-256: `LibreTV-<ver>.apk.sha256` como asset + linha `SHA-256: …` no corpo (D19)
- [x] 4. Dependabot + configuration-cache
  - [x] 4.1 `.github/dependabot.yml` (gradle + github-actions, weekly, sem grupos — D20)
  - [x] 4.2 `org.gradle.configuration-cache=true` testado localmente (`test` 2× + `assembleDebug`); reverter se falhar
- [x] 5. Verificação e fecho
  - [x] 5.1 `./gradlew test` verde; `i18n_coverage.py` exit 0; YAML dos workflows válido
  - [x] 5.2 `openspec validate fase-6-ci --strict`, arquivar, commit, push
