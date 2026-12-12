package io.github.libretv.libretv

import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.libretv.libretv.core.xtream.XtreamCredentials
import io.github.libretv.libretv.data.BufferPreset
import io.github.libretv.libretv.data.SyncProgress
import io.github.libretv.libretv.data.UpDownMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsTest {

    @get:Rule
    val rule = createEmptyComposeRule()

    @get:Rule
    val smokeReset = SmokeResetRule()

    private lateinit var fixtures: FixtureServer
    private var scenario: ActivityScenario<LibreTVActivity>? = null
    private val graph get() = ApplicationProvider.getApplicationContext<LibreTVApp>().graph

    @Before
    fun setUp() {
        forceEnglish()
        fixtures = FixtureServer().start()
    }

    @After
    fun tearDown() {
        scenario?.close()
        fixtures.shutdown()
    }

    private fun launchWith(xtream: Boolean) {
        runBlocking {
            val id = if (xtream) {
                graph.playlists.addXtream("Fixture Xtream", XtreamCredentials(fixtures.url("/").trimEnd('/'), "u", "p"), preferHls = true)
            } else {
                graph.playlists.addM3uUrl("Fixture", fixtures.url("/list.m3u"), null, null)
            }
            graph.playlists.sync(id).first { it is SyncProgress.Done || it is SyncProgress.Failed }
            graph.settings.update { it.copy(activePlaylistId = id, startFullscreen = true) } // these flows start from fullscreen
        }
        scenario = ActivityScenario.launch(LibreTVActivity::class.java)
        rule.waitUntil(15_000) { graph.player.engine.state.value.isPlaying }
        rule.waitForIdle()
        // Left opens the rail on "All channels"; Settings is the last entry (after 2 groups).
        rule.openCategories()
        rule.downUntilFocused("Settings", tries = 40) // the rail grows with every playlist and group the suite adds
        Remote.ok()
        rule.waitUntil(5_000) { rule.onAllNodesWithTagExists("settings_screen") }
        rule.waitForIdle()
    }

    /** On a short screen (a TV, a phone turned sideways) the list scrolls to the last section, "About", instead of hiding its name. */

    /** Left from a section's settings landed on the section beside them, not the one open. */
    @Test
    @Smoke
    fun leftFromASectionsSettingsReturnsToThatSection() {
        launchWith(xtream = false)
        rule.downUntilFocused("Playback")
        Remote.ok()
        rule.waitForIdle()
        Remote.right()
        Remote.down(8) // well down the Playback settings, level with a section further down the list
        rule.waitForIdle()
        Remote.left()
        rule.waitUntil(3_000) { runCatching { rule.onNodeWithTag("section_player").assertIsFocused() }.isSuccess }
    }

    @Test
    fun theLastSectionComesIntoViewOnAShortScreen() {
        val automation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.setRotation(android.app.UiAutomation.ROTATION_FREEZE_90)
        try {
            launchWith(xtream = false)
            rule.waitUntil(5_000) { rule.onAllNodesWithTagExists("section_general") }
            repeat(12) { Remote.down(); rule.waitForIdle() } // to the last section
            val about = rule.onNodeWithTag("section_about").fetchSemanticsNode()
            val screen = rule.onRoot().fetchSemanticsNode().size.height
            // Squeezed by the sections above, it was 0 px tall: a blank row that still opened "About".
            org.junit.Assert.assertTrue("About has room for its name (${about.size})", about.size.height > 0)
            org.junit.Assert.assertTrue(
                "About is on screen (bottom ${about.positionInRoot.y + about.size.height} of $screen)",
                about.positionInRoot.y + about.size.height <= screen,
            )
        } finally {
            automation.setRotation(android.app.UiAutomation.ROTATION_UNFREEZE)
        }
    }

    /** Asked by a viewer coming from an alternative player: hiding groups (categories) opens from Settings too. */
    @Test
    fun manageGroupsOpensFromSettings() {
        launchWith(xtream = false)
        rule.onNodeWithTag("section_appearance").activate()
        rule.waitUntil(5_000) { rule.onAllNodesWithTagExists("setting_manage_groups") }
        rule.onNodeWithTag("setting_manage_groups").activate()
        rule.waitUntil(5_000) { rule.onAllNodesWithTagExists("manage_groups") }
        // Sam: hide or show every group at once.
        val pid = runBlocking { graph.settings.settings.first().activePlaylistId!! }
        rule.onNodeWithTag("groups_hide_all").activate()
        rule.waitUntil(5_000) { runBlocking { graph.db.channels().allGroups(pid).first() }.all { it.hidden } }
        rule.onNodeWithTag("groups_show_all").activate()
        rule.waitUntil(5_000) { runBlocking { graph.db.channels().allGroups(pid).first() }.none { it.hidden } }
    }

    /** Asked by a viewer with 50,000 channels: with "Don't load hidden groups" on, a hidden group's channels are left out. */
    @Test
    fun hiddenGroupsCanBeLeftOutOfThePlaylist() {
        launchWith(xtream = false)
        val pid = runBlocking { graph.settings.settings.first().activePlaylistId!! }
        runBlocking { graph.channels.setGroupHidden(pid, "Entertainment", true) }
        rule.onNodeWithTag("section_playlists").activate()
        rule.waitUntil(5_000) { rule.onAllNodesWithTagExists("setting_skip_hidden") }
        rule.onNodeWithTag("setting_skip_hidden").activate()
        try {
            rule.waitUntil(30_000) { runBlocking { graph.db.channels().count(pid) } == 2 } // News & Sports only
        } finally {
            runBlocking { graph.settings.update { it.copy(skipHiddenGroups = false) } }
        }
    }

    @Test
    fun changeBufferPresetPersists() {
        launchWith(xtream = false)
        rule.onNodeWithTag("section_player").activate()
        rule.waitUntil(3_000) { rule.onAllNodesWithTagExists("setting_buffer") }
        rule.onNodeWithTag("setting_buffer").activate() // Normal → Stable
        rule.waitUntil(3_000) { runBlocking { graph.settings.settings.first().bufferPreset == BufferPreset.LARGE } }
    }

    @Test
    fun addManualEpgSourceAndRefresh() {
        launchWith(xtream = false)
        rule.onNodeWithTag("section_guide").activate()
        rule.waitUntil(3_000) { rule.onAllNodesWithTagExists("epg_url") }
        rule.onNodeWithTag("epg_url").activate()
        rule.onNodeWithTag("epg_url_input").performTextInput(fixtures.url("/epg.xml?manual=1"))
        rule.onNodeWithTag("epg_add").activate()
        rule.waitUntil(5_000) { runBlocking { graph.db.epg().observeSources().first().size == 2 } }
        rule.waitUntil(5_000) { rule.textExists("manual=1") }
        rule.onNodeWithTag("epg_refresh").activate()
        rule.waitUntil(10_000) { runBlocking { graph.db.epg().observeSources().first().all { it.lastSyncAt != null } } }
    }

    /** with two playlists there was no way to switch in Settings (tapping a playlist did nothing). */
    @Test
    fun anotherPlaylistCanBeMadeActiveFromSettings() {
        launchWith(xtream = false)
        // Added once Settings is open (a second playlist adds an entry to the categories the setup walks through).
        val other = runBlocking {
            graph.playlists.addM3uUrl("Second", fixtures.url("/flussonic.m3u"), null, null).also { id ->
                graph.playlists.sync(id).first { it is SyncProgress.Done || it is SyncProgress.Failed }
            }
        }
        rule.onNodeWithTag("section_playlists").activate()
        rule.waitUntil(3_000) { rule.onAllNodesWithTagExists("playlist_use_0") || rule.onAllNodesWithTagExists("playlist_use_1") }
        val use = if (rule.onAllNodesWithTagExists("playlist_use_0")) "playlist_use_0" else "playlist_use_1"
        rule.onNodeWithTag(use).activate()
        rule.waitUntil(5_000) { runBlocking { graph.settings.settings.first().activePlaylistId } == other }
        rule.waitUntil(5_000) { !rule.onAllNodesWithTagExists("settings_screen") }
        rule.waitUntil(10_000) { graph.player.current.value?.playlistId == other }
    }

    @Test
    fun deletePlaylistReturnsToWelcomeWhenNoneLeft() {
        launchWith(xtream = false)
        rule.onNodeWithTag("section_playlists").activate()
        rule.waitUntil(3_000) { rule.onAllNodesWithTagExists("playlist_delete_0") }
        rule.onNodeWithTag("playlist_delete_0").activate()
        rule.waitUntil(3_000) { rule.onAllNodesWithTagExists("confirm_delete") }
        rule.onNodeWithTag("confirm_delete").activate()
        rule.waitUntil(5_000) { rule.onAllNodesWithTagExists("welcome_screen") }
        assertEquals(0, runBlocking { graph.db.playlists().all().size })
    }

    @Test
    fun editPlaylistSavesNewDetailsAndReloads() {
        launchWith(xtream = true)
        rule.onNodeWithTag("section_playlists").activate()
        rule.waitUntil(3_000) { rule.onAllNodesWithTagExists("playlist_edit_0") }
        rule.onNodeWithTag("playlist_edit_0").activate()
        rule.waitUntil(5_000) { rule.onAllNodesWithTagExists("add_playlist_screen") }
        rule.waitUntil(3_000) { rule.textExists("Fixture Xtream") } // the saved details are filled in
        rule.onNodeWithTag("field_name").activate()
        rule.onNodeWithTag("field_name_input").performTextClearance()
        rule.onNodeWithTag("field_name_input").performTextInput("Home IPTV")
        rule.onNodeWithTag("save_playlist").activate()
        rule.waitUntil(10_000) { runBlocking { graph.db.playlists().all().single().name == "Home IPTV" } }
        val p = runBlocking { graph.db.playlists().all().single() }
        assertEquals("login is kept unless changed", "p", p.xtreamPass)
        rule.waitUntil(15_000) { runBlocking { graph.db.playlists().all().single().lastSyncAt != null } }
    }

    @Test
    fun remoteControlModeSwitchesUpDown() {
        launchWith(xtream = false)
        rule.onNodeWithTag("section_remote").activate()
        rule.waitUntil(3_000) { rule.onAllNodesWithTagExists("setting_updown") }
        rule.onNodeWithTag("setting_updown").activate()
        rule.waitUntil(3_000) { runBlocking { graph.settings.settings.first().upDownMode == UpDownMode.ZAP } }
        rule.waitUntil(3_000) { rule.textExists("Up and Down: change channel") }
    }

    @Test
    fun confirmExitCanBeTurnedOff() {
        launchWith(xtream = false)
        rule.onNodeWithTag("section_general").activate()
        rule.waitUntil(3_000) { rule.onAllNodesWithTagExists("setting_confirm_exit") }
        rule.onNodeWithTag("setting_confirm_exit").activate()
        rule.waitUntil(3_000) { runBlocking { !graph.settings.settings.first().confirmExit } }
    }

    @Test
    fun guideKeepsTheChosenNumberOfPastDays() {
        launchWith(xtream = false)
        rule.onNodeWithTag("section_guide").activate()
        rule.waitUntil(3_000) { rule.onAllNodesWithTagExists("setting_epg_past_days") }
        rule.onNodeWithTag("setting_epg_past_days").activate() // 1 → 2 days
        rule.waitUntil(3_000) { runBlocking { graph.settings.settings.first().epgPastDays == 2 } }
    }

    @Test
    fun xtreamAccountStatusShown() {
        launchWith(xtream = true)
        rule.onNodeWithTag("section_playlists").activate()
        rule.waitUntil(8_000) { rule.textExists("Active") && rule.textExists("Expires") }
    }

    @Test
    fun appearanceAndRecentChoicesPersist() {
        launchWith(xtream = false)
        rule.onNodeWithTag("section_appearance").activate()
        rule.waitUntil(3_000) { rule.onAllNodesWithTagExists("setting_panel_timeout") }
        rule.onNodeWithTag("setting_panel_timeout").activate() // 10 s → 20 s
        rule.onNodeWithTag("setting_guide_highlight").activate() // On-air → Progress only
        rule.onNodeWithTag("setting_list_programme").activate()
        rule.waitUntil(3_000) {
            runBlocking { graph.settings.settings.first().let { it.panelTimeoutSec == 20 && it.guideHighlight == io.github.libretv.libretv.data.GuideHighlight.PROGRESS && !it.listShowProgramme } }
        }
        rule.onNodeWithTag("section_other").activate()
        rule.waitUntil(3_000) { rule.onAllNodesWithTagExists("setting_recent_count") }
        rule.onNodeWithTag("setting_recent_count").activate() // 50 → 100
        rule.waitUntil(3_000) { runBlocking { graph.settings.settings.first().recentCount == 100 } }
    }

    /** how early recordings start and how late they end, instead of a fixed 1 and 2 minutes. */
    @Test
    fun recordingPaddingIsChosenInSettings() {
        launchWith(xtream = false)
        rule.onNodeWithTag("section_recording").activate()
        rule.waitUntil(5_000) { rule.onAllNodesWithTagExists("setting_record_early") }
        rule.onNodeWithTag("setting_record_early").activate()
        rule.onNodeWithTag("setting_record_late").activate()
        rule.waitUntil(3_000) { runBlocking { graph.settings.settings.first() }.let { it.recordEarlyMin == 2 && it.recordLateMin == 5 } }
        rule.waitUntil(3_000) { rule.textExists("5 min") }
    }


}
