package io.github.libretv.libretv

import android.view.KeyEvent
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.libretv.libretv.data.SyncProgress
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * with the remote: the reporter's playlist line (Cyrillic name, no tvg-id,
 * `catchup="flussonic" catchup-days="3"`) and "Left goes back to aired programmes" turned on.
 */
@RunWith(AndroidJUnit4::class)
class ArchiveTest {

    @get:Rule
    val rule = createEmptyComposeRule()

    @get:Rule
    val smokeReset = SmokeResetRule()

    private lateinit var fixtures: FixtureServer
    private lateinit var scenario: ActivityScenario<LibreTVActivity>
    private val graph get() = ApplicationProvider.getApplicationContext<LibreTVApp>().graph

    @Before
    fun setUp() {
        forceEnglish()
        fixtures = FixtureServer().start()
        runBlocking {
            val id = graph.playlists.addM3uUrl("Flussonic", fixtures.url("/flussonic.m3u"), null, null)
            graph.playlists.sync(id).first { it is SyncProgress.Done || it is SyncProgress.Failed }
            graph.settings.update { it.copy(activePlaylistId = id, startFullscreen = true, leftToArchive = true) }
        }
        scenario = ActivityScenario.launch(LibreTVActivity::class.java)
        rule.waitUntil(20_000) { graph.player.engine.state.value.isPlaying }
        rule.waitForIdle()
        Remote.right()
        rule.waitUntil(5_000) { rule.onAllNodesWithTagExists("guide_screen") }
        // "НТВ HD" finds its own programmes by name (not those of "Первый канал HD", listed first).
        rule.waitUntil(5_000) { rule.textExists("НТВ Show 3") } // on air
        rule.waitForIdle()
    }

    @After
    fun tearDown() {
        scenario.close()
        fixtures.shutdown()
    }

    private fun focusedOn(title: String) = rule.onAllNodes(hasTestTag("guide_focused") and hasAnyDescendant(hasText(title)), useUnmergedTree = true)
        .fetchSemanticsNodes().isNotEmpty()

    @Test
    fun leftGoesToWhatAiredWhichPlaysFromTheFirstArchiveLinkTheServerKnows() {
        Remote.left()
        rule.waitUntil(3_000) { focusedOn("НТВ Show 2") }
        assertTrue("↺ on what aired", rule.onAllNodesWithContentDescriptionExists("Catch-up"))
        assertFalse("no groups column", rule.onAllNodesWithTagExists("guide_groups"))
        Remote.ok()
        rule.waitUntil(5_000) { graph.player.catchup.value != null && !rule.onAllNodesWithTagExists("guide_screen") }
        // The server answers the archive- and index- links with a page, as the reporter's does.
        rule.waitUntil(20_000) { graph.player.engine.state.value.isPlaying && graph.player.engine.currentUrl.orEmpty().contains("/channel/n595c8c2e/timeshift_abs-") }
        assertTrue("the token stays on the link", graph.player.engine.currentUrl.orEmpty().endsWith("?q=a"))
    }
    /** Batch-1 journey: Left into archive, play catch-up, then Back returns to live. */
    @Test
    @Smoke
    fun archiveLeftPlaysAndBackReturnsToLive() {
        Remote.left()
        rule.waitUntil(3_000) { focusedOn("НТВ Show 2") }
        assertTrue("↺ on what aired", rule.onAllNodesWithContentDescriptionExists("Catch-up"))
        assertFalse("no groups column", rule.onAllNodesWithTagExists("guide_groups"))
        Remote.ok()
        rule.waitUntil(5_000) { graph.player.catchup.value != null && !rule.onAllNodesWithTagExists("guide_screen") }
        rule.waitUntil(20_000) { graph.player.engine.state.value.isPlaying && graph.player.engine.currentUrl.orEmpty().contains("/channel/n595c8c2e/timeshift_abs-") }
        assertTrue("the token stays on the link", graph.player.engine.currentUrl.orEmpty().endsWith("?q=a"))
        // Back returns to live TV (guide screen expected).
        Remote.back()
        rule.waitUntil(5_000) { rule.onAllNodesWithTagExists("guide_screen") }
        rule.waitUntil(10_000) { graph.player.engine.state.value.isPlaying }
    }

    @Test
    fun aLongLeftOpensTheGroups() {
        Remote.hold(KeyEvent.KEYCODE_DPAD_LEFT)
        rule.waitUntil(3_000) { rule.onAllNodesWithTagExists("guide_groups") }
    }

    @Test
    fun theGuideReachesAsFarBackAsTheArchiveAlsoWhereItHasNoProgrammes() {
        Remote.press(KeyEvent.KEYCODE_MEDIA_REWIND, 14) // 28 hours back: more than the one day kept by default
        rule.waitForIdle()
        Remote.ok()
        rule.waitUntil(5_000) { graph.player.catchup.value != null && !rule.onAllNodesWithTagExists("guide_screen") }
        val start = graph.player.catchup.value!!.startMs
        assertTrue("over a day ago", start < System.currentTimeMillis() - 25 * 3_600_000L)
        rule.waitUntil(20_000) { graph.player.engine.state.value.isPlaying }
    }
}
