# Design — Restos do fork

## Contexto

Exploração confirmada:

- `branded()` só é usado em `ui/I18n.kt:65`. `APP_NAMES` só em `Backup.checkHeader` (com o comentário "Renaming the app: keep accepting the other names…") e `BackupFiles.FOLDERS`.
- `APP_NAME` é usado com FQN inline em 8 ficheiros main (HttpClients, BackupFiles, Backup, Logs, SettingsScreen, MediaButtons, BackgroundPlayback) e em `MediaButtonsTest`.
- `isTvDevice()` definido em `ui/TvDevice.kt`; usos reais: `HomeChannels.start` (guarda) e `MainActivity.onTv` → `BackgroundPlayback.wanted(onTv, …)`. O `onTv` em `GuideSideNav`/`GuideScreen`/`LibraryHome` é navegação ("ir para TV"), não detecção — fica (D10).
- `MainActivity.kt` já declara `class LibreTVActivity`; o manifest refere `.LibreTVActivity`. Logo a renomeação é só do ficheiro (+ imports, se houver referências ao nome do ficheiro — não há em Kotlin).
- `versionName = "1.0.0"` em `app/build.gradle.kts:20`; CHANGELOG tem `## 1.0.0 — 2026-12-11` com os bullets falsos nas linhas 13–14; fastlane `1.txt` menciona "optional sync".

## Decisões

- **D8:** manter `val APP_NAME = "LibreTV"`; apagar `APP_NAMES` e `branded()`. `checkHeader` exige `app == "LibreTV"` (via `APP_NAME`); mensagem mantém o nome da app. `FOLDERS = listOf(FOLDER)`.
- **FQN inline (D9):** apenas nos ficheiros abertos nesta fase (Backup, BackupFiles, I18n, HomeChannels, LibreTVActivity se aplicável, MediaButtonsTest se tocado) substituir `io.github.libretv.libretv.APP_NAME` por import. Não varrer o repo.
- **isTvDevice:** apagar `TvDevice.kt` e imports. `HomeChannels`: guarda passa a só `SDK_INT < O` (a guarda Fire TV mantém-se). `LibreTVActivity.onPause`: `wanted(tv = true, …)`. Não tocar em `BackgroundPlayback.wanted` nem nos seus testes (API testada, continua a representar "é TV").
- **Rename:** `git mv MainActivity.kt LibreTVActivity.kt`. Corrigir KDoc trocados encontrados na leitura do ficheiro (verificar o cabeçalho da classe e comentários de métodos).
- **Docs (D11):** `versionName = "0.1.0"`; CHANGELOG `## 0.1.0 — por publicar` sem sync/TMDB/OMDb/OpenSubtitles, com Stalker; README linha de fontes com Stalker; TRANSLATING sem "league"; fastlane 1.txt sem "optional sync" (substituir por "…parental control.").

## Verificação

- `./gradlew test` verde.
- Grep: `branded|APP_NAMES|isTvDevice` = 0 em `app/src`.
- `git mv` preserva histórico do ficheiro renomeado.
