package io.github.libretv.libretv.ui

import android.view.KeyEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.libretv.libretv.data.db.ChannelEntity
import io.github.libretv.libretv.ui.components.KeyAction
import io.github.libretv.libretv.ui.components.LongPressDetector
import io.github.libretv.libretv.ui.components.OkPress
import io.github.libretv.libretv.ui.components.logoCandidates
import io.github.libretv.libretv.ui.components.logosToFetch
import io.github.libretv.libretv.ui.components.monogramInitials
import io.github.libretv.libretv.ui.player.optionOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UiLogicTest {

    private fun channel(logo: String?, fallback: String?) = ChannelEntity(
        playlistId = 1, stableKey = "k", number = 1, name = "N", groupName = null, logoUrl = logo, streamUrl = "s",
        tvgId = null, tvgName = null, userAgent = null, referrer = null, epgRef = null, logoFallback = fallback,
        catchupDays = null, sortIndex = 1, syncStamp = 1,
    )

    @Test
    fun focusedItemsKeepRoomAroundThem() {
        val f: (Float, Float, Float) -> Float = { o, s, c -> io.github.libretv.libretv.ui.theme.comfortScroll(o, s, c) }
        assertEquals("inside the comfortable zone: no scroll", 0f, f(400f, 60f, 1000f), 0.01f)
        assertEquals("near the bottom: scroll down until a fifth is clear", 60f, f(800f, 60f, 1000f), 0.01f)
        assertEquals("near the top: scroll back up (the heading reappears)", -150f, f(50f, 60f, 1000f), 0.01f)
        assertEquals("taller than the zone: centred", 0f, f(100f, 800f, 1000f), 0.01f)
    }

    @Test
    fun minutesLeftRoundsUp() {
        val now = 1_000_000_000L
        assertEquals(34, io.github.libretv.libretv.ui.components.minutesLeft(now + 33 * 60_000 + 1, now))
        assertEquals(1, io.github.libretv.libretv.ui.components.minutesLeft(now + 5_000, now))
        assertEquals(0, io.github.libretv.libretv.ui.components.minutesLeft(now - 5_000, now))
    }

    @Test
    fun backToLiveSitsRightAfterPause() {
        val order = listOf("option_guide", "option_playpause", "option_audio")
        val tags = listOf("option_audio", "option_live", "option_unknown", "option_playpause", "option_guide")
        assertEquals(
            listOf("option_guide", "option_playpause", "option_live", "option_audio", "option_unknown"),
            tags.sortedBy { optionOrder(order, it) },
        )
    }

    /** on TV: the options open with Channels, TV guide and Exit in view, while the focused card is on screen. */
    @Test
    fun theOptionsRowShowsItsFirstCardsOnTv() {
        val cards = io.github.libretv.libretv.data.DEFAULT_OPTION_CARDS
        assertEquals(cards.indexOf("option_guide") + 1, cards.indexOf("option_exit"))
        assertEquals(0, io.github.libretv.libretv.ui.player.firstCardShown(cards.indexOf("option_playpause")))
        assertEquals(0, io.github.libretv.libretv.ui.player.firstCardShown(5))
        assertEquals(10, io.github.libretv.libretv.ui.player.firstCardShown(12))
    }

    @Test
    fun logoModelFallsBackInOrder() {
        // Plain-http logos are tried over https first: some networks stall plain http to CDNs.
        assertEquals(
            listOf("https://a.png", "http://a.png", "https://b.png"),
            logoCandidates(channel("http://a.png", "https://b.png")),
        )
        assertEquals(listOf("https://b.png", "http://b.png"), logoCandidates(channel("  ", "http://b.png")))
        assertEquals(listOf("https://a.png", "http://a.png"), logoCandidates(channel("http://a.png", "http://a.png")))
        assertEquals(listOf("https://x/logo.svg"), logoCandidates(channel("https://x/logo.svg", null)))
        assertEquals(emptyList<String>(), logoCandidates(channel(null, null)))
    }

    @Test
    fun onlyLogosNotSavedYetAreFetched() {
        val channels = listOf(
            channel("https://a.png", null), channel("https://b.png", null),
            channel("https://a.png", null), // same logo twice: fetched once
            channel(null, null), // no logo
        )
        assertEquals(listOf("https://b.png"), logosToFetch(channels) { it == "https://a.png" })
        assertEquals(emptyList<String>(), logosToFetch(channels) { true }) // everything saved: nothing to do
    }

    @Test
    fun monogramInitials() {
        assertEquals("BO", monogramInitials("BBC One"))
        assertEquals("5", monogramInitials("5"))
        assertEquals("CO", monogramInitials("Colors"))
        assertEquals("SS", monogramInitials("Star Sports 1 HD"))
        assertEquals("?", monogramInitials("  "))
    }

    private fun down(t: Long, repeat: Int) = KeyEvent(0, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, repeat)
    private fun up(t: Long) = KeyEvent(0, t, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 0)

    @Test
    fun longPressAfterThreshold() {
        val d = LongPressDetector(thresholdMs = 500)
        assertEquals(KeyAction.None, d.onKey(down(0, 0)))
        assertEquals(KeyAction.None, d.onKey(down(250, 1)))
        assertEquals(KeyAction.Long, d.onKey(down(520, 2)))
        assertEquals(KeyAction.None, d.onKey(down(600, 3)))
        assertEquals(KeyAction.None, d.onKey(up(700)))
    }

    /** the Option cards list showed "option_record" and "option_multiview", untranslated. */
    @Test
    fun everyOptionCardHasAName() {
        val missing = io.github.libretv.libretv.data.DEFAULT_OPTION_CARDS.filter { it !in io.github.libretv.libretv.ui.organise.OPTION_CARD_TITLES }
        assertEquals(emptyList<String>(), missing)
    }

    /** a held OK opened the channel menu, and letting go picked its first item. */
    @Test
    fun okReleaseCountsOnlyOnTheCardThatSawThePress() {
        val held = OkPress(); val menuItem = OkPress(); var longs = 0
        assertFalse(held.consume(down(0, 0)) { longs++ })
        assertTrue(held.consume(down(500, 1)) { longs++ }) // the long press, once
        assertTrue(held.consume(down(550, 2)) { longs++ })
        assertEquals(1, longs)
        // The menu took focus: the rest of the hold and the release land on its first item and are dropped.
        assertTrue(menuItem.consume(down(600, 3), null))
        assertTrue(menuItem.consume(up(700), null))
        // Back on the held card later, a short press still clicks.
        assertFalse(held.consume(down(2_000, 0)) { longs++ })
        assertFalse(held.consume(up(2_100)) { longs++ })
        assertFalse(held.swallowClick)
        assertEquals(1, longs)
    }

    @Test
    fun theReleaseThatEndsALongPressIsNotAClick() {
        val card = OkPress()
        card.consume(down(0, 0)) {}
        card.consume(down(500, 1)) {}
        assertFalse(card.consume(up(600)) {}) // reaches the TV Surface (ends its pressed look)…
        assertTrue(card.swallowClick) // …but the click it reports is dropped
    }

    @Test
    fun shortPressOnRelease() {
        val d = LongPressDetector(thresholdMs = 500)
        assertEquals(KeyAction.None, d.onKey(down(0, 0)))
        assertEquals(KeyAction.Short, d.onKey(up(120)))
    }

    @Test
    fun favoritesOnlyAndPlaylistsThatAreOffShapeTheGroupLists() {
        val groups = listOf(io.github.libretv.libretv.data.db.CategoryRow("News", 3))
        val on = io.github.libretv.libretv.data.db.PlaylistEntity(id = 2, name = "Two", type = io.github.libretv.libretv.data.db.PlaylistType.M3U_URL)
        val off = io.github.libretv.libretv.data.db.PlaylistEntity(id = 3, name = "Three", type = io.github.libretv.libretv.data.db.PlaylistType.M3U_URL, enabled = false)
        val active = io.github.libretv.libretv.data.db.PlaylistEntity(id = 1, name = "One", type = io.github.libretv.libretv.data.db.PlaylistType.M3U_URL)
        val playlists = listOf(active, on, off)

        val normal = io.github.libretv.libretv.ui.guide.groupEntries(groups, playlists, activeId = 1)
        assertEquals(5, normal.count { it is io.github.libretv.libretv.ui.guide.GroupEntry.Pick })
        assertEquals(listOf("Two"), normal.filterIsInstance<io.github.libretv.libretv.ui.guide.GroupEntry.SwitchPlaylist>().map { it.playlist.name })
        // Two playlists are on, so "Favorites from all playlists" is offered; with one on, it isn't.
        assertTrue(normal.any { it is io.github.libretv.libretv.ui.guide.GroupEntry.Pick && it.category == io.github.libretv.libretv.data.Category.AllFavorites })
        val single = io.github.libretv.libretv.ui.guide.groupEntries(groups, listOf(active, off), activeId = 1)
        assertFalse(single.any { it is io.github.libretv.libretv.ui.guide.GroupEntry.Pick && it.category == io.github.libretv.libretv.data.Category.AllFavorites })

        val favOnly = io.github.libretv.libretv.ui.guide.groupEntries(groups, playlists, activeId = 1, showFavorites = false, favoritesOnly = true)
        assertEquals(listOf(io.github.libretv.libretv.data.Category.Favorites, io.github.libretv.libretv.data.Category.AllFavorites), favOnly.filterIsInstance<io.github.libretv.libretv.ui.guide.GroupEntry.Pick>().map { it.category })

        val rail = io.github.libretv.libretv.ui.player.railEntries(groups, playlists, activeId = 1, favoritesOnly = true)
        assertEquals(listOf(io.github.libretv.libretv.data.Category.Favorites, io.github.libretv.libretv.data.Category.AllFavorites), rail.filterIsInstance<io.github.libretv.libretv.ui.player.RailEntry.Pick>().map { it.category })
        assertEquals(listOf("Two"), rail.filterIsInstance<io.github.libretv.libretv.ui.player.RailEntry.SwitchPlaylist>().map { it.playlist.name })
    }

    @Test
    fun reminderCountdownShowsMinutesAndSecondsUntilTheStart() {
        assertEquals("5:00", io.github.libretv.libretv.ui.components.reminderCountdown(300_000))
        assertEquals("0:01", io.github.libretv.libretv.ui.components.reminderCountdown(1))
        assertEquals("1:05", io.github.libretv.libretv.ui.components.reminderCountdown(64_200))
        assertEquals(null, io.github.libretv.libretv.ui.components.reminderCountdown(0))
    }

    @Test
    fun guideLogosCanComeFirst() {
        val c = channel("https://playlist/a.png", "https://guide/b.png")
        assertEquals(listOf("https://playlist/a.png", "https://guide/b.png"), logoCandidates(c, guideFirst = false))
        assertEquals(listOf("https://guide/b.png", "https://playlist/a.png"), logoCandidates(c, guideFirst = true))
        assertEquals(listOf("https://playlist/a.png"), logoCandidates(channel("https://playlist/a.png", null), guideFirst = true))
    }

    @Test
    fun aPictureNamedLikeTheChannelComesFirst() {
        val pictures = io.github.libretv.libretv.ui.components.LocalLogos.pictures(
            listOf("BBC One.png" to "content://f/1", "notes.txt" to "content://f/2", "sky-news.JPG" to "content://f/3"),
        )
        assertEquals(mapOf("bbcone" to "content://f/1", "skynews" to "content://f/3"), pictures)
        val bbc = channel("https://playlist/a.png", null).copy(name = "BBC  ONE")
        assertEquals(listOf("content://f/1", "https://playlist/a.png"), logoCandidates(bbc, guideFirst = false, local = pictures))
        assertEquals(listOf("https://playlist/a.png"), logoCandidates(bbc.copy(name = "ITV"), guideFirst = false, local = pictures))
    }
}
