package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.BookmarkEntity
import com.example.data.local.CollectionEntity
import com.example.data.local.DocumentCollectionCrossRef
import com.example.data.local.JupitorxDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JupitorxMigrationRobolectricTest {

    private val dbName = "jupitorx_migration_test.db"

    @After
    fun tearDown() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `migration 1 to 2 preserves docs, reclassifies pptx to SLIDES, and creates new tables with cascade delete`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase(dbName)

        // 1. Seed a genuine v1 schema database using raw SQLite
        val v1Helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `documents` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `uriString` TEXT NOT NULL,
                                `displayName` TEXT NOT NULL,
                                `mimeType` TEXT NOT NULL,
                                `fileType` TEXT NOT NULL,
                                `sizeBytes` INTEGER NOT NULL,
                                `dateAdded` INTEGER NOT NULL,
                                `lastOpenedAt` INTEGER NOT NULL,
                                `lastPage` INTEGER NOT NULL,
                                `totalPages` INTEGER NOT NULL,
                                `isFavourite` INTEGER NOT NULL,
                                `isRecent` INTEGER NOT NULL,
                                `isSample` INTEGER NOT NULL,
                                `folderId` INTEGER,
                                `folderName` TEXT
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_documents_uriString` ON `documents` (`uriString`)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `added_folders` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `uriString` TEXT NOT NULL,
                                `displayName` TEXT NOT NULL,
                                `dateAdded` INTEGER NOT NULL,
                                `fileCount` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_added_folders_uriString` ON `added_folders` (`uriString`)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `recent_searches` (
                                `query` TEXT NOT NULL,
                                `timestamp` INTEGER NOT NULL,
                                PRIMARY KEY(`query`)
                            )
                            """.trimIndent()
                        )

                        // Insert one DOCX and one PPTX misclassified as WORD in v1
                        db.execSQL(
                            """
                            INSERT INTO documents (uriString, displayName, mimeType, fileType, sizeBytes, dateAdded, lastOpenedAt, lastPage, totalPages, isFavourite, isRecent, isSample)
                            VALUES
                            ('file:///a.docx', 'Assignment_4.docx', 'application/vnd.openxmlformats-officedocument.wordprocessingml.document', 'WORD', 2048, 1000, 2000, 2, 5, 0, 1, 0),
                            ('file:///b.pptx', 'Quarterly_Deck.pptx', 'application/vnd.openxmlformats-officedocument.presentationml.presentation', 'WORD', 4096, 1000, 3000, 1, 10, 1, 1, 0)
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO added_folders (uriString, displayName, dateAdded, fileCount)
                            VALUES ('content://tree/docs', 'Documents', 1000, 2)
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        v1Helper.writableDatabase.close()
        v1Helper.close()

        // 2. Open with Room v2 + MIGRATION_1_2
        val roomDb = Room.databaseBuilder(context, JupitorxDatabase::class.java, dbName)
            .addMigrations(JupitorxDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

        try {
            val dao = roomDb.documentDao()
            val docs = dao.observeAllDocuments().first()
            assertEquals(2, docs.size)

            val docx = docs.firstOrNull { it.displayName == "Assignment_4.docx" }
            val pptx = docs.firstOrNull { it.displayName == "Quarterly_Deck.pptx" }
            assertNotNull(docx)
            assertNotNull(pptx)
            assertEquals("WORD", docx!!.fileType)
            assertEquals("SLIDES", pptx!!.fileType)
            assertEquals(2, docx.lastPage)
            assertEquals(5, docx.totalPages)

            val folders = dao.getAllFolders()
            assertEquals(1, folders.size)
            assertEquals(0L, folders.first().lastSyncedAt)

            // 3. Verify bookmarks + collections + cascade delete on document removal
            val bmId = dao.insertBookmark(BookmarkEntity(documentId = docx.id, pageNumber = 3, note = "Key takeaway"))
            assertTrue(bmId > 0L)
            val colId = dao.insertCollection(CollectionEntity(name = "School"))
            assertTrue(colId > 0L)
            dao.addDocumentToCollection(DocumentCollectionCrossRef(documentId = docx.id, collectionId = colId))

            assertEquals(1, dao.observeAllBookmarks().first().size)
            assertEquals(1, dao.observeAllCollectionLinks().first().size)

            dao.deleteDocumentById(docx.id)
            assertEquals(0, dao.observeAllBookmarks().first().size)
            assertEquals(0, dao.observeAllCollectionLinks().first().size)
            assertEquals(1, dao.observeAllCollections().first().size)
        } finally {
            roomDb.close()
        }
    }
}
