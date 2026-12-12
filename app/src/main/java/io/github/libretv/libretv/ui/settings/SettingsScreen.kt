package io.github.libretv.libretv.ui.settings

import android.annotation.SuppressLint

import kotlinx.coroutines.flow.first
import io.github.libretv.libretv.data.SyncProgress
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.foundation.shape.CircleShape
import io.github.libretv.libretv.ui.components.InfoChip
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.foundation.layout.size
import androidx.tv.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.aspectRatio
import io.github.libretv.libretv.ui.player.backgroundWithHole
import kotlinx.coroutines.flow.map
import androidx.tv.material3.Text
import io.github.libretv.libretv.BuildConfig
import io.github.libretv.libretv.core.xtream.XtreamAccount
import io.github.libretv.libretv.core.xtream.XtreamUrls
import io.github.libretv.libretv.data.AppSettings
import io.github.libretv.libretv.data.BufferPreset
import io.github.libretv.libretv.data.ChannelSort
import io.github.libretv.libretv.data.DisplayMode
import io.github.libretv.libretv.data.OpenOn
import io.github.libretv.libretv.data.GuideHighlight
import io.github.libretv.libretv.AutoStart
import io.github.libretv.libretv.data.UpDownMode
import io.github.libretv.libretv.data.sync.SyncScheduler
import io.github.libretv.libretv.data.db.EpgOrigin
import io.github.libretv.libretv.data.db.PlaylistEntity
import io.github.libretv.libretv.data.db.PlaylistType
import io.github.libretv.libretv.ui.LocalGraph
import io.github.libretv.libretv.ui.LocalNavigator
import io.github.libretv.libretv.ui.Screen
import io.github.libretv.libretv.ui.components.ActionButton
import io.github.libretv.libretv.ui.components.FocusSurface
import io.github.libretv.libretv.ui.components.ToggleRow
import io.github.libretv.libretv.ui.components.TvTextField
import io.github.libretv.libretv.ui.player.focusSoon
import io.github.libretv.libretv.ui.theme.Tokens
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import io.github.libretv.libretv.ui.t
import io.github.libretv.libretv.ui.tf
import io.github.libretv.libretv.data.Parental
import io.github.libretv.libretv.ui.components.PinDialog

private enum class Section(val tag: String, val english: String, val icon: ImageVector) {
    GENERAL("section_general", "General", Icons.Rounded.Tune),
    PLAYLISTS("section_playlists", "Playlists", Icons.Rounded.PlaylistPlay),
    GUIDE("section_guide", "TV guide", Icons.Rounded.CalendarMonth),
    APPEARANCE("section_appearance", "Appearance", Icons.Rounded.Palette),
    PLAYER("section_player", "Playback", Icons.Rounded.PlayCircle),
    REMOTE("section_remote", "Remote control", Icons.Rounded.SettingsRemote),
    RECORDING("section_recording", "Recording", Icons.Rounded.FiberManualRecord),
    PARENTAL("section_parental", "Parental control", Icons.Rounded.Lock),
    PROFILES("section_profiles", "Profiles", Icons.Rounded.People),
    OTHER("section_other", "Other", Icons.Rounded.MoreHoriz),
    ABOUT("section_about", "About", Icons.Rounded.Info);

    /** Looked up each time, so a language change shows at once. */
    val label: String get() = t(english)
}

/**
 * Two-pane settings: sections on the left drive the content on the right.
 */
@Composable
fun SettingsScreen(playInSettings: Boolean) {
    val graph = LocalGraph.current
    // [playInSettings] comes from AppRoot, which already has it: read here, the first frame said "off" while AppRoot had
    // stopped drawing the background, so the video showed through Settings for a moment.
    val current by graph.player.current.collectAsStateWithLifecycle()
    var videoRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val withVideo = playInSettings && current != null
    Box(
        // With the channel playing, Settings paints its own background around the picture (AppRoot leaves it see-through).
        Modifier.fillMaxSize().then(if (playInSettings) Modifier.backgroundWithHole(Tokens.Background, { videoRect.takeIf { withVideo } }) else Modifier),
    ) {
        val video: (@Composable (Modifier) -> Unit)? = if (!withVideo) null else { m ->
            io.github.libretv.libretv.ui.player.VideoSlot(io.github.libretv.libretv.data.DisplayMode.FIT, 100, m.testTag("settings_video"), onBounds = { videoRect = it })
        }
        TwoPaneSettings(video)
    }
}

/** The section the viewer had open last: Settings reopens where they left it, focus included. */
private object SettingsMemory {
    var section: Section = Section.GENERAL
}

@Composable
private fun TwoPaneSettings(video: (@Composable (Modifier) -> Unit)? = null) {
    var section by remember { mutableStateOf(SettingsMemory.section) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusSoon(first) }

    Row(Modifier.fillMaxSize().padding(horizontal = Tokens.SafeMargin, vertical = 20.dp).testTag("settings_screen"), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Column(Modifier.width(210.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(t("Settings"), style = TextStyle(color = Tokens.Text, fontSize = Tokens.TitleSize, fontWeight = FontWeight.Bold), modifier = Modifier.padding(start = 12.dp, bottom = 14.dp))
            SectionList(section, first, Modifier.weight(1f), spacing = 4.dp) { section = it; SettingsMemory.section = it }
            video?.invoke(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        }
        Box(Modifier.weight(1f).fillMaxHeight()) { SectionContent(section) }
    }
}

/** The sections; the list scrolls, so on a short screen (a TV, larger text) the last ones come into view too. */
@Composable
private fun SectionList(selectedSection: Section?, first: FocusRequester, modifier: Modifier, spacing: androidx.compose.ui.unit.Dp, onPick: (Section) -> Unit) {
    Column(
        modifier
            // Back from a section's settings, focus returns to that section, not the one beside the row it left (Left from General's settings landed on Profiles).
            .then(if (selectedSection == null) Modifier else Modifier.focusProperties { onEnter = { first.requestFocus() } }.focusGroup())
            .verticalScroll(androidx.compose.foundation.rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
            Section.entries.forEachIndexed { i, s ->
                val selected = s == selectedSection
                FocusSurface(
                    onClick = { onPick(s) },
                    // Focus lands on the section in use, so re-entering Settings keeps the viewer's place.
                    modifier = (if (s == selectedSection || (selectedSection == null && i == 0)) Modifier.focusRequester(first) else Modifier).fillMaxWidth().testTag(s.tag),
                    container = if (selected) Tokens.Selected else Color.Transparent,
                    shape = Tokens.SmallShape,
                    scale = 1.02f,
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(s.icon, contentDescription = null, tint = if (selected) Tokens.Cyan else Tokens.TextSecondary, modifier = Modifier.size(20.dp))
                        Text(s.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = if (selected) Tokens.Cyan else Tokens.Text, fontSize = Tokens.BodySize, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium))
                    }
                }
            }
    }
}

@Composable
private fun SectionContent(section: Section) {
            when (section) {
                Section.GENERAL -> GeneralSection()
                Section.PLAYLISTS -> PlaylistsSection()
                Section.GUIDE -> GuideSection()
                Section.APPEARANCE -> AppearanceSection()
                Section.PLAYER -> PlayerSection()
                Section.REMOTE -> RemoteSection()
                Section.RECORDING -> RecordingSection()
                Section.PARENTAL -> ParentalSection()
                Section.PROFILES -> ProfilesSection()
                Section.OTHER -> OtherSection()
                Section.ABOUT -> AboutSection()
            }
}

/**
 * Household profiles (off by default): each person's own favourites, recent channels, Continue watching, My list and
 * teams; a kids profile sees only the groups chosen for it, and leaving it needs the PIN.
 */
@Composable
private fun ProfilesSection() {
    val graph = LocalGraph.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by graph.settings.settings.collectAsStateWithLifecycle(graph.settings.latest)
    val profiles by graph.profiles.observe().collectAsStateWithLifecycle(emptyList())
    var naming by remember { mutableStateOf<Boolean?>(null) } // a new profile: true = for kids
    var acting by remember { mutableStateOf<io.github.libretv.libretv.data.db.ProfileEntity?>(null) }
    var renaming by remember { mutableStateOf<io.github.libretv.libretv.data.db.ProfileEntity?>(null) }
    var choosing by remember { mutableStateOf<io.github.libretv.libretv.data.db.ProfileEntity?>(null) }
    SectionColumn {
        Heading(t("Profiles"))
        ToggleRow(t("Profiles"), settings.profiles, {
            scope.launch { if (settings.profiles) graph.profiles.disable() else graph.profiles.enable(t("Me")) }
        }, tag = "setting_profiles")
        Caption(t("Everyone who watches gets their own favourites, recent channels, Continue watching, My list and teams; LibreTV asks who's watching when it starts. A kids profile shows only the groups you choose, and leaving it needs the PIN."))
        if (settings.profiles) {
            profiles.forEach { p ->
                val note = listOfNotNull(t("Kids").takeIf { p.kids }, t("Watching").takeIf { p.id == settings.activeProfileId }).joinToString(" · ")
                ValueRow(p.name, note, "setting_profile_${p.id}") { acting = p }
            }
            ActionButton(t("Add profile"), { naming = false }, tag = "setting_add_profile")
            ActionButton(t("Add kids profile"), {
                if (settings.pinHash == null) android.widget.Toast.makeText(context, t("Set a PIN first: Settings → Parental control"), android.widget.Toast.LENGTH_LONG).show()
                else naming = true
            }, tag = "setting_add_kids_profile")
        }
    }
    naming?.let { kids ->
        io.github.libretv.libretv.ui.organise.TextInputDialog(if (kids) t("Add kids profile") else t("Add profile"), t("Name"), "", onSave = { name ->
            naming = null
            scope.launch {
                val id = graph.profiles.add(name.trim().ifEmpty { t("Profile") }, kids, emptySet())
                if (kids) choosing = graph.db.profiles().get(id)
            }
        }, onCancel = { naming = null }, tag = "profile_name_dialog")
    }
    renaming?.let { p ->
        io.github.libretv.libretv.ui.organise.TextInputDialog(t("Rename profile"), t("Name"), p.name, onSave = { name ->
            renaming = null
            scope.launch { graph.profiles.rename(p.id, name.trim().ifEmpty { p.name }) }
        }, onCancel = { renaming = null }, tag = "profile_name_dialog")
    }
    acting?.let { p ->
        val watching = p.id == settings.activeProfileId
        io.github.libretv.libretv.ui.player.ChoiceDialog(
            p.name,
            buildList {
                if (!watching) add(io.github.libretv.libretv.ui.player.Choice(t("Watch as this profile"), false) { acting = null; graph.appScope.launch { io.github.libretv.libretv.ui.profiles.switchProfile(graph, p) } })
                add(io.github.libretv.libretv.ui.player.Choice(t("Rename"), false) { acting = null; renaming = p })
                if (p.kids) add(io.github.libretv.libretv.ui.player.Choice(t("Choose groups"), false) { acting = null; choosing = p })
                if (!watching) add(io.github.libretv.libretv.ui.player.Choice(t("Delete"), false) { acting = null; scope.launch { graph.profiles.delete(p.id) } })
            },
            tag = "profile_menu", onDismiss = { acting = null },
        )
    }
    choosing?.let { p -> KidsGroupsDialog(p, onDone = { choosing = null }) }
}

/** Choose countries: the groups of the countries left out are hidden (and shown again when picked); groups with no country stay. */
// False positive: sorted() below is on a Map's keys, not a Flow.
@SuppressLint("FlowOperatorInvokedInComposition")
@Composable
private fun CountriesDialog(playlistId: Long, countries: Map<String, List<String>>, onDone: () -> Unit) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val groups by produceState(emptyList<io.github.libretv.libretv.data.db.GroupRow>(), playlistId) { value = graph.channels.allGroups(playlistId).first() }
    var picked by remember(groups) { mutableStateOf(countries.filterValues { names -> groups.any { it.name in names && !it.hidden } }.keys) }
    io.github.libretv.libretv.ui.player.ChoiceDialog(
        t("Choose countries"),
        listOf(io.github.libretv.libretv.ui.player.Choice(tf("Done (%d chosen)", picked.size), false) {
            scope.launch {
                countries.forEach { (country, names) -> graph.channels.setGroupsHidden(playlistId, names, hidden = country !in picked) }
                onDone()
            }
        }) + countries.keys.sorted().map { c ->
            io.github.libretv.libretv.ui.player.Choice(tf("%s · %d groups", c, countries.getValue(c).size), c in picked) { picked = if (c in picked) picked - c else picked + c }
        },
        message = t("The groups of the countries you leave out are hidden. Groups without a country stay as they are."),
        tag = "countries_dialog", onDismiss = onDone,
    )
}

