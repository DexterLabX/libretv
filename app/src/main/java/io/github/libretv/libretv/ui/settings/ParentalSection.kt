package io.github.libretv.libretv.ui.settings

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.libretv.libretv.ui.LocalGraph
import io.github.libretv.libretv.ui.components.ActionButton
import io.github.libretv.libretv.ui.components.ToggleRow
import kotlinx.coroutines.launch
import io.github.libretv.libretv.ui.t
import io.github.libretv.libretv.ui.tf
import io.github.libretv.libretv.data.Parental
import io.github.libretv.libretv.ui.components.PinDialog


private enum class PinStep { NEW, CONFIRM, CHECK_THEN_NEW, CHECK_THEN_OFF }

@Composable
internal fun ParentalSection() {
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
