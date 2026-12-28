package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DeviceEntity::class,
        PlaylistConfigEntity::class,
        LiveChannelEntity::class,
        VodMovieEntity::class,
        SeriesEntity::class,
        EpisodeEntity::class,
        EpgProgramEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class OrientDatabase : RoomDatabase() {
    abstract fun orientDao(): OrientDao

    companion object {
        /** Nombre de lectures, pour « Les plus regardés ». Ce qui a déjà été regardé compte pour une lecture. */
        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (table in listOf("vod_movies", "series")) {
                    db.execSQL("ALTER TABLE $table ADD COLUMN watchCount INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("UPDATE $table SET watchCount = 1 WHERE lastWatchedMillis > 0")
                }
            }
        }

        /** Ordre des bouquets du fournisseur. La prochaine synchronisation relit les playlists pour le connaître. */
        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (table in listOf("live_channels", "vod_movies", "series")) {
                    db.execSQL("ALTER TABLE $table ADD COLUMN categoryRank INTEGER NOT NULL DEFAULT 0")
                }
                db.execSQL("UPDATE playlists SET lastUpdatedMillis = 1 WHERE lastUpdatedMillis > 1")
            }
        }

        /** Ordre des chaînes, films et séries chez le fournisseur : là aussi, les playlists sont relues. */
        internal val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (table in listOf("live_channels", "vod_movies", "series")) {
                    db.execSQL("ALTER TABLE $table ADD COLUMN position INTEGER NOT NULL DEFAULT 0")
                }
                db.execSQL("UPDATE playlists SET lastUpdatedMillis = 1 WHERE lastUpdatedMillis > 1")
            }
        }

        @Volatile
        private var INSTANCE: OrientDatabase? = null

        fun getInstance(context: Context): OrientDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    OrientDatabase::class.java,
                    "orient_player_iptv.db"
                ).addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).fallbackToDestructiveMigration(true).build().also { INSTANCE = it }
            }
        }
    }
}
