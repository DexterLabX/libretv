package io.github.libretv.libretv.ui.library

import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import io.github.libretv.libretv.data.AppSettings
import io.github.libretv.libretv.data.LibraryRepository
import io.github.libretv.libretv.data.db.TitlePrefEntity
import io.github.libretv.libretv.data.VodPlay
import io.github.libretv.libretv.ui.LocalGraph
import io.github.libretv.libretv.ui.LocalNavigator
import io.github.libretv.libretv.ui.Screen
import io.github.libretv.libretv.ui.components.ActionButton
import io.github.libretv.libretv.ui.components.Spinner
import io.github.libretv.libretv.ui.player.Choice
import io.github.libretv.libretv.ui.player.ChoiceDialog
import io.github.libretv.libretv.ui.player.SeekBar
import io.github.libretv.libretv.ui.player.VideoSlot
import io.github.libretv.libretv.ui.player.focusSoon
import io.github.libretv.libretv.ui.t
import io.github.libretv.libretv.ui.tf
import io.github.libretv.libretv.ui.theme.Tokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch

private const val STEP_MS = 10_000L

/**
 * A film or episode, fullscreen. Remote: Left/Right move 10 s, OK shows the controls (seek bar, pause,
 * sound, subtitles), Play/Pause and rewind/fast-forward keys work; Back leaves. Touch: tap for the
 * controls. Where it stopped is saved every few seconds, so it can carry on later.
 */
