# Tasks — Fase 3: Restos do fork

## 1. Identidade

- [x] 1.1 Remover `branded()` e `APP_NAMES` de `AppName.kt`; remover o uso em `I18n.t()`
- [x] 1.2 `Backup.checkHeader`: exigir `app == APP_NAME`; `BackupFiles.FOLDERS = listOf(FOLDER)`; comentários actualizados
- [x] 1.3 FQNs inline de `APP_NAME` → import apenas nos ficheiros tocados

## 2. Só TV

- [x] 2.1 Apagar `ui/TvDevice.kt` e imports; `HomeChannels.start` sem guarda `isTvDevice`
- [x] 2.2 `LibreTVActivity.onPause`: `BackgroundPlayback.wanted(tv = true, …)`; remover `onTv`
- [x] 2.3 `git mv MainActivity.kt LibreTVActivity.kt`; corrigir KDocs trocados

## 3. Docs e versão

- [x] 3.1 `versionName = "0.1.0"`; CHANGELOG `## 0.1.0 — por publicar` sem sync/TMDB/OMDb/OpenSubtitles, com Stalker
- [x] 3.2 README: fontes IPTV incluem portais Stalker
- [x] 3.3 `docs/TRANSLATING.md`: sem "league"; fastlane changelogs sem sync

## 4. Verificação e fecho

- [x] 4.1 Grep `branded|APP_NAMES|isTvDevice` = 0 em `app/src`/`core/src`; `./gradlew test` verde (4m53s cold pós-rename, warm 11s)
- [x] 4.2 Arquivar a change, commitar em main e push
