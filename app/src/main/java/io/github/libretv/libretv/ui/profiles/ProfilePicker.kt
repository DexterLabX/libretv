package io.github.libretv.libretv.ui.profiles

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.libretv.libretv.AppGraph
import io.github.libretv.libretv.data.AppSettings
import io.github.libretv.libretv.data.Category
import io.github.libretv.libretv.data.ChannelQuery
import io.github.libretv.libretv.data.Parental
import io.github.libretv.libretv.data.db.ProfileEntity
import io.github.libretv.libretv.ui.LocalGraph
import io.github.libretv.libretv.ui.components.PinDialog
import io.github.libretv.libretv.ui.player.Choice
import io.github.libretv.libretv.ui.player.ChoiceDialog
import io.github.libretv.libretv.ui.t
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** "Who's watching?" (Settings → Profiles): picks a profile; leaving a kids profile needs the PIN. */
@Composable
fun ProfilePicker(onDone: () -> Unit) {
    val graph = LocalGraph.current
    val profiles by graph.profiles.observe().collectAsState(initial = emptyList())
    val settings by graph.settings.settings.collectAsState(initial = AppSettings())
    var leaving by remember { mutableStateOf<ProfileEntity?>(null) }
    val active = profiles.firstOrNull { it.id == settings.activeProfileId }
    fun go(p: ProfileEntity) {
        onDone()
        graph.appScope.launch { switchProfile(graph, p) }
    }
    leaving?.let { p ->
        PinDialog(t("Enter the PIN to leave the kids profile"), onPin = { pin ->
            Parental.matches(settings, pin).also { ok ->
                if (ok) {
                    Parental.migratedPinHash(settings, pin)?.let { salted ->
                        graph.appScope.launch { graph.settings.update { it.copy(pinHash = salted) } }
                    }
                    go(p)
                }
            }
        }, onCancel = { leaving = null })
        return
    }
    ChoiceDialog(
        t("Who's watching?"),
        profiles.map { p ->
            Choice(if (p.kids) p.name + " · " + t("Kids") else p.name, p.id == active?.id) {
                when {
                    p.id == active?.id -> onDone()
                    active?.kids == true -> leaving = p
                    else -> go(p)
                }
            }
        },
        tag = "profile_picker", onDismiss = onDone,
    )
}

/** Switches to [p]; a kids profile starts on its first channel (the one playing may be outside its groups). */
suspend fun switchProfile(graph: AppGraph, p: ProfileEntity) {
    graph.profiles.switchTo(p.id)
    if (!p.kids) return
    val s = graph.settings.settings.first()
    val pid = s.activePlaylistId ?: return
    val group = graph.db.channels().categories(pid).first().firstOrNull()?.name
    val first = group?.let { graph.db.channels().listRaw(ChannelQuery.select(pid, Category.Group(it), s.channelSort)).firstOrNull() }
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
        if (first == null) graph.player.stop() else graph.player.tune(first, graph.playlists.get(pid)?.userAgent)
    }
}