/** A kids profile's groups, from every playlist that is on: OK adds or removes one, Done keeps them. */
// False positive: the maps below are on Lists/Maps, not Flows.
@SuppressLint("FlowOperatorInvokedInComposition")
@Composable
private fun KidsGroupsDialog(profile: io.github.libretv.libretv.data.db.ProfileEntity, onDone: () -> Unit) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    var picked by remember(profile.id) { mutableStateOf(io.github.libretv.libretv.data.Profiles.decode(profile.allowed)) }
    val groups by produceState(emptyList<Pair<String, String>>()) {
        val playlists = graph.playlists.playlists.first().filter { it.enabled }
        value = playlists.flatMap { pl ->
            graph.db.profiles().groups(pl.id).map { g -> io.github.libretv.libretv.data.Profiles.groupKey(pl.id, g) to if (playlists.size > 1) "${pl.name} · $g" else g }
        }
    }
    io.github.libretv.libretv.ui.player.ChoiceDialog(
        tf("Groups for %s", profile.name),
        listOf(io.github.libretv.libretv.ui.player.Choice(tf("Done (%d chosen)", picked.size), false) {
            scope.launch { graph.profiles.setAllowed(profile.id, picked); onDone() }
        }) + groups.map { (key, label) ->
            io.github.libretv.libretv.ui.player.Choice(label, key in picked) { picked = if (key in picked) picked - key else picked + key }
        },
        empty = t("Loading channels…"), tag = "kids_groups", onDismiss = onDone,
    )
}

@Composable
internal fun SectionColumn(content: @Composable () -> Unit) {
    // Bottom room so the last row is never cut off by the screen edge.
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 48.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
}

@Composable
internal fun Caption(text: String) = Text(text, style = TextStyle(color = Tokens.TextSecondary, fontSize = Tokens.CaptionSize))

/** A setting showing its current value; OK moves to the next choice. */
@Composable
internal fun ValueRow(label: String, value: String, tag: String, onClick: () -> Unit) {
    FocusSurface(onClick = onClick, modifier = Modifier.fillMaxWidth().testTag(tag), shape = Tokens.SmallShape, scale = 1.01f) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f), style = TextStyle(color = Tokens.Text, fontSize = Tokens.BodySize))
            Text(value, style = TextStyle(color = Tokens.Cyan, fontSize = Tokens.BodySize, fontWeight = FontWeight.SemiBold))
        }
    }
}

private fun <T> List<T>.after(current: T): T = this[(indexOf(current).coerceAtLeast(0) + 1) % size]

// False positive: the map below is on I18n.LANGUAGES (a List), not a Flow.
@SuppressLint("FlowOperatorInvokedInComposition")
@Composable
private fun GeneralSection() {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val settings by graph.settings.settings.collectAsStateWithLifecycle(graph.settings.latest)
    var ua by remember(settings.defaultUserAgent) { mutableStateOf(settings.defaultUserAgent.orEmpty()) }
    var pickLanguage by remember { mutableStateOf(false) }
    fun update(transform: (AppSettings) -> AppSettings) = scope.launch { graph.settings.update(transform) }
    if (pickLanguage) {
        io.github.libretv.libretv.ui.player.ChoiceDialog(
            title = t("Language"),
            choices = listOf(io.github.libretv.libretv.ui.player.Choice(t("TV's language"), settings.language == null) { pickLanguage = false; update { it.copy(language = null) } }) +
                io.github.libretv.libretv.ui.I18n.LANGUAGES.map { (tag, name) ->
                    io.github.libretv.libretv.ui.player.Choice(name, settings.language == tag) { pickLanguage = false; update { it.copy(language = tag) } }
                },
            tag = "language_dialog",
            onDismiss = { pickLanguage = false },
        )
        return
    }
    SectionColumn {
        Heading(t("General"))
        ValueRow(t("Language"), settings.language?.let { tag -> io.github.libretv.libretv.ui.I18n.LANGUAGES.firstOrNull { it.first == tag }?.second } ?: t("TV's language"), "setting_language") { pickLanguage = true }
        ToggleRow(t("Open last channel fullscreen on start"), settings.startFullscreen, { update { it.copy(startFullscreen = !it.startFullscreen) } }, tag = "setting_start_fullscreen")
        Caption(t("When off, LibreTV starts on the TV guide; OK on a channel plays it."))
        ToggleRow(t("Show the TV guide"), settings.guideScreen, { update { it.copy(guideScreen = !it.guideScreen) } }, tag = "setting_guide_screen")
        Caption(t("When off, LibreTV opens fullscreen, Right opens the channel list and Back leaves the app."))
        ToggleRow(t("Confirm exit with a second Back"), settings.confirmExit, { update { it.copy(confirmExit = !it.confirmExit) } }, tag = "setting_confirm_exit")
        // Back from the guide back to the channel, not out of LibreTV.
        ToggleRow(t("Back in the TV guide returns to the channel"), settings.guideBackToVideo, { update { it.copy(guideBackToVideo = !it.guideBackToVideo) } }, tag = "setting_guide_back_to_video")
        Caption(t("Back then goes between the channel and the TV guide; leave LibreTV with Exit LibreTV in the options."))
        ToggleRow(t("Keep the channel playing in Settings"), settings.playInSettings, { update { it.copy(playInSettings = !it.playInSettings) } }, tag = "setting_play_in_settings")
        Caption(t("To lock Settings with a PIN: Parental control → Lock Settings too."))
        val context = androidx.compose.ui.platform.LocalContext.current
        ToggleRow(t("Start LibreTV when the TV turns on"), settings.autoStartOnBoot, {
            val turningOn = !settings.autoStartOnBoot
            update { it.copy(autoStartOnBoot = turningOn) }
            if (turningOn) AutoStart.askPermissionIfNeeded(context)
        }, tag = "setting_autostart")
        Caption(t("On Android 10 and newer, allow \"Display over other apps\" for LibreTV when asked — the TV needs it to open LibreTV at start-up."))
        TvTextField(t("Default User-Agent (optional)"), ua, { ua = it }, tag = "setting_ua", hint = t("Leave empty to use LibreTV's"))
        ActionButton(t("Save User-Agent"), { update { it.copy(defaultUserAgent = ua.trim().ifEmpty { null }) } })
        var udpProxy by remember(settings.udpProxy) { mutableStateOf(settings.udpProxy.orEmpty()) }
        TvTextField(t("UDP proxy (optional)"), udpProxy, { udpProxy = it }, tag = "setting_udp_proxy", hint = "192.168.1.1:4022")
        Caption(t("For udp:// and rtp:// multicast channels: the address of a udpxy proxy on your network."))
        ActionButton(t("Save proxy"), { update { it.copy(udpProxy = udpProxy.trim().ifEmpty { null }) } }, tag = "setting_udp_proxy_save")
    }
}

@Composable
private fun RemoteSection() {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val settings by graph.settings.settings.collectAsStateWithLifecycle(graph.settings.latest)
    SectionColumn {
        Heading(t("Remote control"))
        ValueRow(
            t("Up / Down while watching"),
            if (settings.upDownMode == UpDownMode.UP_NEXT_DOWN_OPTIONS) t("Up: next channel · Down: options") else t("Up and Down: change channel"),
            "setting_updown",
        ) {
            scope.launch {
                graph.settings.update {
                    it.copy(upDownMode = if (it.upDownMode == UpDownMode.ZAP) UpDownMode.UP_NEXT_DOWN_OPTIONS else UpDownMode.ZAP)
                }
            }
        }
        Caption(t("Menu or a long press of OK always opens the options. CH+ and CH− always change channel."))
        ToggleRow(t("Swap channel up and down"), settings.invertChannelKeys, {
            scope.launch { graph.settings.update { it.copy(invertChannelKeys = !it.invertChannelKeys) } }
        }, tag = "setting_invert_channel_keys")
        Caption(t("Up and CH+ go to the previous channel, Down and CH− to the next."))
        ToggleRow(t("Left / Right change channel"), settings.leftRightZap, {
            scope.launch { graph.settings.update { it.copy(leftRightZap = !it.leftRightZap) } }
        }, tag = "setting_left_right_zap")
        Caption(t("When on, the channel list and groups are on OK → Channels."))
        ToggleRow(t("OK opens the channel list"), settings.okOpensChannelList, {
            scope.launch { graph.settings.update { it.copy(okOpensChannelList = !it.okOpensChannelList, okShowsInfo = false) } }
        }, tag = "setting_ok_list")
        // A viewer's email: OK shows what's on, and it goes away by itself.
        ToggleRow(t("OK shows the info bar"), settings.okShowsInfo, {
            scope.launch { graph.settings.update { it.copy(okShowsInfo = !it.okShowsInfo, okOpensChannelList = false) } }
        }, tag = "setting_ok_info")
        Caption(t("Hold OK or press Menu for the player options."))
        ToggleRow(t("Loop lists"), settings.wrapLists, {
            scope.launch { graph.settings.update { it.copy(wrapLists = !it.wrapLists) } }
        }, tag = "setting_wrap_lists")
        Caption(t("Down on the last channel or TV guide row goes back to the first. The channel list and the option cards also go round the other way."))
        ToggleRow(t("Media buttons change channel"), settings.mediaButtons, {
            scope.launch { graph.settings.update { it.copy(mediaButtons = !it.mediaButtons) } }
        }, tag = "setting_media_buttons")
        Caption(t("Next and Previous on headphones, Bluetooth remotes and car steering wheels switch channels, and Play/Pause pauses."))
        ToggleRow(t("Left goes back to aired programmes"), settings.leftToArchive, {
            scope.launch { graph.settings.update { it.copy(leftToArchive = !it.leftToArchive) } }
        }, tag = "setting_left_archive")
        Caption(t("TV guide, channels with an archive: Left moves to programmes you can watch again. Hold Left for the groups."))
        val nav = LocalNavigator.current
        ActionButton(t("Option cards (show, hide, order)"), { nav.push(Screen.OptionCards) }, tag = "setting_option_cards")
        ActionButton(t("Remote buttons"), { nav.push(Screen.RemoteButtonSettings) }, tag = "setting_remote_buttons")
    }
}

