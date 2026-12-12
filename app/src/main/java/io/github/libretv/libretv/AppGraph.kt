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
    /** Long press of Back: return to fullscreen from anywhere (the "Long Back"). */
    /** A channel picked on the TV home screen (playlist id, channel key), until the app opens it. */
    val openChannel = kotlinx.coroutines.flow.MutableStateFlow<Pair<Long, String>?>(null)
    /** A film or episode picked in the home screen's Watch Next row (playlist id, item key): its page opens. */
    val openTitle = kotlinx.coroutines.flow.MutableStateFlow<Pair<Long, String>?>(null)
    /** A programme reminder that is due while the app is on screen. */
    val reminderDue = kotlinx.coroutines.flow.MutableStateFlow<io.github.libretv.libretv.data.Reminder?>(null)
    /** A backup file opened from a file manager: LibreTV asks whether to restore it. */
    val restoreRequest = kotlinx.coroutines.flow.MutableStateFlow<android.net.Uri?>(null)
    /** "Who's watching?" is open (Settings → Profiles: at start and from the side menu). */
    val askProfile = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** Watch in multi-view: the channel picked for the tile beside the one on screen (taken once). */
    val multiViewExtra = kotlinx.coroutines.flow.MutableStateFlow<io.github.libretv.libretv.data.db.ChannelEntity?>(null)
    val longBack = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Movies & Series (Xtream). */
    val library: io.github.libretv.libretv.data.LibraryRepository by lazy { io.github.libretv.libretv.data.LibraryRepository(db, http) }
    val profiles: io.github.libretv.libretv.data.Profiles by lazy { io.github.libretv.libretv.data.Profiles(db, settings) }

    /** Stalker portals; their channels' links are made at play time, on the player's loading thread. */
    val stalker: io.github.libretv.libretv.data.stalker.StalkerPortal by lazy { io.github.libretv.libretv.data.stalker.StalkerPortal(http) }

    val player: PlayerController by lazy {
        io.github.libretv.libretv.data.stalker.StalkerLinks.resolve = { link ->
            io.github.libretv.libretv.data.stalker.StalkerLinks.parse(link)?.let { (playlistId, cmd) ->
                val p = kotlinx.coroutines.runBlocking { db.playlists().get(playlistId) }
                if (p?.url == null || p.xtreamUser == null) null else stalker.link(p.url, p.xtreamUser, cmd, p.userAgent, p.xtreamPass)
            }
        }
        io.github.libretv.libretv.data.stalker.StalkerLinks.headers = { link ->
            io.github.libretv.libretv.data.stalker.StalkerLinks.parse(link)?.let { (playlistId, _) ->
                val p = kotlinx.coroutines.runBlocking { db.playlists().get(playlistId) }
                if (p?.url == null || p.xtreamUser == null) null else io.github.libretv.libretv.data.stalker.StalkerLinks.boxHeaders(p.url, p.xtreamUser)
            }.orEmpty()
        }
        PlayerController(appContext, http, settings, channels, appScope)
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
