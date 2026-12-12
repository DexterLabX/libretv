package io.github.libretv.libretv.data

import io.github.libretv.libretv.data.db.ChannelEntity
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentalTest {
    private fun channel(key: String, group: String?) = ChannelEntity(
        playlistId = 3, stableKey = key, number = 1, name = key, groupName = group, logoUrl = null, streamUrl = "http://x/$key",
        tvgId = null, tvgName = null, userAgent = null, referrer = null, epgRef = null, logoFallback = null,
        catchupDays = null, sortIndex = 1, syncStamp = 1,
    )

    @Test
    fun thePinIsStoredAsAHashOnly() {
        val hash = Parental.hash("1234")
        assertTrue("salted format v2:<salt>:<hash>", hash.startsWith("v2:") && hash.count { it == ':' } == 2)
        assertNotEquals("1234", hash)
        // A fresh salt each time: the same PIN stored twice looks different, and both match.
        val again = Parental.hash("1234")
        assertNotEquals(hash, again)
        val s = AppSettings(pinHash = hash)
        val s2 = AppSettings(pinHash = again)
        assertTrue(Parental.matches(s, "1234"))
        assertTrue(Parental.matches(s2, "1234"))
        assertFalse(Parental.matches(s, "4321"))
        assertFalse("no PIN set: nothing matches", Parental.matches(AppSettings(), "1234"))
        // A tampered salt or hash never matches.
        val parts = hash.split(":")
        val tampered = listOf(parts[0], "00" + parts[1].drop(2), parts[2]).joinToString(":")
        assertFalse(Parental.matches(AppSettings(pinHash = tampered), "1234"))
    }

    /** An older install's unsalted hash still opens once, and migrates to the salted format. */
    @Test
    fun aLegacyUnsaltedPinStillMatchesAndMigrates() {
        val legacy = MessageDigest.getInstance("SHA-256").digest("libretv-pin:1234".toByteArray())
            .joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }
        val s = AppSettings(pinHash = legacy)
        assertTrue(Parental.matches(s, "1234"))
        assertFalse(Parental.matches(s, "4321"))
        val migrated = Parental.migratedPinHash(s, "1234")!!
        assertTrue(migrated.startsWith("v2:"))
        assertTrue(Parental.matches(AppSettings(pinHash = migrated), "1234"))
        assertEquals(null, Parental.migratedPinHash(AppSettings(pinHash = migrated), "1234"))
        assertEquals(null, Parental.migratedPinHash(s, "4321"))
        // The recovery word migrates the same way.
        val legacyWord = MessageDigest.getInstance("SHA-256").digest("libretv-recovery:sunflower".toByteArray())
            .joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }
        val sw = AppSettings(pinRecoveryHash = legacyWord)
        assertTrue(Parental.recovers(sw, "  sunflower "))
        val migratedWord = Parental.migratedRecoveryHash(sw, "sunflower")!!
        assertTrue(migratedWord.startsWith("v2:"))
        assertTrue(Parental.recovers(AppSettings(pinRecoveryHash = migratedWord), "SUNFLOWER"))
    }

    @Test
    fun aChannelIsLockedByItselfOrByItsGroup() {
        val kids = channel("k1", "Kids")
        val news = channel("n1", "News")
        val s = AppSettings(pinHash = Parental.hash("1234"), lockedChannels = setOf("3:n1"), lockedGroups = setOf("3|Kids"))
        assertTrue(Parental.locked(s, kids))
        assertTrue(Parental.locked(s, news))
        assertFalse(Parental.locked(s, channel("m1", "Movies")))
        assertFalse("the same group name in another playlist", Parental.locked(s, kids.copy(playlistId = 4)))
        assertFalse("no PIN: locks don't apply", Parental.locked(s.copy(pinHash = null), kids))
    }

    @Test
    fun fiveWrongPinsPauseThePadForAMinute() {
        var now = 0L
        var state = PinLockout()
        val wrong = { state = state.onResult(false, now) }
        repeat(4) { wrong() }
        assertEquals(0L, state.waitMs(now))
        state = state.onResult(true, now) // a right PIN starts the count again
        repeat(4) { wrong() }
        assertEquals(0L, state.waitMs(now))
        wrong()
        assertEquals(PinLockout.PAUSE_MS, state.waitMs(now))
        now += 45_000
        assertEquals(15_000L, state.waitMs(now))
        now += 15_000
        assertEquals(0L, state.waitMs(now))
    }

    /** Each new run of 5 wrong PINs doubles the pause, up to 15 minutes; a right PIN resets it all. */
    @Test
    fun thePauseDoublesEachTimeUpToFifteenMinutes() {
        var now = 0L
        var state = PinLockout()
        fun fiveWrong() { repeat(5) { state = state.onResult(false, now) } }
        fiveWrong()
        assertEquals(60_000L, state.waitMs(now))
        now += state.waitMs(now); fiveWrong()
        assertEquals(120_000L, state.waitMs(now))
        now += state.waitMs(now); fiveWrong()
        assertEquals(240_000L, state.waitMs(now))
        now += state.waitMs(now); fiveWrong()
        assertEquals(480_000L, state.waitMs(now))
        now += state.waitMs(now); fiveWrong()
        assertEquals(PinLockout.MAX_PAUSE_MS, state.waitMs(now))
        now += state.waitMs(now); fiveWrong()
        assertEquals("capped at 15 minutes", PinLockout.MAX_PAUSE_MS, state.waitMs(now))
        state = state.onResult(true, now)
        assertEquals(PinLockout(), state)
        fiveWrong()
        assertEquals("after a right PIN the pause starts at a minute again", 60_000L, state.waitMs(now))
    }

    /** the recovery word opens a forgotten PIN; its case and spaces don't matter. */
    @Test
    fun theRecoveryWordOpensAForgottenPin() {
        val s = AppSettings(pinHash = Parental.hash("2468"), pinRecoveryHash = Parental.recoveryHash("Sunflower"))
        org.junit.Assert.assertTrue(Parental.recovers(s, "  sunflower "))
        org.junit.Assert.assertFalse(Parental.recovers(s, "sunflowers"))
        org.junit.Assert.assertFalse("none set, none works", Parental.recovers(AppSettings(pinHash = Parental.hash("2468")), "sunflower"))
    }
}
