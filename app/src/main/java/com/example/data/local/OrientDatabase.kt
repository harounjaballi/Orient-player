package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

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
    version = 2,
    exportSchema = false
)
abstract class OrientDatabase : RoomDatabase() {
    abstract fun orientDao(): OrientDao

    companion object {
        @Volatile
        private var INSTANCE: OrientDatabase? = null

        fun getInstance(context: Context): OrientDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    OrientDatabase::class.java,
                    "orient_player_iptv.db"
                ).fallbackToDestructiveMigration(true).build().also { INSTANCE = it }
            }
        }
    }
}
