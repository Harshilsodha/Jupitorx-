package com.example.data.repository

import android.net.Uri
import com.example.data.local.DocumentDao
import com.example.data.local.DocumentEntity
import com.example.data.local.FolderEntity
import com.example.data.local.SearchHistoryEntity
import com.example.data.model.DocumentType
import com.example.data.saf.SafHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class DocumentRepository(
    private val dao: DocumentDao,
    private val safHelper: SafHelper,
    private val preferencesRepository: PreferencesRepository
) {
    val allDocuments: Flow<List<DocumentEntity>> = dao.observeAllDocuments()
    val recentDocuments: Flow<List<DocumentEntity>> = dao.observeRecentDocuments()
    val favouriteDocuments: Flow<List<DocumentEntity>> = dao.observeFavouriteDocuments()
    val addedFolders: Flow<List<FolderEntity>> = dao.observeAllFolders()
    val recentSearches: Flow<List<SearchHistoryEntity>> = dao.observeRecentSearches()

    fun observeDocument(id: Long): Flow<DocumentEntity?> = dao.observeDocumentById(id)

    suspend fun ensureSampleDocumentsSeeded() = withContext(Dispatchers.IO) {
        val prefs = preferencesRepository.preferencesFlow.first()
        if (!prefs.hasSeededSamples && dao.countDocuments() == 0) {
            dao.insertDocuments(buildSampleDocuments())
            preferencesRepository.setHasSeededSamples(true)
        }
    }

    suspend fun restoreSampleDocuments() = withContext(Dispatchers.IO) {
        dao.deleteSampleDocuments()
        dao.insertDocuments(buildSampleDocuments())
    }

    suspend fun removeSampleDocuments() = withContext(Dispatchers.IO) {
        dao.deleteSampleDocuments()
    }

    suspend fun importDocumentFromUri(uri: Uri, takePermission: Boolean = true): DocumentEntity? =
        withContext(Dispatchers.IO) {
            val rawUriStr = uri.toString()
            val decodedUriStr = Uri.decode(rawUriStr)
            val now = System.currentTimeMillis()
            val isContentUri = uri.scheme.equals("content", ignoreCase = true)

            // Always attempt persistable permission first (even for ACTION_VIEW URIs),
            // and fall back to an app-private copy if the provider only issued a temporary grant.
            val persisted = if (isContentUri) {
                (safHelper.takePersistableReadPermission(uri) && takePermission) ||
                    safHelper.hasPersistedReadPermission(uri)
            } else {
                true
            }

            val existingByUri = dao.getDocumentByUri(rawUriStr)
                ?: if (decodedUriStr != rawUriStr) dao.getDocumentByUri(decodedUriStr) else null

            val meta = safHelper.readFileMetadata(uri)

            // Resolve a durable URI when the provider didn't grant persistable read permission
            suspend fun resolveDurableUri(fallbackName: String, fallbackMime: String): String? {
                if (!isContentUri || persisted) return rawUriStr
                return when (val copy = safHelper.copyToPrivateStorageDetailed(uri, fallbackName, fallbackMime)) {
                    is com.example.data.saf.CopyResult.Success -> copy.uri.toString()
                    is com.example.data.saf.CopyResult.TooLarge ->
                        if (safHelper.isUriReadable(uri)) rawUriStr else null
                    is com.example.data.saf.CopyResult.Unreadable -> null
                }
            }

            if (existingByUri != null) {
                if (!safHelper.isUriDurableAndReadable(existingByUri.uriString)) {
                    val repairedUri = resolveDurableUri(
                        fallbackName = meta?.displayName ?: existingByUri.displayName,
                        fallbackMime = meta?.mimeType ?: existingByUri.mimeType
                    )
                    if (repairedUri != null && repairedUri != existingByUri.uriString) {
                        val conflict = dao.getDocumentByUri(repairedUri)
                        if (conflict != null && conflict.id != existingByUri.id) {
                            if (existingByUri.isFavourite && !conflict.isFavourite) {
                                dao.setFavourite(conflict.id, true)
                            }
                            dao.deleteDocumentById(existingByUri.id)
                            dao.markOpened(conflict.id, now)
                            return@withContext dao.getDocumentById(conflict.id)
                        }
                        dao.updateUriAndMetadata(
                            id = existingByUri.id,
                            uriString = repairedUri,
                            displayName = meta?.displayName ?: existingByUri.displayName,
                            mimeType = meta?.mimeType ?: existingByUri.mimeType,
                            fileType = meta?.fileType?.name ?: existingByUri.fileType,
                            sizeBytes = meta?.sizeBytes?.takeIf { it > 0L } ?: existingByUri.sizeBytes,
                            openedAt = now
                        )
                        return@withContext dao.getDocumentById(existingByUri.id)
                    }
                }
                dao.markOpened(existingByUri.id, now)
                return@withContext dao.getDocumentById(existingByUri.id)
            }

            val resolvedMeta = meta ?: return@withContext null
            val existingByMeta = if (resolvedMeta.sizeBytes > 0L) {
                dao.findExistingByMetadata(
                    displayName = resolvedMeta.displayName,
                    sizeBytes = resolvedMeta.sizeBytes,
                    fileType = resolvedMeta.fileType.name
                )
            } else {
                null
            }

            if (existingByMeta != null) {
                if (!safHelper.isUriDurableAndReadable(existingByMeta.uriString)) {
                    val repairedUri = resolveDurableUri(resolvedMeta.displayName, resolvedMeta.mimeType)
                    if (repairedUri != null) {
                        val conflict = dao.getDocumentByUri(repairedUri)
                        if (conflict != null && conflict.id != existingByMeta.id) {
                            if (existingByMeta.isFavourite && !conflict.isFavourite) {
                                dao.setFavourite(conflict.id, true)
                            }
                            dao.deleteDocumentById(existingByMeta.id)
                            dao.markOpened(conflict.id, now)
                            return@withContext dao.getDocumentById(conflict.id)
                        }
                        dao.updateUriAndMetadata(
                            id = existingByMeta.id,
                            uriString = repairedUri,
                            displayName = resolvedMeta.displayName,
                            mimeType = resolvedMeta.mimeType,
                            fileType = resolvedMeta.fileType.name,
                            sizeBytes = resolvedMeta.sizeBytes,
                            openedAt = now
                        )
                        return@withContext dao.getDocumentById(existingByMeta.id)
                    }
                }
                dao.markOpened(existingByMeta.id, now)
                return@withContext dao.getDocumentById(existingByMeta.id)
            }

            val durableUriStr = resolveDurableUri(resolvedMeta.displayName, resolvedMeta.mimeType)
                ?: return@withContext null

            val existingDurable = if (durableUriStr != rawUriStr) dao.getDocumentByUri(durableUriStr) else null
            if (existingDurable != null) {
                dao.markOpened(existingDurable.id, now)
                return@withContext dao.getDocumentById(existingDurable.id)
            }

            val entity = DocumentEntity(
                uriString = durableUriStr,
                displayName = resolvedMeta.displayName,
                mimeType = resolvedMeta.mimeType,
                fileType = resolvedMeta.fileType.name,
                sizeBytes = resolvedMeta.sizeBytes,
                dateAdded = now,
                lastOpenedAt = now,
                lastPage = 1,
                totalPages = 1,
                isFavourite = false,
                isRecent = true,
                isSample = false
            )
            val id = dao.insertDocument(entity)
            if (id > 0L) dao.getDocumentById(id) else dao.getDocumentByUri(durableUriStr)
        }

    /**
     * If an already-saved document still points to a temporary content:// URI that happens to be
     * readable right now, promotes it to an app-private offline copy so it stops breaking later.
     */
    suspend fun repairIfTransientAndReadable(id: Long) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = dao.getDocumentById(id) ?: return@withContext
        if (!existing.isSample) {
            val uri = Uri.parse(existing.uriString)
            if (uri.scheme.equals("content", ignoreCase = true) && !safHelper.hasPersistedReadPermission(uri)) {
                val copy = safHelper.copyToPrivateStorageDetailed(uri, existing.displayName, existing.mimeType)
                if (copy is com.example.data.saf.CopyResult.Success) {
                    val newUriStr = copy.uri.toString()
                    val conflict = dao.getDocumentByUri(newUriStr)
                    if (conflict == null || conflict.id == id) {
                        dao.updateUriString(id, newUriStr)
                    }
                }
            }
        }
        dao.markOpened(id, now)
    }

    /**
     * Replaces an expired/inaccessible document URI in-place while preserving favourites and progress.
     */
    suspend fun relinkDocument(documentId: Long, newUri: Uri): DocumentEntity? = withContext(Dispatchers.IO) {
        val existing = dao.getDocumentById(documentId) ?: return@withContext null
        val isContentUri = newUri.scheme.equals("content", ignoreCase = true)
        val persisted = if (isContentUri) {
            safHelper.takePersistableReadPermission(newUri) || safHelper.hasPersistedReadPermission(newUri)
        } else {
            true
        }
        val meta = safHelper.readFileMetadata(newUri)
        val displayName = meta?.displayName ?: existing.displayName
        val mimeType = meta?.mimeType ?: existing.mimeType
        val fileType = meta?.fileType?.name ?: existing.fileType
        val sizeBytes = meta?.sizeBytes?.takeIf { it > 0L } ?: existing.sizeBytes

        val durableUriStr = if (!isContentUri || persisted) {
            newUri.toString()
        } else {
            when (val copy = safHelper.copyToPrivateStorageDetailed(newUri, displayName, mimeType)) {
                is com.example.data.saf.CopyResult.Success -> copy.uri.toString()
                is com.example.data.saf.CopyResult.TooLarge ->
                    if (safHelper.isUriReadable(newUri)) newUri.toString() else return@withContext null
                is com.example.data.saf.CopyResult.Unreadable -> return@withContext null
            }
        }

        val now = System.currentTimeMillis()
        val conflict = dao.getDocumentByUri(durableUriStr)
        if (conflict != null && conflict.id != documentId) {
            if (existing.isFavourite && !conflict.isFavourite) {
                dao.setFavourite(conflict.id, true)
            }
            dao.deleteDocumentById(documentId)
            dao.markOpened(conflict.id, now)
            return@withContext dao.getDocumentById(conflict.id)
        }

        val oldUri = existing.uriString
        dao.updateUriAndMetadata(
            id = documentId,
            uriString = durableUriStr,
            displayName = displayName,
            mimeType = mimeType,
            fileType = fileType,
            sizeBytes = sizeBytes,
            openedAt = now
        )
        if (oldUri != durableUriStr) {
            safHelper.deletePrivateCopyIfOwned(oldUri)
        }
        dao.getDocumentById(documentId)
    }

    data class FolderSyncSummary(
        val added: Int,
        val removed: Int,
        val total: Int
    )

    suspend fun addFolderFromTreeUri(treeUri: Uri): Int = withContext(Dispatchers.IO) {
        safHelper.takePersistableReadPermission(treeUri)
        val uriStr = treeUri.toString()
        val now = System.currentTimeMillis()
        val folderName = safHelper.readFolderName(treeUri)

        val existingFolder = dao.getFolderByUri(uriStr)
        val folderId = existingFolder?.id ?: dao.insertFolder(
            FolderEntity(
                uriString = uriStr,
                displayName = folderName,
                dateAdded = now,
                fileCount = 0,
                lastSyncedAt = now
            )
        )

        val files = safHelper.listSupportedFilesInFolder(treeUri)
        val newEntities = buildList {
            for (meta in files) {
                val fileUri = meta.uri.toString()
                if (dao.getDocumentByUri(fileUri) != null) continue
                add(
                    DocumentEntity(
                        uriString = fileUri,
                        displayName = meta.displayName,
                        mimeType = meta.mimeType,
                        fileType = meta.fileType.name,
                        sizeBytes = meta.sizeBytes,
                        dateAdded = now,
                        lastOpenedAt = 0L,
                        lastPage = 1,
                        totalPages = 1,
                        isFavourite = false,
                        isRecent = false,
                        isSample = false,
                        folderId = folderId,
                        folderName = folderName
                    )
                )
            }
        }
        if (newEntities.isNotEmpty()) {
            dao.insertDocuments(newEntities)
        }
        dao.updateFolderSync(folderId, files.size, now)
        files.size
    }

    suspend fun resyncFolder(folderId: Long): FolderSyncSummary = withContext(Dispatchers.IO) {
        val folder = dao.getFolderById(folderId) ?: return@withContext FolderSyncSummary(0, 0, 0)
        val treeUri = Uri.parse(folder.uriString)
        val files = safHelper.listSupportedFilesInFolder(treeUri)
        val currentByUri = dao.getDocumentsByFolderId(folderId).associateBy { it.uriString }
        val discoveredUris = files.map { it.uri.toString() }.toSet()
        val now = System.currentTimeMillis()

        val toInsert = mutableListOf<DocumentEntity>()
        for (meta in files) {
            val fileUri = meta.uri.toString()
            val existing = currentByUri[fileUri]
            if (existing == null) {
                if (dao.getDocumentByUri(fileUri) == null) {
                    toInsert.add(
                        DocumentEntity(
                            uriString = fileUri,
                            displayName = meta.displayName,
                            mimeType = meta.mimeType,
                            fileType = meta.fileType.name,
                            sizeBytes = meta.sizeBytes,
                            dateAdded = now,
                            lastOpenedAt = 0L,
                            lastPage = 1,
                            totalPages = 1,
                            isFavourite = false,
                            isRecent = false,
                            isSample = false,
                            folderId = folderId,
                            folderName = folder.displayName
                        )
                    )
                }
            } else if (existing.sizeBytes != meta.sizeBytes || existing.fileType != meta.fileType.name) {
                dao.refreshMetadata(existing.id, meta.displayName, meta.mimeType, meta.fileType.name, meta.sizeBytes)
            }
        }
        if (toInsert.isNotEmpty()) {
            dao.insertDocuments(toInsert)
        }

        // Remove entries that no longer exist on disk inside this folder (preserving favourites if needed? Wait: dead URIs can't be opened)
        val vanished = currentByUri.values.filter { it.uriString !in discoveredUris }
        if (vanished.isNotEmpty()) {
            dao.deleteDocumentsByIds(vanished.map { it.id })
        }

        dao.updateFolderSync(folderId, files.size, now)
        FolderSyncSummary(added = toInsert.size, removed = vanished.size, total = files.size)
    }

    suspend fun resyncAllFolders(): FolderSyncSummary = withContext(Dispatchers.IO) {
        val folders = dao.getAllFolders()
        var added = 0
        var removed = 0
        var total = 0
        for (folder in folders) {
            val s = resyncFolder(folder.id)
            added += s.added
            removed += s.removed
            total += s.total
        }
        FolderSyncSummary(added = added, removed = removed, total = total)
    }

    suspend fun removeFolder(folderId: Long) = withContext(Dispatchers.IO) {
        val folder = dao.getFolderById(folderId)
        val docs = dao.getDocumentsByFolderId(folderId)
        dao.deleteDocumentsByFolderId(folderId)
        dao.deleteFolderById(folderId)
        // Release persisted tree permission & clean any owned private copies
        if (folder != null) {
            safHelper.releasePersistableReadPermission(folder.uriString)
        }
        val remainingUris = dao.getAllDocumentUriStrings().toSet()
        docs.forEach { doc ->
            if (!doc.isSample && doc.uriString !in remainingUris) {
                safHelper.deletePrivateCopyIfOwned(doc.uriString)
            }
        }
    }

    suspend fun toggleFavourite(doc: DocumentEntity) = withContext(Dispatchers.IO) {
        dao.setFavourite(doc.id, !doc.isFavourite)
    }

    suspend fun setFavouriteBatch(ids: List<Long>, isFavourite: Boolean) = withContext(Dispatchers.IO) {
        if (ids.isNotEmpty()) dao.setFavouriteBatch(ids, isFavourite)
    }

    suspend fun renameDocument(id: Long, newName: String) = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        if (trimmed.isNotEmpty()) {
            dao.renameDocument(id, trimmed)
        }
    }

    suspend fun removeFromRecents(id: Long) = withContext(Dispatchers.IO) {
        dao.setRecent(id, false)
    }

    suspend fun removeFromRecentsBatch(ids: List<Long>) = withContext(Dispatchers.IO) {
        if (ids.isNotEmpty()) dao.setRecentBatch(ids, false)
    }

    suspend fun deleteDocument(id: Long) = withContext(Dispatchers.IO) {
        val existing = dao.getDocumentById(id)
        dao.deleteDocumentById(id)
        if (existing != null && !existing.isSample) {
            safHelper.deletePrivateCopyIfOwned(existing.uriString)
        }
    }

    suspend fun deleteDocumentsBatch(ids: List<Long>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        val docs = ids.mapNotNull { dao.getDocumentById(it) }
        dao.deleteDocumentsByIds(ids)
        docs.forEach { doc ->
            if (!doc.isSample) {
                safHelper.deletePrivateCopyIfOwned(doc.uriString)
            }
        }
    }

    suspend fun markOpened(id: Long) = withContext(Dispatchers.IO) {
        dao.markOpened(id, System.currentTimeMillis())
    }

    suspend fun updatePageProgressOnly(id: Long, page: Int, totalPages: Int) =
        withContext(Dispatchers.IO) {
            dao.updatePageProgressOnly(
                id = id,
                lastPage = page.coerceAtLeast(1),
                totalPages = totalPages.coerceAtLeast(1)
            )
        }

    suspend fun updateReadingProgress(id: Long, page: Int, totalPages: Int) =
        withContext(Dispatchers.IO) {
            dao.updateReadingProgress(
                id = id,
                lastPage = page.coerceAtLeast(1),
                totalPages = totalPages.coerceAtLeast(1),
                openedAt = System.currentTimeMillis()
            )
        }

    suspend fun registerGeneratedPdf(file: java.io.File, pageCount: Int): DocumentEntity? =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val uriStr = Uri.fromFile(file).toString()
            val existing = dao.getDocumentByUri(uriStr)
            if (existing != null) {
                dao.updateReadingProgress(existing.id, 1, pageCount.coerceAtLeast(1), now)
                return@withContext dao.getDocumentById(existing.id)
            }
            val entity = DocumentEntity(
                uriString = uriStr,
                displayName = file.name,
                mimeType = "application/pdf",
                fileType = DocumentType.PDF.name,
                sizeBytes = file.length(),
                dateAdded = now,
                lastOpenedAt = now,
                lastPage = 1,
                totalPages = pageCount.coerceAtLeast(1),
                isFavourite = false,
                isRecent = true,
                isSample = false
            )
            val id = dao.insertDocument(entity)
            if (id > 0L) dao.getDocumentById(id) else dao.getDocumentByUri(uriStr)
        }

    // Bookmarks
    val allBookmarks: Flow<List<com.example.data.local.BookmarkEntity>> = dao.observeAllBookmarks()

    fun observeBookmarksForDocument(documentId: Long): Flow<List<com.example.data.local.BookmarkEntity>> =
        dao.observeBookmarksForDocument(documentId)

    suspend fun addOrUpdateBookmark(documentId: Long, pageNumber: Int, note: String = ""): Long =
        withContext(Dispatchers.IO) {
            dao.insertBookmark(
                com.example.data.local.BookmarkEntity(
                    documentId = documentId,
                    pageNumber = pageNumber.coerceAtLeast(1),
                    note = note.trim(),
                    createdAt = System.currentTimeMillis()
                )
            )
        }

    suspend fun updateBookmarkNote(id: Long, note: String) = withContext(Dispatchers.IO) {
        dao.updateBookmarkNote(id, note.trim())
    }

    suspend fun deleteBookmarkById(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteBookmarkById(id)
    }

    suspend fun deleteBookmarkForPage(documentId: Long, pageNumber: Int) = withContext(Dispatchers.IO) {
        dao.deleteBookmarkForPage(documentId, pageNumber)
    }

    // Collections
    val allCollections: Flow<List<com.example.data.local.CollectionEntity>> = dao.observeAllCollections()
    val allCollectionLinks: Flow<List<com.example.data.local.DocumentCollectionCrossRef>> = dao.observeAllCollectionLinks()

    suspend fun createCollection(name: String, accentHex: String = "#2563EB"): Long =
        withContext(Dispatchers.IO) {
            val cleaned = name.trim()
            if (cleaned.isEmpty()) return@withContext -1L
            dao.insertCollection(
                com.example.data.local.CollectionEntity(
                    name = cleaned,
                    accentHex = accentHex,
                    dateCreated = System.currentTimeMillis()
                )
            )
        }

    suspend fun renameCollection(id: Long, name: String) = withContext(Dispatchers.IO) {
        val cleaned = name.trim()
        if (cleaned.isNotEmpty()) dao.renameCollection(id, cleaned)
    }

    suspend fun deleteCollection(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteCollectionById(id)
    }

    suspend fun addDocumentsToCollection(documentIds: List<Long>, collectionId: Long) =
        withContext(Dispatchers.IO) {
            documentIds.forEach { docId ->
                dao.addDocumentToCollection(
                    com.example.data.local.DocumentCollectionCrossRef(documentId = docId, collectionId = collectionId)
                )
            }
        }

    suspend fun removeDocumentFromCollection(documentId: Long, collectionId: Long) =
        withContext(Dispatchers.IO) {
            dao.removeDocumentFromCollection(documentId, collectionId)
        }

    // Storage & Cache Manager
    suspend fun getStorageUsageStats(): SafHelper.StorageUsageStats = withContext(Dispatchers.IO) {
        safHelper.getStorageUsageStats()
    }

    suspend fun clearTempViewerCache(): Long = withContext(Dispatchers.IO) {
        safHelper.clearTempViewerCache()
    }

    suspend fun cleanOrphanedPrivateCopies(): Int = withContext(Dispatchers.IO) {
        val uris = dao.getAllDocumentUriStrings().toSet()
        safHelper.cleanOrphanedPrivateCopies(uris)
    }

    suspend fun recordSearch(query: String) = withContext(Dispatchers.IO) {
        val cleaned = query.trim()
        if (cleaned.isNotEmpty()) {
            dao.insertSearch(SearchHistoryEntity(query = cleaned, timestamp = System.currentTimeMillis()))
        }
    }

    suspend fun deleteSearch(query: String) = withContext(Dispatchers.IO) {
        dao.deleteSearch(query)
    }

    suspend fun clearSearchHistory() = withContext(Dispatchers.IO) {
        dao.clearSearchHistory()
    }

    fun shareDocument(doc: DocumentEntity) {
        safHelper.shareDocument(
            uriString = doc.uriString,
            displayName = doc.displayName,
            mimeType = doc.mimeType,
            isSample = doc.isSample
        )
    }

    fun openWithAnotherApp(doc: DocumentEntity): Boolean {
        return safHelper.openWithAnotherApp(
            uriString = doc.uriString,
            displayName = doc.displayName,
            mimeType = doc.mimeType,
            isSample = doc.isSample
        )
    }

    private fun buildSampleDocuments(): List<DocumentEntity> {
        val now = System.currentTimeMillis()
        val minute = 60_000L
        val hour = 60 * minute
        val day = 24 * hour

        return listOf(
            DocumentEntity(
                uriString = "sample://field_guide_reading.pdf",
                displayName = "Calm Reading Principles.pdf",
                mimeType = "application/pdf",
                fileType = DocumentType.PDF.name,
                sizeBytes = 2_480_000L,
                dateAdded = now - 2 * day,
                lastOpenedAt = now - 14 * minute,
                lastPage = 4,
                totalPages = 12,
                isFavourite = true,
                isRecent = true,
                isSample = true
            ),
            DocumentEntity(
                uriString = "sample://quarterly_notes.docx",
                displayName = "Monsoon Travel Itinerary.docx",
                mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                fileType = DocumentType.WORD.name,
                sizeBytes = 418_000L,
                dateAdded = now - 3 * day,
                lastOpenedAt = now - 3 * hour,
                lastPage = 2,
                totalPages = 5,
                isFavourite = false,
                isRecent = true,
                isSample = true
            ),
            DocumentEntity(
                uriString = "sample://monthly_budget.xlsx",
                displayName = "Household Budget 2026.xlsx",
                mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                fileType = DocumentType.EXCEL.name,
                sizeBytes = 156_000L,
                dateAdded = now - 4 * day,
                lastOpenedAt = now - 1 * day,
                lastPage = 1,
                totalPages = 3,
                isFavourite = true,
                isRecent = true,
                isSample = true
            ),
            DocumentEntity(
                uriString = "sample://multilingual_poetry.txt",
                displayName = "Gujarati & Hindi Reading Note.txt",
                mimeType = "text/plain",
                fileType = DocumentType.TEXT.name,
                sizeBytes = 18_400L,
                dateAdded = now - 5 * day,
                lastOpenedAt = now - 2 * day,
                lastPage = 1,
                totalPages = 2,
                isFavourite = false,
                isRecent = true,
                isSample = true
            ),
            DocumentEntity(
                uriString = "sample://horizon_sketch.png",
                displayName = "Coastal Horizon Reference.png",
                mimeType = "image/png",
                fileType = DocumentType.IMAGE.name,
                sizeBytes = 1_820_000L,
                dateAdded = now - 6 * day,
                lastOpenedAt = now - 4 * day,
                lastPage = 1,
                totalPages = 1,
                isFavourite = false,
                isRecent = true,
                isSample = true
            )
        )
    }
}

