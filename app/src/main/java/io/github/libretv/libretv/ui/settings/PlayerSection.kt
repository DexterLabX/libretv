package io.github.libretv.libretv.ui.settings

import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import io.github.libretv.libretv.data.AppSettings
import io.github.libretv.libretv.data.BufferPreset
import io.github.libretv.libretv.data.DisplayMode
import io.github.libretv.libretv.ui.LocalGraph
import io.github.libretv.libretv.ui.components.ActionButton
import io.github.libretv.libretv.ui.components.FocusSurface
import io.github.libretv.libretv.ui.components.ToggleRow
import io.github.libretv.libretv.ui.theme.Tokens
import kotlinx.coroutines.launch
import io.github.libretv.libretv.ui.t
import io.github.libretv.libretv.ui.tf

@Composable
internal fun PlayerSection() {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val settings by graph.settings.settings.collectAsStateWithLifecycle(graph.settings.latest)
    fun update(transform: (AppSettings) -> AppSettings) = scope.launch { graph.settings.update(transform) }
    SectionColumn {
        Heading(t("Playback"))
        val label = settings.bufferPreset.label
        FocusSurface(onClick = { update { it.copy(bufferPreset = nextPreset(it.bufferPreset)) } }, modifier = Modifier.fillMaxWidth().testTag("setting_buffer")) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t("Buffer size"), modifier = Modifier.weight(1f), style = TextStyle(color = Tokens.Text, fontSize = Tokens.BodySize))
                Text(label, style = TextStyle(color = Tokens.Cyan, fontSize = Tokens.BodySize, fontWeight = FontWeight.SemiBold))
            }
        }
        Caption(t("A bigger buffer helps if channels often pause to load; a smaller one changes channels faster on a good connection."))
        ToggleRow(t("Prefer software video decoder"), settings.preferSoftwareDecoder, { update { it.copy(preferSoftwareDecoder = !it.preferSoftwareDecoder) } }, tag = "setting_software")
        ToggleRow(t("Prefer software audio decoder"), settings.preferSoftwareAudio, { update { it.copy(preferSoftwareAudio = !it.preferSoftwareAudio) } }, tag = "setting_software_audio")
        Caption(t("Turn on if a channel plays without sound or the sound stutters."))
        ToggleRow(t("Audio passthrough (Dolby, DTS)"), settings.audioPassthrough, { update { it.copy(audioPassthrough = !it.audioPassthrough) } }, tag = "setting_passthrough")
        Caption(t("Surround sound goes to the TV, soundbar or receiver as it is, when it can take it. Turn off if one gives no sound: LibreTV then decodes it."))
        ToggleRow(t("Always highest quality"), settings.highestQuality, { update { it.copy(highestQuality = !it.highestQuality) } }, tag = "setting_highest_quality")
        Caption(t("Off: automatic — the quality follows your connection."))
        ToggleRow(t("Tunneled playback"), settings.tunneling, { update { it.copy(tunneling = !it.tunneling) } }, tag = "setting_tunneling")
        ToggleRow(t("Match TV refresh rate to video"), settings.matchRefreshRate, { update { it.copy(matchRefreshRate = !it.matchRefreshRate) } }, tag = "setting_afr")
        Caption(t("Refresh-rate matching removes judder on 25/50 fps channels; the screen may blink when it switches."))
        ToggleRow(t("Prefer surround sound (5.1/7.1) when a channel has it"), settings.preferSurround, { update { it.copy(preferSurround = !it.preferSurround) } }, tag = "setting_surround")
        ValueRow(t("Audio sync"), io.github.libretv.libretv.ui.player.audioSyncLabel(settings.audioOffsetMs), "setting_audio_sync") {
            update { it.copy(audioOffsetMs = listOf(0, 50, 100, 150, 200, 300, 400, 500, -500, -400, -300, -200, -150, -100, -50).after(it.audioOffsetMs)) }
        }
        ToggleRow(t("Black screen while switching channels"), settings.blackOnSwitch, { update { it.copy(blackOnSwitch = !it.blackOnSwitch) } }, tag = "setting_black")
        ToggleRow(t("Use TextureView for the video"), settings.videoTextureView, { update { it.copy(videoTextureView = !it.videoTextureView) } }, tag = "setting_texture_view")
        Caption(t("Keeps the last picture on screen while switching (some TVs turn green without it); may cost HDR or overlays on others."))
        ToggleRow(t("Rewind live TV"), settings.liveRewind, { update { it.copy(liveRewind = !it.liveRewind) } }, tag = "setting_live_rewind")
        if (settings.liveRewind) {
            ValueRow(t("Keep the last"), tf("%d min", settings.liveRewindMinutes), "setting_live_rewind_minutes") {
                update { it.copy(liveRewindMinutes = listOf(15, 30, 60, 120).after(it.liveRewindMinutes)) }
            }
        }
        Caption(t("Pause and go back on any live channel: LibreTV keeps the last minutes on the device while you watch (about 1 GB an hour in HD). Channels take a moment longer to start."))
        // how far Left/Right skip in the archive (to jump past adverts).
        ValueRow(t("Skip with Left/Right in the archive"), settings.archiveSkipSec.let { if (it < 60) tf("%d s", it) else tf("%d min", it / 60) }, "setting_archive_skip") {
            update { it.copy(archiveSkipSec = listOf(5, 10, 15, 30, 60, 120, 300).after(it.archiveSkipSec)) }
        }
        ToggleRow(t("Speed button for films and episodes"), settings.filmSpeed, { update { it.copy(filmSpeed = !it.filmSpeed) } }, tag = "setting_film_speed")
        Caption(t("Play films and episodes from 0.5× to 2×. Live channels always play at normal speed."))
        ToggleRow(t("Multi-view: one big picture and three small"), settings.multiViewBig, { update { it.copy(multiViewBig = !it.multiViewBig) } }, tag = "setting_multiview_big")
        Caption(t("Off: four pictures of the same size."))
        ToggleRow(t("Play from another playlist when a channel can't play"), settings.failoverToOtherPlaylists, { update { it.copy(failoverToOtherPlaylists = !it.failoverToOtherPlaylists) } }, tag = "setting_failover")
        ToggleRow(t("Play a channel's repeats as its sources"), settings.repeatsAsSources, { update { it.copy(repeatsAsSources = !it.repeatsAsSources) } }, tag = "setting_repeats_as_sources")
        Caption(t("Multi-source lists (one channel listed with several links) show one row; the player's Sources option picks a link."))
        // Only with repeats as sources: the player looks up a channel's other links then.
        if (settings.repeatsAsSources) {
            ToggleRow(t("Try the channel's other sources in the same list"), settings.failoverWithinPlaylist, { update { it.copy(failoverWithinPlaylist = !it.failoverWithinPlaylist) } }, tag = "setting_failover_siblings")
            Caption(t("Multi-source lists (one channel listed with several links) play the next link when one fails."))
        }
        ToggleRow(t("Try catch-up even when the playlist says nothing about it"), settings.catchupGuess, { update { it.copy(catchupGuess = !it.catchupGuess) } }, tag = "setting_catchup_guess")
        ToggleRow(t("Always open channels in another player"), settings.alwaysExternalPlayer, { update { it.copy(alwaysExternalPlayer = !it.alwaysExternalPlayer) } }, tag = "setting_external")
        ToggleRow(t("Picture-in-picture when Home is pressed"), settings.pipOnHome, { update { it.copy(pipOnHome = !it.pipOnHome) } }, tag = "setting_pip_home")
        ToggleRow(t("Play the next episode automatically"), settings.autoNextEpisode, { update { it.copy(autoNextEpisode = !it.autoNextEpisode) } }, tag = "setting_auto_next")
        val captionContext = androidx.compose.ui.platform.LocalContext.current
        ActionButton(t("Subtitle style (TV settings)"), {
            runCatching { captionContext.startActivity(android.content.Intent(android.provider.Settings.ACTION_CAPTIONING_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }, tag = "setting_caption_style")
        Caption(t("Subtitles use the size, colour and background chosen in the TV's caption settings."))
        Heading(t("For all channels"))
        ValueRow(
            t("Audio language"),
            settings.preferredAudioLanguage?.let { java.util.Locale.forLanguageTag(it).displayLanguage.ifBlank { it } } ?: t("Not set"),
            "setting_audio_lang",
        ) { if (settings.preferredAudioLanguage != null) update { it.copy(preferredAudioLanguage = null) } }
        Caption(t("Choose it while watching: Down → Audio → \"Use this language for all channels\". OK here clears it."))
        ToggleRow(t("Subtitles on"), settings.subtitlesForAll, { update { it.copy(subtitlesForAll = !it.subtitlesForAll) } }, tag = "setting_subs_all")
        ToggleRow(t("Subtitles on for English channels"), settings.englishSubtitles, { update { it.copy(englishSubtitles = !it.englishSubtitles) } }, tag = "setting_subs_english")
        ValueRow(t("Display mode"), settings.displayMode.label, "setting_display_mode") { update { it.copy(displayMode = DisplayMode.entries.after(it.displayMode)) } }
        ValueRow(t("Zoom"), "${settings.zoomPercent}%", "setting_zoom") { update { it.copy(zoomPercent = listOf(100, 110, 120, 130, 140, 150).after(it.zoomPercent)) } }
    }
}

private fun nextPreset(p: BufferPreset) = BufferPreset.entries[(p.ordinal + 1) % BufferPreset.entries.size]