/** "0 h", "+1 h", "−2 h 30 min". */
internal fun offsetLabel(minutes: Int): String {
    if (minutes == 0) return "0 h"
    val sign = if (minutes > 0) "+" else "−"
    val m = kotlin.math.abs(minutes)
    return sign + (m / 60).toString() + " h" + if (m % 60 != 0) " ${m % 60} min" else ""
}

@Composable
private fun RecordingSection() {
    val graph = LocalGraph.current
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val settings by graph.settings.settings.collectAsStateWithLifecycle(graph.settings.latest)
    val folders = remember { io.github.libretv.libretv.data.record.Recordings.folders(context) }
    val current = io.github.libretv.libretv.data.record.Recordings.folder(context, settings.recordingFolder)
    val index = folders.indexOfFirst { it.path == current.path }.coerceAtLeast(0)
    SectionColumn {
        Heading(t("Recording"))
        Caption(t("Record the channel you are watching from the options, or a programme from the TV guide (long-press OK on it). While it records, a recording uses one of your provider's connections."))
        ToggleRow(t("Allow recording"), settings.recordingAllowed, { scope.launch { graph.settings.update { it.copy(recordingAllowed = !it.recordingAllowed) } } }, tag = "setting_recording_allowed")
        Caption(t("Off: Record disappears from the player options and the TV guide, so nobody fills the storage by mistake. Recordings already made or booked stay."))
        val free = android.text.format.Formatter.formatShortFileSize(context, io.github.libretv.libretv.data.record.Recordings.freeBytes(current))
        ValueRow(
            t("Save recordings to"),
            (if (index == 0) t("This device") else t("USB drive or memory card")) + "  ·  " + tf("%s free", free),
            "setting_recording_folder",
        ) {
            if (folders.size > 1) {
                val next = folders[(index + 1) % folders.size]
                scope.launch { graph.settings.update { it.copy(recordingFolder = next.path) } }
            }
        }
        if (folders.size == 1) Caption(t("Plug in a USB drive to record onto it."))
        ValueRow(t("Start recordings early"), tf("%d min", settings.recordEarlyMin), "setting_record_early") {
            scope.launch { graph.settings.update { it.copy(recordEarlyMin = listOf(0, 1, 2, 5, 10, 15).after(it.recordEarlyMin)) } }
        }
        ValueRow(t("End recordings late"), tf("%d min", settings.recordLateMin), "setting_record_late") {
            scope.launch { graph.settings.update { it.copy(recordLateMin = listOf(0, 2, 5, 10, 15, 30, 60).after(it.recordLateMin)) } }
        }
        Caption(t("Guides are often a few minutes off: a programme recorded from the TV guide starts this much earlier and ends this much later."))
        ToggleRow(t("Download films and episodes"), settings.downloads, { scope.launch { graph.settings.update { it.copy(downloads = !it.downloads) } } }, tag = "setting_downloads")
        Caption(t("A Download button on films, and hold OK on an episode. Downloads are kept, played and deleted with the recordings; while one downloads it uses one of your provider's connections."))
        ActionButton(t("Open recordings"), { nav.push(Screen.Recordings) }, tag = "setting_open_recordings")
    }
}

private enum class PinStep { NEW, CONFIRM, CHECK_THEN_NEW, CHECK_THEN_OFF }

@Composable
private fun ParentalSection() {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val settings by graph.settings.settings.collectAsStateWithLifecycle(graph.settings.latest)
    var step by remember { mutableStateOf<PinStep?>(null) }
    var firstPin by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<String?>(null) }
    var settingWord by remember { mutableStateOf(false) }
    if (settingWord) {
        io.github.libretv.libretv.ui.organise.TextInputDialog(t("Recovery word"), t("A word only grown-ups know (empty: none)"), "", onSave = { word ->
            settingWord = false
            scope.launch { graph.settings.update { it.copy(pinRecoveryHash = word.takeIf(String::isNotBlank)?.let(Parental::recoveryHash)) } }
            note = if (word.isBlank()) t("Recovery word removed") else t("Recovery word saved")
        }, onCancel = { settingWord = false }, tag = "pin_recovery_dialog")
        return
    }
    SectionColumn {
        Heading(t("Parental control"))
        Caption(t("A 4-digit PIN locks the channels and groups you choose. Long-press OK on a channel (or in a group) and pick Lock. Locked channels ask for the PIN before they play."))
        Caption(t("The same PIN can lock Settings too, so nobody changes them without it (Lock Settings too, once a PIN is set)."))
        if (settings.pinHash == null) {
            ActionButton(t("Set a PIN"), { note = null; step = PinStep.NEW }, tag = "setting_pin_set")
        } else {
            Caption(tf("Locked: %1\$d channels, %2\$d groups", settings.lockedChannels.size, settings.lockedGroups.size))
            ToggleRow(t("Lock Settings too"), settings.lockSettings, {
                scope.launch { graph.settings.update { it.copy(lockSettings = !it.lockSettings) } }
            }, tag = "setting_lock_settings")
            ValueRow(
                t("Stay unlocked"),
                when (settings.unlockMinutes) {
                    0 -> t("Until you leave LibreTV")
                    io.github.libretv.libretv.data.UNLOCK_EVERY_TIME -> t("Ask every time")
                    else -> tf("%d min", settings.unlockMinutes)
                },
                "setting_unlock_minutes",
            ) {
                scope.launch { graph.settings.update { it.copy(unlockMinutes = listOf(0, io.github.libretv.libretv.data.UNLOCK_EVERY_TIME, 10, 30, 60, 120).after(it.unlockMinutes)) } }
            }
            ValueRow(
                t("Close the PIN screen after"),
                when (val sec = settings.pinTimeoutSec) { 0 -> t("Off"); in 1..59 -> tf("%d s", sec); else -> tf("%d min", sec / 60) },
                "setting_pin_timeout",
            ) {
                scope.launch { graph.settings.update { it.copy(pinTimeoutSec = listOf(0, 30, 60, 120).after(it.pinTimeoutSec)) } }
            }
            ToggleRow(t("Pause the PIN after 5 wrong tries"), settings.pinLockout, { scope.launch { graph.settings.update { it.copy(pinLockout = !it.pinLockout) } } }, tag = "setting_pin_lockout")
            ActionButton(t("Change PIN"), { note = null; step = PinStep.CHECK_THEN_NEW }, tag = "setting_pin_change")
            ValueRow(t("Recovery word"), if (settings.pinRecoveryHash != null) t("Set") else t("None"), "setting_pin_recovery") { settingWord = true }
            Caption(t("If the PIN is forgotten, the PIN pad's Forgot PIN? takes this word instead: it opens the lock and removes the PIN, to choose a new one."))
            ActionButton(t("Turn off parental control"), { note = null; step = PinStep.CHECK_THEN_OFF }, tag = "setting_pin_off", danger = true)
        }
        note?.let { Caption(it) }
    }
    when (step) {
        PinStep.NEW -> PinDialog(t("Choose a 4-digit PIN"), onPin = { pin -> firstPin = pin; step = PinStep.CONFIRM; true }, onCancel = { step = null })
        PinStep.CONFIRM -> PinDialog(t("Enter the same PIN again"), onPin = { pin ->
            if (pin == firstPin) {
                scope.launch { graph.settings.update { it.copy(pinHash = Parental.hash(pin)) } }
                graph.player.unlock()
                note = t("PIN saved")
            } else {
                note = t("The PINs didn't match. Try again.")
            }
            step = null
            true
        }, onCancel = { step = null })
        PinStep.CHECK_THEN_NEW, PinStep.CHECK_THEN_OFF -> PinDialog(t("Enter the current PIN"), onPin = { pin ->
            Parental.matches(settings, pin).also { ok ->
                if (!ok) return@also
                // Re-store a legacy unsalted hash salted (the CHECK_THEN_OFF path clears it anyway).
                Parental.migratedPinHash(settings, pin)?.let { salted ->
                    scope.launch { graph.settings.update { it.copy(pinHash = salted) } }
                }
                if (step == PinStep.CHECK_THEN_NEW) {
                    step = PinStep.NEW
                } else {
                    scope.launch { graph.settings.update { it.copy(pinHash = null, pinRecoveryHash = null, lockedChannels = emptySet(), lockedGroups = emptySet(), lockSettings = false) } }
                    note = t("Parental control is off")
                    step = null
                }
            }
        }, onCancel = { step = null })
        null -> Unit
    }
}

@Composable
internal fun Heading(text: String) = Text(text, style = TextStyle(color = Tokens.Cyan, fontSize = Tokens.HeadingSize, fontWeight = FontWeight.SemiBold))

