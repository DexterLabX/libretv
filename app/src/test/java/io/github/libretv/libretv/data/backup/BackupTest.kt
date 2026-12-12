package io.github.libretv.libretv.data.backup

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.libretv.libretv.data.ChannelSort
import io.github.libretv.libretv.data.SettingsStore
import io.github.libretv.libretv.data.db.ChannelEntity
import io.github.libretv.libretv.data.db.CustomGroupEntity
import io.github.libretv.libretv.data.db.CustomGroupMemberEntity
import io.github.libretv.libretv.data.db.EpgOrigin
import io.github.libretv.libretv.data.db.EpgSourceEntity
import io.github.libretv.libretv.data.db.PlaylistEntity
import io.github.libretv.libretv.data.db.PlaylistType
import io.github.libretv.libretv.data.db.LibreTVDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class BackupTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun newDb() = Room.inMemoryDatabaseBuilder(context, LibreTVDatabase::class.java).allowMainThreadQueries().build()
    private fun newSettings() = SettingsStore.forFile(File(context.filesDir, "backup-test-${System.nanoTime()}.preferences_pb"))
    private val source = newDb()
    private val target = newDb()

    @After
    fun tearDown() {
        source.close()
        target.close()
    }

    /** What the provider's playlist holds: the same two channels on every load. */
    private fun channels(pid: Long) = listOf("A", "B").mapIndexed { i, k ->
        ChannelEntity(
            playlistId = pid, stableKey = k, number = i + 1, name = "Channel $k", groupName = "News", logoUrl = null,
            streamUrl = "http://h/$k.ts", tvgId = null, tvgName = null, userAgent = null, referrer = null, epgRef = null,
            logoFallback = null, catchupDays = null, sortIndex = i, syncStamp = 1, originalName = "Channel $k",
        )
    }

    @Test
    fun everythingTheViewerSetUpComesBackOnAnEmptyTv() = runBlocking {
        // A TV with a playlist (and its login), favourites, an own group, a hidden and a renamed channel,
        // a manual guide link and some settings.
        val pid = source.playlists().insert(
            PlaylistEntity(name = "My IPTV", type = PlaylistType.XTREAM, url = null, xtreamServer = "http://s", xtreamUser = "u", xtreamPass = "p"),
        )
        source.channels().insertAll(channels(pid))
        val b = source.channels().byKey(pid, "B")!!
        source.channels().setHidden(pid, listOf("A"), true)
        source.channels().setName(b.id, "My B", renamed = true)
        source.channels().setEpgOverride(b.id, "9:b.in", null)
        source.favorites().toggle(pid, "B", nowMs = 5)
        val gid = source.organise().insertCustomGroup(CustomGroupEntity(playlistId = pid, name = "Kids", position = 0))
        source.organise().addMembers(listOf(CustomGroupMemberEntity(gid, "A", 0)))
        source.epg().insertSource(EpgSourceEntity(url = "http://g/guide.xml", name = "Extra guide", origin = EpgOrigin.MANUAL, priority = 0))
        val settings = newSettings()
        settings.update { it.copy(activePlaylistId = pid, channelSort = ChannelSort.NAME, zoomPercent = 120, hiddenOptionCards = setOf("option_stats")) }

        val json = Backup(source, settings, "0.1.0").toJson(nowMs = 42)
        assertEquals("LibreTV", JSONObject(json).getString("app"))

        val restored = newSettings()
        var reloaded = emptyList<Long>()
        Backup(target, restored, "0.1.0").restore(json) { id ->
            reloaded = reloaded + id
            target.channels().insertAll(channels(id)) // what the real sync does: channels come back from the provider
        }

        assertEquals(listOf(pid), reloaded)
        val p = target.playlists().get(pid)!!
        assertEquals("My IPTV" to "p", p.name to p.xtreamPass)
        assertTrue("hidden channel stays hidden", target.channels().byKey(pid, "A")!!.hidden)
        val rb = target.channels().byKey(pid, "B")!!
        assertEquals("My B", rb.name)
        assertEquals("9:b.in", rb.epgOverride)
        assertEquals(setOf("B"), target.favorites().observeKeys(pid).first().toSet())
        assertEquals("Kids", target.organise().customGroups(pid).first().single().name)
        assertEquals(listOf("A"), target.organise().memberKeys(gid))
        assertEquals(listOf("Extra guide"), target.epg().observeSources().first().map { it.name })
        val s = restored.settings.first()
        assertEquals(pid, s.activePlaylistId)
        assertEquals(ChannelSort.NAME, s.channelSort)
        assertEquals(120, s.zoomPercent)
        assertEquals(setOf("option_stats"), s.hiddenOptionCards)
    }

    /** Moving to the renamed app on Google Play: films' progress, watched marks and each title's choices come too. */
    /** A backup from an older LibreTV, with settings this version no longer knows (sync, API keys, sports), restores: unknown keys are ignored, the viewer's own settings arrive. */
    @Test
    fun aBackupWithSettingsThisVersionDoesNotKnowStillRestores() = runBlocking {
        val pid = source.playlists().insert(PlaylistEntity(name = "P", type = PlaylistType.M3U_URL, url = "http://x/list.m3u"))
        val settings = newSettings()
        settings.update { it.copy(activePlaylistId = pid, zoomPercent = 130) }
        val json = JSONObject(Backup(source, settings, "1").toJson())
        val oldSettings = Backup.encodeSettings(
            mapOf("sync_mode" to "webdav", "sync_webdav_pass" to "secret", "tmdb_key" to "k", "sports_scores" to true, "zoom_percent" to 140),
        )
        json.put("settings", oldSettings)
        val into = newDb()
        val restored = newSettings()
        Backup(into, restored, "1").restore(json.toString()) {}
        assertEquals(listOf("P"), into.playlists().all().map { it.name })
        assertEquals(140, restored.settings.first().zoomPercent)
        into.close()
    }

    /** Backups restore under the LibreTV app identity. */
    @Test
    fun aBackupFromTheAppsOtherNamesRestores() = runBlocking {
        val pid = source.playlists().insert(PlaylistEntity(name = "From Play", type = PlaylistType.M3U_URL, url = "http://x/list.m3u"))
        for (name in listOf("LibreTV")) {
            val json = JSONObject(Backup(source, newSettings(), "1.0.0").toJson()).put("app", name).toString()
            val into = newDb()
            Backup(into, newSettings(), "0.8.6").restore(json) {}
            assertEquals(name, "From Play", into.playlists().get(pid)!!.name)
            into.close()
        }
        assertTrue("another app's backup is refused", runCatching {
            Backup(newDb(), newSettings(), "0.8.6").restore(JSONObject(Backup(source, newSettings(), "1.0.0").toJson()).put("app", "Other").toString()) {}
        }.isFailure)
    }

    @Test
    fun filmProgressWatchedMarksAndTitleChoicesComeBack() = runBlocking {
        val pid = source.playlists().insert(PlaylistEntity(name = "VOD", type = PlaylistType.M3U_URL, url = "http://x/list.m3u"))
        source.openHelper.writableDatabase.run {
            execSQL("INSERT INTO watch_progress (playlistId, itemKey, title, poster, positionMs, durationMs, updatedAt, finished) VALUES ($pid, 'movie:7', 'Film', NULL, 600000, 5400000, 1, 0)")
            execSQL("INSERT INTO vod_mark (playlistId, itemKey, kind, addedAt) VALUES ($pid, 'movie:7', 1, 2)")
            execSQL("INSERT INTO title_pref (playlistId, titleKey, audioLang, textLang) VALUES ($pid, 'movie:7', 'tr', 'en')")
        }
        val json = Backup(source, newSettings(), "0.8.4").toJson(nowMs = 42)
        Backup(target, newSettings(), "0.8.4").restore(json) {}

        fun count(sql: String) = target.openHelper.readableDatabase.query(sql).use { it.moveToFirst(); it.getInt(0) }
        assertEquals("where the film was stopped", 1, count("SELECT COUNT(*) FROM watch_progress WHERE itemKey = 'movie:7' AND positionMs = 600000"))
        assertEquals("its mark", 1, count("SELECT COUNT(*) FROM vod_mark WHERE itemKey = 'movie:7'"))
        assertEquals("its audio and subtitle choice", 1, count("SELECT COUNT(*) FROM title_pref WHERE titleKey = 'movie:7' AND audioLang = 'tr' AND textLang = 'en'"))
    }

    /** a restore cut short (the app closed, the provider slow) leaves its playlists to load at the next start. */
    @Test
    fun aRestoredPlaylistLoadsAgainWhenItsReloadDidNotFinish() = runBlocking {
        val pid = source.playlists().insert(PlaylistEntity(name = "My IPTV", type = PlaylistType.M3U_URL, url = "http://x/l.m3u", lastSyncAt = 1_000))
        val json = Backup(source, newSettings(), "0.1.0").toJson(nowMs = 42)
        Backup(target, newSettings(), "0.1.0").restore(json) { throw java.io.IOException("provider unreachable") }
        assertEquals("not loaded yet, so the next start loads it", null, target.playlists().get(pid)!!.lastSyncAt)
    }

    @Test
    fun aBackupThatCantBeWrittenLeavesEverythingAsItWas() = runBlocking {
        val pid = target.playlists().insert(PlaylistEntity(name = "Mine", type = PlaylistType.M3U_URL, url = "http://x/list.m3u"))
        target.favorites().toggle(pid, "A", nowMs = 1)
        // A playlist row without its name (NOT NULL): the insert fails half-way through the restore.
        val broken = """{"app":"LibreTV","format":1,"tables":{"playlist":[{"id":7,"type":"M3U_URL"}]},"settings":{}}"""
        assertTrue(runCatching { Backup(target, newSettings(), "0.2.3").restore(broken) {} }.isFailure)
        assertEquals(listOf("Mine"), target.playlists().all().map { it.name })
        assertEquals(setOf("A"), target.favorites().observeKeys(pid).first().toSet())
    }

    @Test
    fun aBackupFromANewerVersionWithExtraColumnsStillRestores() = runBlocking {
        val pid = source.playlists().insert(PlaylistEntity(name = "My IPTV", type = PlaylistType.M3U_URL, url = "http://x/list.m3u"))
        val json = JSONObject(Backup(source, newSettings(), "0.2.3").toJson())
        json.getJSONObject("tables").getJSONArray("playlist").getJSONObject(0).put("someFutureColumn", 5)
        Backup(target, newSettings(), "0.2.3").restore(json.toString()) {}
        assertEquals("My IPTV", target.playlists().get(pid)!!.name)
    }

    @Test
    fun otherFilesAreRefused() = runBlocking {
        val r = runCatching { Backup(target, newSettings(), "0.1.0").restore("""{"app":"Other"}""") {} }
        assertTrue(r.isFailure)
    }

    /** PBKDF2-HMAC-SHA256 against the RFC 7914 test vectors (dkLen 32). */
    @Test
    fun pbkdf2MatchesTheReferenceVectors() {
        val b = Backup(source, newSettings(), "1")
        fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }
        assertEquals(
            "120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b",
            hex(b.pbkdf2HmacSha256("password", "salt".toByteArray(), 1, 32)),
        )
        assertEquals(
            "ae4d0c95af6b46d32d0adff928f06dd02a303f8ef3c251dfd6e2d85a95474c43",
            hex(b.pbkdf2HmacSha256("password", "salt".toByteArray(), 2, 32)),
        )
        assertEquals(
            "c5e478d59288c841aa530db6845c4c8d962893a001ce4e11a4963873aa98134a",
            hex(b.pbkdf2HmacSha256("password", "salt".toByteArray(), 4096, 32)),
        )
    }

    /** A plain backup never carries the PIN hash; restoring it leaves no PIN behind. */
    @Test
    fun aPlainBackupCarriesNoPinHash() = runBlocking {
        val pid = source.playlists().insert(PlaylistEntity(name = "P", type = PlaylistType.M3U_URL, url = "http://x/l.m3u"))
        val settings = newSettings()
        settings.update { it.copy(activePlaylistId = pid, pinHash = io.github.libretv.libretv.data.Parental.hash("1234")) }
        val json = Backup(source, settings, "0.1.0").toJson(nowMs = 42)
        val root = JSONObject(json)
        assertEquals(2, root.getInt("format"))
        assertTrue("no encrypted envelope", !root.optBoolean("encrypted"))
        assertTrue("the PIN hash must not be in a plain backup", !json.contains("parental_pin_hash"))
        val restored = newSettings()
        restored.update { it.copy(pinHash = io.github.libretv.libretv.data.Parental.hash("9999")) } // the target's own PIN
        Backup(target, restored, "0.1.0").restore(json) {}
        assertEquals(null, restored.settings.first().pinHash)
    }

    /** An encrypted backup round-trips everything, PIN hash included; the wrong password gets nothing. */
    @Test
    fun anEncryptedBackupRestoresWithItsPasswordOnly() = runBlocking {
        val pid = source.playlists().insert(PlaylistEntity(name = "My IPTV", type = PlaylistType.XTREAM, url = null, xtreamServer = "http://s", xtreamUser = "u", xtreamPass = "p"))
        val settings = newSettings()
        settings.update { it.copy(activePlaylistId = pid, zoomPercent = 110, pinHash = io.github.libretv.libretv.data.Parental.hash("1234")) }
        val json = Backup(source, settings, "0.1.0").toJson(nowMs = 42, password = "correct horse")
        val root = JSONObject(json)
        assertTrue(root.optBoolean("encrypted"))
        assertTrue("no plaintext settings in the envelope", !root.has("settings"))
        assertTrue("no plaintext login in the envelope", !json.contains("\"xtreamPass\":\"p\""))
        assertTrue(runCatching { Backup(newDb(), newSettings(), "0.1.0").restore(json, password = "wrong") {} }.isFailure)
        assertTrue(runCatching { Backup(newDb(), newSettings(), "0.1.0").restore(json) {} }.isFailure)
        val restored = newSettings()
        Backup(target, restored, "0.1.0").restore(json, password = "correct horse") {}
        val s = restored.settings.first()
        assertEquals(110, s.zoomPercent)
        assertTrue("the PIN hash comes across encrypted", io.github.libretv.libretv.data.Parental.matches(s, "1234"))
        assertEquals("p", target.playlists().get(pid)!!.xtreamPass)
    }

    /** A format-1 plain backup (which did carry the old PIN hash) still restores; the PIN doesn't come across. */
    @Test
    fun aFormat1BackupRestoresButDropsItsPinHash() = runBlocking {
        val pid = source.playlists().insert(PlaylistEntity(name = "P", type = PlaylistType.M3U_URL, url = "http://x/l.m3u"))
        val settings = newSettings()
        val legacyHash = java.security.MessageDigest.getInstance("SHA-256").digest("libretv-pin:1234".toByteArray())
            .joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }
        settings.update { it.copy(activePlaylistId = pid, pinHash = legacyHash, zoomPercent = 130) }
        val json = JSONObject(Backup(source, settings, "0.1.0").toJson(nowMs = 42))
        // Pretend it's the old format: put the PIN hash back and roll the format number down.
        json.put("format", 1)
        json.getJSONObject("settings").put("parental_pin_hash", JSONObject().put("t", "s").put("v", legacyHash))
        val restored = newSettings()
        val result = Backup(target, restored, "0.1.0").restore(json.toString()) {}
        assertTrue(result.pinCleared)
        val s = restored.settings.first()
        assertEquals(null, s.pinHash)
        assertEquals(130, s.zoomPercent)
    }

    /** A playlist that can't reload is named in the result; the others still come back. */
    @Test
    fun aPlaylistThatCantReloadIsNamedAndTheRestComeBack() = runBlocking {
        val good = source.playlists().insert(PlaylistEntity(name = "Good", type = PlaylistType.M3U_URL, url = "http://x/g.m3u"))
        val bad = source.playlists().insert(PlaylistEntity(name = "Provider down", type = PlaylistType.M3U_URL, url = "http://x/b.m3u"))
        val json = Backup(source, newSettings(), "0.1.0").toJson(nowMs = 42)
        val result = Backup(target, newSettings(), "0.1.0").restore(json) { id ->
            if (id == bad) throw java.io.IOException("provider unreachable")
            target.channels().insertAll(channels(id))
        }
        assertEquals(listOf("Provider down"), result.failedPlaylists)
        assertTrue("the other playlist still loaded", target.channels().byKey(good, "A") != null)
        assertEquals(null, target.playlists().get(bad)!!.lastSyncAt)
    }
}
