package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents ORDER BY lastOpenedAt DESC, dateAdded DESC")
    fun observeAllDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isRecent = 1 ORDER BY lastOpenedAt DESC, dateAdded DESC")
    fun observeRecentDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isFavourite = 1 ORDER BY lastOpenedAt DESC, displayName ASC")
    fun observeFavouriteDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    fun observeDocumentById(id: Long): Flow<DocumentEntity?>

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    suspend fun getDocumentById(id: Long): DocumentEntity?

    @Query("SELECT * FROM documents WHERE uriString = :uriString LIMIT 1")
    suspend fun getDocumentByUri(uriString: String): DocumentEntity?

    @Query("SELECT * FROM documents WHERE folderId = :folderId")
    suspend fun getDocumentsByFolderId(folderId: Long): List<DocumentEntity>

    @Query("SELECT uriString FROM documents")
    suspend fun getAllDocumentUriStrings(): List<String>

    @Query("SELECT * FROM documents WHERE isSample = 0 AND sizeBytes = :sizeBytes AND displayName = :displayName AND fileType = :fileType LIMIT 1")
    suspend fun findExistingByMetadata(displayName: String, sizeBytes: Long, fileType: String): DocumentEntity?

    @Query("SELECT COUNT(*) FROM documents")
    suspend fun countDocuments(): Int

    @Query("SELECT COUNT(*) FROM documents WHERE isSample = 1")
    suspend fun countSampleDocuments(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDocument(document: DocumentEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDocuments(documents: List<DocumentEntity>)

    @Query("UPDATE documents SET isFavourite = :isFavourite WHERE id = :id")
    suspend fun setFavourite(id: Long, isFavourite: Boolean)

    @Query("UPDATE documents SET isFavourite = :isFavourite WHERE id IN (:ids)")
    suspend fun setFavouriteBatch(ids: List<Long>, isFavourite: Boolean)

    @Query("UPDATE documents SET displayName = :newName WHERE id = :id")
    suspend fun renameDocument(id: Long, newName: String)

    @Query("UPDATE documents SET isRecent = :isRecent WHERE id = :id")
    suspend fun setRecent(id: Long, isRecent: Boolean)

    @Query("UPDATE documents SET isRecent = :isRecent WHERE id IN (:ids)")
    suspend fun setRecentBatch(ids: List<Long>, isRecent: Boolean)

    @Query("UPDATE documents SET lastOpenedAt = :openedAt, isRecent = 1 WHERE id = :id")
    suspend fun markOpened(id: Long, openedAt: Long)

    @Query("UPDATE documents SET lastPage = :lastPage, totalPages = :totalPages WHERE id = :id")
    suspend fun updatePageProgressOnly(id: Long, lastPage: Int, totalPages: Int)

    @Query("UPDATE documents SET lastPage = :lastPage, totalPages = :totalPages, lastOpenedAt = :openedAt, isRecent = 1 WHERE id = :id")
    suspend fun updateReadingProgress(id: Long, lastPage: Int, totalPages: Int, openedAt: Long)

    @Query("UPDATE documents SET sizeBytes = :sizeBytes, displayName = :displayName, mimeType = :mimeType, fileType = :fileType WHERE id = :id")
    suspend fun refreshMetadata(id: Long, displayName: String, mimeType: String, fileType: String, sizeBytes: Long)

    @Query("UPDATE documents SET uriString = :uriString WHERE id = :id")
    suspend fun updateUriString(id: Long, uriString: String)

    @Query("UPDATE documents SET uriString = :uriString, displayName = :displayName, mimeType = :mimeType, fileType = :fileType, sizeBytes = :sizeBytes, lastOpenedAt = :openedAt, isRecent = 1 WHERE id = :id")
    suspend fun updateUriAndMetadata(
        id: Long,
        uriString: String,
        displayName: String,
        mimeType: String,
        fileType: String,
        sizeBytes: Long,
        openedAt: Long
    )

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteDocumentById(id: Long)

    @Query("DELETE FROM documents WHERE id IN (:ids)")
    suspend fun deleteDocumentsByIds(ids: List<Long>)

    @Query("DELETE FROM documents WHERE folderId = :folderId")
    suspend fun deleteDocumentsByFolderId(folderId: Long)

    @Query("DELETE FROM documents WHERE isSample = 1")
    suspend fun deleteSampleDocuments()

    // Folders
    @Query("SELECT * FROM added_folders ORDER BY dateAdded DESC")
    fun observeAllFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM added_folders")
    suspend fun getAllFolders(): List<FolderEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFolder(folder: FolderEntity): Long

    @Query("SELECT * FROM added_folders WHERE id = :id LIMIT 1")
    suspend fun getFolderById(id: Long): FolderEntity?

    @Query("SELECT * FROM added_folders WHERE uriString = :uriString LIMIT 1")
    suspend fun getFolderByUri(uriString: String): FolderEntity?

    @Query("UPDATE added_folders SET fileCount = :count, lastSyncedAt = :syncedAt WHERE id = :id")
    suspend fun updateFolderSync(id: Long, count: Int, syncedAt: Long)

    @Query("DELETE FROM added_folders WHERE id = :id")
    suspend fun deleteFolderById(id: Long)

    // Search history
    @Query("SELECT * FROM recent_searches ORDER BY timestamp DESC LIMIT 10")
    fun observeRecentSearches(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSearch(entry: SearchHistoryEntity)

    @Query("DELETE FROM recent_searches WHERE query = :query")
    suspend fun deleteSearch(query: String)

    @Query("DELETE FROM recent_searches")
    suspend fun clearSearchHistory()

    // Bookmarks
    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun observeAllBookmarks(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE documentId = :documentId ORDER BY pageNumber ASC, createdAt DESC")
    fun observeBookmarksForDocument(documentId: Long): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookmarkEntity): Long

    @Query("UPDATE bookmarks SET note = :note WHERE id = :id")
    suspend fun updateBookmarkNote(id: Long, note: String)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteBookmarkById(id: Long)

    @Query("DELETE FROM bookmarks WHERE documentId = :documentId AND pageNumber = :pageNumber")
    suspend fun deleteBookmarkForPage(documentId: Long, pageNumber: Int)

    // Virtual Collections
    @Query("SELECT * FROM collections ORDER BY name COLLATE NOCASE ASC")
    fun observeAllCollections(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM document_collections")
    fun observeAllCollectionLinks(): Flow<List<DocumentCollectionCrossRef>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCollection(collection: CollectionEntity): Long

    @Query("UPDATE collections SET name = :name WHERE id = :id")
    suspend fun renameCollection(id: Long, name: String)

    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun deleteCollectionById(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addDocumentToCollection(crossRef: DocumentCollectionCrossRef)

    @Query("DELETE FROM document_collections WHERE documentId = :documentId AND collectionId = :collectionId")
    suspend fun removeDocumentFromCollection(documentId: Long, collectionId: Long)
}
