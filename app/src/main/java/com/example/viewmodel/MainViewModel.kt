package com.example.viewmodel

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.BookmarkEntity
import com.example.data.local.CollectionEntity
import com.example.data.local.DocumentCollectionCrossRef
import com.example.data.local.DocumentEntity
import com.example.data.local.FolderEntity
import com.example.data.local.SearchHistoryEntity
import com.example.data.model.DocumentType
import com.example.data.model.GlassMode
import com.example.data.model.MainTab
import com.example.data.model.ReaderPaperMode
import com.example.data.model.SortDirection
import com.example.data.model.SortOption
import com.example.data.model.ThemeMode
import com.example.data.model.ViewMode
import com.example.data.model.formatFileSize
import com.example.data.repository.DocumentRepository
import com.example.data.repository.PreferencesRepository
import com.example.data.repository.UserPreferences
import com.example.data.saf.SafHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

enum class NavDirection {
    FORWARD,
    BACKWARD
}

@Immutable
data class MainUiState(
    val selectedTab: MainTab = MainTab.HOME,
    val tabNavDirection: NavDirection = NavDirection.FORWARD,
    val canPopTab: Boolean = false,
    val allDocuments: List<DocumentEntity> = emptyList(),
    val recentDocuments: List<DocumentEntity> = emptyList(),
    val favouriteDocuments: List<DocumentEntity> = emptyList(),
    val folders: List<FolderEntity> = emptyList(),
    val collections: List<CollectionEntity> = emptyList(),
    val collectionLinks: List<DocumentCollectionCrossRef> = emptyList(),
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val recentSearches: List<SearchHistoryEntity> = emptyList(),
    val homeFilter: DocumentType? = null,
    val filesFilter: DocumentType? = null,
    val filesFavouritesOnly: Boolean = false,
    val searchFilter: DocumentType? = null,
    val searchQuery: String = "",
    val selectedFolderId: Long? = null,
    val selectedCollectionId: Long? = null,
    val selectedDocumentIds: Set<Long> = emptySet(),
    val isImportingFile: Boolean = false,
    val isSyncingFolders: Boolean = false,
    val storageStats: SafHelper.StorageUsageStats = SafHelper.StorageUsageStats(0L, 0, 0L),
    val preferences: UserPreferences = UserPreferences(),
    val isLoaded: Boolean = false,
    val continueReading: DocumentEntity? = null,
    val filteredHomeDocuments: List<DocumentEntity> = emptyList(),
    val filteredFilesDocuments: List<DocumentEntity> = emptyList(),
    val searchResults: List<DocumentEntity> = emptyList()
)

sealed interface UiEvent {
    data class ShowMessage(val message: String) : UiEvent
    data class OpenDocument(val documentId: Long) : UiEvent
}

