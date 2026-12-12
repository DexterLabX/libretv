package io.github.libretv.libretv.ui.search

import io.github.libretv.libretv.ui.components.roomForFocus
import io.github.libretv.libretv.ui.components.FocusRoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.libretv.libretv.ui.player.VideoSlot
import io.github.libretv.libretv.ui.player.backgroundWithHole
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.tv.material3.Text
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRestorer
import io.github.libretv.libretv.data.ProgrammeHit
import io.github.libretv.libretv.data.SearchResult
import io.github.libretv.libretv.data.db.ChannelEntity
import io.github.libretv.libretv.ui.player.Choice
import io.github.libretv.libretv.ui.player.ChoiceDialog
import io.github.libretv.libretv.ui.LocalGraph
import io.github.libretv.libretv.ui.Screen
import io.github.libretv.libretv.ui.LocalNavigator
import io.github.libretv.libretv.ui.components.ChannelLogo
import io.github.libretv.libretv.ui.components.FocusSurface
import io.github.libretv.libretv.ui.components.TvTextField
import io.github.libretv.libretv.ui.components.formatTime
import io.github.libretv.libretv.ui.player.focusSoon
import io.github.libretv.libretv.ui.theme.Tokens
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import io.github.libretv.libretv.ui.t
import io.github.libretv.libretv.ui.tf

/**
 * Channels by name and what's on now/next by title. Results update as the viewer types. The Radar variant
 * ([radar]) lists what just started and what starts soon in the viewer's own guide, by kind.
 */
