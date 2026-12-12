package io.github.libretv.libretv.ui

import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusProperties
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.libretv.libretv.data.sync.SyncScheduler
import io.github.libretv.libretv.ui.guide.GuideScreen
import io.github.libretv.libretv.ui.player.PlayerScreen
import io.github.libretv.libretv.ui.search.SearchScreen
import io.github.libretv.libretv.ui.settings.SettingsScreen
import io.github.libretv.libretv.ui.theme.Tokens
import io.github.libretv.libretv.ui.welcome.AddPlaylistScreen
import io.github.libretv.libretv.ui.welcome.SyncingScreen
import io.github.libretv.libretv.ui.welcome.WelcomeScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The screens a kids profile reaches without the PIN. */
private val KIDS_SCREENS = setOf(Screen.Loading, Screen.Player, Screen.Guide, Screen.Search)

@Composable
fun AppRoot() {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val nav = remember { Navigator(Screen.Loading) }

    LaunchedEffect(Unit) {
        val opening = graph.openedFromHome // started from a channel on the TV home screen
        val playlists = graph.db.playlists().all()
        if (playlists.isEmpty()) {
            nav.replaceAll(Screen.Welcome)
            return@LaunchedEffect
        }
        val settings = graph.settings.settings.first()
        val active = playlists.firstOrNull { it.id == settings.activePlaylistId } ?: playlists.first()
        if (settings.activePlaylistId != active.id) graph.settings.update { it.copy(activePlaylistId = active.id) }
        nav.replaceAll(Screen.Player)
        // TV: start on the guide (Back goes fullscreen).
        if (!opening && !settings.startFullscreen && settings.guideScreen) nav.push(Screen.Guide)
        if (graph.playlists.needsStartSync(settings.playlistUpdate, settings.updateOnStart)) {
            // A playlist that never loaded goes now; a routine refresh waits until the viewer has settled in.
            SyncScheduler.syncNow(context, atStart = true, delaySec = if (playlists.any { it.lastSyncAt == null }) 0 else 45)
        }
    }

    // A film or episode picked in the home screen's Watch Next row: its page (Resume is there).
    LaunchedEffect(Unit) {
        graph.openTitle.collect { pick ->
            val (playlistId, key) = pick
            val screen = when {
                key.startsWith("movie:") -> key.removePrefix("movie:").toLongOrNull()?.let { Screen.MovieDetails(playlistId, it) }
                else -> graph.library.progress(playlistId, key)?.seriesId?.let { Screen.SeriesDetails(playlistId, it) }
            } ?: return@collect
            if (graph.settings.settings.first().activePlaylistId != playlistId) graph.settings.update { it.copy(activePlaylistId = playlistId) }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) { nav.push(screen) }
        }
    }

    // A channel picked on the TV home screen: play it fullscreen.
    LaunchedEffect(Unit) {
        graph.openChannel.collect { pick ->
            val (playlistId, key) = pick
            val channel = graph.db.channels().byKey(playlistId, key) ?: return@collect
            val playlist = graph.playlists.get(playlistId) ?: return@collect
            if (graph.settings.settings.first().activePlaylistId != playlistId) graph.settings.update { it.copy(activePlaylistId = playlistId) }
            // The player lives on the main thread; the lookups above may have resumed elsewhere.
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                graph.player.tune(channel, playlist.userAgent)
                nav.replaceAll(Screen.Player)
            }
        }
    }

    BackHandler(enabled = nav.canGoBack) { nav.back() }
    LaunchedEffect(Unit) {
        graph.longBack.collect { if (nav.current != Screen.Player && nav.current !is Screen.Welcome && nav.current !is Screen.AddPlaylist) nav.replaceAll(Screen.Player) }
    }

    val videoLayout = remember { io.github.libretv.libretv.ui.player.VideoLayout() }
    // Each screen fades in quickly; the video under it never moves layers, so this stays cheap.
    val fade = remember { androidx.compose.animation.core.Animatable(1f) }
    // No fade into Settings with the channel playing: the half-drawn screen let the picture show through where the
    // previous screen had it, until Settings moved it into its corner.
    // The screen as drawn: read again inside the effect, the list could be empty by then (a restore), and that closed LibreTV.
    val shown = nav.current
    LaunchedEffect(shown) {
        fadeInScreen(fade, io.github.libretv.libretv.ui.theme.ThemeState.animations && !(shown == Screen.Settings && graph.settings.latest.playInSettings))
    }
    CompositionLocalProvider(LocalNavigator provides nav, io.github.libretv.libretv.ui.player.LocalVideoLayout provides videoLayout) {
        Box(Modifier.fillMaxSize().background(Tokens.Background)) {
            io.github.libretv.libretv.ui.player.VideoHost(graph.player.engine)
            val playing by graph.player.engine.state.collectAsState()
            io.github.libretv.libretv.ui.player.KeepScreenOn((playing.channelKey != null && !playing.isPaused) || nav.current == Screen.MultiView)
            // "Keep the channel playing in Settings": Settings then draws its own background around a small picture.
            val playInSettings by remember { graph.settings.screenSettings.map { it.playInSettings } }.collectAsState(false)
            // Only the player, the guide and search let the video show through; every other screen is opaque.
            val opaque = nav.current != Screen.Player && nav.current != Screen.Guide && nav.current != Screen.Search && nav.current != Screen.Radar &&
                nav.current !is Screen.VodPlayer && !(nav.current == Screen.Settings && playInSettings)
            // Live TV stops on screens without the video (Settings, Movies & Series…) and plays again on the way back.
            // Films and multi-view play video of their own.
            LaunchedEffect(nav.current, playInSettings) {
                val screen = nav.current
                when {
                    screen is Screen.VodPlayer || screen == Screen.MultiView -> Unit
                    // "Keep the channel playing in Settings" holds for its own screens too.
                    playInSettings && screen.isPartOfSettings() -> graph.player.resumeAfterScreen()
                    opaque -> graph.player.pauseForScreen()
                    else -> graph.player.resumeAfterScreen()
                }
            }
            // Parental control: a locked channel waits for the PIN; locked Settings open only with it.
            val appSettings by graph.settings.settings.collectAsState(initial = io.github.libretv.libretv.data.AppSettings())
            // "Media buttons change channel".
            if (appSettings.mediaButtons) {
                val playerVm: io.github.libretv.libretv.ui.player.PlayerViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = io.github.libretv.libretv.ui.player.PlayerViewModel.factory(graph))
                val mediaChannel by graph.player.current.collectAsState()
                io.github.libretv.libretv.ui.player.MediaButtonsSession(channelName = mediaChannel?.name, onNext = { playerVm.zap(forward = true) }, onPrevious = { playerVm.zap(forward = false) }, onPlayPause = { playerVm.togglePause() })
            }
            val pinRequest by graph.player.pinRequest.collectAsState()
            val unlocked by graph.player.unlocked.collectAsState()
            // "Stay unlocked: Ask every time": back on the live screens, the PIN is needed again (Settings' own screens keep it).
            LaunchedEffect(nav.current) {
                if (appSettings.unlockMinutes == io.github.libretv.libretv.data.UNLOCK_EVERY_TIME && (nav.current == Screen.Player || nav.current == Screen.Guide)) graph.player.unlocked.value = false
            }
            // "Stay unlocked" for N minutes: locked again when the time is up.
            LaunchedEffect(unlocked) {
                val until = graph.player.unlockedUntil
                if (unlocked && until > 0) { kotlinx.coroutines.delay((until - System.currentTimeMillis()).coerceAtLeast(0)); graph.player.unlocked.value = false }
            }
            // A kids profile (Settings → Profiles): only live TV, the guide and Search without the PIN.
            val kids by graph.profiles.kidsOn.collectAsState(initial = false)
            // With no PIN (forgotten and recovered) nothing could open it: the kids profile then asks nothing.
            val grownUpsOnly = kids && !unlocked && appSettings.pinHash != null && nav.current !in KIDS_SCREENS
            val settingsLocked = grownUpsOnly || (nav.current == Screen.Settings && appSettings.lockSettings && appSettings.pinHash != null && !unlocked)
            var reminderDue by androidx.compose.runtime.remember { mutableStateOf<io.github.libretv.libretv.data.Reminder?>(null) }
            LaunchedEffect(Unit) { graph.reminderDue.collect { reminderDue = it } }
            var restoreUri by androidx.compose.runtime.remember { mutableStateOf<android.net.Uri?>(null) }
            LaunchedEffect(Unit) { graph.restoreRequest.collect { restoreUri = it } }
            // Profiles: "Who's watching?" once when the player first shows (with two or more), and from the side menu.
            val askProfile by graph.askProfile.collectAsState()
            var askedAtStart by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(appSettings.profiles, nav.current) {
                if (!askedAtStart && appSettings.profiles && nav.current == Screen.Player) {
                    askedAtStart = true
                    if (graph.db.profiles().all().size > 1) graph.askProfile.value = true
                }
            }
            val appContext = androidx.compose.ui.platform.LocalContext.current
            val dialogOpen = pinRequest != null || settingsLocked || reminderDue != null || askProfile || restoreUri != null
            // The dialog kept the focus away from the screen; when it closes, hand the focus back
            // (otherwise nothing is focused and the first key press is lost).
            val screensFocus = remember { androidx.compose.ui.focus.FocusRequester() }
            var wasOpen by remember { mutableStateOf(false) }
            LaunchedEffect(dialogOpen) {
                if (wasOpen && !dialogOpen) {
                    for (i in 0 until 10) {
                        if (runCatching { screensFocus.requestFocus() }.isSuccess) break
                        kotlinx.coroutines.delay(16)
                    }
                }
                wasOpen = dialogOpen
            }
            Box(
                Modifier.fillMaxSize().then(if (opaque) Modifier.background(Tokens.Background) else Modifier).graphicsLayer { alpha = fade.value }
                    // While the update dialog is open the screen behind it gets no focus and no keys.
                    .onPreviewKeyEvent { dialogOpen }
                    .focusProperties { onEnter = { if (dialogOpen) cancelFocusChange() } }
                    .focusRequester(screensFocus)
                    .focusGroup(),
            ) {
            // The restore question takes Back over the screens behind it: theirs give way while it is up.
            androidx.compose.runtime.CompositionLocalProvider(LocalScreenActive provides (restoreUri == null)) {
            when (val screen = nav.current) {
                Screen.Loading -> Unit
                Screen.Welcome -> WelcomeScreen()
                is Screen.AddPlaylist -> AddPlaylistScreen(screen.type, screen.editId)
                is Screen.Syncing -> SyncingScreen(screen.playlistId, screen.isEdit)
                Screen.Player -> PlayerScreen()
                Screen.Guide -> GuideScreen()
                Screen.Search -> SearchScreen()
                Screen.Radar -> SearchScreen(radar = true)
                is Screen.ManageChannels -> io.github.libretv.libretv.ui.organise.ManageChannelsScreen(screen.playlistId, screen.category, screen.reorder)
                is Screen.ManageGroups -> io.github.libretv.libretv.ui.organise.ManageGroupsScreen(screen.playlistId)
                is Screen.ManageLibraryGroups -> io.github.libretv.libretv.ui.organise.ManageLibraryGroupsScreen(screen.playlistId, screen.series)
                Screen.OptionCards -> io.github.libretv.libretv.ui.organise.OptionCardsScreen()
                Screen.RemoteButtonSettings -> io.github.libretv.libretv.ui.organise.RemoteButtonsScreen()
                Screen.Settings -> SettingsScreen(playInSettings)
                Screen.Library -> io.github.libretv.libretv.ui.library.LibraryScreen()
                is Screen.LibraryAll -> io.github.libretv.libretv.ui.library.LibraryAllScreen(screen.series, screen.category, screen.all, screen.newest)
                is Screen.MovieDetails -> io.github.libretv.libretv.ui.library.MovieDetailsScreen(screen.playlistId, screen.streamId)
                is Screen.SeriesDetails -> io.github.libretv.libretv.ui.library.SeriesDetailsScreen(screen.playlistId, screen.seriesId)
                is Screen.VodPlayer -> io.github.libretv.libretv.ui.library.VodPlayerScreen(screen.item)
                Screen.Recordings -> io.github.libretv.libretv.ui.library.RecordingsScreen()
                Screen.MultiView -> io.github.libretv.libretv.ui.player.MultiViewScreen()
            }
            }
            }
            // The channel couldn't play and another playlist's copy took over: said once, when it starts playing
            // (fullscreen, the guide preview and the phone's Live screen alike).
            val from by graph.player.playingFrom.collectAsState()
            val notice by graph.player.notice.collectAsState()
            var told by remember { mutableStateOf<Long?>(null) }
            var toast by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(notice) {
                notice?.let { toast = t(it) }
            }
            LaunchedEffect(from?.channel?.id, playing.isPlaying) {
                val copy = from
                if (copy == null) told = null
                else if (playing.isPlaying && told != copy.channel.id) { told = copy.channel.id; toast = tf("Playing from %s", copy.playlist.name) }
            }
            LaunchedEffect(toast) { if (toast != null) { kotlinx.coroutines.delay(5_000); toast = null } }
            toast?.let { io.github.libretv.libretv.ui.player.Toast(it) }
            fun unlock(pin: String): Boolean {
                if (!io.github.libretv.libretv.data.Parental.matches(appSettings, pin)) return false
                // An older install's unsalted PIN hash: re-store it salted now that it matched.
                io.github.libretv.libretv.data.Parental.migratedPinHash(appSettings, pin)?.let { salted ->
                    graph.appScope.launch { graph.settings.update { it.copy(pinHash = salted) } }
                }
                graph.player.unlock()
                return true
            }
            when {
                pinRequest != null -> io.github.libretv.libretv.ui.components.PinDialog(
                    t("This channel is locked. Enter the PIN"),
                    onPin = { pin -> unlock(pin).also { ok -> if (ok) { val retry = pinRequest; graph.player.pinRequest.value = null; retry?.invoke() } } },
                    onCancel = { graph.player.pinRequest.value = null },
                )
                askProfile -> io.github.libretv.libretv.ui.profiles.ProfilePicker(onDone = { graph.askProfile.value = false })
                grownUpsOnly -> io.github.libretv.libretv.ui.components.PinDialog(t("This is for grown-ups. Enter the PIN"), onPin = ::unlock, onCancel = { nav.back() })
                settingsLocked -> io.github.libretv.libretv.ui.components.PinDialog(t("Enter the PIN to open Settings"), onPin = ::unlock, onCancel = { nav.back() })
                // A restore replaces the settings: with Settings locked, the PIN comes first.
                restoreUri != null && appSettings.lockSettings && appSettings.pinHash != null && !unlocked ->
                    io.github.libretv.libretv.ui.components.PinDialog(t("Enter the PIN to open Settings"), onPin = ::unlock, onCancel = { restoreUri = null })
                restoreUri != null -> restoreUri?.let { uri -> io.github.libretv.libretv.ui.settings.RestoreBackupDialog(uri) { restoreUri = null } }
                reminderDue != null -> reminderDue?.let { r ->
                    io.github.libretv.libretv.ui.components.ReminderPrompt(r, onWatch = {
                        reminderDue = null
                        graph.sendOpenChannel(r.playlistId to r.stableKey) // plays it fullscreen (locked channels ask for the PIN)
                    }, onDismiss = { reminderDue = null })
                }
            }
        }
    }
}

/** Each new screen fades in from 60 % (or appears at once with Animations off). */
internal suspend fun fadeInScreen(fade: androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D>, animate: Boolean) {
    if (animate) {
        fade.snapTo(0.6f)
        fade.animateTo(1f, androidx.compose.animation.core.tween(160, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    } else {
        // A fade cut short by the previous screen change must not leave everything dimmed.
        fade.snapTo(1f)
    }
}
