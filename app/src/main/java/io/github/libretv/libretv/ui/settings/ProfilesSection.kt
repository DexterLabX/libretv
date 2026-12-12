package io.github.libretv.libretv.ui.settings

import android.annotation.SuppressLint
import kotlinx.coroutines.flow.first
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.map
import io.github.libretv.libretv.ui.LocalGraph
import io.github.libretv.libretv.ui.components.ActionButton
import io.github.libretv.libretv.ui.components.ToggleRow
import kotlinx.coroutines.launch
import io.github.libretv.libretv.ui.t
import io.github.libretv.libretv.ui.tf
import io.github.libretv.libretv.data.Parental

/**
 * Household profiles (off by default): each person's own favourites, recent channels, Continue watching, My list and
 * teams; a kids profile sees only the groups chosen for it, and leaving it needs the PIN.
 */
@Composable
internal fun ProfilesSection() {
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
internal fun CountriesDialog(playlistId: Long, countries: Map<String, List<String>>, onDone: () -> Unit) {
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
