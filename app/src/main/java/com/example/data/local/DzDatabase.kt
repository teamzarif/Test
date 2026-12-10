package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DzScriptEntity::class,
        VaultHistoryEntity::class,
        TeamKeyEntity::class,
        TeamNoticeEntity::class,
    ],
    version = 1,
    exportSchema = false
)
abstract class DzDatabase : RoomDatabase() {
    abstract fun dzDao(): DzDao

    companion object {
        @Volatile
        private var instance: DzDatabase? = null

        fun getInstance(context: Context): DzDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    DzDatabase::class.java,
                    "dz_team_studio.db"
                ).build().also { instance = it }
            }
        }
    }
}
