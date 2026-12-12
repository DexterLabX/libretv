# Testes ao mínimo

## Why

Os testes JVM demoraram 3m04s com `--rerun-tasks` (Fase 1, warm 13 s). A maior parte do peso não é tempo de execução de testes: é compilação repetida (debug+release), Robolectric a arrancar dezenas de vezes e suites instrumentadas que exigem aparelho. O plano pede `./gradlew test` abaixo de ~2 min sem emulador/dispositivo, com decisões registadas.

## What Changes

- Apagar todo `app/src/androidTest` (50 ficheiros, 220 `@Test`: @Smoke, MigrationTest, FixtureServer, Smoke.kt, LibreTVTestRunner, screenshots, Release073/085/086/087, FeatureSprint, AirMouse).
- Remover de `app/build.gradle.kts` o que só serve androidTest: sourceSet `androidTest.assets` (schemas), `testInstrumentationRunner` + `clearPackageData`, orchestrator, todas as deps `androidTestImplementation`/`androidTestUtil` (incl. `kotlinx-serialization-core` só para room-testing), e a nota de `debug` sobre testes instrumentados.
- Manter todos os testes JVM puros/rápidos (decisão D4): app 62 ficheiros/338 `@Test`, core 21/125 — incluindo Robolectric onde já existe. Nada de UI instrumentada.
- **Room (D6=A):** apagar migrations 1→7 e schemas `1.json`–`7.json`, manter `8.json`. Verificação prévia: nunca foi distribuído um APK; nenhuma DB abaixo da v8 em instalações do aparelho local (MiBox só tem APKs de teste) nem em AVDs locais. Instalações antigas <8 deixam de abrir (sem fallback) — aceite porque nunca houve distribuição pública.
- Criar `scripts/release-check.sh`: `assembleRelease` (keystore local se existir, senão debug key), `adb install -r`, lança a actividade, espera ~15 s, falha se o processo morrer ou logcat tiver `FATAL EXCEPTION`/`AndroidRuntime`. Reporta a duração.
- Criar `docs/RELEASE_CHECKLIST.md`: checklist manual pós-release (adicionar playlist M3U, tocar canal, abrir guia, abrir definições).
- Correr `release-check.sh` uma vez ao entregar (D7).

## Capabilities

Sem nova capability; `skip_specs: true`.

## Impact

- Apagado: `app/src/androidTest` inteiro, `Migrations.kt` (só 1→7), schemas 1–7.
- Editado: `app/build.gradle.kts`, `LibreTVDatabase.kt` (remove `addMigrations`).
- Novo: `scripts/release-check.sh`, `docs/RELEASE_CHECKLIST.md`.
- Verificação: `./gradlew test` verde e <2 min; tabela antes/depois no fim da fase.
