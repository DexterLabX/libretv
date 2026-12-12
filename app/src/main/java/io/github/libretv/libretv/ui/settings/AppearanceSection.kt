package io.github.libretv.libretv.ui.settings

import kotlinx.coroutines.flow.first
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.Info
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import io.github.libretv.libretv.data.AppSettings
import io.github.libretv.libretv.data.GuideHighlight
import io.github.libretv.libretv.ui.LocalGraph
import io.github.libretv.libretv.ui.LocalNavigator
import io.github.libretv.libretv.ui.Screen
import io.github.libretv.libretv.ui.components.ActionButton
import io.github.libretv.libretv.ui.components.FocusSurface
import io.github.libretv.libretv.ui.components.ToggleRow
import io.github.libretv.libretv.ui.theme.Tokens
import kotlinx.coroutines.launch
import io.github.libretv.libretv.ui.t

@Composable
internal fun AppearanceSection() {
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
