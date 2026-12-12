package io.github.libretv.libretv.ui.settings

import kotlinx.coroutines.flow.first
import androidx.compose.foundation.layout.size
import androidx.tv.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.focusGroup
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
import androidx.tv.material3.Text
import io.github.libretv.libretv.data.DisplayMode
import io.github.libretv.libretv.ui.LocalGraph
import io.github.libretv.libretv.ui.components.FocusSurface
import io.github.libretv.libretv.ui.player.focusSoon
import io.github.libretv.libretv.ui.theme.Tokens
import io.github.libretv.libretv.ui.t
import io.github.libretv.libretv.data.Parental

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

