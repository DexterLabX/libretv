package io.github.libretv.libretv.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.TextStyle
import androidx.tv.material3.Text
import io.github.libretv.libretv.BuildConfig
import io.github.libretv.libretv.ui.components.ActionButton
import io.github.libretv.libretv.ui.theme.Tokens
import kotlinx.coroutines.launch
import io.github.libretv.libretv.ui.t

@Composable
internal fun AboutSection() {
    SectionColumn {
        Heading("${io.github.libretv.libretv.APP_NAME} ${BuildConfig.VERSION_NAME}")
        Caption(t("A player for your own IPTV playlists. LibreTV doesn't provide any channels or content."))
        Text(t("Licence: GNU GPL v3.0"), style = TextStyle(color = Tokens.Text, fontSize = Tokens.BodySize))
        val context = androidx.compose.ui.platform.LocalContext.current
        val scope = rememberCoroutineScope()
        ActionButton(t("Share recent log"), { scope.launch { io.github.libretv.libretv.data.Logs.share(context) } }, tag = "about_share_logs")
        Caption(t("Shares LibreTV's recent log as a text file. Links are cut down to their server name and logins are taken out."))
        Heading(t("Legal"))
        Caption(t("LibreTV is a player only. It does not provide, host or store any channels, playlists or streams."))
        Caption(t("You add your own subscription from your own provider, and you are responsible for having the right to watch it."))
        Caption(t("No accounts, no ads and no tracking: your logins stay on this device."))
        Caption(
            t("Open-source components: AndroidX Media3 (ExoPlayer), Jetpack Compose & Compose for TV, Room, WorkManager, ") +
                t("DataStore, Paging (Apache-2.0); OkHttp & Okio, Moshi (Apache-2.0); Coil (Apache-2.0); XZ for Java (0BSD); Kotlin (Apache-2.0); ") +
                t("Jellyfin FFmpeg decoder and FFmpeg (GPL-3.0)."),
        )
    }
}
