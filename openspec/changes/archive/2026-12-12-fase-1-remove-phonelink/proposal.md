# Remover o PhoneLink

## Why

O LibreTV é para Android TV. O fluxo "Easier with your phone" (servidor LAN no canal 8765-8775, código de 4 dígitos e QR) é resto do fork, não serve o utilizador de TV e mantém código, dependência ZXing e strings i18n sem uso. Remover simplifica a app e a superfície de rede local.

## What Changes

- Remover `data/PhoneLink.kt` e `ui/components/PhonePanel.kt` (incl. `QrImage`).
- Remover a entrada "Easier with your phone" de `AddPlaylistScreen` (botão, `phoneHelp`, `fromPhone`). Os restantes métodos de adicionar playlist (URL, Xtream, Stalker, ficheiro M3U local) ficam intactos.
- Remover chaves i18n usadas só pelo PhoneLink (decisão D3): as partilhadas com os formulários de `AddPlaylistScreen` ficam.
- `core/qr/QrCode.kt` só é usado por `PhonePanel`: remover o pacote, a dependência ZXing em `core/build.gradle.kts` e `gradle/libs.versions.toml`, e a entrada correspondente no `NOTICE`.
- Apagar testes dependentes: `PhoneLinkTest` (app unit) e `QrCodeTest` (core).
- Sem alteração visível além da remoção da entrada do telemóvel. `LICENSE`/`NOTICE` só mudam na entrada da dependência que deixa de existir.

## Capabilities

Sem nova capability; `skip_specs: true` (remoção de funcionalidade, sem novo comportamento especificável).

## Impact

- Ficheiros apagados: `PhoneLink.kt`, `PhonePanel.kt`, `core/qr/QrCode.kt`, 2 testes.
- Ficheiros editados: `AddPlaylistScreen.kt`, `app/src/main/assets/i18n/pt-PT.json`, `core/build.gradle.kts`, `gradle/libs.versions.toml`, `NOTICE`.
- Verificação: `./gradlew test` verde (sem testes instrumentados nem emulador).