@Composable
fun SearchScreen(radar: Boolean = false) {
    val graph = LocalGraph.current
    val nav = LocalNavigator.current
    var text by remember { mutableStateOf("") }
    var result by remember { mutableStateOf(SearchResult(emptyList(), emptyList())) }
    var searching by remember { mutableStateOf(false) }
    var userAgent by remember { mutableStateOf<String?>(null) }
    val field = remember { FocusRequester() }
    val context = androidx.compose.ui.platform.LocalContext.current
    var toast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(toast) { if (toast != null) { delay(2_500); toast = null } }
    // Radar: what just started and what starts soon, of one kind (null: all).
    var radarKind by remember { mutableStateOf<io.github.libretv.libretv.core.match.ProgrammeKind?>(null) }
    var radarNow by remember { mutableStateOf<io.github.libretv.libretv.data.RadarNow?>(null) }
    val radarFirst = remember { FocusRequester() }
    var focusedHit by remember { mutableStateOf<io.github.libretv.libretv.data.ProgrammeHit?>(null) }
    val body = remember { FocusRequester() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    val speech = remember {
        android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    }
    val canSpeak = remember { context.packageManager.resolveActivity(speech, 0) != null }
    val listen = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { text = it }
    }
    LaunchedEffect(Unit) { if (radar) focusSoon(radarFirst) else focusSoon(field) }
    LaunchedEffect(Unit) {
        val pid = graph.settings.settings.first().activePlaylistId
        userAgent = pid?.let { graph.playlists.get(it)?.userAgent }
    }
    // While on screen (not behind the TV's home screen): the Radar, again every 30 seconds.
    LifecycleStartEffect(radarKind) {
        val job = scope.launch {
            while (true) {
                val pid = graph.settings.settings.first().activePlaylistId
                if (radar) radarNow = pid?.let { graph.channels.radar(it, radarKind) } ?: io.github.libretv.libretv.data.RadarNow(emptyList(), emptyList())
                delay(30_000)
            }
        }
        onStopOrDispose { job.cancel() }
    }
    // Watching while searching: the playing channel stays in view, above (phones) or beside the title.
    val current by graph.player.current.collectAsStateWithLifecycle()
    var videoRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val searchSettings by graph.settings.screenSettings.collectAsStateWithLifecycle(io.github.libretv.libretv.data.AppSettings())
    // Films and series whose name matches (Settings can leave them out): label, kind, where OK goes.
    var titles by remember { mutableStateOf<List<Triple<String, String, Screen>>>(emptyList()) }
    // A kids profile (Settings → Profiles): channels of its groups only, no films or series.
    val kids by graph.profiles.kidsOn.collectAsStateWithLifecycle(false)
    LaunchedEffect(text, searchSettings.searchFavoritesFirst, searchSettings.searchLibrary, kids) {
        searching = text.isNotBlank()
        delay(300) // debounce typing
        val pid = graph.settings.settings.first().activePlaylistId ?: run { searching = false; return@LaunchedEffect }
        userAgent = graph.playlists.get(pid)?.userAgent
        // Channels at once, the guide's programmes after: on a TV with big guides those took 15 s, and the channels
        // waited with them under "Nothing found".
        result = if (text.isBlank()) SearchResult(emptyList(), emptyList()) else SearchResult(graph.channels.searchChannels(pid, text, searchSettings.searchFavoritesFirst), emptyList())
        val q = text.trim()
        titles = if (q.length < 2 || !searchSettings.searchLibrary || kids) emptyList() else {
            graph.db.vod().findMovies(pid, q).map { Triple(it.name, t("Movies"), Screen.MovieDetails(pid, it.streamId) as Screen) } +
                graph.db.vod().findSeries(pid, q).map { Triple(it.name, t("Series"), Screen.SeriesDetails(pid, it.seriesId)) }
        }
        if (text.isNotBlank()) result = graph.channels.search(pid, text, searchSettings.searchFavoritesFirst, result.channels)
        searching = false
    }

    // Fullscreen is the player at the root: Search often sits over the guide, where Back led to the guide.
    fun fullscreen() = nav.replaceAll(io.github.libretv.libretv.ui.Screen.Player)

    // A result plays in view and the search stays; the channel already playing goes fullscreen.
    fun play(channel: ChannelEntity) {
        // The search led somewhere: it goes into the recent searches (Settings can turn them off).
        if (searchSettings.searchHistoryOn && text.isNotBlank()) {
            val q = text
            graph.appScope.launch { graph.settings.update { it.copy(recentSearches = io.github.libretv.libretv.data.rememberSearch(it.recentSearches, q)) } }
        }
        if (channel.stableKey == current?.stableKey && channel.playlistId == current?.playlistId) fullscreen() else graph.player.tune(channel, userAgent)
    }

    // Later programmes: a press sets (or cancels) a reminder instead of switching now.
    fun remindOf(channel: ChannelEntity, title: String, startMs: Long) {
        graph.appScope.launch {
            val set = io.github.libretv.libretv.data.Reminders.toggle(context, graph.settings, channel, title, startMs)
            toast = if (set) tf("Reminder set for %s", io.github.libretv.libretv.ui.guide.dayLabel(startMs, System.currentTimeMillis()) + " " + android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(startMs))) else t("Reminder cancelled")
        }
    }

    fun remind(hit: ProgrammeHit) = remindOf(hit.channel, hit.programme.title, hit.programme.startMs)

    fun playArchive(hit: io.github.libretv.libretv.data.ProgrammeHit) {
        val p = hit.programme
        graph.appScope.launch {
            val playlist = graph.playlists.get(hit.channel.playlistId)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                if (graph.player.playCatchup(hit.channel, playlist, p.title, p.startMs, p.stopMs)) nav.back() else play(hit.channel)
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().backgroundWithHole(Tokens.Background, { videoRect.takeIf { current != null } }).imePadding().testTag(if (radar) "radar_screen" else "search_screen")
            .focusGroup(),
    ) {
    // The title and the field stay put while the results scroll beneath them: after a search scrolled
    // down, typing again needed scrolling all the way back up to reach the field.
    Column(Modifier.fillMaxWidth().padding(Tokens.SafeMargin), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (radar) t("Radar") else t("Search"), style = TextStyle(color = Tokens.Text, fontSize = Tokens.TitleSize, fontWeight = FontWeight.SemiBold))
                // the space beside the preview stayed empty; it shows the highlighted programme.
                if (radar) focusedHit?.let { hit ->
                    Column(Modifier.padding(end = 28.dp).testTag("radar_details"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(hit.channel.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = Tokens.Cyan, fontSize = Tokens.CaptionSize, fontWeight = FontWeight.SemiBold))
                        Text(hit.programme.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = TextStyle(color = Tokens.Text, fontSize = Tokens.HeadingSize, fontWeight = FontWeight.SemiBold))
                        Text("${formatTime(hit.programme.startMs)} – ${formatTime(hit.programme.stopMs)}", style = TextStyle(color = Tokens.TextSecondary, fontSize = Tokens.CaptionSize))
                        hit.programme.description?.let { Text(it, maxLines = 4, overflow = TextOverflow.Ellipsis, style = TextStyle(color = Tokens.Text, fontSize = Tokens.CaptionSize)) }
                    }
                }
            }
            if (current != null) {
                // The preview names its channel, and OK on it goes fullscreen.
                var previewFocused by remember { mutableStateOf(false) }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FocusSurface(
                        onClick = ::fullscreen,
                        modifier = Modifier.width(320.dp).aspectRatio(16f / 9f).testTag("search_video_full").onFocusChanged { previewFocused = it.isFocused },
                        container = androidx.compose.ui.graphics.Color.Transparent, focusedContainer = androidx.compose.ui.graphics.Color.Transparent, scale = 1f,
                    ) {
                        VideoSlot(io.github.libretv.libretv.data.DisplayMode.FIT, 100, Modifier.fillMaxSize().testTag("search_video"), onBounds = { videoRect = it })
                    }
                    Text(
                        current?.name.orEmpty() + if (previewFocused) " · " + t("Fullscreen") else "",
                        modifier = Modifier.width(320.dp).testTag("search_video_channel"), maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        style = TextStyle(color = if (previewFocused) Tokens.Cyan else Tokens.TextSecondary, fontSize = Tokens.CaptionSize, fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }
        if (!radar) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvTextField(
                    t("Channel or programme"), text, { text = it }, Modifier.weight(1f).focusRequester(field),
                    tag = "search_field", hint = t("Type a name…"), keyboardType = KeyboardType.Text,
                    onSearch = { },
                )
                // Voice search, where the device has a speech recognizer (many Fire TVs don't: the button stays away there).
                if (canSpeak) io.github.libretv.libretv.ui.components.ActionButton(t("Voice search"), { runCatching { listen.launch(speech) } }, tag = "search_voice", icon = androidx.compose.material.icons.Icons.Rounded.Mic)
            }
        }
    }
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = Tokens.SafeMargin).padding(bottom = Tokens.SafeMargin)
            .focusRequester(body).focusRestorer().focusGroup(),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        // Recent searches under the empty field: OK fills it in.
        if (radar) {
            val kinds = listOf(null to t("All")) + listOf(
                io.github.libretv.libretv.core.match.ProgrammeKind.SPORTS to t("Sports"), io.github.libretv.libretv.core.match.ProgrammeKind.MOVIES to t("Movies"),
                io.github.libretv.libretv.core.match.ProgrammeKind.SERIES to t("Series"), io.github.libretv.libretv.core.match.ProgrammeKind.NEWS to t("News"),
                io.github.libretv.libretv.core.match.ProgrammeKind.KIDS to t("Kids"), io.github.libretv.libretv.core.match.ProgrammeKind.DOCUMENTARIES to t("Documentaries"),
            )
            androidx.compose.foundation.lazy.LazyRow(Modifier.roomForFocus(), contentPadding = FocusRoom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(kinds) { i, (kind, label) ->
                    io.github.libretv.libretv.ui.library.Chip(label, kind == radarKind, "radar_kind_$i", if (i == 0) Modifier.focusRequester(radarFirst) else Modifier) {
                        if (kind != radarKind) { radarKind = kind; radarNow = null }
                    }
                }
            }
            val found = radarNow
            val secondary = TextStyle(color = Tokens.TextSecondary, fontSize = Tokens.BodySize)
            when {
                found == null -> Text(t("Loading…"), style = secondary)
                found.started.isEmpty() && found.soon.isEmpty() ->
                    Text(t("Nothing in your TV guide starts around now. Radar lists what the guide shows starting in the last half hour and the next two hours."), modifier = Modifier.testTag("radar_empty"), style = secondary)
                else -> {
                    ProgrammeSection(t("Just started"), found.started, "radar_started", withDay = false, onFocus = { focusedHit = it }) { play(it.channel) }
                    ProgrammeSection(t("Starting soon"), found.soon, "radar_soon", withDay = false, dayAfterMidnight = true, onFocus = { focusedHit = it }) { hit ->
                        // Started since the list was made: it plays (a reminder now would go off at once).
                        if (hit.programme.startMs <= System.currentTimeMillis()) play(hit.channel) else remind(hit)
                    }
                }
            }
        }
        if (!radar && text.isBlank() && searchSettings.searchHistoryOn && searchSettings.recentSearches.isNotEmpty()) {
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                searchSettings.recentSearches.forEachIndexed { i, q -> io.github.libretv.libretv.ui.components.ActionButton(q, { text = q }, tag = "recent_search_$i") }
                io.github.libretv.libretv.ui.components.ActionButton(t("Clear searches"), {
                    graph.appScope.launch { graph.settings.update { it.copy(recentSearches = emptyList()) } }
                }, tag = "recent_search_clear")
            }
        }
        // Programmes watched lately: OK replays one from catch-up when it is over and the channel has it, else plays the channel.
        val watched = if (!radar && text.isBlank() && searchSettings.programmeHistoryOn) searchSettings.programmeHistory.mapNotNull(io.github.libretv.libretv.data.WatchedProgramme::decode).take(10) else emptyList()
        if (watched.isNotEmpty()) {
            Section(t("Programmes you watched")) {
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val nowMs = System.currentTimeMillis()
                    watched.forEachIndexed { i, w ->
                        io.github.libretv.libretv.ui.components.ActionButton("${io.github.libretv.libretv.ui.guide.dayLabel(w.startMs, nowMs)} ${formatTime(w.startMs)}  ·  ${w.channel}  ·  ${w.title}", {
                            graph.appScope.launch {
                                val channel = graph.channels.byKey(w.playlistId, w.key) ?: return@launch
                                val playlist = graph.playlists.get(w.playlistId)
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                    if (w.stopMs < System.currentTimeMillis() && graph.player.playCatchup(channel, playlist, w.title, w.startMs, w.stopMs)) nav.back() else play(channel)
                                }
                            }
                        }, tag = "watched_programme_$i")
                    }
                }
            }
        }
        if (text.isNotBlank() && result.channels.isEmpty() && result.programmes.isEmpty() && result.later.isEmpty() && result.archive.isEmpty() && titles.isEmpty()) {
            Text(if (searching) t("Searching…") else tf("Nothing found for “%s”", text), modifier = Modifier.testTag("search_status"), style = TextStyle(color = Tokens.TextSecondary, fontSize = Tokens.BodySize))
        }
        if (result.channels.isNotEmpty()) {
            Section(t("Channels")) {
                // Columns of three, not one long row; at most 50 are found, so no lazy list is needed.
                Row(
                    Modifier.roomForFocus().horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(FocusRoom),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Down from a column's last channel goes on to the next column's first, so Down reaches them all.
                    val stops = List(result.channels.size) { FocusRequester() }
                    result.channels.withIndex().chunked(3).forEach { column ->
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            column.forEach { (i, c) ->
                                val step = Modifier.focusRequester(stops[i]).focusProperties {
                                    if (i % 3 == 2 && i + 1 < stops.size) down = stops[i + 1]
                                    if (i % 3 == 0 && i > 0) up = stops[i - 1]
                                }
                                FocusSurface(onClick = { play(c) }, modifier = Modifier.width(220.dp).then(step).testTag("search_channel_$i")) {
                                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        ChannelLogo(c, 44.dp)
                                        Text(c.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = TextStyle(color = Tokens.Text, fontSize = Tokens.BodySize, fontWeight = FontWeight.Medium))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        // The channel query stops at 50 matches; say so instead of silently cutting the rest off.
        if (result.channels.size >= 50) Text(
            tf("Showing the first %d channel matches — type more of the name to narrow them", result.channels.size),
            style = TextStyle(color = Tokens.TextSecondary, fontSize = Tokens.CaptionSize),
        )
        ProgrammeSection(t("On now & next"), result.programmes, "search_programme", withDay = false) { play(it.channel) }
        ProgrammeSection(t("Later this week"), result.later, "search_later", withDay = true, onClick = ::remind)
        ProgrammeSection(t("Catch-up"), result.archive, "search_archive", withDay = true, onClick = ::playArchive)
        if (titles.isNotEmpty()) {
            Section(t("Movies & Series")) {
                LazyRow(Modifier.roomForFocus(), contentPadding = FocusRoom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    itemsIndexed(titles, key = { i, _ -> i }) { i, (name, kind, screen) ->
                        FocusSurface(onClick = {
                            if (searchSettings.searchHistoryOn) { val q = text; graph.appScope.launch { graph.settings.update { it.copy(recentSearches = io.github.libretv.libretv.data.rememberSearch(it.recentSearches, q)) } } }
                            nav.push(screen)
                        }, modifier = Modifier.width(220.dp).testTag("search_title_$i")) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = TextStyle(color = Tokens.Text, fontSize = Tokens.BodySize, fontWeight = FontWeight.Medium))
                                Text(kind, style = TextStyle(color = Tokens.TextSecondary, fontSize = Tokens.CaptionSize))
                            }
                        }
                    }
                }
            }
        }
    }
    }
    // Over the screen, so it shows however far down the rows go.
    toast?.let {
        Text(
            it, modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp).background(Tokens.Raised, Tokens.PillShape)
                .padding(horizontal = 20.dp, vertical = 10.dp).testTag("search_toast"),
            style = TextStyle(color = Tokens.Cyan, fontSize = Tokens.BodySize, fontWeight = FontWeight.Medium),
        )
    }
    }
}

