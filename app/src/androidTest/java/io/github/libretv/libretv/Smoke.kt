package io.github.libretv.libretv

/** Marks a test as part of the @Smoke gate. */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class Smoke

/** The app process takes its language from its own settings; force English so the gate's asserts are locale-independent. */
/** Restores the settings every gate journey depends on, before each test: English UI, no last
 *  channel to resume, no active playlist (each class's @Before adds its own); startFullscreen is left to each class's @Before. */
class SmokeResetRule : org.junit.rules.TestWatcher() {
    override fun starting(description: org.junit.runner.Description) {
        val graph = androidx.test.core.app.ApplicationProvider.getApplicationContext<LibreTVApp>().graph
        kotlinx.coroutines.runBlocking {
            // The group (category) picked in a previous test would filter the guide and the channel list here.
            graph.settings.update { it.copy(language = "en", lastChannelKey = null, lastChannelPlaylistId = null, lastGroup = null, favoritesOnly = false, leftToArchive = false, activePlaylistId = null) }
        }
    }
}

fun forceEnglish() {
    val graph = androidx.test.core.app.ApplicationProvider.getApplicationContext<LibreTVApp>().graph
    kotlinx.coroutines.runBlocking { graph.settings.update { it.copy(language = "en") } }
}
