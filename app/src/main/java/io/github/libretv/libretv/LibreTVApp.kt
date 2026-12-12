package io.github.libretv.libretv

import android.app.Application
import io.github.libretv.libretv.ui.images.buildImageLoader
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class LibreTVApp : Application(), SingletonImageLoader.Factory {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        // The language table's state is made here, before any screen draws: made first by a background thread (a restore)
        // while a screen was drawing, reading it closed LibreTV ("created after the snapshot was taken", restore tests).
        io.github.libretv.libretv.ui.I18n.current
        io.github.libretv.libretv.data.Logs.keepCrashes(this)
        io.github.libretv.libretv.data.EventLog.init(this)
        graph = AppGraph(this)
        // Useful features on by default, also for earlier installs, once.
        graph.appScope.launch(kotlinx.coroutines.Dispatchers.IO) { graph.settings.turnOnNewDefaults() }
        // "Logos folder": its pictures are read at start and whenever another folder is picked.
        graph.appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            graph.settings.settings.map { it.logoFolder }.distinctUntilChanged().collect { io.github.libretv.libretv.ui.components.LocalLogos.index(this@LibreTVApp, it) }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        io.github.libretv.libretv.ui.components.LogoUrls.init(this)
        return buildImageLoader(this, graph.http)
    }
}
