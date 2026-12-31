package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [MediaEntryEntity::class], version = 1, exportSchema = false)
abstract class VCamDatabase : RoomDatabase() {
    abstract fun mediaEntryDao(): MediaEntryDao

    companion object {
        @Volatile
        private var INSTANCE: VCamDatabase? = null

        fun getInstance(context: Context): VCamDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VCamDatabase::class.java,
                    "vcam_media.db"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
