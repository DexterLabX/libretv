# Design — Testes ao mínimo

## Baseline

- Fase 1: `./gradlew test --rerun-tasks` = **3m04s** (73 tasks executadas); warm subsequente 13 s.
- Suites: app debug 338 testes, app release 338 (mesmas classes, outra variante), core 125. Sem falhas.
- androidTest: 50 ficheiros, 220 `@Test`, 2,3 MB.

## Decisões

- **D4 (literal do utilizador):** manter todos os testes JVM puros/rápidos actuais; apagar só o androidTest completo. Não podar mais nesta fase — medir o wall-clock depois da limpeza e decidir com dados.
- **D6=A:** apagar migrations `MIGRATION_1_2`…`MIGRATION_6_7`, `ALL` fica vazio → remover `.addMigrations(*Migrations.ALL)` de `LibreTVDatabase.create()` e apagar `Migrations.kt` por completo (só continha 1→7). Apagar `1.json`–`7.json`; manter `8.json` e `room.schemaLocation` (necessário para o futuro teste 8→9).
  - Verificação antes de apagar: (1) utilizador confirma que nunca distribuiu um APK (2026-12-12); (2) na MiBox local só existem pacotes de teste `io.github.libretv.libretv.test`/`.debug.test` — nenhum `libretv.db` sob `run-as` nem em `/data/data`; (3) nenhum `libretv.db` em AVDs locais (`api37`, `medium_phone`) nem no disco acessível. Logo: nenhuma instalação abaixo da v8 pode ser quebrada.
- **Build (`app/build.gradle.kts`):** remover linha 11 (sourceSet schemas p/ androidTest), linhas 22–24 (`testInstrumentationRunner` + `clearPackageData`), linha 72 (orchestrator), linhas 114–117 (`room.testing` + `kotlinx-serialization-core` com comentário), linhas 146–157 (todas as `androidTestImplementation`/`androidTestUtil`). Comentário da variante debug (linha 49) passa a reflectir que não há testes instrumentados. `debugImplementation(compose.ui.test.manifest)` fica: é variante debug para previews, não androidTest (rever se pesar).
- **release-check.sh:** bash com `set -euo pipefail`, serial opcional como `$1` (senão primeiro `adb devices` em estado `device`). `assembleRelease`; se `keystore.properties` existir usa release, senão `assembleDebug` com debug key só para esta verificação (D7). `adb install -r`, `am start -n <pkg>/io.github.libretv.libretv.LibreTVActivity`, sleep 15, verifica `pidof` e `logcat -d` por `FATAL EXCEPTION|AndroidRuntime` desde o lançamento (limpa o log antes). Imprime duração total e por passo.
- **RELEASE_CHECKLIST.md:** passos manuais mínimos com critério de paragem.

## Verificação

- `./gradlew test` verde; wall-clock <2 min (warm) reportado; tabela antes/depois (ficheiros/testes/tempo).
- `./assembleRelease` compila sem as migrations (KSP gera schema 8 igual).
- `scripts/release-check.sh` corrido uma vez com sucesso no fim da fase.
