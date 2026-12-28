package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DocumentEntity::class,
        FolderEntity::class,
        SearchHistoryEntity::class,
        BookmarkEntity::class,
        CollectionEntity::class,
        DocumentCollectionCrossRef::class
    ],
    version = 2,
    exportSchema = false
)
abstract class JupitorxDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Add folder sync freshness timestamp
                db.execSQL("ALTER TABLE added_folders ADD COLUMN lastSyncedAt INTEGER NOT NULL DEFAULT 0")

                // 2. Reclassify existing presentation files into the new SLIDES category
                db.execSQL(
                    """
                    UPDATE documents SET fileType = 'SLIDES'
                    WHERE LOWER(displayName) LIKE '%.ppt'
                       OR LOWER(displayName) LIKE '%.pptx'
                       OR LOWER(displayName) LIKE '%.pptm'
                       OR LOWER(displayName) LIKE '%.pps'
                       OR LOWER(displayName) LIKE '%.ppsx'
                       OR LOWER(displayName) LIKE '%.odp'
                       OR LOWER(displayName) LIKE '%.otp'
                       OR LOWER(mimeType) LIKE '%presentation%'
                       OR LOWER(mimeType) LIKE '%powerpoint%'
                    """.trimIndent()
                )

                // 3. Create bookmarks table with cascade delete
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS bookmarks (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        documentId INTEGER NOT NULL,
                        pageNumber INTEGER NOT NULL,
                        note TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(documentId) REFERENCES documents(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_bookmarks_documentId_pageNumber ON bookmarks(documentId, pageNumber)")

                // 4. Create virtual collections tables
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS collections (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        accentHex TEXT NOT NULL,
                        dateCreated INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_collections_name ON collections(name)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS document_collections (
                        documentId INTEGER NOT NULL,
                        collectionId INTEGER NOT NULL,
                        PRIMARY KEY(documentId, collectionId),
                        FOREIGN KEY(documentId) REFERENCES documents(id) ON DELETE CASCADE,
                        FOREIGN KEY(collectionId) REFERENCES collections(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_document_collections_collectionId ON document_collections(collectionId)")
            }
        }

        @Volatile
        private var INSTANCE: JupitorxDatabase? = null

        fun getInstance(context: Context): JupitorxDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    JupitorxDatabase::class.java,
                    "jupitorx.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
