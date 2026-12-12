package io.github.libretv.libretv.ui.settings

import kotlinx.coroutines.flow.first
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.libretv.libretv.data.UpDownMode
import io.github.libretv.libretv.ui.LocalGraph
import io.github.libretv.libretv.ui.LocalNavigator
import io.github.libretv.libretv.ui.Screen
import io.github.libretv.libretv.ui.components.ActionButton
import io.github.libretv.libretv.ui.components.ToggleRow
import kotlinx.coroutines.launch
import io.github.libretv.libretv.ui.t

@Composable
internal fun RemoteSection() {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val settings by graph.settings.settings.collectAsStateWithLifecycle(graph.settings.latest)
    SectionColumn {
        Heading(t("Remote control"))
        ValueRow(
            t("Up / Down while watching"),
            if (settings.upDownMode == UpDownMode.UP_NEXT_DOWN_OPTIONS) t("Up: next channel · Down: options") else t("Up and Down: change channel"),
            "setting_updown",
        ) {
            scope.launch {
                graph.settings.update {
                    it.copy(upDownMode = if (it.upDownMode == UpDownMode.ZAP) UpDownMode.UP_NEXT_DOWN_OPTIONS else UpDownMode.ZAP)
                }
            }
        }
        Caption(t("Menu or a long press of OK always opens the options. CH+ and CH− always change channel."))
        ToggleRow(t("Swap channel up and down"), settings.invertChannelKeys, {
            scope.launch { graph.settings.update { it.copy(invertChannelKeys = !it.invertChannelKeys) } }
        }, tag = "setting_invert_channel_keys")
        Caption(t("Up and CH+ go to the previous channel, Down and CH− to the next."))
        ToggleRow(t("Left / Right change channel"), settings.leftRightZap, {
            scope.launch { graph.settings.update { it.copy(leftRightZap = !it.leftRightZap) } }
        }, tag = "setting_left_right_zap")
        Caption(t("When on, the channel list and groups are on OK → Channels."))
        ToggleRow(t("OK opens the channel list"), settings.okOpensChannelList, {
            scope.launch { graph.settings.update { it.copy(okOpensChannelList = !it.okOpensChannelList, okShowsInfo = false) } }
        }, tag = "setting_ok_list")
        // A viewer's email: OK shows what's on, and it goes away by itself.
        ToggleRow(t("OK shows the info bar"), settings.okShowsInfo, {
            scope.launch { graph.settings.update { it.copy(okShowsInfo = !it.okShowsInfo, okOpensChannelList = false) } }
        }, tag = "setting_ok_info")
        Caption(t("Hold OK or press Menu for the player options."))
        ToggleRow(t("Loop lists"), settings.wrapLists, {
            scope.launch { graph.settings.update { it.copy(wrapLists = !it.wrapLists) } }
        }, tag = "setting_wrap_lists")
        Caption(t("Down on the last channel or TV guide row goes back to the first. The channel list and the option cards also go round the other way."))
        ToggleRow(t("Media buttons change channel"), settings.mediaButtons, {
            scope.launch { graph.settings.update { it.copy(mediaButtons = !it.mediaButtons) } }
        }, tag = "setting_media_buttons")
        Caption(t("Next and Previous on headphones, Bluetooth remotes and car steering wheels switch channels, and Play/Pause pauses."))
        ToggleRow(t("Left goes back to aired programmes"), settings.leftToArchive, {
            scope.launch { graph.settings.update { it.copy(leftToArchive = !it.leftToArchive) } }
        }, tag = "setting_left_archive")
        Caption(t("TV guide, channels with an archive: Left moves to programmes you can watch again. Hold Left for the groups."))
        val nav = LocalNavigator.current
        ActionButton(t("Option cards (show, hide, order)"), { nav.push(Screen.OptionCards) }, tag = "setting_option_cards")
        ActionButton(t("Remote buttons"), { nav.push(Screen.RemoteButtonSettings) }, tag = "setting_remote_buttons")
    }
}