@Composable
private fun PlaylistsSection() {
    val graph = LocalGraph.current
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val playlists by graph.playlists.playlists.collectAsStateWithLifecycle(emptyList())
    val settings by graph.settings.settings.collectAsStateWithLifecycle(graph.settings.latest)
    var confirm by remember { mutableStateOf<PlaylistEntity?>(null) }

    val pending = confirm
    if (pending != null) {
        val first = remember { FocusRequester() }
        LaunchedEffect(Unit) { focusSoon(first) }
        Column(Modifier.fillMaxWidth().background(Tokens.Surface, Tokens.Shape).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tf("Delete “%s”?", pending.name), style = TextStyle(color = Tokens.Text, fontSize = Tokens.HeadingSize, fontWeight = FontWeight.SemiBold))
            Caption(t("Its channels, favorites and history on this device are removed."))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ActionButton(t("Delete"), {
                    confirm = null
                    // On the app's scope: leaving Settings right away must not stop a delete halfway.
                    graph.appScope.launch {
                        graph.player.stop()
                        graph.playlists.delete(pending.id)
                        val remaining = graph.db.playlists().all()
                        if (remaining.isEmpty()) {
                            graph.settings.update { it.copy(activePlaylistId = null, lastChannelKey = null, lastGroup = null) }
                            nav.replaceAll(Screen.Welcome)
                        } else if (settings.activePlaylistId == pending.id) {
                            graph.settings.update { it.copy(activePlaylistId = (remaining.firstOrNull { p -> p.enabled } ?: remaining.first()).id, lastChannelKey = null, lastGroup = null) }
                        }
                    }
                }, Modifier.focusRequester(first), primary = true, tag = "confirm_delete")
                ActionButton(t("Cancel"), { confirm = null })
            }
        }
        return
    }

    SectionColumn {
        Heading(t("Playlists"))
        ToggleRow(t("Tidier channel names"), settings.plainChannelNames, {
            val on = !settings.plainChannelNames
            scope.launch { graph.settings.update { it.copy(plainChannelNames = on) }; graph.playlists.applyPlainNames(on) }
        }, tag = "setting_plain_names")
        Caption(t("Styled letters such as ⓋⒾⓅ or ᴿᴬᵂ become plain, symbols go, and rows like \"##### UK SPORTS #####\" that only separate the list are hidden."))
        ToggleRow(t("Match guides more loosely"), settings.looseGuideMatch, {
            val on = !settings.looseGuideMatch
            scope.launch { graph.settings.update { it.copy(looseGuideMatch = on) }; graph.playlists.relinkGuides(on, settings.guideIdOnly) }
        }, tag = "setting_loose_guide")
        Caption(t("More channels find their guide: \"&\" counts as \"and\", long names one letter apart match, and a channel without a guide takes its other copy's. Hold OK on a channel → Assign guide to fix one."))
        ToggleRow(t("Match guides by channel id only"), settings.guideIdOnly, {
            val on = !settings.guideIdOnly
            scope.launch { graph.settings.update { it.copy(guideIdOnly = on) }; graph.playlists.relinkGuides(settings.looseGuideMatch, on) }
        }, tag = "setting_guide_id_only")
        Caption(t("For a guide made for your list: a channel gets a guide only when its tvg-id is the guide's channel id, never by its name."))
        // Favorites: their own sort, and numbers 1, 2, 3… for the remote's number keys.
        ValueRow(t("Sort favorites"), settings.favoritesSort.label, "setting_favorites_sort") {
            scope.launch { graph.settings.update { it.copy(favoritesSort = listOf(ChannelSort.MANUAL, ChannelSort.NAME, ChannelSort.NUMBER).after(it.favoritesSort)) } }
        }
        ToggleRow(t("Number favorites 1, 2, 3…"), settings.numberFavorites, { scope.launch { graph.settings.update { it.copy(numberFavorites = !it.numberFavorites) } } }, tag = "setting_number_favorites")
        Caption(t("In Favorites the list counts from 1, and the number keys pick from it."))
        ToggleRow(t("Number every group 1, 2, 3…"), settings.numberEachGroup, { scope.launch { graph.settings.update { it.copy(numberEachGroup = !it.numberEachGroup) } } }, tag = "setting_number_each_group")
        Caption(t("Each group counts its channels from 1, and the number keys pick from the group you are in. All channels keeps the playlist's numbers."))
        ValueRow(t("Sort channels"), settings.channelSort.label, "setting_channel_sort") {
            scope.launch { graph.settings.update { it.copy(channelSort = ChannelSort.entries.after(it.channelSort)) } }
        }
        ValueRow(t("Open a playlist on"), settings.openPlaylistOn.label, "setting_open_on") {
            scope.launch { graph.settings.update { it.copy(openPlaylistOn = OpenOn.entries.after(it.openPlaylistOn)) } }
        }
        ValueRow(t("Update playlists"), settings.playlistUpdate.label, "setting_playlist_update") {
            scope.launch { graph.settings.update { it.copy(playlistUpdate = io.github.libretv.libretv.data.PlaylistUpdate.entries.after(it.playlistUpdate)) } }
        }
        ToggleRow(t("Don't load hidden groups"), settings.skipHiddenGroups, {
            scope.launch {
                graph.settings.update { it.copy(skipHiddenGroups = !it.skipHiddenGroups) }
                graph.appScope.launch { graph.playlists.syncAll() } // the change shows after a reload
            }
        }, tag = "setting_skip_hidden")
        ToggleRow(t("Give a channel's repeats one number"), settings.oneNumberForRepeats, { scope.launch { graph.settings.update { it.copy(oneNumberForRepeats = !it.oneNumberForRepeats) } } }, tag = "setting_one_number_repeats")
        ToggleRow(t("Update a playlist when switching to it"), settings.updateOnSwitch, { scope.launch { graph.settings.update { it.copy(updateOnSwitch = !it.updateOnSwitch) } } }, tag = "setting_update_on_switch")
        Caption(t("Hidden groups are left out when a playlist loads, guide included: much faster with very big playlists. Showing a group again reloads the playlist."))
        // The same player model the Live screen uses: switching here plays the new playlist there.
        val player: io.github.libretv.libretv.ui.player.PlayerViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = io.github.libretv.libretv.ui.player.PlayerViewModel.factory(graph))
        playlists.forEachIndexed { i, p ->
            // Keyed: after Move up / down the focused button travels with its playlist.
            androidx.compose.runtime.key(p.id) {
                PlaylistCard(i, p, active = p.id == settings.activePlaylistId, movable = playlists.size > 1, onDelete = { confirm = p }, onUse = { player.switchPlaylist(p.id); nav.replaceAll(Screen.Player) })
            }
        }
        if (playlists.any { !it.enabled }) Caption(t("A playlist that is off keeps its channels but is not updated, not offered when switching and not used as a backup."))
        if (playlists.size > 1) {
            var updatingAll by remember { mutableStateOf(false) }
            ActionButton(if (updatingAll) t("Updating…") else t("Update all playlists"), {
                if (!updatingAll) {
                    updatingAll = true
                    graph.appScope.launch { graph.playlists.syncAll(); updatingAll = false }
                }
            }, tag = "playlist_update_all")
        }
        Caption(t("Add another playlist"))
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ActionButton(t("M3U link"), { nav.push(Screen.AddPlaylist(PlaylistType.M3U_URL)) })
            ActionButton(t("Xtream Codes"), { nav.push(Screen.AddPlaylist(PlaylistType.XTREAM)) })
            ActionButton(t("Stalker portal"), { nav.push(Screen.AddPlaylist(PlaylistType.STALKER)) }, tag = "add_stalker")
            ActionButton(t("Local file"), { nav.push(Screen.AddPlaylist(PlaylistType.M3U_FILE)) })
        }
    }
}

@Composable
private fun PlaylistCard(index: Int, p: PlaylistEntity, active: Boolean, movable: Boolean, onDelete: () -> Unit, onUse: () -> Unit) {
    val graph = LocalGraph.current
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    var channels by remember(p.id) { mutableStateOf<Int?>(null) }
    var account by remember(p.id) { mutableStateOf<XtreamAccount?>(null) }
    var syncing by remember(p.id) { mutableStateOf(false) }
    var namesEditor by remember(p.id) { mutableStateOf(false) }
    // Choose countries: offered when the groups name two countries or more.
    var choosingCountries by remember { mutableStateOf(false) }
    val countries by produceState(emptyMap<String, List<String>>(), p.id, p.lastSyncAt) {
        value = graph.channels.allGroups(p.id).first().mapNotNull { g -> io.github.libretv.libretv.core.match.GroupCountry.of(g.name)?.let { it to g.name } }
            .groupBy({ it.first }, { it.second })
    }
    if (choosingCountries) CountriesDialog(p.id, countries) { choosingCountries = false }
    // What to load: only accounts with films and series offer it.
    var loadChoices by remember { mutableStateOf(false) }
    val hasLibrary = remember(p) { runCatching { io.github.libretv.libretv.data.LibraryRepository.libraryCreds(p) }.getOrNull() != null }
    fun setLoad(live: Boolean = p.loadLive, movies: Boolean = p.loadMovies, series: Boolean = p.loadSeries) = graph.appScope.launch {
        graph.playlists.setLoad(p.id, live, movies, series)
        graph.playlists.sync(p.id).collect { }
    }
    var prefixes by remember(p.id, p.namePrefixes) { mutableStateOf(p.namePrefixes.orEmpty()) }
    var suffixes by remember(p.id, p.nameSuffixes) { mutableStateOf(p.nameSuffixes.orEmpty()) }
    LaunchedEffect(p.id, p.lastSyncAt) {
        channels = graph.playlists.channelCount(p.id)
        if (p.type == PlaylistType.XTREAM) account = graph.playlists.xtreamAccount(p.id)
    }
    val typeIcon = when (p.type) {
        PlaylistType.M3U_URL -> Icons.Rounded.Link
        PlaylistType.M3U_FILE -> Icons.Rounded.FolderOpen
        PlaylistType.XTREAM -> Icons.Rounded.Dns
        PlaylistType.STALKER -> Icons.Rounded.Router
    }
    Column(
        Modifier.fillMaxWidth()
            .background(if (active) Tokens.Selected else Tokens.Surface, Tokens.Shape)
            .then(if (active) Modifier.border(1.dp, Tokens.Cyan.copy(alpha = 0.45f), Tokens.Shape) else Modifier)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(44.dp).background(Tokens.BrandGradient, CircleShape), contentAlignment = Alignment.Center) {
                Icon(typeIcon, contentDescription = null, tint = Tokens.Text, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = Tokens.Text, fontSize = Tokens.HeadingSize, fontWeight = FontWeight.SemiBold))
                    if (active) Text(t("Active"), style = TextStyle(color = Tokens.Background, fontSize = Tokens.CaptionSize, fontWeight = FontWeight.Bold), modifier = Modifier.background(Tokens.Cyan, Tokens.PillShape).padding(horizontal = 10.dp, vertical = 2.dp))
                    if (!p.enabled) Text(t("Off"), style = TextStyle(color = Tokens.Text, fontSize = Tokens.CaptionSize, fontWeight = FontWeight.Bold), modifier = Modifier.background(Tokens.TextSecondary.copy(alpha = 0.35f), Tokens.PillShape).padding(horizontal = 10.dp, vertical = 2.dp).testTag("playlist_off_$index"))
                }
                Text(
                    when (p.type) {
                        PlaylistType.M3U_URL -> t("M3U link")
                        PlaylistType.M3U_FILE -> t("Local file")
                        PlaylistType.XTREAM -> t("Xtream Codes")
                        PlaylistType.STALKER -> t("Stalker portal")
                    },
                    style = TextStyle(color = Tokens.TextSecondary, fontSize = Tokens.CaptionSize),
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            channels?.let { InfoChip(Icons.Rounded.LiveTv, "$it") }
            p.lastSyncAt?.let { InfoChip(Icons.Rounded.Sync, DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))) }
            account?.let { a ->
                a.status?.let { InfoChip(Icons.Rounded.VerifiedUser, it, if (it.equals("Active", ignoreCase = true)) Tokens.Cyan else Tokens.Danger) }
                a.expiresAtMs?.let { exp ->
                    val days = ((exp - System.currentTimeMillis()) / 86_400_000L).coerceAtLeast(0)
                    InfoChip(Icons.Rounded.Event, tf("Expires %s", DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(exp))) + "  ·  $days d", if (days < 7) Tokens.Danger else Tokens.TextSecondary)
                }
                a.maxConnections?.let { InfoChip(Icons.Rounded.Devices, "${a.activeConnections ?: 0}/$it") }
            }
        }
        p.lastError?.let { Text(it, style = TextStyle(color = Tokens.Danger, fontSize = Tokens.CaptionSize)) }
        if (namesEditor) {
            Caption(t("Remove these from the start and end of channel names, separated by commas — for example \"UK:, IN |\" and \"| FHD, HEVC\"."))
            TvTextField(t("Prefixes to remove"), prefixes, { prefixes = it }, tag = "names_prefixes_$index")
            TvTextField(t("Suffixes to remove"), suffixes, { suffixes = it }, tag = "names_suffixes_$index")
            ActionButton(t("Apply"), {
                namesEditor = false
                scope.launch { graph.playlists.setNameEditor(p.id, prefixes, suffixes) }
            }, primary = true, tag = "names_apply_$index")
        }
        if (loadChoices && hasLibrary) {
            Caption(t("Turn off what you don't watch from this account: it loads faster and uses less storage. The playlist updates now."))
            ToggleRow(t("Live TV"), p.loadLive, { setLoad(live = !p.loadLive) }, tag = "playlist_load_live_$index")
            ToggleRow(t("Movies"), p.loadMovies, { setLoad(movies = !p.loadMovies) }, tag = "playlist_load_movies_$index")
            ToggleRow(t("Series"), p.loadSeries, { setLoad(series = !p.loadSeries) }, tag = "playlist_load_series_$index")
        }
        // Wraps onto a second line when the buttons do not fit (long translations, narrow screens).
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!active && p.enabled) ActionButton(t("Use this playlist"), onUse, primary = true, tag = "playlist_use_$index", icon = Icons.Rounded.PlayArrow)
            ActionButton(if (syncing) t("Updating…") else t("Update now"), icon = Icons.Rounded.Refresh, onClick = {
                if (!syncing) {
                    syncing = true
                    graph.appScope.launch {
                        graph.playlists.sync(p.id).collect { }
                        syncing = false
                    }
                }
            }, tag = "playlist_refresh_$index")
            ActionButton(t("Edit"), { nav.push(Screen.AddPlaylist(p.type, editId = p.id)) }, tag = "playlist_edit_$index", icon = Icons.Rounded.Edit)
            ActionButton(t("Names editor"), { namesEditor = !namesEditor }, tag = "playlist_names_$index", icon = Icons.Rounded.TextFields)
            if (hasLibrary) ActionButton(t("What to load"), { loadChoices = !loadChoices }, tag = "playlist_load_$index", icon = Icons.Rounded.Tune)
            if (countries.size > 1) ActionButton(t("Choose countries"), { choosingCountries = true }, tag = "playlist_countries_$index", icon = Icons.Rounded.Public)
            if (!active) ActionButton(if (p.enabled) t("Turn off") else t("Turn on"), { scope.launch { graph.playlists.setEnabled(p.id, !p.enabled) } }, tag = "playlist_enabled_$index", icon = Icons.Rounded.PowerSettingsNew)
            if (movable) {
                // Always shown (a no-op at the ends) so the focused button never vanishes on TV.
                ActionButton(t("Move up"), { scope.launch { graph.playlists.move(p.id, up = true) } }, tag = "playlist_up_$index", icon = Icons.Rounded.ArrowUpward)
                ActionButton(t("Move down"), { scope.launch { graph.playlists.move(p.id, up = false) } }, tag = "playlist_down_$index", icon = Icons.Rounded.ArrowDownward)
            }
            ActionButton(t("Delete"), onDelete, tag = "playlist_delete_$index", icon = Icons.Rounded.Delete, danger = true)
        }
    }
}

