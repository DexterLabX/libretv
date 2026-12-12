package io.github.libretv.libretv.ui.settings

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.libretv.libretv.ui.LocalGraph
import io.github.libretv.libretv.ui.LocalNavigator
import io.github.libretv.libretv.ui.Screen
import io.github.libretv.libretv.ui.components.ActionButton
import io.github.libretv.libretv.ui.components.ToggleRow
import kotlinx.coroutines.launch
import io.github.libretv.libretv.ui.t
import io.github.libretv.libretv.ui.tf

@Composable
internal fun RecordingSection() {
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