class MainViewModel(
    private val documentRepository: DocumentRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(MainTab.HOME)
    private val _tabNavDirection = MutableStateFlow(NavDirection.FORWARD)
    private val _tabBackStack = MutableStateFlow(listOf(MainTab.HOME))
    private val _homeFilter = MutableStateFlow<DocumentType?>(null)
    private val _filesFilter = MutableStateFlow<DocumentType?>(null)
    private val _filesFavouritesOnly = MutableStateFlow(false)
    private val _searchFilter = MutableStateFlow<DocumentType?>(null)
    private val _searchQuery = MutableStateFlow("")
    private val _selectedFolderId = MutableStateFlow<Long?>(null)
    private val _selectedCollectionId = MutableStateFlow<Long?>(null)
    private val _selectedDocumentIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _isImportingFile = MutableStateFlow(false)
    private val _isSyncingFolders = MutableStateFlow(false)
    private val _storageStats = MutableStateFlow(SafHelper.StorageUsageStats(0L, 0, 0L))

    private val _events = MutableSharedFlow<UiEvent>(
        replay = 0,
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val events = _events.asSharedFlow()

    private val _pendingOpenDocumentId = MutableStateFlow<Long?>(null)
    val pendingOpenDocumentId: StateFlow<Long?> = _pendingOpenDocumentId.asStateFlow()

    fun consumePendingOpenDocument(documentId: Long) {
        if (_pendingOpenDocumentId.value == documentId) {
            _pendingOpenDocumentId.value = null
        }
    }

    var hasPlayedHomeEntrance = false

    private val filterState = combine(
        _homeFilter,
        combine(_filesFilter, _filesFavouritesOnly) { f, fav -> f to fav },
        _searchFilter,
        _searchQuery,
        combine(_selectedFolderId, _selectedCollectionId, _selectedDocumentIds) { f, c, s ->
            SelectionFilter(f, c, s)
        }
    ) { homeF, filesPair, searchF, query, sel ->
        FilterState(homeF, filesPair.first, filesPair.second, searchF, query, sel.folderId, sel.collectionId, sel.selectedIds)
    }

    private val coreDataState = combine(
        documentRepository.allDocuments,
        documentRepository.recentDocuments,
        documentRepository.favouriteDocuments,
        documentRepository.addedFolders,
        documentRepository.recentSearches
    ) { all, recents, favs, folders, searches ->
        CoreData(all, recents, favs, folders, searches)
    }

    private val extraDataState = combine(
        documentRepository.allCollections,
        documentRepository.allCollectionLinks,
        documentRepository.allBookmarks
    ) { cols, links, marks ->
        ExtraData(cols, links, marks)
    }

    private val statusState = combine(
        _isImportingFile,
        _isSyncingFolders,
        _storageStats
    ) { importing, syncing, stats ->
        StatusState(importing, syncing, stats)
    }

    private val navState = combine(
        _selectedTab,
        _tabNavDirection,
        _tabBackStack
    ) { tab, dir, stack ->
        NavState(tab, dir, stack.size > 1)
    }

    val uiState: StateFlow<MainUiState> = combine(
        navState,
        filterState,
        combine(coreDataState, extraDataState) { c, e -> c to e },
        combine(preferencesRepository.preferencesFlow, statusState) { p, s -> p to s }
    ) { nav, filters, dataPair, prefStatus ->
        val (data, extra) = dataPair
        val (prefs, status) = prefStatus

        val continueDoc = data.recents.firstOrNull { it.lastOpenedAt > 0L }
            ?: data.all.firstOrNull { it.lastOpenedAt > 0L }
            ?: data.recents.firstOrNull()

        val homeList = if (filters.homeFilter == null) {
            data.recents
        } else {
            val fromRecent = data.recents.filter { it.documentType == filters.homeFilter }
            if (fromRecent.isNotEmpty()) fromRecent else data.all.filter { it.documentType == filters.homeFilter }
        }

        val collectionDocIds = if (filters.selectedCollectionId != null) {
            extra.links.filter { it.collectionId == filters.selectedCollectionId }.map { it.documentId }.toSet()
        } else {
            null
        }

        val filesFiltered = data.all.asSequence()
            .filter { filters.selectedFolderId == null || it.folderId == filters.selectedFolderId }
            .filter { collectionDocIds == null || it.id in collectionDocIds }
            .filter { !filters.filesFavouritesOnly || it.isFavourite }
            .filter { filters.filesFilter == null || it.documentType == filters.filesFilter }
            .toList()

        val asc = prefs.sortDirection == SortDirection.ASC
        val filesSorted = when (prefs.sortOption) {
            SortOption.DATE -> if (asc) {
                filesFiltered.sortedBy { maxOf(it.lastOpenedAt, it.dateAdded) }
            } else {
                filesFiltered.sortedByDescending { maxOf(it.lastOpenedAt, it.dateAdded) }
            }
            SortOption.NAME -> if (asc) {
                filesFiltered.sortedBy { it.displayName.lowercase() }
            } else {
                filesFiltered.sortedByDescending { it.displayName.lowercase() }
            }
            SortOption.SIZE -> if (asc) {
                filesFiltered.sortedBy { it.sizeBytes }
            } else {
                filesFiltered.sortedByDescending { it.sizeBytes }
            }
        }

        val queryLower = filters.searchQuery.trim().lowercase()
        val collectionsById = extra.collections.associateBy { it.id }
        val docCollectionsMap = extra.links.groupBy({ it.documentId }, { collectionsById[it.collectionId]?.name.orEmpty() })
        val docBookmarksMap = extra.bookmarks.groupBy({ it.documentId }, { it.note })

        val searchList = data.all.filter { doc ->
            val matchesType = filters.searchFilter == null || doc.documentType == filters.searchFilter
            val matchesQuery = queryLower.isEmpty() ||
                doc.displayName.lowercase().contains(queryLower) ||
                doc.folderName?.lowercase()?.contains(queryLower) == true ||
                docCollectionsMap[doc.id]?.any { it.lowercase().contains(queryLower) } == true ||
                docBookmarksMap[doc.id]?.any { it.lowercase().contains(queryLower) } == true
            matchesType && matchesQuery
        }

        val validIds = data.all.map { it.id }.toSet()
        val cleanedSelection = filters.selectedDocumentIds.intersect(validIds)

        MainUiState(
            selectedTab = nav.selectedTab,
            tabNavDirection = nav.direction,
            canPopTab = nav.canPopTab,
            allDocuments = data.all,
            recentDocuments = data.recents,
            favouriteDocuments = data.favs,
            folders = data.folders,
            collections = extra.collections,
            collectionLinks = extra.links,
            bookmarks = extra.bookmarks,
            recentSearches = data.searches,
            homeFilter = filters.homeFilter,
            filesFilter = filters.filesFilter,
            filesFavouritesOnly = filters.filesFavouritesOnly,
            searchFilter = filters.searchFilter,
            searchQuery = filters.searchQuery,
            selectedFolderId = filters.selectedFolderId,
            selectedCollectionId = filters.selectedCollectionId,
            selectedDocumentIds = cleanedSelection,
            isImportingFile = status.isImporting,
            isSyncingFolders = status.isSyncing,
            storageStats = status.storageStats,
            preferences = prefs,
            isLoaded = true,
            continueReading = continueDoc,
            filteredHomeDocuments = homeList,
            filteredFilesDocuments = filesSorted,
            searchResults = searchList
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = MainUiState()
        )

    init {
        viewModelScope.launch {
            documentRepository.removeSampleDocuments()
            documentRepository.cleanOrphanedPrivateCopies()
            refreshStorageStats()
        }
    }

    fun selectTab(tab: MainTab) {
        val current = _selectedTab.value
        if (tab == current) return
        _selectedDocumentIds.value = emptySet()
        _tabNavDirection.value = if (tab.ordinal > current.ordinal) NavDirection.FORWARD else NavDirection.BACKWARD
        val stack = _tabBackStack.value
        _tabBackStack.value = if (tab == MainTab.HOME) {
            listOf(MainTab.HOME)
        } else {
            (stack.filterNot { it == tab }) + tab
        }
        _selectedTab.value = tab
    }

    fun popTabBack(): Boolean {
        if (_selectedDocumentIds.value.isNotEmpty()) {
            _selectedDocumentIds.value = emptySet()
            return true
        }
        val stack = _tabBackStack.value
        if (stack.size <= 1) return false
        val updated = stack.dropLast(1)
        _tabNavDirection.value = NavDirection.BACKWARD
        _tabBackStack.value = updated
        _selectedTab.value = updated.last()
        return true
    }

    fun setHomeFilter(type: DocumentType?) {
        _homeFilter.value = type
    }

    fun setFilesFilter(type: DocumentType?) {
        _filesFavouritesOnly.value = false
        _filesFilter.value = type
    }

    fun setFilesFavouritesOnly(enabled: Boolean) {
        _filesFavouritesOnly.value = enabled
        if (enabled) {
            _filesFilter.value = null
        }
    }

    fun openSeeAllFiles() {
        _filesFavouritesOnly.value = false
        _filesFilter.value = _homeFilter.value
        _selectedFolderId.value = null
        _selectedCollectionId.value = null
        selectTab(MainTab.FILES)
    }

    fun selectFolder(folderId: Long?) {
        _selectedCollectionId.value = null
        _selectedFolderId.value = if (_selectedFolderId.value == folderId) null else folderId
    }

    fun selectCollection(collectionId: Long?) {
        _selectedFolderId.value = null
        _selectedCollectionId.value = if (_selectedCollectionId.value == collectionId) null else collectionId
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSearchFilter(type: DocumentType?) {
        _searchFilter.value = type
    }

    fun submitSearch() {
        val q = _searchQuery.value.trim()
        if (q.isNotEmpty()) {
            viewModelScope.launch { documentRepository.recordSearch(q) }
        }
    }

    fun deleteSearchHistoryItem(query: String) {
        viewModelScope.launch { documentRepository.deleteSearch(query) }
    }

    fun clearSearchHistory() {
        viewModelScope.launch { documentRepository.clearSearchHistory() }
    }

    fun importFileUri(uri: Uri, takePermission: Boolean = true, openAfter: Boolean = true) {
        viewModelScope.launch {
            _isImportingFile.value = true
            try {
                val doc = documentRepository.importDocumentFromUri(uri, takePermission)
                refreshStorageStats()
                if (doc != null) {
                    if (openAfter) {
                        _pendingOpenDocumentId.value = doc.id
                        _events.tryEmit(UiEvent.OpenDocument(doc.id))
                    } else {
                        _events.emit(UiEvent.ShowMessage("Added ${doc.displayName}"))
                    }
                } else {
                    _events.emit(UiEvent.ShowMessage("Couldn't open this file."))
                }
            } finally {
                _isImportingFile.value = false
            }
        }
    }

    fun addFolderUri(treeUri: Uri) {
        viewModelScope.launch {
            _isSyncingFolders.value = true
            try {
                val count = documentRepository.addFolderFromTreeUri(treeUri)
                val msg = if (count == 0) {
                    "Folder added (no supported documents found)"
                } else {
                    "Added folder with $count document${if (count == 1) "" else "s"}"
                }
                _events.emit(UiEvent.ShowMessage(msg))
            } finally {
                _isSyncingFolders.value = false
            }
        }
    }

    fun resyncFolders(targetFolderId: Long? = null) {
        viewModelScope.launch {
            if (_isSyncingFolders.value) return@launch
            _isSyncingFolders.value = true
            try {
                val summary = if (targetFolderId != null) {
                    documentRepository.resyncFolder(targetFolderId)
                } else {
                    documentRepository.resyncAllFolders()
                }
                val msg = when {
                    uiState.value.folders.isEmpty() -> "No linked folders to refresh"
                    summary.added == 0 && summary.removed == 0 -> "Folders are up to date (${summary.total} files)"
                    else -> "Synced: +${summary.added} added, ${summary.removed} removed"
                }
                _events.emit(UiEvent.ShowMessage(msg))
            } finally {
                _isSyncingFolders.value = false
            }
        }
    }

    fun removeFolder(folderId: Long) {
        viewModelScope.launch {
            if (_selectedFolderId.value == folderId) _selectedFolderId.value = null
            documentRepository.removeFolder(folderId)
            refreshStorageStats()
            _events.emit(UiEvent.ShowMessage("Folder removed"))
        }
    }

    fun onDocumentOpened(documentId: Long) {
        viewModelScope.launch {
            documentRepository.repairIfTransientAndReadable(documentId)
        }
    }

    fun relinkDocument(documentId: Long, newUri: Uri) {
        viewModelScope.launch {
            _isImportingFile.value = true
            try {
                val updated = documentRepository.relinkDocument(documentId, newUri)
                refreshStorageStats()
                if (updated != null) {
                    if (updated.id != documentId) {
                        _events.emit(UiEvent.OpenDocument(updated.id))
                    }
                    _events.emit(UiEvent.ShowMessage("Saved offline copy of ${updated.displayName}"))
                } else {
                    _events.emit(UiEvent.ShowMessage("Couldn't read the selected file."))
                }
            } finally {
                _isImportingFile.value = false
            }
        }
    }

    fun updatePageProgressOnly(documentId: Long, page: Int, totalPages: Int) {
        viewModelScope.launch {
            documentRepository.updatePageProgressOnly(documentId, page, totalPages)
        }
    }

    fun toggleFavourite(doc: DocumentEntity) {
        viewModelScope.launch {
            documentRepository.toggleFavourite(doc)
        }
    }

    fun renameDocument(id: Long, newName: String) {
        viewModelScope.launch {
            documentRepository.renameDocument(id, newName)
            _events.emit(UiEvent.ShowMessage("Renamed"))
        }
    }

    fun removeFromRecents(id: Long) {
        viewModelScope.launch {
            documentRepository.removeFromRecents(id)
            _events.emit(UiEvent.ShowMessage("Removed from recents"))
        }
    }

    fun deleteDocument(id: Long) {
        viewModelScope.launch {
            documentRepository.deleteDocument(id)
            refreshStorageStats()
            _events.emit(UiEvent.ShowMessage("Removed from Jupitorx"))
        }
    }

    // Batch Multi-Select
    fun toggleDocumentSelection(docId: Long) {
        val current = _selectedDocumentIds.value
        _selectedDocumentIds.value = if (docId in current) current - docId else current + docId
    }

    fun selectAllVisibleFiles() {
        val visible = uiState.value.filteredFilesDocuments.map { it.id }.toSet()
        _selectedDocumentIds.value = if (_selectedDocumentIds.value == visible) emptySet() else visible
    }

    fun clearSelection() {
        _selectedDocumentIds.value = emptySet()
    }

    fun starSelectedDocuments(isFavourite: Boolean) {
        val ids = _selectedDocumentIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            documentRepository.setFavouriteBatch(ids, isFavourite)
            _selectedDocumentIds.value = emptySet()
            _events.emit(UiEvent.ShowMessage(if (isFavourite) "Starred ${ids.size} files" else "Unstarred ${ids.size} files"))
        }
    }

    fun removeSelectedFromRecents() {
        val ids = _selectedDocumentIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            documentRepository.removeFromRecentsBatch(ids)
            _selectedDocumentIds.value = emptySet()
            _events.emit(UiEvent.ShowMessage("Removed ${ids.size} from recents"))
        }
    }

    fun deleteSelectedDocuments() {
        val ids = _selectedDocumentIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            documentRepository.deleteDocumentsBatch(ids)
            _selectedDocumentIds.value = emptySet()
            refreshStorageStats()
            _events.emit(UiEvent.ShowMessage("Removed ${ids.size} document${if (ids.size == 1) "" else "s"}"))
        }
    }

    // Virtual Collections
    fun createCollection(name: String, accentHex: String = "#2563EB", assignDocIds: List<Long> = emptyList()) {
        viewModelScope.launch {
            val id = documentRepository.createCollection(name, accentHex)
            if (id > 0L) {
                if (assignDocIds.isNotEmpty()) {
                    documentRepository.addDocumentsToCollection(assignDocIds, id)
                    _selectedDocumentIds.value = emptySet()
                }
                _events.emit(UiEvent.ShowMessage("Created collection \"$name\""))
            } else {
                _events.emit(UiEvent.ShowMessage("A collection with that name already exists"))
            }
        }
    }

    fun deleteCollection(id: Long) {
        viewModelScope.launch {
            if (_selectedCollectionId.value == id) _selectedCollectionId.value = null
            documentRepository.deleteCollection(id)
            _events.emit(UiEvent.ShowMessage("Collection removed"))
        }
    }

    fun addDocumentsToCollection(documentIds: List<Long>, collectionId: Long, collectionName: String) {
        viewModelScope.launch {
            documentRepository.addDocumentsToCollection(documentIds, collectionId)
            _selectedDocumentIds.value = emptySet()
            _events.emit(UiEvent.ShowMessage("Added to \"$collectionName\""))
        }
    }

    // Bookmarks
    fun addOrUpdateBookmark(documentId: Long, pageNumber: Int, note: String = "") {
        viewModelScope.launch {
            documentRepository.addOrUpdateBookmark(documentId, pageNumber, note)
            _events.emit(UiEvent.ShowMessage("Bookmarked page $pageNumber"))
        }
    }

    fun deleteBookmark(bookmarkId: Long) {
        viewModelScope.launch {
            documentRepository.deleteBookmarkById(bookmarkId)
            _events.emit(UiEvent.ShowMessage("Bookmark removed"))
        }
    }

    fun toggleBookmarkForPage(documentId: Long, pageNumber: Int) {
        viewModelScope.launch {
            val existing = uiState.value.bookmarks.firstOrNull {
                it.documentId == documentId && it.pageNumber == pageNumber
            }
            if (existing != null) {
                documentRepository.deleteBookmarkById(existing.id)
                _events.emit(UiEvent.ShowMessage("Removed bookmark on page $pageNumber"))
            } else {
                documentRepository.addOrUpdateBookmark(documentId, pageNumber)
                _events.emit(UiEvent.ShowMessage("Bookmarked page $pageNumber"))
            }
        }
    }

    // Generated PDF registration (Merge / Split / Images -> PDF)
    fun registerAndOpenGeneratedPdf(file: File, pageCount: Int) {
        viewModelScope.launch {
            val doc = documentRepository.registerGeneratedPdf(file, pageCount)
            refreshStorageStats()
            if (doc != null) {
                _events.emit(UiEvent.ShowMessage("Saved ${doc.displayName}"))
                _events.emit(UiEvent.OpenDocument(doc.id))
            } else {
                _events.emit(UiEvent.ShowMessage("Could not register PDF in library."))
            }
        }
    }

    fun registerGeneratedPdfSilently(file: java.io.File, pageCount: Int) {
        viewModelScope.launch {
            documentRepository.registerGeneratedPdf(file, pageCount)
            refreshStorageStats()
        }
    }

    fun shareLocalPdf(file: java.io.File) = documentRepository.shareLocalPdf(file)

    // Storage & Cache Manager
    fun refreshStorageStats() {
        viewModelScope.launch {
            _storageStats.value = documentRepository.getStorageUsageStats()
        }
    }

    fun clearTempCache() {
        viewModelScope.launch {
            val freed = documentRepository.clearTempViewerCache()
            refreshStorageStats()
            val label = if (freed > 0L) formatFileSize(freed) else "0 KB"
            _events.emit(UiEvent.ShowMessage("Cleared $label temporary cache"))
        }
    }

    fun cleanOrphanedCopies() {
        viewModelScope.launch {
            val removed = documentRepository.cleanOrphanedPrivateCopies()
            refreshStorageStats()
            val msg = if (removed == 0) "No unused offline copies found" else "Removed $removed unused cop${if (removed == 1) "y" else "ies"}"
            _events.emit(UiEvent.ShowMessage(msg))
        }
    }

    fun shareDocument(doc: DocumentEntity) = documentRepository.shareDocument(doc)

    fun openWithAnotherApp(doc: DocumentEntity) {
        if (!documentRepository.openWithAnotherApp(doc)) {
            viewModelScope.launch {
                _events.emit(UiEvent.ShowMessage("No compatible app found to open ${doc.displayName}"))
            }
        }
    }

    // Preferences
    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setSkyAnimationEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setSkyAnimationEnabled(enabled) }
    }

    fun setGlassMode(mode: GlassMode) {
        viewModelScope.launch { preferencesRepository.setGlassMode(mode) }
    }

    fun setSortOption(option: SortOption) {
        viewModelScope.launch { preferencesRepository.setSortOption(option) }
    }

    fun toggleSortDirection() {
        val next = if (uiState.value.preferences.sortDirection == SortDirection.DESC) {
            SortDirection.ASC
        } else {
            SortDirection.DESC
        }
        viewModelScope.launch { preferencesRepository.setSortDirection(next) }
    }

    fun toggleViewMode() {
        val next = if (uiState.value.preferences.viewMode == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST
        viewModelScope.launch { preferencesRepository.setViewMode(next) }
    }

    fun setReaderPaperMode(mode: ReaderPaperMode) {
        viewModelScope.launch { preferencesRepository.setReaderPaperMode(mode) }
    }

    fun setReaderFontScale(scale: Float) {
        viewModelScope.launch { preferencesRepository.setReaderFontScale(scale) }
    }

    fun setReaderLineSpacing(spacing: Float) {
        viewModelScope.launch { preferencesRepository.setReaderLineSpacing(spacing) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setKeepScreenOn(enabled) }
    }

    fun completeOnboarding() {
        viewModelScope.launch { preferencesRepository.setOnboardingCompleted(true) }
    }

    private data class NavState(val selectedTab: MainTab, val direction: NavDirection, val canPopTab: Boolean)
    private data class SelectionFilter(val folderId: Long?, val collectionId: Long?, val selectedIds: Set<Long>)
    private data class FilterState(
        val homeFilter: DocumentType?,
        val filesFilter: DocumentType?,
        val filesFavouritesOnly: Boolean,
        val searchFilter: DocumentType?,
        val searchQuery: String,
        val selectedFolderId: Long?,
        val selectedCollectionId: Long?,
        val selectedDocumentIds: Set<Long>
    )
    private data class CoreData(
        val all: List<DocumentEntity>,
        val recents: List<DocumentEntity>,
        val favs: List<DocumentEntity>,
        val folders: List<FolderEntity>,
        val searches: List<SearchHistoryEntity>
    )
    private data class ExtraData(
        val collections: List<CollectionEntity>,
        val links: List<DocumentCollectionCrossRef>,
        val bookmarks: List<BookmarkEntity>
    )
    private data class StatusState(
        val isImporting: Boolean,
        val isSyncing: Boolean,
        val storageStats: SafHelper.StorageUsageStats
    )

    companion object {
        fun factory(
            documentRepository: DocumentRepository,
            preferencesRepository: PreferencesRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MainViewModel(documentRepository, preferencesRepository) as T
            }
        }
    }
}
