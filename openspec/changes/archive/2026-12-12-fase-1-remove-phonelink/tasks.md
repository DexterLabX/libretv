# Tasks — Fase 1: Remover o PhoneLink

## 1. Código

- [x] 1.1 Remover a entrada do telemóvel de `AddPlaylistScreen.kt` (botão, `phoneHelp`, `fromPhone`, imports de `PhoneLink`/`PhonePanel`)
- [x] 1.2 Apagar `data/PhoneLink.kt` e `ui/components/PhonePanel.kt`

## 2. QR / ZXing

- [x] 2.1 Apagar `core/src/main/kotlin/.../qr/QrCode.kt`
- [x] 2.2 Remover `implementation(libs.zxing.core)` de `core/build.gradle.kts` e `zxing-core` de `gradle/libs.versions.toml`
- [x] 2.3 Remover a entrada ZXing do `NOTICE` (não tocar no `LICENSE`)

## 3. i18n e testes

- [x] 3.1 Remover de `assets/i18n/pt-PT.json` as chaves usadas só pelo PhoneLink (grep confirma zero usos restantes; em caso de dúvida a chave fica)
- [x] 3.2 Apagar `PhoneLinkTest.kt` e `QrCodeTest.kt`; remover referências restantes ao PhoneLink em androidTest se existirem

## 4. Verificação e fecho

- [x] 4.1 Grep por `PhoneLink|PhonePanel|QrCode|zxing` sem referências em código/gradle/i18n
- [x] 4.2 `./gradlew test` verde — frio 5m38 (compilação pós-remoção QR + downloads Robolectric), warm 13 s; 338+338 app, 125 core, 0 falhas
- [x] 4.3 Arquivar a change, commitar em main e push