@Composable
fun VodPlayerScreen(item: VodPlay) {
    val graph = LocalGraph.current
    val nav = LocalNavigator.current
    val engine = graph.player.engine
    val context = LocalContext.current
    val settings by graph.settings.screenSettings.collectAsStateWithLifecycle(AppSettings())
    val playback by engine.state.collectAsStateWithLifecycle()
    val ended by graph.player.vodEnded.collectAsState()
    var controls by remember { mutableStateOf(true) }
    var touchedAt by remember { mutableLongStateOf(0L) }
    var picker by remember { mutableStateOf<String?>(null) }
    val root = remember { FocusRequester() }
    val pause = remember { FocusRequester() }
    fun touched() { touchedAt = android.os.SystemClock.uptimeMillis() }
    // Still watching?: any key or touch during this episode shows someone is there. Per item: this screen stays
    // the same composable from one episode to the next.
    var hadInput by remember(item) { mutableStateOf(false) }
    var stillWatching by remember(item) { mutableStateOf<VodPlay?>(null) }

    fun save() {
        if (item.itemKey.startsWith("recording:")) return // recordings aren't in Continue watching
        val info = engine.seekInfo() ?: return
        graph.appScope.launch { graph.library.saveProgress(item, info.positionMs, info.durationMs) }
    }
    // The player lives on the main thread; the lookup below may resume elsewhere (it did in tests).
    LaunchedEffect(item) { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
        graph.player.playVod(item.url, item.itemKey, item.startAtMs, item.userAgent)
        while (true) { delay(10_000); save() }
    } }
    DisposableEffect(item) {
        onDispose { save(); graph.player.stopVod() }
    }
    LaunchedEffect(ended) { onMain {
        if (!ended) return@onMain
        if (!item.itemKey.startsWith("recording:")) engine.seekInfo()?.let { graph.library.saveProgress(item, it.durationMs, it.durationMs) }
        // A series goes on with its next episode (unless turned off in Settings).
        val next = if (item.seriesId != null && graph.settings.settings.first().autoNextEpisode) runCatching { graph.library.nextEpisode(item) }.getOrNull() else null
        graph.player.vodEnded.value = false // the next screen mustn't see this end as its own
        when {
            next == null -> nav.back()
            // Episodes nobody touched came on one after another: ask before playing on all night.
            stillWatchingDue(item.autoPlays, hadInput) -> stillWatching = next
            else -> { nav.back(); nav.push(Screen.VodPlayer(next.copy(autoPlays = (if (hadInput) 0 else item.autoPlays) + 1))) }
        }
    } }
    // Per film or series (episodes share it): the sound and subtitles chosen last time, and where the intro ends.
    val remembers = !item.itemKey.startsWith("recording:")
    val titleKey = LibraryRepository.titleKey(item)
    fun rememberChoice(change: (TitlePrefEntity) -> TitlePrefEntity) {
        if (remembers) graph.appScope.launch { graph.library.updatePref(item.playlistId, titleKey, change) }
    }
    var introEnd by remember(item) { mutableStateOf<Long?>(null) }
    LaunchedEffect(item) { onMain {
        if (!remembers) return@onMain
        val pref = graph.library.pref(item.playlistId, titleKey) ?: return@onMain
        if (item.seriesId != null) introEnd = pref.introEndMs
        if (pref.audioLang == null && pref.textLang == null) return@onMain
        // shortcut: polls until the stream's tracks are known (at most 15 s); a "tracks changed" signal from the engine would be neater.
        withTimeoutOrNull(15_000) { while (engine.audioTracks().isEmpty() && engine.textTracks().isEmpty()) delay(300) }
        pref.audioLang?.let { lang -> engine.audioTracks().firstOrNull { it.language == lang && !it.selected }?.let(engine::selectAudio) }
        when (val lang = pref.textLang) {
            null -> Unit
            "off" -> engine.selectText(null)
            else -> engine.textTracks().firstOrNull { it.language == lang && !it.selected }?.let(engine::selectText)
        }
    } }
    // Skip intro: shown while an episode is still before where its series' intro ends.
    var inIntro by remember(item) { mutableStateOf(false) }
    var hadSkip by remember(item) { mutableStateOf(false) }
    val skip = remember { FocusRequester() }
    LaunchedEffect(introEnd) { onMain {
        val end = introEnd ?: return@onMain
        while (true) {
            val at = engine.seekInfo()?.positionMs
            inIntro = at != null && at < end - 1_000
            if (at != null && at >= end - 1_000) break
            delay(500)
        }
    } }
    LaunchedEffect(inIntro) {
        if (inIntro) { hadSkip = true; focusSoon(skip) } else if (hadSkip) { hadSkip = false; focusSoon(root) }
    }
    LaunchedEffect(controls, touchedAt, picker) {
        if (controls && picker == null) { delay(4_000); controls = false }
    }
    // Seeking keeps the focus on the picture (so Left/Right go on seeking); OK, Up and Down move it to the buttons.
    var toButtons by remember { mutableIntStateOf(0) }
    var rootFocused by remember { mutableStateOf(false) }
    LaunchedEffect(controls) { if (!controls && stillWatching == null) focusSoon(root) }
    LaunchedEffect(toButtons) { if (toButtons > 0) focusSoon(pause) }
    LaunchedEffect(item) { focusSoon(root) } // per item: the next episode comes on in this same screen
    BackHandler(enabled = picker == null) { nav.back() }

    Box(
        Modifier.fillMaxSize().testTag("vod_player")
            .onPreviewKeyEvent { hadInput = true; false }
            .pointerInput(item) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); hadInput = true } }
            .focusRequester(root)
            .onFocusChanged { rootFocused = it.isFocused }
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                val code = e.nativeKeyEvent.keyCode
                when (code) {
                    AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> { engine.seekBy(-STEP_MS); controls = true; touched(); true }
                    AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { engine.seekBy(STEP_MS); controls = true; touched(); true }
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, AndroidKeyEvent.KEYCODE_MEDIA_PLAY, AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> { engine.togglePause(); controls = true; touched(); true }
                    // Left/Right seek while the picture has the focus; on the buttons they move between them.
                    AndroidKeyEvent.KEYCODE_DPAD_LEFT -> if (rootFocused) { engine.seekBy(-STEP_MS); controls = true; touched(); true } else { touched(); false }
                    AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> if (rootFocused) { engine.seekBy(STEP_MS); controls = true; touched(); true } else { touched(); false }
                    AndroidKeyEvent.KEYCODE_DPAD_CENTER, AndroidKeyEvent.KEYCODE_ENTER, AndroidKeyEvent.KEYCODE_DPAD_UP, AndroidKeyEvent.KEYCODE_DPAD_DOWN,
                    AndroidKeyEvent.KEYCODE_MENU -> if (rootFocused) { controls = true; touched(); toButtons++; true } else { touched(); false }
                    else -> false
                }
            }
            .focusable()
            .pointerInput(Unit) { detectTapGestures { controls = !controls; touched() } },
    ) {
        VideoSlot(settings.displayMode, settings.zoomPercent, Modifier.fillMaxSize())
        when {
            playback.issue != null -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t(playback.issue!!.title), style = TextStyle(color = Tokens.Text, fontSize = Tokens.BodySize))
                ActionButton(t("Try again"), { engine.retryNow() }, tag = "vod_retry")
            }
            playback.isBuffering && !playback.isPaused -> Box(Modifier.align(Alignment.Center)) { Spinner(48.dp) }
        }
        if (controls) {
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Tokens.Scrim).padding(horizontal = Tokens.SafeMargin, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = Tokens.Text, fontSize = Tokens.HeadingSize, fontWeight = FontWeight.SemiBold))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ActionButton(if (playback.isPaused) t("Play") else t("Pause"), { engine.togglePause(); touched() }, Modifier.focusRequester(pause), primary = true, tag = "vod_pause")
                    ActionButton(t("Audio"), { picker = "audio" }, tag = "vod_audio")
                    ActionButton(t("Subtitles"), { picker = "subtitles" }, tag = "vod_subtitles")
                    if (settings.filmSpeed) ActionButton(tf("Speed %s", speedLabel(engine.speed)), { picker = "speed" }, tag = "vod_speed")
                    if (item.seriesId != null) {
                        ActionButton(t("Intro ends here"), {
                            engine.seekInfo()?.positionMs?.let { at -> introEnd = at; rememberChoice { it.copy(introEndMs = at) } }
                            touched()
                        }, tag = "vod_intro_set")
                    }
                }
                SeekBar(engine, onUse = ::touched)
            }
        }
        if (inIntro) {
            ActionButton(
                t("Skip intro"), { introEnd?.let { engine.seekTo(it) }; inIntro = false },
                Modifier.align(Alignment.BottomEnd).padding(end = Tokens.SafeMargin, bottom = if (controls) 150.dp else Tokens.SafeMargin).focusRequester(skip),
                primary = true, tag = "vod_skip_intro",
            )
        }
        stillWatching?.let { next -> StillWatchingDialog(onNext = { nav.back(); nav.push(Screen.VodPlayer(next.copy(autoPlays = 0))) }, onClose = { nav.back() }) }
        when (picker) {
            "speed" -> ChoiceDialog(
                t("Speed"),
                SPEEDS.map { v -> Choice(speedLabel(v), v == engine.speed) { engine.setSpeed(v); picker = null; touched() } },
                tag = "vod_speed_picker", onDismiss = { picker = null },
            )
            "audio" -> ChoiceDialog(
                t("Audio"),
                engine.audioTracks().map { o -> Choice(o.label, o.selected) { engine.selectAudio(o); picker = null; rememberChoice { it.copy(audioLang = o.language) } } },
                empty = t("This stream has one sound track."), onDismiss = { picker = null },
            )
            "subtitles" -> ChoiceDialog(
                t("Subtitles"),
                listOf(Choice(t("Off"), engine.textTracks().none { it.selected }) { engine.selectText(null); picker = null; rememberChoice { it.copy(textLang = "off") } }) +
                    engine.textTracks().map { o -> Choice(o.label, o.selected) { engine.selectText(o); picker = null; rememberChoice { it.copy(textLang = o.language) } } },
                onDismiss = { picker = null },
            )
        }
        if (picker != null) BackHandler { picker = null }
    }
}

/** Settings → Playback → "Speed button for films", and an archive programme's Speed: the choices (1.1–1.2 like YouTube, a viewer's email). */
internal val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.1f, 1.15f, 1.2f, 1.25f, 1.5f, 2f)

/** "1×", "1.5×" ("1,5×" where a comma is the decimal mark). */
internal fun speedLabel(speed: Float): String = java.text.NumberFormat.getInstance().format(speed.toDouble()) + "×"

/** The player is used on the main thread only; a database read inside an effect may resume elsewhere (it did in tests). */
private suspend fun onMain(block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate, block)
