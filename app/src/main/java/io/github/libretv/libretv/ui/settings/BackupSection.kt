package io.github.libretv.libretv.ui.settings

import kotlinx.coroutines.flow.first
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import io.github.libretv.libretv.BuildConfig
import io.github.libretv.libretv.ui.LocalGraph
import io.github.libretv.libretv.ui.components.ActionButton
import io.github.libretv.libretv.ui.player.focusSoon
import io.github.libretv.libretv.ui.theme.Tokens
import kotlinx.coroutines.launch
import io.github.libretv.libretv.ui.t
import io.github.libretv.libretv.ui.tf
import io.github.libretv.libretv.data.Parental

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
internal fun BackupRows() {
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