@Composable
private fun GuideSection() {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val sources by graph.playlists.epgSources.collectAsStateWithLifecycle(emptyList())
    val settings by graph.settings.settings.collectAsStateWithLifecycle(graph.settings.latest)
    var url by remember { mutableStateOf("") }
    // The update runs app-wide: coming back to Settings shows it going on instead of offering another.
    val guide by graph.playlists.guideProgress.collectAsStateWithLifecycle()
    val updating = guide != null
    var unguided by remember { mutableStateOf<List<io.github.libretv.libretv.data.db.ChannelEntity>?>(null) }
    var assigning by remember { mutableStateOf<io.github.libretv.libretv.data.db.ChannelEntity?>(null) }
    assigning?.let { ch ->
        io.github.libretv.libretv.ui.organise.AssignGuideDialog(ch, onDismiss = { assigning = null }) {
            assigning = null
            scope.launch { unguided = graph.db.channels().withoutGuide(ch.playlistId) }
        }
        return
    }
    val manualSources = sources.count { it.origin == EpgOrigin.MANUAL }
    SectionColumn {
        Heading(t("TV guide sources"))
        Caption(t("The guide from your playlist is added automatically. Add more XMLTV links (plain, .gz or .xz) to fill gaps."))
        sources.forEach { s ->
            Column(Modifier.fillMaxWidth().background(Tokens.Surface, Tokens.Shape).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    s.name + (if (s.origin == EpgOrigin.AUTO) "  (from playlist)" else "") + if (!s.enabled) "  · " + t("Off") else "",
                    style = TextStyle(color = if (s.enabled) Tokens.Text else Tokens.TextSecondary, fontSize = Tokens.BodySize, fontWeight = FontWeight.Medium),
                )
                Text(XtreamUrls.redact(s.url), maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = Tokens.TextSecondary, fontSize = Tokens.CaptionSize))
                Caption(s.lastSyncAt?.let { tf("Updated %s", DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it))) } ?: t("Not updated yet"))
                s.lastError?.let { Text(t(it), style = TextStyle(color = Tokens.Danger, fontSize = Tokens.CaptionSize)) } // known errors are translated
                var renaming by remember(s.id) { mutableStateOf(false) }
                var newName by remember(s.id, s.name) { mutableStateOf(s.name) }
                if (renaming) {
                    TvTextField(t("Source name"), newName, { newName = it }, tag = "epg_name_${s.id}")
                    ActionButton(t("Save name"), { renaming = false; scope.launch { graph.playlists.renameEpgSource(s.id, newName) } }, tag = "epg_name_save_${s.id}")
                }
                // A guide in the wrong time zone: move all its programmes by an hour at a time.
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tf("Time offset: %s", offsetLabel(s.timeOffsetMin)), style = TextStyle(color = Tokens.Text, fontSize = Tokens.CaptionSize), modifier = Modifier.testTag("epg_offset_${s.id}"))
                    ActionButton("−1 h", { scope.launch { graph.channels.setEpgOffset(s.id, s.timeOffsetMin - 60) } }, tag = "epg_offset_minus_${s.id}")
                    ActionButton("+1 h", { scope.launch { graph.channels.setEpgOffset(s.id, s.timeOffsetMin + 60) } }, tag = "epg_offset_plus_${s.id}")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!renaming) ActionButton(t("Rename"), { renaming = true }, tag = "epg_rename_${s.id}")
                    // the playlist's own guide can step aside for one the viewer added.
                    ActionButton(if (s.enabled) t("Turn off") else t("Turn on"), {
                        scope.launch { graph.playlists.setEpgSourceEnabled(s.id, !s.enabled, settings.looseGuideMatch, settings.guideIdOnly) }
                    }, tag = "epg_enabled_${s.id}")
                    if (s.origin == EpgOrigin.MANUAL) ActionButton(t("Remove"), { scope.launch { graph.playlists.deleteEpgSource(s.id) } })
                    if (s.origin == EpgOrigin.MANUAL && manualSources > 1) {
                        ActionButton(t("Move up"), { scope.launch { graph.playlists.moveEpgSource(s.id, up = true) } }, tag = "epg_up_${s.id}")
                        ActionButton(t("Move down"), { scope.launch { graph.playlists.moveEpgSource(s.id, up = false) } }, tag = "epg_down_${s.id}")
                    }
                }
            }
        }
        TvTextField(t("Add a guide link"), url, { url = it }, tag = "epg_url", hint = "http://…/guide.xml.gz")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ActionButton(t("Add"), {
                if (url.startsWith("http")) scope.launch { graph.playlists.addEpgSource(url); url = "" }
            }, tag = "epg_add")
            ActionButton(guide?.let { g -> g.percent?.let { tf("Updating guide… %d%%", it) } ?: tf("Updating guide… %d programmes", g.programmes) } ?: t("Update guide now"), {
                val pid = settings.activePlaylistId ?: return@ActionButton
                if (!updating) graph.appScope.launch { runCatching { graph.playlists.refreshGuide(pid) } }
            }, primary = true, tag = "epg_refresh")
        }
        if (manualSources > 1) Caption(t("When two guide links have the same channel, the higher one wins (from the next guide update)."))
        settings.activePlaylistId?.let { pid ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ActionButton(if (unguided == null) t("Channels without a guide") else t("Hide the list"), {
                    scope.launch { unguided = if (unguided == null) graph.db.channels().withoutGuide(pid) else null }
                }, tag = "epg_unguided")
                ActionButton(t("Clear guide data"), {
                    if (!updating) graph.appScope.launch { runCatching { graph.playlists.clearGuide(pid) } }
                }, tag = "epg_clear")
            }
            Caption(t("Clear guide data removes every programme and loads the guide again: it helps when the guide shows old or wrong programmes."))
            unguided?.let { list ->
                Caption(if (list.isEmpty()) t("Every channel has a guide.") else tf("%d channels have no guide. OK picks one by hand.", list.size))
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // shortcut: the first 300 only, so a huge unmatched playlist can't freeze Settings; a paged list if anyone needs more.
                    list.take(300).forEach { ch -> ActionButton(ch.name, { assigning = ch }, tag = "unguided_${ch.id}") }
                }
            }
        }
        Heading(t("Updates"))
        val context = androidx.compose.ui.platform.LocalContext.current
        ValueRow(t("Keep past programmes for"), if (settings.epgPastDays == 1) "1 day" else "${settings.epgPastDays} days", "setting_epg_past_days") {
            scope.launch { graph.settings.update { it.copy(epgPastDays = listOf(1, 2, 3, 7).after(it.epgPastDays)) } }
        }
        ToggleRow(t("Programme descriptions"), settings.guideDescriptions, { scope.launch { graph.settings.update { it.copy(guideDescriptions = !it.guideDescriptions) } } }, tag = "setting_guide_descriptions")
        Caption(t("Off keeps only programme titles: the guide loads faster and takes less space. Applies at the next guide update."))
        ValueRow(t("Reminders come before the start"), tf("%d min", settings.reminderLeadMinutes), "setting_reminder_lead") {
            scope.launch { graph.settings.update { it.copy(reminderLeadMinutes = listOf(1, 2, 5, 10, 15).after(it.reminderLeadMinutes)) } }
        }
        // My reminders: the ones still to come; OK cancels one.
        val upcoming = io.github.libretv.libretv.data.Reminders.all(settings).filter { it.startMs > System.currentTimeMillis() }
        if (upcoming.isNotEmpty()) {
            Caption(t("Your reminders (OK cancels one):"))
            val timeFormat = android.text.format.DateFormat.getTimeFormat(context)
            val dateFormat = android.text.format.DateFormat.getMediumDateFormat(context)
            upcoming.forEach { r ->
                val day = java.util.Date(r.startMs)
                ActionButton("${dateFormat.format(day)} ${timeFormat.format(day)}  ·  ${r.channelName}  ·  ${r.title}", {
                    scope.launch { io.github.libretv.libretv.data.Reminders.cancel(context, graph.settings, r) }
                }, tag = "reminder_row_${r.startMs}")
            }
        }
        ToggleRow(t("Update the guide when LibreTV starts"), settings.updateOnStart, { scope.launch { graph.settings.update { it.copy(updateOnStart = !it.updateOnStart) } } }, tag = "setting_update_on_start")
        ValueRow(t("Update the guide every"), tf("%d hours", settings.updateIntervalHours), "setting_update_interval") {
            val next = listOf(6, 12, 24).after(settings.updateIntervalHours)
            scope.launch { graph.settings.update { it.copy(updateIntervalHours = next) } }
            graph.appScope.launch(kotlinx.coroutines.Dispatchers.IO) { SyncScheduler.schedulePeriodic(context, next) }
        }
    }
}

