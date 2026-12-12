package io.github.libretv.libretv.ui.settings

import android.annotation.SuppressLint
import kotlinx.coroutines.flow.first
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.map
import io.github.libretv.libretv.data.AppSettings
import io.github.libretv.libretv.AutoStart
import io.github.libretv.libretv.ui.LocalGraph
import io.github.libretv.libretv.ui.components.ActionButton
import io.github.libretv.libretv.ui.components.ToggleRow
import io.github.libretv.libretv.ui.components.TvTextField
import kotlinx.coroutines.launch
import io.github.libretv.libretv.ui.t
import io.github.libretv.libretv.data.Parental

// False positive: the map below is on I18n.LANGUAGES (a List), not a Flow.
@SuppressLint("FlowOperatorInvokedInComposition")
@Composable
internal fun GeneralSection() {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val settings by graph.settings.settings.collectAsStateWithLifecycle(graph.settings.latest)
    var ua by remember(settings.defaultUserAgent) { mutableStateOf(settings.defaultUserAgent.orEmpty()) }
    var pickLanguage by remember { mutableStateOf(false) }
    fun update(transform: (AppSettings) -> AppSettings) = scope.launch { graph.settings.update(transform) }
    if (pickLanguage) {
        io.github.libretv.libretv.ui.player.ChoiceDialog(
            title = t("Language"),
            choices = listOf(io.github.libretv.libretv.ui.player.Choice(t("TV's language"), settings.language == null) { pickLanguage = false; update { it.copy(language = null) } }) +
                io.github.libretv.libretv.ui.I18n.LANGUAGES.map { (tag, name) ->
                    io.github.libretv.libretv.ui.player.Choice(name, settings.language == tag) { pickLanguage = false; update { it.copy(language = tag) } }
                },
            tag = "language_dialog",
            onDismiss = { pickLanguage = false },
        )
        return
    }
    SectionColumn {
        Heading(t("General"))
        ValueRow(t("Language"), settings.language?.let { tag -> io.github.libretv.libretv.ui.I18n.LANGUAGES.firstOrNull { it.first == tag }?.second } ?: t("TV's language"), "setting_language") { pickLanguage = true }
        ToggleRow(t("Open last channel fullscreen on start"), settings.startFullscreen, { update { it.copy(startFullscreen = !it.startFullscreen) } }, tag = "setting_start_fullscreen")
        Caption(t("When off, LibreTV starts on the TV guide; OK on a channel plays it."))
        ToggleRow(t("Show the TV guide"), settings.guideScreen, { update { it.copy(guideScreen = !it.guideScreen) } }, tag = "setting_guide_screen")
        Caption(t("When off, LibreTV opens fullscreen, Right opens the channel list and Back leaves the app."))
        ToggleRow(t("Confirm exit with a second Back"), settings.confirmExit, { update { it.copy(confirmExit = !it.confirmExit) } }, tag = "setting_confirm_exit")
        // Back from the guide back to the channel, not out of LibreTV.
        ToggleRow(t("Back in the TV guide returns to the channel"), settings.guideBackToVideo, { update { it.copy(guideBackToVideo = !it.guideBackToVideo) } }, tag = "setting_guide_back_to_video")
        Caption(t("Back then goes between the channel and the TV guide; leave LibreTV with Exit LibreTV in the options."))
        ToggleRow(t("Keep the channel playing in Settings"), settings.playInSettings, { update { it.copy(playInSettings = !it.playInSettings) } }, tag = "setting_play_in_settings")
        Caption(t("To lock Settings with a PIN: Parental control → Lock Settings too."))
        val context = androidx.compose.ui.platform.LocalContext.current
        ToggleRow(t("Start LibreTV when the TV turns on"), settings.autoStartOnBoot, {
            val turningOn = !settings.autoStartOnBoot
            update { it.copy(autoStartOnBoot = turningOn) }
            if (turningOn) AutoStart.askPermissionIfNeeded(context)
        }, tag = "setting_autostart")
        Caption(t("On Android 10 and newer, allow \"Display over other apps\" for LibreTV when asked — the TV needs it to open LibreTV at start-up."))
        TvTextField(t("Default User-Agent (optional)"), ua, { ua = it }, tag = "setting_ua", hint = t("Leave empty to use LibreTV's"))
        ActionButton(t("Save User-Agent"), { update { it.copy(defaultUserAgent = ua.trim().ifEmpty { null }) } })
        var udpProxy by remember(settings.udpProxy) { mutableStateOf(settings.udpProxy.orEmpty()) }
        TvTextField(t("UDP proxy (optional)"), udpProxy, { udpProxy = it }, tag = "setting_udp_proxy", hint = "192.168.1.1:4022")
        Caption(t("For udp:// and rtp:// multicast channels: the address of a udpxy proxy on your network."))
        ActionButton(t("Save proxy"), { update { it.copy(udpProxy = udpProxy.trim().ifEmpty { null }) } }, tag = "setting_udp_proxy_save")
    }
}
