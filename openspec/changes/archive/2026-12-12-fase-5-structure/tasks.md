# Tasks: Fase 5 — Estrutura

- [x] 1. SettingsScreen partido por secção (sem mexer em Settings.kt)
  - [x] 1.1 Mover helpers partilhados para `SettingsCommon.kt` (`SectionColumn`, `Heading`, `Caption`, `ValueRow`, `offsetLabel`, `List.after`)
  - [x] 1.2 Mover cada secção para o seu ficheiro (`General`, `Playlists`, `Guide`, `Appearance`, `Player`, `Remote`, `Recording`, `Parental`, `Profiles`, `Other`, `About`) — corpos intactos, só imports ajustados
  - [x] 1.3 `SettingsScreen.kt` fica só com moldura (enum `Section`, ecrã, two-pane, memória); `Settings.kt` intocado
- [x] 2. StalkerLinks injectado (interface síncrona)
  - [x] 2.1 `StalkerLinkResolver` + `NoStalkerLinkResolver` + `DbStalkerLinkResolver` em `data/stalker/StalkerLinkResolver.kt`
  - [x] 2.2 `StalkerLinks` sem globais (só `SCHEME`/`of`/`parse`/`boxHeaders`/`userAgent`)
  - [x] 2.3 `Media3Engine` e `PlayerController` recebem o resolver no construtor (default = NoStalker); `AppGraph` monta `DbStalkerLinkResolver` sem efeitos colaterais
- [x] 3. Eventos one-shot via Channel no AppGraph
  - [x] 3.1 `openChannel`/`openTitle`/`reminderDue`/`restoreRequest`/`multiViewExtra` → `Channel(BUFFERED)` + `receiveAsFlow()`; `askProfile` e `longBack` intactos
  - [x] 3.2 Emissores com `trySend`: `LibreTVActivity`, `WelcomeScreen`, `Reminders`, `AppRoot` (lembrete→canal), emissor de `multiViewExtra`
  - [x] 3.3 Consumidores: `AppRoot` colecta sem limpar `.value` (estado local para reminder/restore; flag síncrona `openedFromHome`); `MultiViewScreen` consome com `tryReceive`
- [x] 4. Permissão de notificações via Activity Result API
  - [x] 4.1 `registerForActivityResult(RequestPermission())` em `LibreTVActivity`; remover `requestPermissions(…, 7)` mantendo as condições actuais
- [x] 5. Verificação e fecho
  - [x] 5.1 `./gradlew test` verde + greps de verificação (0 globais Stalker, 0 `requestPermissions`, 0 `.value = null` dos eventos)
  - [x] 5.2 `openspec validate fase-5-structure --strict`, arquivar, commit, push
