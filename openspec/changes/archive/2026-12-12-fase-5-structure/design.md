# Design: Fase 5 — Estrutura

## Contexto (estado actual verificado)

- `ui/settings/SettingsScreen.kt` — 1422 linhas. Edifício:
  `Section` (enum, linha 121), `SettingsScreen` (142), `SettingsMemory`
  (161), `TwoPaneSettings` (166), `SectionList` (183), `SectionContent`
  (211), `ProfilesSection` (232) + `CountriesDialog` (295) +
  `KidsGroupsDialog` (319), helpers `SectionColumn`/`Caption`/
  `ValueRow`/`Heading` (341–604), `GeneralSection` (365),
  `RemoteSection` (414), `RecordingSection` (475), `ParentalSection`
  (517, com `PinStep` linha 514), `PlaylistsSection` (607) +
  `PlaylistCard` (717), `GuideSection` (835), `PlayerSection` (955) +
  `nextPreset` (1033), `AppearanceSection` (1036) + `nextBanner`
  (1137), `OtherSection` (1140), `AboutSection` (1161),
  `restoreBackup`/`restoreMessages`/`RestoreBackupDialog`/`BackupRows`
  (1187–1422). Consumidores externos: `AppRoot` importa
  `SettingsScreen` e usa `RestoreBackupDialog` por FQN. `offsetLabel`
  tem teste JVM (`WatchTimeLabelTest`).
- `data/Settings.kt` — 859 linhas: enums (`BufferPreset`…), `AppSettings`
  (115), `SettingsStore` (351), `read()`/`edit()` com todas as chaves.
  **Não se toca** (D16): `AppSettings` é uma data class única e as
  chaves DataStore têm de ficar byte-a-byte iguais.
- `data/stalker/StalkerPortal.kt` — `StalkerLinks` (linha 137):
  `SCHEME`, `of()` (141), `parse()` (147), `@Volatile var resolve`
  (154), `@Volatile var headers` (160), `boxHeaders()` (162),
  `userAgent()` (172). Montagem dos globais em `AppGraph.player`
  (linhas 58–72) com `runBlocking { db.playlists().get(id) }`.
  Consumidores com I/O: `Media3Engine` linhas 430–432 (dentro do
  `ResolvingDataSource`). Consumidores puros: `PlaylistSyncer:207`
  (`of`), `PlayerController:281`, `MultiViewScreen:316`,
  `Recordings:155` (`userAgent`). Testes: `StalkerSyncTest` usa
  `parse`/`userAgent`/`of`; `Media3EngineTest` instancia
  `Media3Engine(context, http, AppSettings())` **7 vezes** (linhas
  63–129) — por isso o novo parâmetro tem de ter default.
- `AppGraph.kt` (linhas 36–49): 5×`MutableStateFlow<…?>` one-shot +
  `askProfile: MutableStateFlow<Boolean>` + `longBack: MutableSharedFlow`.
  Emissores: `LibreTVActivity` 51/52/56 (onCreate) e 153–155
  (onNewIntent) — `openChannel`, `openTitle`, `restoreRequest`;
  `Reminders.fire` 89 — `reminderDue`; `WelcomeScreen` 75/79 —
  `restoreRequest`; `AppRoot` 258 — `openChannel`;
  `MultiViewScreen` 136–137 lê e limpa `multiViewExtra`.
  Consumidores: `AppRoot` 46–47 (lê `openChannel.value` no arranque),
  67–76 (`openTitle.collect` + limpa), 80–93 (`openChannel.collect` +
  limpa), 156–159 (`collectAsState` de `reminderDue`/`restoreRequest`/
  `askProfile`), 168 (`dialogOpen` derivado dos três),
  191 (`LocalScreenActive provides restoreUri == null`), 242–261
  (diálogos PIN/restore/lembrete com prioridade entre eles).
- `LibreTVActivity.kt` linha 63: `requestPermissions(…, 7)` dentro de
  `lifecycleScope.launch` após `settings.first { reminders.isNotEmpty() }`,
  guarda SDK ≥ 33 (linha 59) + `checkSelfPermission`.

## Decisões de desenho

### 1. SettingsScreen por secção

Ficheiros novos em `ui/settings/` (mesmo package `…ui.settings`,
`internal` onde hoje é `internal`, `private` onde hoje é `private` —
mover tal e qual, sem renomear símbolos):

| Ficheiro | Conteúdo |
|---|---|
| `SettingsScreen.kt` (fica) | `Section` enum, `SettingsScreen`, `SettingsMemory`, `TwoPaneSettings`, `SectionList`, `SectionContent` |
| `SettingsCommon.kt` | `SectionColumn`, `Caption`, `ValueRow`, `Heading`, `List.after`, `offsetLabel` |
| `GeneralSection.kt` | `GeneralSection` |
| `RemoteSection.kt` | `RemoteSection`, `WindowSize` se aplicável |
| `RecordingSection.kt` | `RecordingSection` |
| `ParentalSection.kt` | `ParentalSection`, `PinStep` |
| `PlaylistsSection.kt` | `PlaylistsSection`, `PlaylistCard` |
| `GuideSection.kt` | `GuideSection` |
| `PlayerSection.kt` | `PlayerSection`, `nextPreset` |
| `AppearanceSection.kt` | `AppearanceSection`, `nextBanner` |
| `OtherSection.kt` | `OtherSection` |
| `AboutSection.kt` | `AboutSection` + `BackupRows` + `RestoreBackupDialog` + `restoreBackup`/`restoreMessages` |
| `ProfilesSection.kt` | `ProfilesSection`, `CountriesDialog`, `KidsGroupsDialog` |

