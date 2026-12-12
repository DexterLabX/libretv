package io.github.libretv.libretv.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PlaylistEntity::class, ChannelEntity::class, ChannelFts::class, FavoriteEntity::class,
        HistoryEntity::class, EpgSourceEntity::class, EpgChannelEntity::class, ProgrammeEntity::class,
        GroupPrefEntity::class, CustomGroupEntity::class, CustomGroupMemberEntity::class,
        MovieEntity::class, SeriesEntity::class, WatchProgressEntity::class, RecordingEntity::class,
        VodMarkEntity::class, TitlePrefEntity::class, MetaCacheEntity::class, ProfileEntity::class, KidsGroupEntity::class,
    ],
    version = 8,
    exportSchema = true,
)
abstract class LibreTVDatabase : RoomDatabase() {
    abstract fun playlists(): PlaylistDao
    abstract fun channels(): ChannelDao
    abstract fun favorites(): FavoriteDao
    abstract fun history(): HistoryDao
    abstract fun epg(): EpgDao
    abstract fun organise(): OrganiseDao
    abstract fun vod(): VodDao
    abstract fun recordings(): RecordingDao
    abstract fun profiles(): ProfileDao

    companion object {
        fun create(context: Context): LibreTVDatabase =
            Room.databaseBuilder(context, LibreTVDatabase::class.java, "libretv.db")
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                // The first public release is born at schema v8: no migrations below it exist.
                // Only a downgrade (older app over newer data) may start fresh.
                .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                .build()
    }
}