@Composable
private fun PlayerSection() {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val settings by graph.settings.settings.collectAsStateWithLifecycle(graph.settings.latest)
    fun update(transform: (AppSettings) -> AppSettings) = scope.launch { graph.settings.update(transform) }
    SectionColumn {
        Heading(t("Playback"))
        val label = settings.bufferPreset.label
        FocusSurface(onClick = { update { it.copy(bufferPreset = nextPreset(it.bufferPreset)) } }, modifier = Modifier.fillMaxWidth().testTag("setting_buffer")) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t("Buffer size"), modifier = Modifier.weight(1f), style = TextStyle(color = Tokens.Text, fontSize = Tokens.BodySize))
                Text(label, style = TextStyle(color = Tokens.Cyan, fontSize = Tokens.BodySize, fontWeight = FontWeight.SemiBold))
            }
        }
        Caption(t("A bigger buffer helps if channels often pause to load; a smaller one changes channels faster on a good connection."))
        ToggleRow(t("Prefer software video decoder"), settings.preferSoftwareDecoder, { update { it.copy(preferSoftwareDecoder = !it.preferSoftwareDecoder) } }, tag = "setting_software")
        ToggleRow(t("Prefer software audio decoder"), settings.preferSoftwareAudio, { update { it.copy(preferSoftwareAudio = !it.preferSoftwareAudio) } }, tag = "setting_software_audio")
        Caption(t("Turn on if a channel plays without sound or the sound stutters."))
        ToggleRow(t("Audio passthrough (Dolby, DTS)"), settings.audioPassthrough, { update { it.copy(audioPassthrough = !it.audioPassthrough) } }, tag = "setting_passthrough")
        Caption(t("Surround sound goes to the TV, soundbar or receiver as it is, when it can take it. Turn off if one gives no sound: LibreTV then decodes it."))
        ToggleRow(t("Always highest quality"), settings.highestQuality, { update { it.copy(highestQuality = !it.highestQuality) } }, tag = "setting_highest_quality")
        Caption(t("Off: automatic — the quality follows your connection."))
        ToggleRow(t("Tunneled playback"), settings.tunneling, { update { it.copy(tunneling = !it.tunneling) } }, tag = "setting_tunneling")
        ToggleRow(t("Match TV refresh rate to video"), settings.matchRefreshRate, { update { it.copy(matchRefreshRate = !it.matchRefreshRate) } }, tag = "setting_afr")
        Caption(t("Refresh-rate matching removes judder on 25/50 fps channels; the screen may blink when it switches."))
        ToggleRow(t("Prefer surround sound (5.1/7.1) when a channel has it"), settings.preferSurround, { update { it.copy(preferSurround = !it.preferSurround) } }, tag = "setting_surround")
        ValueRow(t("Audio sync"), io.github.libretv.libretv.ui.player.audioSyncLabel(settings.audioOffsetMs), "setting_audio_sync") {
            update { it.copy(audioOffsetMs = listOf(0, 50, 100, 150, 200, 300, 400, 500, -500, -400, -300, -200, -150, -100, -50).after(it.audioOffsetMs)) }
        }
        ToggleRow(t("Black screen while switching channels"), settings.blackOnSwitch, { update { it.copy(blackOnSwitch = !it.blackOnSwitch) } }, tag = "setting_black")
        ToggleRow(t("Use TextureView for the video"), settings.videoTextureView, { update { it.copy(videoTextureView = !it.videoTextureView) } }, tag = "setting_texture_view")
        Caption(t("Keeps the last picture on screen while switching (some TVs turn green without it); may cost HDR or overlays on others."))
        ToggleRow(t("Rewind live TV"), settings.liveRewind, { update { it.copy(liveRewind = !it.liveRewind) } }, tag = "setting_live_rewind")
        if (settings.liveRewind) {
            ValueRow(t("Keep the last"), tf("%d min", settings.liveRewindMinutes), "setting_live_rewind_minutes") {
                update { it.copy(liveRewindMinutes = listOf(15, 30, 60, 120).after(it.liveRewindMinutes)) }
            }
        }
        Caption(t("Pause and go back on any live channel: LibreTV keeps the last minutes on the device while you watch (about 1 GB an hour in HD). Channels take a moment longer to start."))
        // how far Left/Right skip in the archive (to jump past adverts).
        ValueRow(t("Skip with Left/Right in the archive"), settings.archiveSkipSec.let { if (it < 60) tf("%d s", it) else tf("%d min", it / 60) }, "setting_archive_skip") {
            update { it.copy(archiveSkipSec = listOf(5, 10, 15, 30, 60, 120, 300).after(it.archiveSkipSec)) }
        }
        ToggleRow(t("Speed button for films and episodes"), settings.filmSpeed, { update { it.copy(filmSpeed = !it.filmSpeed) } }, tag = "setting_film_speed")
        Caption(t("Play films and episodes from 0.5× to 2×. Live channels always play at normal speed."))
        ToggleRow(t("Multi-view: one big picture and three small"), settings.multiViewBig, { update { it.copy(multiViewBig = !it.multiViewBig) } }, tag = "setting_multiview_big")
        Caption(t("Off: four pictures of the same size."))
        ToggleRow(t("Play from another playlist when a channel can't play"), settings.failoverToOtherPlaylists, { update { it.copy(failoverToOtherPlaylists = !it.failoverToOtherPlaylists) } }, tag = "setting_failover")
        ToggleRow(t("Play a channel's repeats as its sources"), settings.repeatsAsSources, { update { it.copy(repeatsAsSources = !it.repeatsAsSources) } }, tag = "setting_repeats_as_sources")
        Caption(t("Multi-source lists (one channel listed with several links) show one row; the player's Sources option picks a link."))
        // Only with repeats as sources: the player looks up a channel's other links then.
        if (settings.repeatsAsSources) {
            ToggleRow(t("Try the channel's other sources in the same list"), settings.failoverWithinPlaylist, { update { it.copy(failoverWithinPlaylist = !it.failoverWithinPlaylist) } }, tag = "setting_failover_siblings")
            Caption(t("Multi-source lists (one channel listed with several links) play the next link when one fails."))
        }
        ToggleRow(t("Try catch-up even when the playlist says nothing about it"), settings.catchupGuess, { update { it.copy(catchupGuess = !it.catchupGuess) } }, tag = "setting_catchup_guess")
        ToggleRow(t("Always open channels in another player"), settings.alwaysExternalPlayer, { update { it.copy(alwaysExternalPlayer = !it.alwaysExternalPlayer) } }, tag = "setting_external")
        ToggleRow(t("Picture-in-picture when Home is pressed"), settings.pipOnHome, { update { it.copy(pipOnHome = !it.pipOnHome) } }, tag = "setting_pip_home")
        ToggleRow(t("Play the next episode automatically"), settings.autoNextEpisode, { update { it.copy(autoNextEpisode = !it.autoNextEpisode) } }, tag = "setting_auto_next")
        val captionContext = androidx.compose.ui.platform.LocalContext.current
        ActionButton(t("Subtitle style (TV settings)"), {
            runCatching { captionContext.startActivity(android.content.Intent(android.provider.Settings.ACTION_CAPTIONING_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }, tag = "setting_caption_style")
        Caption(t("Subtitles use the size, colour and background chosen in the TV's caption settings."))
        Heading(t("For all channels"))
        ValueRow(
            t("Audio language"),
            settings.preferredAudioLanguage?.let { java.util.Locale.forLanguageTag(it).displayLanguage.ifBlank { it } } ?: t("Not set"),
            "setting_audio_lang",
        ) { if (settings.preferredAudioLanguage != null) update { it.copy(preferredAudioLanguage = null) } }
        Caption(t("Choose it while watching: Down → Audio → \"Use this language for all channels\". OK here clears it."))
        ToggleRow(t("Subtitles on"), settings.subtitlesForAll, { update { it.copy(subtitlesForAll = !it.subtitlesForAll) } }, tag = "setting_subs_all")
        ToggleRow(t("Subtitles on for English channels"), settings.englishSubtitles, { update { it.copy(englishSubtitles = !it.englishSubtitles) } }, tag = "setting_subs_english")
        ValueRow(t("Display mode"), settings.displayMode.label, "setting_display_mode") { update { it.copy(displayMode = DisplayMode.entries.after(it.displayMode)) } }
        ValueRow(t("Zoom"), "${settings.zoomPercent}%", "setting_zoom") { update { it.copy(zoomPercent = listOf(100, 110, 120, 130, 140, 150).after(it.zoomPercent)) } }
    }
}

private fun nextPreset(p: BufferPreset) = BufferPreset.entries[(p.ordinal + 1) % BufferPreset.entries.size]

@Composable
private fun AppearanceSection() {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val settings by graph.settings.settings.collectAsStateWithLifecycle(graph.settings.latest)
    fun update(transform: (AppSettings) -> AppSettings) = scope.launch { graph.settings.update(transform) }
    SectionColumn {
        Heading(t("Appearance"))
        ValueRow(t("Accent colour"), settings.accent.label, "setting_accent") { update { it.copy(accent = io.github.libretv.libretv.data.AccentColor.entries.after(it.accent)) } }
        ValueRow(t("Background"), settings.backgroundTheme.label, "setting_background") { update { it.copy(backgroundTheme = io.github.libretv.libretv.data.BackgroundTheme.entries.after(it.backgroundTheme)) } }
        ValueRow(t("Font size"), settings.fontSize.label, "setting_font_size") { update { it.copy(fontSize = io.github.libretv.libretv.data.FontSize.entries.after(it.fontSize)) } }
        ToggleRow(t("Bigger channel logos"), settings.bigLogos, { update { it.copy(bigLogos = !it.bigLogos) } }, tag = "setting_big_logos")
        ValueRow(t("Panel transparency"), "${settings.panelTransparency} %", "setting_transparency") { update { it.copy(panelTransparency = listOf(0, 20, 40, 60).after(it.panelTransparency)) } }
        ValueRow(t("Logo style"), settings.logoStyle.label, "setting_logo_style") { update { it.copy(logoStyle = io.github.libretv.libretv.data.LogoStyle.entries.after(it.logoStyle)) } }
        // Logos and posters load again from the provider: for pictures that changed or broke.
        val imageContext = androidx.compose.ui.platform.LocalContext.current
        var cacheCleared by remember { mutableStateOf(false) }
        ActionButton(if (cacheCleared) t("Picture cache cleared") else t("Clear picture cache"), {
            coil3.SingletonImageLoader.get(imageContext).let { it.memoryCache?.clear(); it.diskCache?.clear() }
            cacheCleared = true
        }, tag = "setting_clear_images")
        ToggleRow(t("Two-line channel names"), settings.twoLineNames, { update { it.copy(twoLineNames = !it.twoLineNames) } }, tag = "setting_two_line_names")
        ToggleRow(t("Channel counts beside the groups"), settings.groupCounts, { update { it.copy(groupCounts = !it.groupCounts) } }, tag = "setting_group_counts")
        ToggleRow(t("Two-line programme titles in the guide"), settings.twoLineTitles, { update { it.copy(twoLineTitles = !it.twoLineTitles) } }, tag = "setting_two_line_titles")
        ToggleRow(t("Show playlist and group name in the info bar"), settings.showPlaylistAndGroup, { update { it.copy(showPlaylistAndGroup = !it.showPlaylistAndGroup) } }, tag = "setting_show_source")
        ToggleRow(t("Animations"), settings.animations, { update { it.copy(animations = !it.animations) } }, tag = "setting_animations")
        ToggleRow(t("Loading spinner"), settings.loadingSpinner, { update { it.copy(loadingSpinner = !it.loadingSpinner) } }, tag = "setting_loading_spinner")
        Caption(t("The spinning wheel while a channel opens or changes."))
        ToggleRow(t("Prefer the guide's channel logos"), settings.guideLogosFirst, { update { it.copy(guideLogosFirst = !it.guideLogosFirst) } }, tag = "setting_guide_logos_first")
        Caption(t("Off: the playlist's logo comes first and the guide's icon fills in where it has none."))
        val logoContext = androidx.compose.ui.platform.LocalContext.current
        var folderNote by remember { mutableStateOf<String?>(null) }
        val folderPicker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                runCatching { logoContext.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                update { it.copy(logoFolder = uri.toString()) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionButton(if (settings.logoFolder == null) t("Choose a logos folder") else t("Change the logos folder"), {
                runCatching { folderPicker.launch(null) }.onFailure { folderNote = t("This device can't pick a folder.") }
            }, tag = "setting_logo_folder")
            if (settings.logoFolder != null) ActionButton(t("Stop using the folder"), { update { it.copy(logoFolder = null) } }, tag = "setting_logo_folder_off")
        }
        Caption(folderNote ?: t("Pictures named like a channel (for example \"BBC One.png\") replace its logo."))
        Heading(t("Clock"))
        ValueRow(t("Clock size"), settings.clockSize.label, "setting_clock_size") { update { it.copy(clockSize = io.github.libretv.libretv.data.ClockSize.entries.after(it.clockSize)) } }
        ToggleRow(t("Show the date"), settings.clockShowDate, { update { it.copy(clockShowDate = !it.clockShowDate) } }, tag = "setting_clock_date")
        ValueRow(t("Clock on the video"), settings.clockCorner.label, "setting_clock_corner") { update { it.copy(clockCorner = io.github.libretv.libretv.data.ClockCorner.entries.after(it.clockCorner)) } }
        Heading(t("Groups list"))
        ToggleRow(t("Show \"All channels\""), settings.showAllChannels, { update { it.copy(showAllChannels = !it.showAllChannels) } }, tag = "setting_show_all")
        ToggleRow(t("Show \"Favorites\""), settings.showFavoritesGroup, { update { it.copy(showFavoritesGroup = !it.showFavoritesGroup) } }, tag = "setting_show_favorites")
        ToggleRow(t("Show \"Recent\""), settings.showRecentGroup, { update { it.copy(showRecentGroup = !it.showRecentGroup) } }, tag = "setting_show_recent")
        ToggleRow(t("Show \"Catch-up\": every channel with an archive"), settings.showCatchupGroup, { update { it.copy(showCatchupGroup = !it.showCatchupGroup) } }, tag = "setting_show_catchup")
        ToggleRow(t("Continue watching on the TV's home screen"), settings.homeWatchNext, { update { it.copy(homeWatchNext = !it.homeWatchNext) } }, tag = "setting_home_watch_next")
        Caption(t("Films and episodes you haven't finished appear in the home screen's Watch Next row (Android TV, not Fire TV)."))
        ToggleRow(t("Show Favorites only"), settings.favoritesOnly, { update { it.copy(favoritesOnly = !it.favoritesOnly) } }, tag = "setting_favorites_only")
        Caption(t("The groups list offers only your favorites, and every playlist opens on them."))
        // Hide, show and order the playlist's groups (also in a channel's menu): where people coming from other players look.
        settings.activePlaylistId?.let { pid ->
            val nav = LocalNavigator.current
            ActionButton(t("Manage groups"), { nav.push(Screen.ManageGroups(pid)) }, tag = "setting_manage_groups")
        }
        Heading(t("Screens"))
        ToggleRow(t("TV guide over the full-screen video"), settings.guideOverlay, { update { it.copy(guideOverlay = !it.guideOverlay) } }, tag = "setting_guide_overlay")
        if (!settings.guideOverlay) ToggleRow(t("Smaller video preview in the TV guide"), settings.guideSmallPreview, { update { it.copy(guideSmallPreview = !it.guideSmallPreview) } }, tag = "setting_guide_small_preview")
        ToggleRow(t("Channel list with a small video window"), settings.listPreview, { update { it.copy(listPreview = !it.listPreview) } }, tag = "setting_list_preview")
        ToggleRow(t("Stay on the channel list after switching"), settings.stayOnList, { update { it.copy(stayOnList = !it.stayOnList) } }, tag = "setting_stay_on_list")
        ToggleRow(t("Favorites first in search"), settings.searchFavoritesFirst, { update { it.copy(searchFavoritesFirst = !it.searchFavoritesFirst) } }, tag = "setting_search_favorites_first")
        ToggleRow(t("Remember recent searches"), settings.searchHistoryOn, {
            update { it.copy(searchHistoryOn = !it.searchHistoryOn, recentSearches = if (it.searchHistoryOn) emptyList() else it.recentSearches) }
        }, tag = "setting_search_history")
        ToggleRow(t("Movies and series in search"), settings.searchLibrary, { update { it.copy(searchLibrary = !it.searchLibrary) } }, tag = "setting_search_library")
        ToggleRow(t("Remember watched programmes"), settings.programmeHistoryOn, {
            update { it.copy(programmeHistoryOn = !it.programmeHistoryOn, programmeHistory = if (it.programmeHistoryOn) emptyList() else it.programmeHistory) }
        }, tag = "setting_programme_history")
        Caption(t("Search shows the programmes you watched lately; OK plays one again from catch-up when the channel has it."))
        ValueRow(t("Play the channel you stop on in the list"), if (settings.autoplayDelaySec == 0) t("Off") else "after ${settings.autoplayDelaySec} s", "setting_autoplay") {
            update { it.copy(autoplayDelaySec = listOf(0, 1, 2, 3).after(it.autoplayDelaySec)) }
        }
        ToggleRow(t("Show what's on in the channel list"), settings.listShowProgramme, { update { it.copy(listShowProgramme = !it.listShowProgramme) } }, tag = "setting_list_programme")
        ToggleRow(t("Show programme descriptions"), settings.listShowDescription, { update { it.copy(listShowDescription = !it.listShowDescription) } }, tag = "setting_list_description")
        ValueRow(t("Highlight in the TV guide"), settings.guideHighlight.label, "setting_guide_highlight") {
            update { it.copy(guideHighlight = GuideHighlight.entries.after(it.guideHighlight)) }
        }
        ValueRow(
            t("Close the channel list and options after"),
            if (settings.panelTimeoutSec == 0) t("Never") else "${settings.panelTimeoutSec} s",
            "setting_panel_timeout",
        ) { update { it.copy(panelTimeoutSec = listOf(0, 10, 20, 30).after(it.panelTimeoutSec)) } }
        ToggleRow(t("Show channel numbers"), settings.showChannelNumbers, { update { it.copy(showChannelNumbers = !it.showChannelNumbers) } })
        ToggleRow(t("Show clock"), settings.showClock, { update { it.copy(showClock = !it.showClock) } })
        val seconds = settings.bannerTimeoutMs / 1000
        FocusSurface(onClick = { update { it.copy(bannerTimeoutMs = nextBanner(it.bannerTimeoutMs)) } }, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(t("Info bar stays for"), modifier = Modifier.weight(1f), style = TextStyle(color = Tokens.Text, fontSize = Tokens.BodySize))
                Text("$seconds s", style = TextStyle(color = Tokens.Cyan, fontSize = Tokens.BodySize, fontWeight = FontWeight.SemiBold))
            }
        }
    }
}

private fun nextBanner(ms: Int): Int = listOf(3_000, 4_000, 6_000, 8_000).let { list -> list[(list.indexOf(ms).coerceAtLeast(0) + 1) % list.size] }

@Composable
private fun OtherSection() {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val settings by graph.settings.settings.collectAsStateWithLifecycle(graph.settings.latest)
    var done by remember { mutableStateOf(false) }
    SectionColumn {
        BackupRows()
        Heading(t("Recent channels"))
        ValueRow(t("Channels to keep"), "${settings.recentCount}", "setting_recent_count") {
            scope.launch { graph.settings.update { it.copy(recentCount = listOf(20, 50, 100).after(it.recentCount)) } }
        }
        ValueRow(t("Add a channel after watching for"), "${settings.recentDelaySec} s", "setting_recent_delay") {
            scope.launch { graph.settings.update { it.copy(recentDelaySec = listOf(3, 5, 10, 30).after(it.recentDelaySec)) } }
        }
        ActionButton(if (done) t("History cleared") else t("Clear history"), {
            settings.activePlaylistId?.let { pid -> scope.launch { graph.playlists.clearHistory(pid); done = true } }
        }, tag = "clear_history")
    }
}

@Composable
private fun AboutSection() {
    SectionColumn {
        Heading("${io.github.libretv.libretv.APP_NAME} ${BuildConfig.VERSION_NAME}")
        Caption(t("A player for your own IPTV playlists. LibreTV doesn't provide any channels or content."))
        Text(t("Licence: GNU GPL v3.0"), style = TextStyle(color = Tokens.Text, fontSize = Tokens.BodySize))
        val context = androidx.compose.ui.platform.LocalContext.current
        val scope = rememberCoroutineScope()
        ActionButton(t("Share recent log"), { scope.launch { io.github.libretv.libretv.data.Logs.share(context) } }, tag = "about_share_logs")
        Caption(t("Shares LibreTV's recent log as a text file. Links are cut down to their server name and logins are taken out."))
        Heading(t("Legal"))
        Caption(t("LibreTV is a player only. It does not provide, host or store any channels, playlists or streams."))
        Caption(t("You add your own subscription from your own provider, and you are responsible for having the right to watch it."))
        Caption(t("No accounts, no ads and no tracking: your logins stay on this device."))
        Caption(
            t("Open-source components: AndroidX Media3 (ExoPlayer), Jetpack Compose & Compose for TV, Room, WorkManager, ") +
                t("DataStore, Paging (Apache-2.0); OkHttp & Okio, Moshi (Apache-2.0); Coil (Apache-2.0); XZ for Java (0BSD); Kotlin (Apache-2.0); ") +
                t("Jellyfin FFmpeg decoder and FFmpeg (GPL-3.0)."),
        )
    }
}

/**
 * Restores the backup at [uri] (its playlists' channels load first), then restarts the screens; [done] says whether it
 * worked. The guides and Movies & Series load afterwards in the background: waiting for a big guide kept the dialog up
 * for many minutes.
 */
internal fun restoreBackup(
    graph: io.github.libretv.libretv.AppGraph,
    activity: android.app.Activity,
    uri: android.net.Uri,
    password: String? = null,
    done: (Boolean, io.github.libretv.libretv.data.backup.RestoreResult?) -> Unit,
) {
    graph.appScope.launch {
        val result = runCatching {
            val json = io.github.libretv.libretv.data.backup.BackupFiles.read(activity, uri)
            restoreJson(graph, json, password)
        }.getOrNull()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            done(result != null, result)
            if (result != null) activity.recreate()
        }
    }
}

