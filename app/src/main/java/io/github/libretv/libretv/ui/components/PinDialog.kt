package io.github.libretv.libretv.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import io.github.libretv.libretv.data.Parental
import io.github.libretv.libretv.ui.player.focusSoon
import io.github.libretv.libretv.ui.t
import kotlinx.coroutines.launch
import io.github.libretv.libretv.ui.tf
import io.github.libretv.libretv.ui.theme.Tokens

/**
 * Asks for the 4-digit parental PIN: the remote's number keys, the on-screen pad (D-pad or touch) or a
 * keyboard. [onPin] says whether the PIN is right; a wrong one clears the dots to try again.
 */
@Composable
fun PinDialog(title: String, onPin: (String) -> Boolean, onCancel: () -> Unit) {
    var digits by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    BackHandler(onBack = onCancel)
    LaunchedEffect(Unit) { focusSoon(first) }
    // "Pause the PIN after 5 wrong tries" (Settings): the pad waits, and says for how long.
    val prefs = io.github.libretv.libretv.ui.LocalGraph.current.settings.screenSettings.collectAsState(io.github.libretv.libretv.data.AppSettings()).value
    val lockout = prefs.pinLockout
    // "Close the PIN screen after": no key for that long, and the PIN screen goes back where it came from.
    val cancel by androidx.compose.runtime.rememberUpdatedState(onCancel)
    val graph = io.github.libretv.libretv.ui.LocalGraph.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(digits, prefs.pinTimeoutSec) {
        if (prefs.pinTimeoutSec > 0) { kotlinx.coroutines.delay(prefs.pinTimeoutSec * 1_000L); cancel() }
    }
    // The lockout is part of the settings now: closing LibreTV doesn't reset it, so the wait comes from prefs.
    val lockoutState = io.github.libretv.libretv.data.PinLockout(prefs.pinFailures, prefs.pinBlockedUntilMs, prefs.pinBackoffLevel)
    val wait by produceState(0L, prefs.pinBlockedUntilMs) {
        while (true) { value = lockoutState.waitMs(System.currentTimeMillis()); kotlinx.coroutines.delay(500) }
    }
    fun add(d: Char) {
        if (lockout && lockoutState.waitMs(System.currentTimeMillis()) > 0) return
        if (digits.length >= Parental.PIN_LENGTH) return
        digits += d
        wrong = false
        if (digits.length == Parental.PIN_LENGTH) {
            val ok = onPin(digits)
            if (lockout) {
                val next = lockoutState.onResult(ok, System.currentTimeMillis())
                scope.launch {
                    graph.settings.update {
                        it.copy(pinFailures = next.failures, pinBlockedUntilMs = next.blockedUntilMs, pinBackoffLevel = next.level)
                    }
                }
            }
            if (!ok) { wrong = true; digits = "" }
        }
    }
    val message = when {
        lockout && wait > 0 -> tf("Too many wrong PINs. Try again in %d s", ((wait + 999) / 1000).toInt())
        wrong -> t("Wrong PIN")
        else -> " "
    }

    // Forgot PIN?: the recovery word set in Settings → Parental control opens the lock and removes the PIN.
    var recovering by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    if (recovering) {
        io.github.libretv.libretv.ui.organise.TextInputDialog(t("Forgot PIN?"), t("Recovery word"), "", onSave = { word ->
            recovering = false
            if (Parental.recovers(prefs, word)) {
                graph.appScope.launch { graph.settings.update { it.copy(pinHash = null, pinRecoveryHash = null) } }
                graph.player.unlock()
                android.widget.Toast.makeText(context, t("PIN removed. Choose a new one in Settings → Parental control."), android.widget.Toast.LENGTH_LONG).show()
                cancel()
            } else {
                android.widget.Toast.makeText(context, t("That's not the recovery word"), android.widget.Toast.LENGTH_LONG).show()
            }
        }, onCancel = { recovering = false }, tag = "pin_recovery_check")
        return
    }
    val forgot = prefs.pinRecoveryHash != null
    val pad = @Composable {
        PinPad(title, digits.length, message, first, onCancel, onDelete = { digits = digits.dropLast(1) }, onDigit = ::add)
        if (forgot) ActionButton(t("Forgot PIN?"), { recovering = true }, tag = "pin_forgot")
    }
    Box(
        Modifier.fillMaxSize().background(Tokens.Scrim).testTag("pin_dialog")
            .focusProperties { onExit = { cancelFocusChange() } }
            .focusGroup()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val n = e.nativeKeyEvent.keyCode
                when {
                    n in android.view.KeyEvent.KEYCODE_0..android.view.KeyEvent.KEYCODE_9 -> { add('0' + (n - android.view.KeyEvent.KEYCODE_0)); true }
                    n in android.view.KeyEvent.KEYCODE_NUMPAD_0..android.view.KeyEvent.KEYCODE_NUMPAD_9 -> { add('0' + (n - android.view.KeyEvent.KEYCODE_NUMPAD_0)); true }
                    e.key == Key.Backspace || e.key == Key.Delete -> { digits = digits.dropLast(1); true }
                    else -> false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.background(Tokens.Surface, Tokens.Shape).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) { pad() }
    }
}

/** Title, the dots, and the 3 × 4 keypad. */
@Composable
private fun PinPad(title: String, entered: Int, message: String, first: FocusRequester, onCancel: () -> Unit, onDelete: () -> Unit, onDigit: (Char) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(title, style = TextStyle(color = Tokens.Text, fontSize = Tokens.HeadingSize, fontWeight = FontWeight.SemiBold))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.testTag("pin_dots")) {
            repeat(Parental.PIN_LENGTH) { i ->
                Box(Modifier.size(16.dp).background(if (i < entered) Tokens.Cyan else Tokens.Outline, CircleShape))
            }
        }
        Text(message, modifier = Modifier.testTag("pin_message"), style = TextStyle(color = Tokens.Danger, fontSize = Tokens.CaptionSize))
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "cancel", "0", "delete")
        keys.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { k ->
                    val label = when (k) { "cancel" -> t("Cancel"); "delete" -> "⌫"; else -> k }
                    FocusSurface(
                        onClick = {
                            when (k) {
                                "cancel" -> onCancel()
                                "delete" -> onDelete()
                                else -> onDigit(k[0])
                            }
                        },
                        modifier = (if (k == "1") Modifier.focusRequester(first) else Modifier).size(width = 84.dp, height = 52.dp).testTag("pin_$k"),
                        shape = Tokens.SmallShape,
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(label, style = TextStyle(color = Tokens.Text, fontSize = if (k.length == 1) Tokens.HeadingSize else Tokens.CaptionSize, fontWeight = FontWeight.SemiBold))
                        }
                    }
                }
            }
        }
    }
}
