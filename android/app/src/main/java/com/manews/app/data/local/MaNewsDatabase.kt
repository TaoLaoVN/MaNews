package com.manews.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ArticleEntity::class, HighlightEntity::class, TranslationEntity::class],
    version = 5,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class MaNewsDatabase : RoomDatabase() {

    abstract fun articleDao(): ArticleDao

    abstract fun translationDao(): TranslationDao

    companion object {
        @Volatile
        private var INSTANCE: MaNewsDatabase? = null

        /** Adds the topic-cluster columns. Real migrations (not a wipe): saved articles live in this cache. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE articles ADD COLUMN clusterId TEXT")
                db.execSQL("ALTER TABLE articles ADD COLUMN relatedSources TEXT NOT NULL DEFAULT '[]'")
            }
        }

        /** Adds "Bài liên quan" (topic matches) and the time they were fetched. */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE articles ADD COLUMN relatedArticles TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE articles ADD COLUMN relatedFetchedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Adds sentiment and impact classification columns. */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE articles ADD COLUMN sentiment TEXT")
                db.execSQL("ALTER TABLE articles ADD COLUMN impact TEXT")
            }
        }

        fun getInstance(context: Context): MaNewsDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    MaNewsDatabase::class.java,
                    "manews.db"
                ).addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigration().build()
                INSTANCE = instance
                instance
            }
        }
    }
}