object SampleDocumentContent {
    fun getSamplePages(uriString: String): List<String> = when (uriString) {
        "sample://field_guide_reading.pdf" -> listOf(
            "Chapter 1 — Quiet Surfaces\n\nA reading app should disappear the moment a page opens. Every border, tint, and spacing decision exists to keep your eyes relaxed across long sessions.\n\nIn Jupitorx, generous margins, warm serif rhythm, and high-contrast ink replace visual clutter.",
            "Chapter 2 — Offline by Default\n\nDocuments belong on your device. No account sign-in, no background uploads, and no ads interrupting a single paragraph.\n\nUsing Android's Storage Access Framework, you choose exactly which files or folders to open, and your reading position stays safely in local Room storage.",
            "Chapter 3 — Typography That Breathes\n\nSource Serif 4 pairs classic editorial clarity with crisp screen rendering at 17sp and a 1.6 line height. Inter handles compact labels, file sizes, and navigation with calm precision.",
            "Chapter 4 — Time-of-Day Rhythm\n\nMorning opens cool and bright. Afternoon shines clear blue. Evening softens into violet and rose. Night settles into deep indigo with faint stars.\n\nContinue reading from this page whenever you return to Home.",
            "Chapter 5 — Fast Filtering\n\nTap PDF, Word, Excel, Images, or Text along the shortcut strip to narrow your desk instantly. Star key documents so they live under Favourites.",
            "Chapter 6 — Sharing From Anywhere\n\nOpen files directly from WhatsApp, Gmail, or your device Files app into Jupitorx. Every supported format routes smoothly into your library.",
            "Chapter 7 — Clear vs Frosted Glass\n\nSwitch between Frosted and Clear glass surfaces in Settings, or pause the living sky clouds whenever you prefer a completely still canvas.",
            "Chapter 8 — Reading Comfort\n\nLight mode uses soft sky-tinted paper (#F3F6FD) instead of harsh pure white, while Dark mode settles into deep slate navy (#070B18) for late-night reading.",
            "Chapter 9 — Multilingual Support\n\nIndic scripts including Gujarati (ગુજરાતી) and Hindi (हिन्दी) render cleanly using system fallback fonts beside Latin serif typography.",
            "Chapter 10 — Organized Folders\n\nAdd entire folders from your device via Files → Add folder. Jupitorx remembers persistable permissions so your library stays ready offline.",
            "Chapter 11 — Gentle Motion\n\nSprings respond smoothly to touch and shrink controls slightly when scrolling so more of your library shines through.",
            "Chapter 12 — End of Preview\n\nThis sample document illustrates how Jupitorx tracks your page number and progress bar on the Home screen. Open any real PDF from your device to read it natively with Android's built-in PdfRenderer."
        )
        "sample://quarterly_notes.docx" -> listOf(
            "Monsoon Travel Itinerary\n\nDay 1 — Arrival & Evening Walk\nArrive before sunset, check in near the waterfront, and keep the evening light with coastal tea and local food.",
            "Day 2 — Hills & Viewpoints\nEarly start at 6:30 AM while the clouds sit low over the valley. Pack a light rain jacket, offline maps, and spare water.",
            "Day 3 — Heritage Quarter\nExplore quiet morning lanes, bookshops, and architectural courtyards before afternoon showers roll in.",
            "Day 4 — Packing Checklist\n• Waterproof pouch for phone\n• Offline tickets saved as PDF\n• Compact umbrella\n• Notebook & charger",
            "Day 5 — Return Journey\nConfirm departure time the evening before and leave 45 minutes buffer for wet roads."
        )
        "sample://monthly_budget.xlsx" -> listOf(
            "Sheet 1 — Summary (2026)\n\nCategory         | Planned   | Actual\n-----------------+-----------+---------\nHome & Utilities | ₹24,000   | ₹22,850\nGroceries        | ₹12,000   | ₹11,420\nTransport        | ₹4,500    | ₹3,980\nBooks & Study    | ₹2,500    | ₹2,100\nSavings          | ₹18,000   | ₹18,000",
            "Sheet 2 — Quarterly Notes\n\nUtilities stayed 4.8% below budget across Q1. Keep transport buffer ready for summer travel.",
            "Sheet 3 — Goals\n\nEmergency Reserve: 82% complete\nNew Reading Tablet: 54% complete\nAnnual Travel Fund: 68% complete"
        )
        "sample://multilingual_poetry.txt" -> listOf(
            "Multilingual Typography Sample\n\nEnglish:\nEvery file, crystal clear. Designed for quiet focus and effortless offline reading across languages.\n\nગુજરાતી (Gujarati):\nદરેક દસ્તાવેજ, સ્પષ્ટ અને શાંત વાંચન માટે. સવારના આકાશથી રાતના તારાઓ સુધી.\n\nहिन्दी (Hindi):\nहर फ़ाइल, बिल्कुल स्पष्ट और शांत पठन अनुभव के लिए। बिना इंटरनेट, बिना विज्ञापन।",
            "Reading Comfort Check\n\nIf all three scripts above appear crisp, balanced, and properly shaped with comfortable line height (1.6×), multilingual rendering is working as expected on this device."
        )
        "sample://horizon_sketch.png" -> listOf(
            "Coastal Horizon Reference\n\nThis sample represents an image document. Open any photo, scan, or screenshot from your device using \"Open a file\" to view it at full clarity offline."
        )
        else -> listOf("Open a document from your device to view it offline in Jupitorx.")
    }
}