/**
 * A row of programme cards: channel, title and time (with the day for other days, or with [dayAfterMidnight] once
 * past midnight). [first] goes on the first card.
 */
@Composable
private fun ProgrammeSection(
    title: String, hits: List<io.github.libretv.libretv.data.ProgrammeHit>, tag: String, withDay: Boolean, dayAfterMidnight: Boolean = false,
    first: FocusRequester? = null,
    /** The card the focus rests on (the Radar shows its details beside the preview). */
    onFocus: (io.github.libretv.libretv.data.ProgrammeHit) -> Unit = {},
    onClick: (io.github.libretv.libretv.data.ProgrammeHit) -> Unit,
) {
    if (hits.isEmpty()) return
    val now = System.currentTimeMillis()
    Section(title) {
        LazyRow(Modifier.roomForFocus(), contentPadding = FocusRoom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            itemsIndexed(hits, key = { _, h -> h.programme.id }) { i, hit ->
                FocusSurface(onClick = { onClick(hit) }, modifier = (if (i == 0 && first != null) Modifier.focusRequester(first) else Modifier).width(300.dp).testTag("${tag}_$i")
                    .onFocusChanged { if (it.isFocused) onFocus(hit) }) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ChannelLogo(hit.channel, 32.dp)
                            Text(hit.channel.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = Tokens.TextSecondary, fontSize = Tokens.CaptionSize))
                        }
                        Text(hit.programme.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = TextStyle(color = Tokens.Text, fontSize = Tokens.BodySize, fontWeight = FontWeight.Medium))
                        val time = "${formatTime(hit.programme.startMs)} – ${formatTime(hit.programme.stopMs)}"
                        Text(
                            if (withDay || (dayAfterMidnight && !android.text.format.DateUtils.isToday(hit.programme.startMs))) {
                                io.github.libretv.libretv.ui.guide.dayLabel(hit.programme.startMs, now) + " · " + time
                            } else time,
                            style = TextStyle(color = Tokens.Cyan, fontSize = Tokens.CaptionSize),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = TextStyle(color = Tokens.Cyan, fontSize = Tokens.HeadingSize, fontWeight = FontWeight.SemiBold))
        content()
        androidx.compose.foundation.layout.Spacer(Modifier.height(4.dp))
    }
}
