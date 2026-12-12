# Restos do fork

## Why

O LibreTV nasceu do fork Tiviate e ainda carrega identidade/nomes/branches do projecto original: `branded()` (identidade), `APP_NAMES` (nomes de outros builds), `isTvDevice()`/ramos phone (a app é só TV, manifest exige leanback), `MainActivity.kt` com classe `LibreTVActivity` e KDocs trocados, FQNs inline `io.github.libretv.libretv.X`, e docs que anunciam sync entre dispositivos e TMDB/OMDb/OpenSubtitles que não existem.

## What Changes

- Remover `branded()` de `AppName.kt` e o seu uso em `I18n.t()` (D8: manter a constante `APP_NAME`, só remover `branded()`/`APP_NAMES`).
- Remover `APP_NAMES`: `Backup.checkHeader` passa a exigir `"app" == "LibreTV"`; `BackupFiles.FOLDERS` passa a só `[FOLDER]`. Backups em pastas de nomes antigos deixam de ser listados (aceite em D8).
- Remover `isTvDevice()` (`ui/TvDevice.kt` apagado) e os ramos phone: `HomeChannels.start` perde a guarda `!isTvDevice` (mantém SDK≥26 e a guarda Fire TV); `LibreTVActivity.onPause` passa `tv = true` a `BackgroundPlayback.wanted` (a app só corre em TV — manifest `leanback required=true`). `BackgroundPlayback.wanted(tv=...)` e o seu teste ficam como estão (a API continua a existir; só deixa de haver detecção).
- Renomear `MainActivity.kt` → `LibreTVActivity.kt` (a classe já se chama `LibreTVActivity`); corrigir KDocs trocados detectados na leitura; FQNs inline de `APP_NAME` nos ficheiros tocados passam a `import` normal (D9: só ficheiros tocados). O `onTv` de navegação do `GuideSideNav` (ir para a secção TV) fica (D10) — não é detecção de aparelho.
- Alinhar docs com a verdade (D11, `versionName = "0.1.0"`):
  - `CHANGELOG.md`: `## 0.1.0 — por publicar`; remover bullets sync Google Drive/WebDAV e TMDB/OMDb/OpenSubtitles; adicionar portais Stalker.
  - `README.md`: fontes IPTV passam a incluir **portais Stalker**.
  - `docs/TRANSLATING.md:34`: remover "league and provider names" → "the app's name and provider names".
  - Comentário desactualizado em `Backup.checkHeader` (era sobre renomear a app) substituído.
  - fastlane changelogs (1.txt en-US/pt-PT) alinhados com o 0.1.0.

## Capabilities

Sem nova capability; `skip_specs: true`. Sem alteração visível de comportamento excepto: backups de outros nomes já não são aceites/listados.

## Impact

- Apagado: `ui/TvDevice.kt`; renomeado `MainActivity.kt` → `LibreTVActivity.kt`.
- Editado: `AppName.kt`, `I18n.kt`, `Backup.kt`, `BackupFiles.kt`, `HomeChannels.kt`, `app/build.gradle.kts` (versionName), docs/CHANGELOG/README/fastlane.
- Verificação: `./gradlew test` verde.
