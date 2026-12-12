# Tasks — Fase 2: Testes ao mínimo

## 1. Apagar androidTest

- [x] 1.1 Apagar `app/src/androidTest` inteiro (50 ficheiros, 220 `@Test`)
- [x] 1.2 Remover de `app/build.gradle.kts`: sourceSet schemas androidTest, `testInstrumentationRunner`+`clearPackageData`, orchestrator, deps `androidTestImplementation`/`androidTestUtil` e `kotlinx-serialization-core`

## 2. Room v8 nasce aqui (D6=A)

- [x] 2.1 Confirmar: nunca distribuído APK; nenhuma DB <v8 nas instalações locais
- [x] 2.2 Apagar `Migrations.kt` e schemas `1.json`–`7.json`; remover `.addMigrations(...)` de `LibreTVDatabase.create()`; manter `8.json`

## 3. Release check

- [x] 3.1 Criar `scripts/release-check.sh` (assembleRelease/keystore local ou debug key, adb install -r, lançamento, ~15 s, falha em morte do processo ou FATAL EXCEPTION/AndroidRuntime no logcat, duração reportada)
- [x] 3.2 Criar `docs/RELEASE_CHECKLIST.md`
- [x] 3.3 Correr `release-check.sh` uma vez

## 4. Medição e fecho

- [x] 4.1 `./gradlew test` verde — 1m20s (cold pós-limpeza), warm 11s; antes 3m04s rerun-tasks. Tabela: app 338+338 e core 125 testes mantidos (0 falhas); androidTest 220 `@Test`/50 ficheiros apagados (instrumentados, exigem aparelho — fora do orçamento <2min sem dispositivo); migrations 1–7 e schemas 1–7 apagados (D6=A, nunca houve APK distribuído nem DB <v8 local); fixtures HLS dos testes JVM movidas para `src/test/resources`. release-check corrido: OK, 328s (build release frio 301s)
- [x] 4.2 Arquivar a change, commitar em main e push
