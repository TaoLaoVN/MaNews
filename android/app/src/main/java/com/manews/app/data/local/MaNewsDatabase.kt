package com.manews.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [ArticleEntity::class, HighlightEntity::class, TranslationEntity::class],
    version = 2,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class MaNewsDatabase : RoomDatabase() {

    abstract fun articleDao(): ArticleDao

    abstract fun translationDao(): TranslationDao

    companion object {
        @Volatile
        private var INSTANCE: MaNewsDatabase? = null

        fun getInstance(context: Context): MaNewsDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    MaNewsDatabase::class.java,
                    "manews.db"
                ).fallbackToDestructiveMigration().build()
                INSTANCE = instance
                instance
            }
        }
    }
}
