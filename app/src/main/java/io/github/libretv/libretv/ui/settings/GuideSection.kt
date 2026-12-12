package io.github.libretv.libretv.ui.settings

import kotlinx.coroutines.flow.first
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import io.github.libretv.libretv.core.xtream.XtreamUrls
import io.github.libretv.libretv.data.sync.SyncScheduler
import io.github.libretv.libretv.data.db.EpgOrigin
import io.github.libretv.libretv.ui.LocalGraph
import io.github.libretv.libretv.ui.components.ActionButton
import io.github.libretv.libretv.ui.components.ToggleRow
import io.github.libretv.libretv.ui.components.TvTextField
import io.github.libretv.libretv.ui.theme.Tokens
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import io.github.libretv.libretv.ui.t
import io.github.libretv.libretv.ui.tf

@Composable
internal fun GuideSection() {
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
