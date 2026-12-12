package io.github.libretv.libretv

import android.content.Context
import android.net.Uri
import android.util.Xml
import io.github.libretv.libretv.data.ChannelRepository
import io.github.libretv.libretv.data.PlaylistRepository
import io.github.libretv.libretv.data.SettingsStore
import io.github.libretv.libretv.data.db.LibreTVDatabase
import io.github.libretv.libretv.data.sync.EpgSyncer
import io.github.libretv.libretv.data.sync.HttpClients
import io.github.libretv.libretv.data.sync.PlaylistSyncer
import io.github.libretv.libretv.player.PlayerController
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient

/** Hand-wired app-wide dependencies. Created once by [LibreTVApp]; everything is lazy so startup stays cheap. */
class AppGraph(context: Context) {
    private val appContext = context.applicationContext

    val db: LibreTVDatabase by lazy { LibreTVDatabase.create(appContext) }
    val http: OkHttpClient by lazy { HttpClients.create() }
    val settings: SettingsStore by lazy { SettingsStore.create(appContext) }
    val appScope: CoroutineScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            // e.g. storage full while saving watch history: log it, keep playing.
            kotlinx.coroutines.CoroutineExceptionHandler { _, e -> android.util.Log.w("LibreTV", "Background task failed", e) },
    )
    val channels: ChannelRepository by lazy { ChannelRepository(db, sortSetting = settings.settings.map { it.channelSort }, favoritesSort = settings.settings.map { it.favoritesSort }, repeatsAsSources = settings.settings.map { it.repeatsAsSources }, plainNames = settings.settings.map { it.plainChannelNames }) }
    // One-shot events: a buffered Channel, so an event fired before any screen is listening (a channel
    // picked on the TV home screen while the app was closed) is delivered once, to the first collector,
    // and never replayed. Emitters never block (trySend); collectors take each event exactly once.
    /** A channel picked on the TV home screen (playlist id, channel key), until the app opens it. */
    private val openChannelChan = kotlinx.coroutines.channels.Channel<Pair<Long, String>>(kotlinx.coroutines.channels.Channel.BUFFERED)
    val openChannel: kotlinx.coroutines.flow.Flow<Pair<Long, String>> = openChannelChan.receiveAsFlow()
    fun sendOpenChannel(pick: Pair<Long, String>) {
        openedFromHome = true
        openChannelChan.trySend(pick)
    }

    /** True once [sendOpenChannel] ever fired: the app was started from a home-screen channel (AppRoot reads it at startup). */
    @Volatile var openedFromHome = false
        private set

    /** A film or episode picked in the home screen's Watch Next row (playlist id, item key): its page opens. */
    private val openTitleChan = kotlinx.coroutines.channels.Channel<Pair<Long, String>>(kotlinx.coroutines.channels.Channel.BUFFERED)
    val openTitle: kotlinx.coroutines.flow.Flow<Pair<Long, String>> = openTitleChan.receiveAsFlow()
    fun sendOpenTitle(pick: Pair<Long, String>) { openTitleChan.trySend(pick) }

    /** A programme reminder that is due while the app is on screen. */
    private val reminderChan = kotlinx.coroutines.channels.Channel<io.github.libretv.libretv.data.Reminder>(kotlinx.coroutines.channels.Channel.BUFFERED)
    val reminderDue: kotlinx.coroutines.flow.Flow<io.github.libretv.libretv.data.Reminder> = reminderChan.receiveAsFlow()
    fun sendReminder(r: io.github.libretv.libretv.data.Reminder) { reminderChan.trySend(r) }

    /** A backup file opened from a file manager: LibreTV asks whether to restore it. */
    private val restoreChan = kotlinx.coroutines.channels.Channel<android.net.Uri>(kotlinx.coroutines.channels.Channel.BUFFERED)
    val restoreRequest: kotlinx.coroutines.flow.Flow<android.net.Uri> = restoreChan.receiveAsFlow()
    fun sendRestoreRequest(uri: android.net.Uri) { restoreChan.trySend(uri) }

    /** "Who's watching?" is open (Settings → Profiles: at start and from the side menu). State, not an event. */
    val askProfile = kotlinx.coroutines.flow.MutableStateFlow(false)

    /** Watch in multi-view: the channel picked for the tile beside the one on screen (taken once). No emitter today. */
    private val multiViewExtraChan = kotlinx.coroutines.channels.Channel<io.github.libretv.libretv.data.db.ChannelEntity>(kotlinx.coroutines.channels.Channel.BUFFERED)
    fun sendMultiViewExtra(channel: io.github.libretv.libretv.data.db.ChannelEntity) { multiViewExtraChan.trySend(channel) }
    fun takeMultiViewExtra(): io.github.libretv.libretv.data.db.ChannelEntity? = multiViewExtraChan.tryReceive().getOrNull()

    /** Long press of Back: return to fullscreen from anywhere (the "Long Back"). Two collectors, so a SharedFlow. */
    val longBack = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Movies & Series (Xtream). */
    val library: io.github.libretv.libretv.data.LibraryRepository by lazy { io.github.libretv.libretv.data.LibraryRepository(db, http) }
    val profiles: io.github.libretv.libretv.data.Profiles by lazy { io.github.libretv.libretv.data.Profiles(db, settings) }

    /** Stalker portals; their channels' links are made at play time, on the player's loading thread. */
    val stalker: io.github.libretv.libretv.data.stalker.StalkerPortal by lazy { io.github.libretv.libretv.data.stalker.StalkerPortal(http) }

    /** Stalker portal links; their channels' links are made at play time, on the player's loading thread. */
    val stalkerLinks: io.github.libretv.libretv.data.stalker.StalkerLinkResolver by lazy {
        io.github.libretv.libretv.data.stalker.DbStalkerLinkResolver(db, stalker)
    }

    val player: PlayerController by lazy {
        PlayerController(appContext, http, settings, channels, appScope, stalkerLinks)
    }

    val playlists: PlaylistRepository by lazy {
        PlaylistRepository(
            db = db,
            http = http,
            playlistSyncer = PlaylistSyncer(db, http, openLocal = ::openLocal, skipHiddenGroups = { settings.settings.first().skipHiddenGroups }, oneNumberForRepeats = { settings.settings.first().oneNumberForRepeats }, plainNames = { settings.settings.first().plainChannelNames }, looseGuideMatch = { settings.settings.first().looseGuideMatch }, guideIdOnly = { settings.settings.first().guideIdOnly }, stalker = stalker),
            epgSyncer = EpgSyncer(db, http, newPullParser = { Xml.newPullParser() }, pastDays = { settings.settings.first().epgPastDays }, descriptions = { settings.settings.first().guideDescriptions }, looseMatch = { settings.settings.first().looseGuideMatch }, idOnlyMatch = { settings.settings.first().guideIdOnly }, channelOffsets = { io.github.libretv.libretv.data.GuideOffsets.decode(settings.settings.first().guideOffsets) }),
            librarySyncer = io.github.libretv.libretv.data.sync.LibrarySyncer(db, http),
            scope = appScope,
            appUpdatedAt = { appContext.packageManager.getPackageInfo(appContext.packageName, 0).lastUpdateTime },
            plainNames = { settings.settings.first().plainChannelNames },
        )
    }

    private fun openLocal(uri: String): InputStream =
        if (uri.startsWith("content://")) {
            requireNotNull(appContext.contentResolver.openInputStream(Uri.parse(uri))) { "Cannot open $uri" }
        } else {
            File(uri.removePrefix("file://")).inputStream()
        }
}