/** Whether the backup at [uri] is encrypted (and so needs its password before it can restore). */
internal suspend fun backupIsEncrypted(context: android.content.Context, uri: android.net.Uri): Boolean = runCatching {
    io.github.libretv.libretv.data.backup.BackupFiles.read(context, uri).let { json ->
        org.json.JSONObject(json).optBoolean("encrypted")
    }
}.getOrDefault(false)

/** A backup's data, settings and channels; then the guides and films in the background. */
internal suspend fun restoreJson(graph: io.github.libretv.libretv.AppGraph, json: String, password: String? = null): io.github.libretv.libretv.data.backup.RestoreResult {
    graph.player.stop()
    val result = io.github.libretv.libretv.data.backup.Backup(graph.db, graph.settings, BuildConfig.VERSION_NAME)
        .restore(json, password) { id -> graph.playlists.syncChannels(id) }
    graph.playlists.loadGuidesAndLibraries()
    return result
}

/** What a finished restore tells the viewer: the PIN didn't come across (plain backup), playlists that failed. */
internal fun restoreMessages(result: io.github.libretv.libretv.data.backup.RestoreResult): List<String> = buildList {
    if (result.pinCleared) add(t("The PIN was not restored: set a new one in Settings → Parental control."))
    if (result.failedPlaylists.isNotEmpty()) {
        add(tf("%d playlist(s) couldn't be loaded: %s", result.failedPlaylists.size, result.failedPlaylists.joinToString(", ")))
    }
}

