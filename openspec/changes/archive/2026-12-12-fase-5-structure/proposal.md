# Proposal: Fase 5 — Estrutura

## Why

O LibreTV funciona, mas quatro pontos de estrutura foram herdados do fork e
ficaram frágeis:

- `SettingsScreen.kt` tem **1422 linhas** num só ficheiro (11 secções +
  diálogos de backup). Qualquer mudança toca o ficheiro inteiro e dificulta
  revisão.
- `StalkerLinks.resolve`/`headers` são globais mutáveis (`@Volatile var`)
  montados como efeito colateral na inicialização lazy de
  `AppGraph.player`, com `runBlocking` a fazer IO à DB na thread de
  carregamento do player. Não há interface, não há teste possível sem
  mexer no global, e `Media3Engine` depende implicitamente do singleton.
- Os eventos one-shot do `AppGraph` (`openChannel`, `openTitle`,
  `reminderDue`, `restoreRequest`, `multiViewExtra`) são
  `MutableStateFlow<…?>` com leitura de `.value` + limpeza manual
  (`value = null`). Um evento emitido antes de a UI começar a ouvir
  (ex.: canal aberto do ecrã inicial com a app fechada, ou lembrete que
  vence durante o arranque) pode ser consumido duas vezes, perdido ao
  re-emitir `null`, ou ficar preso como estado. `longBack` já usa
  `MutableSharedFlow`, mas os outros não.
- `LibreTVActivity` pede `POST_NOTIFICATIONS` com a API antiga
  `requestPermissions(..., 7)`, sem launcher tipado nem tratamento da
  resposta — inconsistente com o resto do código Compose/Activity Result
  que já existe na app.

## What Changes

Sem mudança de comportamento visível (decisão D16/D17/D18 do plano):

1. **SettingsScreen partido por secção (D16).** `SettingsScreen.kt` fica
   apenas com a moldura (ecrã, lista de secções, conteúdo, memória da
   secção aberta) e os helpers partilhados (`SectionColumn`, `Heading`,
   `Caption`, `ValueRow`, `offsetLabel`, `List.after`, `restoreBackup`,
   `restoreMessages`, `RestoreBackupDialog`). Cada secção passa para o
   seu ficheiro em `ui/settings/`: `GeneralSection.kt`,
   `RemoteSection.kt`, `RecordingSection.kt`, `ParentalSection.kt`,
   `PlaylistsSection.kt`, `GuideSection.kt`, `PlayerSection.kt`,
   `AppearanceSection.kt`, `OtherSection.kt`, `AboutSection.kt`,
   `ProfilesSection.kt`. `Settings.kt` (AppSettings/SettingsStore)
   **não muda** — chaves DataStore e formato intactos.

2. **StalkerLinks com interface injectada síncrona (D17).** Nova
   interface `StalkerLinkResolver` (métodos síncronos `resolve(link)` e
   `headers(link)`) em `data/stalker/`; `StalkerLinks` fica com apenas
   `SCHEME`, `of()`, `parse()`, `boxHeaders()`, `userAgent()` (funções
   puras, já sem globais). A implementação concreta
   (`DbStalkerLinkResolver`, construtor com `LibreTVDatabase` +
   `StalkerPortal`) vive em `data/stalker/` e é instanciada no
   `AppGraph` sem efeitos colaterais. `Media3Engine` recebe o resolver
   no construtor (default: resolver que devolve `null`/vazio, para os
   testes JVM actuais continuarem a compilar sem alteração) e
   `PlayerController` passa-lhe o resolver injectado. Os consumidores
   de `userAgent()` (`PlayerController`, `MultiViewScreen`,
   `Recordings`) mantêm-se a chamar a função pura.

3. **Eventos one-shot do AppGraph via Channel (D18).** `openChannel`,
   `openTitle`, `reminderDue`, `restoreRequest` e `multiViewExtra`
   passam de `MutableStateFlow<…?>` para `Channel<…>(BUFFERED)` +
   `receiveAsFlow()`, expostos como `Flow<…>`. Emissores usam
   `trySend` (Activity, WelcomeScreen, Reminders, AppRoot). Consumidores:
   `AppRoot` colecta `openChannel`/`openTitle` uma vez cada (sem
   `.value = null`), `reminderDue`/`restoreRequest` passam a estado
   local `remember { mutableStateOf(…) }` alimentado por
   `LaunchedEffect` + `collect`, `MultiViewScreen` consome
   `multiViewExtra` com `tryReceive()` no seu efeito inicial único.
   `askProfile` fica `StateFlow<Boolean>` (é estado "diálogo aberto",
   não evento). `longBack` fica `MutableSharedFlow` como está.

4. **requestPermissions → Activity Result API.** Em `LibreTVActivity`,
   o pedido de `POST_NOTIFICATIONS` (código 7) passa para
   `registerForActivityResult(ActivityResultContracts.RequestPermission())`,
   registado como propriedade da Activity e disparado nas mesmas
   condições de hoje (SDK ≥ 33, primeiro `settings` com lembretes não
   vazios, permissão ainda não concedida).

Fora de âmbito: qualquer alteração ao comportamento/settings/chaves
DataStore, ao formato dos backups, à UI visível, ou às assinaturas
públicas de testes JVM existentes (excepto onde a injecção exigir, e
só nesses pontos).
