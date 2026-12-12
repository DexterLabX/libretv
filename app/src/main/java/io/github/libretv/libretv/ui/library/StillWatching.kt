package io.github.libretv.libretv.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import io.github.libretv.libretv.ui.player.Choice
import io.github.libretv.libretv.ui.player.ChoiceDialog
import io.github.libretv.libretv.ui.t
import kotlinx.coroutines.delay

/**
 * Whether the episode that just ended asks "Still watching?" instead of playing on: [autoPlays] episodes in a row
 * came on by themselves, and nobody pressed a key or touched the screen during this one.
 */
fun stillWatchingDue(autoPlays: Int, hadInput: Boolean, limit: Int = 3) = !hadInput && autoPlays + 1 >= limit

/** Next episode (focused) or Close; nobody answering within a minute closes. */
@Composable
internal fun StillWatchingDialog(onNext: () -> Unit, onClose: () -> Unit) {
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(Unit) { delay(60_000); close() }
    ChoiceDialog(
        t("Still watching?"), listOf(Choice(t("Next episode"), false, onNext), Choice(t("Close"), false, onClose)),
        tag = "vod_still_watching", onDismiss = onClose,
    )
}
