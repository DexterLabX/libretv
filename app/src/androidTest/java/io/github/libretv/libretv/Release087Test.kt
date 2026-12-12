package io.github.libretv.libretv

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.libretv.libretv.data.AppSettings
import io.github.libretv.libretv.data.SyncProgress
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** LibreTV on a TV remote: the archive clock in the channel list. */
@RunWith(AndroidJUnit4::class)
class Release087Test {

    @get:Rule
    val rule = createEmptyComposeRule()

    private val fixtures = FixtureServer().start()
    private var scenario: ActivityScenario<LibreTVActivity>? = null
    private val graph get() = ApplicationProvider.getApplicationContext<LibreTVApp>().graph
    private var playlistId = 0L

    @After
    fun tearDown() {
        scenario?.close()
        fixtures.shutdown()
    }

    private fun start(configure: (AppSettings) -> AppSettings = { it }) {
        runBlocking {
            playlistId = graph.playlists.addM3uUrl("Fixture", fixtures.url("/list.m3u"), null, null)
            graph.playlists.sync(playlistId).first { it is SyncProgress.Done || it is SyncProgress.Failed }
            graph.settings.update { configure(it.copy(activePlaylistId = playlistId, startFullscreen = true)) }
        }
        scenario = ActivityScenario.launch(LibreTVActivity::class.java)
        rule.waitUntil(15_000) { graph.player.engine.state.value.isPlaying }
        rule.waitForIdle()
    }

    private fun shows(tag: String, text: String) =
        rule.onAllNodes(hasTestTag(tag) and (hasText(text, substring = true) or hasAnyDescendant(hasText(text, substring = true))), useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()

    private fun openChannelList() {
        Remote.down()
        rule.waitUntil(3_000) { rule.onAllNodesWithTagExists("options_panel") }
        repeat(30) { if (runCatching { rule.onNodeWithTag("option_channels").assertIsFocused() }.isFailure) { Remote.left(); rule.waitForIdle() } }
        Remote.ok()
        rule.waitUntil(5_000) { rule.onAllNodesWithTagExists("channel_panel") }
    }

    /** a channel with an archive has a clock after its name; the others don't. */
    @Test
    fun aChannelWithAnArchiveShowsAClockInTheChannelList() {
        start()
        openChannelList()
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("channel_archive"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals("only Aurora News has an archive", 1, rule.onAllNodes(hasTestTag("channel_archive"), useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    /** a car screen gets the TV layout but has no remote; tapping the group's name opens the groups. */
    @Test
    fun tappingTheGroupNameAboveTheChannelsOpensTheGroups() {
        start()
        openChannelList()
        rule.onNodeWithTag("channel_panel_title").performClick()
        rule.waitUntil(3_000) { rule.onAllNodesWithTagExists("categories_rail") }
    }

    /** the channel counts beside the groups can be turned off (Settings → Appearance). */
    @Test
    fun groupCountsCanBeTurnedOff() {
        start { it.copy(groupCounts = false) }
        openChannelList()
        Remote.left()
        rule.waitUntil(3_000) { rule.onAllNodesWithTagExists("categories_rail") }
        rule.waitForIdle()
        assertEquals(0, rule.onAllNodes(hasTestTag("group_count"), useUnmergedTree = true).fetchSemanticsNodes().size)
        repeat(4) { if (!rule.onAllNodesWithTagExists("guide_screen")) { Remote.back(); rule.waitForIdle() } }
        rule.waitUntil(5_000) { rule.onAllNodesWithTagExists("guide_screen") }
        Remote.left(); rule.waitUntil(3_000) { rule.onAllNodesWithTagExists("guide_groups") }
        rule.waitForIdle()
        assertEquals(0, rule.onAllNodes(hasTestTag("group_count"), useUnmergedTree = true).fetchSemanticsNodes().size)
    }
}
