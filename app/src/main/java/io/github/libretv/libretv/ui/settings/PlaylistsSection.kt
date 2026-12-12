package io.github.libretv.libretv.ui.settings

import kotlinx.coroutines.flow.first
import androidx.compose.material.icons.rounded.Router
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
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import io.github.libretv.libretv.core.xtream.XtreamAccount
import io.github.libretv.libretv.data.ChannelSort
import io.github.libretv.libretv.data.OpenOn
import io.github.libretv.libretv.data.db.PlaylistEntity
import io.github.libretv.libretv.data.db.PlaylistType
import io.github.libretv.libretv.ui.LocalGraph
import io.github.libretv.libretv.ui.LocalNavigator
import io.github.libretv.libretv.ui.Screen
import io.github.libretv.libretv.ui.components.ActionButton
import io.github.libretv.libretv.ui.components.ToggleRow
import io.github.libretv.libretv.ui.components.TvTextField
import io.github.libretv.libretv.ui.player.focusSoon
import io.github.libretv.libretv.ui.theme.Tokens
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import io.github.libretv.libretv.ui.t
import io.github.libretv.libretv.ui.tf

@Composable
internal fun PlaylistsSection() {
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