/** A backup file opened from a file manager: restore it, or not. */
@Composable
internal fun RestoreBackupDialog(uri: android.net.Uri, onClose: () -> Unit) {
    val graph = LocalGraph.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = androidx.activity.compose.LocalActivity.current
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var encrypted by remember { mutableStateOf(false) }
    var askingPassword by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusSoon(first) }
    LaunchedEffect(uri) { encrypted = backupIsEncrypted(context, uri) }
    // Back closes it, also while restoring (that goes on, and the screens restart when it's done): on a TV the dialog
    // had no way out.
    androidx.activity.compose.BackHandler { onClose() }
    if (askingPassword) {
        io.github.libretv.libretv.ui.organise.TextInputDialog(
            t("This backup is encrypted"), t("Backup password"), "",
            onSave = { password ->
                askingPassword = false
                val a = activity ?: return@TextInputDialog
                busy = true
                failed = false
                restoreBackup(graph, a, uri, password) { ok, result ->
                    busy = false
                    if (ok) {
                        restoreMessages(result ?: io.github.libretv.libretv.data.backup.RestoreResult())
                            .forEach { msg -> android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show() }
                        onClose()
                    } else failed = true
                }
            },
            onCancel = { askingPassword = false },
            tag = "restore_backup_password",
        )
        return
    }
    io.github.libretv.libretv.ui.organise.DialogFrame(t("Restore this backup?"), "restore_backup_dialog", onDismiss = { onClose() }) {
        Caption(
            when {
                failed -> t("Couldn't read this backup")
                busy -> t("Restoring… loading your channels")
                encrypted -> t("This backup is encrypted: you'll be asked for its password.")
                else -> t("It replaces the playlists, favourites and settings on this TV.")
            },
        )
        if (!busy) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionButton(t("Restore"), {
                    val a = activity ?: return@ActionButton
                    if (encrypted) { askingPassword = true; return@ActionButton }
                    busy = true
                    restoreBackup(graph, a, uri) { ok, result ->
                        busy = false
                        if (ok) {
                            restoreMessages(result ?: io.github.libretv.libretv.data.backup.RestoreResult())
                                .forEach { msg -> android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show() }
                            onClose()
                        } else failed = true
                    }
                }, Modifier.focusRequester(first), primary = true, tag = "restore_backup_confirm")
                ActionButton(t("Cancel"), onClose, tag = "restore_backup_cancel")
            }
        }
    }
}


@Composable
private fun BackupRows() {
    val graph = LocalGraph.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as? android.app.Activity
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var backups by remember { mutableStateOf(emptyList<io.github.libretv.libretv.data.backup.BackupFile>()) }
    var confirm by remember { mutableStateOf<android.net.Uri?>(null) }
    var wantingPassword by remember { mutableStateOf(false) }
    var passwordForRestore by remember { mutableStateOf<android.net.Uri?>(null) }
    val backup = remember { io.github.libretv.libretv.data.backup.Backup(graph.db, graph.settings, BuildConfig.VERSION_NAME) }
    LaunchedEffect(Unit) { backups = io.github.libretv.libretv.data.backup.BackupFiles.list(context) }

    fun startRestore(uri: android.net.Uri, password: String? = null) {
        busy = true
        status = t("Restoring… loading your channels")
        restoreBackup(graph, activity ?: return, uri, password) { ok, result ->
            busy = false
            status = if (!ok) t("Couldn't read this backup")
            else restoreMessages(result ?: io.github.libretv.libretv.data.backup.RestoreResult()).joinToString(" ")
                .takeIf { it.isNotBlank() }
        }
    }
    fun restore(uri: android.net.Uri) {
        scope.launch {
            if (backupIsEncrypted(context, uri)) passwordForRestore = uri else startRestore(uri)
        }
    }
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) confirm = uri
    }
    val writePermission = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }

    Heading(t("Backup"))
    Caption(t("Backups include your playlist logins — keep the file private. A plain backup never includes your parental PIN; encrypt it with a password to carry everything."))
    if (wantingPassword) {
        io.github.libretv.libretv.ui.organise.TextInputDialog(
            t("Encrypt this backup?"), t("Password (empty: no encryption)"), "",
            onSave = { password ->
                wantingPassword = false
                scope.launch {
                    val pwd = password.takeIf { it.isNotEmpty() }
                    // A save that fails says so, with the reason, and logs it.
                    status = runCatching {
                        val where = io.github.libretv.libretv.data.backup.BackupFiles.save(context, backup.toJson(password = pwd))
                        tf("Saved to %s", where) + when {
                            where.startsWith("Android/data/") -> " " +
                                t("This TV doesn't let apps save in Download, so it's in LibreTV's own folder, which goes if LibreTV is uninstalled: copy it elsewhere to keep it.")
                            pwd != null -> " " + t("If you forget this password, the backup can't be read again.")
                            else -> ""
                        }
                    }
                        .getOrElse { e ->
                            io.github.libretv.libretv.data.EventLog.note("Backup", "save failed: $e")
                            tf("Couldn't save the backup: %s", e.message ?: e.javaClass.simpleName)
                        }
                    backups = io.github.libretv.libretv.data.backup.BackupFiles.list(context)
                }
            },
            onCancel = { wantingPassword = false },
            tag = "backup_password",
        )
        return
    }
    passwordForRestore?.let { uri ->
        io.github.libretv.libretv.ui.organise.TextInputDialog(
            t("This backup is encrypted"), t("Backup password"), "",
            onSave = { password -> passwordForRestore = null; startRestore(uri, password) },
            onCancel = { passwordForRestore = null },
            tag = "backup_restore_password",
        )
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ActionButton(t("Back up now"), {
            if (busy) return@ActionButton
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q &&
                androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) { writePermission.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE); return@ActionButton }
            wantingPassword = true
        }, tag = "backup_now", icon = androidx.compose.material.icons.Icons.Rounded.Backup)
        ActionButton(t("Choose a file…"), {
            // Some Fire TV models have no file picker.
            runCatching { pick.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }.onFailure { status = t("This device can't pick a file.") }
        }, tag = "backup_pick", icon = androidx.compose.material.icons.Icons.Rounded.FolderOpen)
    }
    // Moving to the renamed app on Google Play: the whole backup handed straight to it.
    io.github.libretv.libretv.data.backup.AppMove.newPackage?.let { pkg ->
        val name = io.github.libretv.libretv.data.backup.AppMove.newName ?: pkg
        ActionButton(tf("Move everything to %s", name), {
            if (busy) return@ActionButton
            scope.launch {
                val sent = runCatching { io.github.libretv.libretv.data.backup.AppMove.send(context, backup.toJson(), pkg) }.getOrDefault(false)
                if (!sent) status = tf("Install %s from Google Play, then try again.", name)
            }
        }, tag = "backup_move")
        Caption(tf("Sends your playlists, favourites, channel changes, film progress and settings straight to %s. Recordings stay here.", name))
    }
    status?.let { Caption(it) }
    backups.take(5).forEach { f ->
        ActionButton(t("Restore") + ": " + f.name.substringAfter("-backup-").removeSuffix(".json"), { confirm = f.uri }, tag = "backup_restore_${f.name}", icon = androidx.compose.material.icons.Icons.Rounded.Restore)
    }
    confirm?.let { uri ->
        Column(Modifier.fillMaxWidth().background(Tokens.Surface, Tokens.Shape).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t("Restore this backup?"), style = TextStyle(color = Tokens.Text, fontSize = Tokens.HeadingSize, fontWeight = FontWeight.SemiBold))
            Caption(t("It replaces the playlists, favourites and settings on this TV."))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionButton(t("Restore"), { confirm = null; restore(uri) }, primary = true, tag = "backup_confirm")
                // One of the backups listed here (not a file picked elsewhere): it can be deleted too.
                if (backups.any { it.uri == uri }) ActionButton(t("Delete"), {
                    confirm = null
                    scope.launch {
                        status = if (io.github.libretv.libretv.data.backup.BackupFiles.delete(context, uri)) t("Backup deleted")
                            else t("Couldn't delete this backup. Delete it with a file manager.")
                        backups = io.github.libretv.libretv.data.backup.BackupFiles.list(context)
                    }
                }, tag = "backup_delete", icon = androidx.compose.material.icons.Icons.Rounded.Delete)
                ActionButton(t("Cancel"), { confirm = null }, tag = "backup_cancel")
            }
        }
    }
}