`BackupRows` vive dentro de `OtherSection` hoje (verificado: é chamado
a partir de `OtherSection`); neste desenho junta-se a `AboutSection`
no ficheiro de backup porque partilha estado com `RestoreBackupDialog`
(`busy`/`status` são locais a cada um — sem estado partilhado entre
eles, apenas funções `restoreBackup`/`restoreMessages`). Se a leitura
detalhada mostrar dependência cruzada, `BackupRows` fica com
`OtherSection.kt`/`SettingsCommon.kt`; o critério é: **nenhuma função
muda de corpo**, só de ficheiro.

Antes de mover, listar imports reais de cada bloco (o ficheiro actual
tem ~120 imports; cada ficheiro novo fica com só os que usa — o
compilador avisa dos que faltam/sobram).

### 2. StalkerLinks → interface injectada síncrona

Novo ficheiro `data/stalker/StalkerLinkResolver.kt`:

```kotlin
package …data.stalker

/** Resolves a stored stalker:// link to a playable one, at play time. Synchronous: called on the loading thread. */
interface StalkerLinkResolver {
    fun resolve(link: String): String?
    fun headers(link: String): Map<String, String>
}

/** Default when no portal has been wired (tests): no link, no headers. */
object NoStalkerLinkResolver : StalkerLinkResolver {
    override fun resolve(link: String) = null
    override fun headers(link: String) = emptyMap()
}

/** The AppGraph implementation: looks the playlist up in the DB (blocking, loading thread) and asks the portal. */
class DbStalkerLinkResolver(
    private val db: LibreTVDatabase,
    private val portal: StalkerPortal,
) : StalkerLinkResolver {
    override fun resolve(link: String): String? =
        StalkerLinks.parse(link)?.let { (playlistId, cmd) ->
            val p = runBlocking { db.playlists().get(playlistId) }
            if (p?.url == null || p.xtreamUser == null) null else portal.link(p.url, p.xtreamUser, cmd, p.userAgent, p.xtreamPass)
        }
    override fun headers(link: String): Map<String, String> =
        StalkerLinks.parse(link)?.let { (playlistId, _) ->
            val p = runBlocking { db.playlists().get(playlistId) }
            if (p?.url == null || p.xtreamUser == null) null else StalkerLinks.boxHeaders(p.url, p.xtreamUser)
        }.orEmpty()
}
```

- `StalkerLinks`: remover `resolve`/`headers` (`@Volatile var`),
  manter `SCHEME`, `of()`, `parse()`, `boxHeaders()`, `userAgent()`.
  Actualizar o KDoc do objecto.
- `Media3Engine`: novo parâmetro
  `private val stalkerLinks: StalkerLinkResolver = NoStalkerLinkResolver`
  (antes de `watchdog` ou depois — **depois de `settings`**, para os 7
  call sites de teste comporem sem nomeação). Linhas 430–432 passam a
  `stalkerLinks.resolve(…)`/`stalkerLinks.headers(…)`.
- `PlayerController`: novo parâmetro
  `private val stalkerLinks: StalkerLinkResolver = NoStalkerLinkResolver`
  (último parâmetro com default). Linha 144:
  `Media3Engine(context, http, settings, stalkerLinks = stalkerLinks)`.
- `AppGraph`: remover a montagem dos globais do `player` lazy;
  `val stalkerLinks: StalkerLinkResolver by lazy { DbStalkerLinkResolver(db, stalker) }`
  e `PlayerController(…, stalkerLinks = stalkerLinks)`. Sem `runBlocking`
  fora do resolver — o bloqueio continua a existir (thread de
  carregamento, como hoje), mas isolado e testável.

Verificação: `grep StalkerLinks.resolve\|StalkerLinks.headers`
em `app/src` deve dar 0 resultados depois; `StalkerSyncTest` e
`Media3EngineTest` compilam sem edição.

### 3. Eventos one-shot via Channel

Em `AppGraph` (mesma ordem de declaração, novos tipos):

```kotlin
private val openChannelChan = Channel<Pair<Long, String>>(Channel.BUFFERED)
val openChannel: Flow<Pair<Long, String>> = openChannelChan.receiveAsFlow()
fun sendOpenChannel(p: Pair<Long, String>) { openChannelChan.trySend(p) }
```

Idem para `openTitle`, `multiViewExtra` (`Channel<ChannelEntity>`).
Para `reminderDue` e `restoreRequest`, o consumidor (`AppRoot`) usa-os
como **estado de diálogo**, por isso o padrão é:

```kotlin
private val reminderChan = Channel<Reminder>(Channel.BUFFERED)
val reminderDue: Flow<Reminder> = reminderChan.receiveAsFlow()
fun sendReminder(r: Reminder) { reminderChan.trySend(r) }
```

```kotlin
// AppRoot, junto aos outros remember:
var reminderDue by remember { mutableStateOf<Reminder?>(null) }
LaunchedEffect(Unit) { graph.reminderDue.collect { reminderDue = it } }
var restoreUri by remember { mutableStateOf<Uri?>(null) }
LaunchedEffect(Unit) { graph.restoreRequest.collect { restoreUri = it } }
```

E os dismissals deixam de escrever no grafo: `reminderDue = null`,
`restoreUri = null` (local). Não há "cancelar" de evento pendente na
fila — hoje também não há (o `value = null` apaga o actual; um lembrete
novo logo a seguir perder-se-ia igualmente). Com `Channel.BUFFERED`
o evento **nunca se perde por chegar cedo** (sem UI a ouvir): é
entregue ao primeiro `collect` — que é exactamente o comportamento
querido para o canal do ecrã inicial com a app fechada.

NOTA (verificado na implementação): `multiViewExtra` **não tem
emissor** em lado nenhum do código actual (só declaração em
`AppGraph:48` e leitura/limpeza em `MultiViewScreen:136-137`). É
código morto herdado: a conversão para Channel preserva exactamente
esse estado (nenhum emissor novo é inventado nesta fase).

`multiViewExtra`: consumidor único (`MultiViewScreen`, efeito inicial
linhas 136–141). Padrão sem `collect` perpétuo:

```kotlin
// MultiViewScreen (dentro do LaunchedEffect existente):
val extra = graph.multiViewExtra.tryReceive().getOrNull()
```

exposto como `fun takeMultiViewExtra(): ChannelEntity? = chan.tryReceive().getOrNull()`
no `AppGraph` para o ecrã não conhecer o canal. Emissor:
`sendMultiViewExtra(extra)` no `AppGraph` (sem call sites hoje —
ver nota acima).

`openChannel.value != null` em `AppRoot:47` (arranque): hoje decide
"started from a channel on the TV home screen" para não abrir o guia.
Com Channel, o colector de `openChannel` regista `opening = true`
antes de actuar; o `LaunchedEffect` de arranque passa a ler uma flag
`var openedFromHome by remember` definida pelo colector — **atenção à
ordem**: o colector pode correr depois do efeito de arranque. Desenho
seguro: o colector de `openChannel`/`openTitle` fica definido **antes**
do efeito de arranque no `AppRoot` (ordem de composição), e a flag é
lida dentro do efeito de arranque com um `yield`/re-leitura — ou mais
simples: manter no `AppGraph` um `var openedFromHome: Boolean`
síncrono definido por `sendOpenChannel` (é estado de arranque, não
evento). Decisão: `sendOpenChannel` marca `openedFromHome = true`;
`AppRoot:47` lê `graph.openedFromHome`. Sem mudança de comportamento.

`longBack`: fica `MutableSharedFlow(extraBufferCapacity = 1)` +
`tryEmit` na Activity — já é o padrão certo e tem dois colectores
(`AppRoot`, `PlayerScreen`), logo **não** é Channel.

### 4. Activity Result API para notificações

`LibreTVActivity`:

```kotlin
private val notificationsPermission =
    registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* granted or not: nothing to do */ }
```

(disponível desde `onCreate` como propriedade — `registerForActivityResult`
tem de ser chamado antes de `STARTED`). No bloco actual (linhas 59–66):

```kotlin
if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
    notificationsPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
}
```

O código de pedido `7` desaparece; as condições (SDK ≥ 33, lembretes
não vazios) ficam iguais.

## Riscos

- **Ordem de arranque (item 3):** a flag `openedFromHome` síncrona
  evita race entre colector e efeito de arranque. Validar por
  leitura: fluxo "app fechada → abrir canal do ecrã inicial → não
  abre guia, toca fullscreen".
- **Channel BUFFERED e emissores antigos:** `trySend` em canal
  BUFFERED (64 slots) nunca bloqueia nem perde com UI desligada —
  comportamento igual ou melhor que o `StateFlow` actual.
- **SettingsScreen:** mover ~1300 linhas entre ficheiros é mecânico
  mas com muitos imports; risco é só de compilação (o
  `./gradlew test` apanha tudo, sem instrumentados não há rede de
  segurança visual — por isso **nenhum corpo de função muda**).
- **`Media3Engine` default:** os testes JVM actuais instanciam sem
  resolver; com o default `NoStalkerLinkResolver`, links `stalker://`
  nesses testes lançam `IOException("The portal gave no link…")` como
  hoje aconteceria com o global por defeito `{ null }`. Igual.

## Verificação

- `./gradlew test` verde (debug+release+core), contagem antes/depois.
- `grep`: `StalkerLinks.resolve`/`StalkerLinks.headers` = 0;
  `requestPermissions(` em main = 0; `.value = null` sobre os 5
  eventos no AppGraph = 0.
- `./gradlew :app:lintDebug` deve continuar verde (não é exigido
  pela fase, mas confirma que a Activity Result API está bem registada).
