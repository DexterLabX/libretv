# Design — Remover o PhoneLink

## Contexto

Exploração prévia (confirmada no código):

- `PhoneLink` só é usado via `PhonePanel`, e `PhonePanel` só tem uma entrada: `ui/welcome/AddPlaylistScreen.kt` linha 223, `if (phoneHelp) PhonePanel(PhoneLink.Form.PLAYLIST, ::fromPhone)`, com `phoneHelp = editId == null`.
- `WelcomeScreen` não chama `PhonePanel` directamente (os cartões empurram `AddPlaylistScreen`); Settings não tem entrada de telemóvel.
- `core/qr.QrCode` só é importado por `PhonePanel` (e pelo seu teste). ZXing entra só por `core/build.gradle.kts` via `libs.zxing.core`.
- `PhoneLink.page()` gera HTML com textos que em parte se repetem nos formulários de `AddPlaylistScreen` (Xtream/M3U/Stalker). As chaves i18n desses textos continuam em uso pelos formulários; só as chaves exclusivas do fluxo do telemóvel saem.

## Decisões

- **Entrada UI:** remover botão “Easier with your phone”, estado `phoneHelp` e callback `fromPhone` de `AddPlaylistScreen`. Sem substituto.
- **i18n (D3):** remover de `pt-PT.json` apenas as chaves usadas exclusivamente por `PhoneLink`/`PhonePanel` (ex.: `Easier with your phone`, `Code shown on the TV`, `Received from your phone.`, `Connect your phone…`, `Scan the code…`, `Enter the code shown here…`, `Couldn't reach the TV…`). Verificar cada chave candidata com grep no `app/src/main` depois de remover o código: chave sem referências restantes sai; qualquer dúvida, a chave fica (a Fase 2 mede cobertura).
- **ZXing:** remover `implementation(libs.zxing.core)` de `core/build.gradle.kts`, remover `zxing-core` do `gradle/libs.versions.toml` (incl. comentário QR) e a entrada ZXing do `NOTICE`. Não tocar no `LICENSE`.
- **Testes:** apagar `data/PhoneLinkTest.kt` (app) e `core/qr/QrCodeTest.kt`. As referências em `androidTest` (`AddPlaylistFlowTest`, `TestSupport`) morrem já se forem só do PhoneLink; o resto do androidTest só é apagado na Fase 2.

## Verificação

- `./gradlew test` verde.
- Grep final por `PhoneLink`, `PhonePanel`, `QrCode`, `zxing`: zero referências em `app/src/main`, `core/src`, gradle e i18n (excepto histórico OpenSpec).
