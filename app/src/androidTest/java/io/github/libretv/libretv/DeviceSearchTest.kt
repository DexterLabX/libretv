package io.github.libretv.libretv

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.libretv.libretv.data.ChannelRepository
import io.github.libretv.libretv.data.db.ChannelEntity
import io.github.libretv.libretv.data.db.PlaylistEntity
import io.github.libretv.libretv.data.db.PlaylistType
import io.github.libretv.libretv.data.db.LibreTVDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * channel search with the device's own SQLite (unit tests use the computer's), for Cyrillic names
 * typed in lower case, as on the reporter's TV.
 */
@RunWith(AndroidJUnit4::class)
class DeviceSearchTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), LibreTVDatabase::class.java).build()
    private val repo = ChannelRepository(db, clock = { 1_000L })

    @After
    fun tearDown() = db.close()

    @Test
    fun cyrillicNamesAreFoundInLowerCase() = runBlocking {
        val pid = db.playlists().insert(PlaylistEntity(name = "P", type = PlaylistType.M3U_URL, url = "u"))
        db.channels().insertAll(
            listOf("ТНТ HD", "Первый канал", "НТВ HD", "Markíza").mapIndexed { i, n ->
                ChannelEntity(
                    playlistId = pid, stableKey = n, number = i + 1, name = n, groupName = "HD", logoUrl = null, streamUrl = "s$i",
                    tvgId = null, tvgName = null, userAgent = null, referrer = null, epgRef = null, logoFallback = null,
                    catchupDays = 7, sortIndex = i + 1, syncStamp = 1,
                )
            },
        )
        assertEquals(listOf("ТНТ HD"), repo.search(pid, "тнт").channels.map { it.name })
        assertEquals(listOf("ТНТ HD"), repo.search(pid, "ТНТ").channels.map { it.name })
        assertEquals(listOf("Первый канал"), repo.search(pid, "перв").channels.map { it.name })
        assertEquals(listOf("Markíza"), repo.search(pid, "markiza").channels.map { it.name })
    }
}
