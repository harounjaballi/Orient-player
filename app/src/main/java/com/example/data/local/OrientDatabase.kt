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
    version = 3,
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

        @Volatile
        private var INSTANCE: OrientDatabase? = null

        fun getInstance(context: Context): OrientDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    OrientDatabase::class.java,
                    "orient_player_iptv.db"
                ).addMigrations(MIGRATION_2_3).fallbackToDestructiveMigration(true).build().also { INSTANCE = it }
            }
        }
    }
}
