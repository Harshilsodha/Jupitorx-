package com.example

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.app.Activity
import android.content.Intent
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.animation.doOnEnd
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.DocumentEntity
import com.example.data.model.DocumentType
import com.example.data.model.MainTab
import com.example.data.saf.SafHelper
import com.example.ui.components.BatchSelectionBar
import com.example.ui.components.CreateCollectionDialog
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.DocumentActionsSheet
import com.example.ui.components.DocumentDetailsDialog
import com.example.ui.components.FloatingGlassTabBar
import com.example.ui.components.LocalReducedMotion
import com.example.ui.components.Motion
import com.example.ui.components.PickCollectionDialog
import com.example.ui.components.RenameDocumentDialog
import com.example.ui.components.rememberReducedMotion
import com.example.ui.screens.DocumentReaderScreen
import com.example.ui.screens.FavouritesScreen
import com.example.ui.screens.FilesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PdfToolMode
import com.example.ui.screens.PdfToolsSheet
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.liquidGlass
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.NavDirection
import com.example.viewmodel.UiEvent
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged

sealed interface AppOverlay {
    data object None : AppOverlay
    data object Search : AppOverlay
    data object Settings : AppOverlay
    data class Reader(val documentId: Long) : AppOverlay
}

class MainActivity : ComponentActivity() {
    private val pendingIncomingUri = MutableStateFlow<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splashView ->
                val fadeOut = ObjectAnimator.ofFloat(splashView, View.ALPHA, 1f, 0f)
                val scaleX = ObjectAnimator.ofFloat(splashView, View.SCALE_X, 1f, 1.08f)
                val scaleY = ObjectAnimator.ofFloat(splashView, View.SCALE_Y, 1f, 1.08f)
                AnimatorSet().apply {
                    interpolator = DecelerateInterpolator()
                    duration = 260L
                    playTogether(fadeOut, scaleX, scaleY)
                    doOnEnd { splashView.remove() }
                    start()
                }
            }
        }
        enableEdgeToEdge()
        requestMaxRefreshRate()

        val container = (application as JupitorxApplication).container
        pendingIncomingUri.value = extractIncomingDocumentUri(intent)

        setContent {
            val viewModel: MainViewModel = viewModel(
                factory = MainViewModel.factory(
                    documentRepository = container.documentRepository,
                    preferencesRepository = container.preferencesRepository
                )
            )

            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val incomingUri by pendingIncomingUri.collectAsStateWithLifecycle()
            val reducedMotion = rememberReducedMotion()

            LaunchedEffect(incomingUri) {
                incomingUri?.let { uri ->
                    viewModel.importFileUri(uri, takePermission = false, openAfter = true)
                    pendingIncomingUri.value = null
                }
            }

            CompositionLocalProvider(LocalReducedMotion provides reducedMotion) {
                JupitorxTheme(
                    themeMode = uiState.preferences.themeMode,
                    glassMode = uiState.preferences.glassMode
                ) {
                    JupitorxAppRoot(
                        viewModel = viewModel,
                        uiState = uiState
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingDocumentUri(intent)?.let { uri ->
            pendingIncomingUri.value = uri
        }
    }

    private fun extractIncomingDocumentUri(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> {
                intent.data ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            }
            Intent.ACTION_SEND -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            }
            else -> null
        }
    }

    /**
     * Opts the window into the highest supported refresh rate at the current physical resolution
     * (e.g., 90Hz/120Hz/144Hz) so springs, scrolling, and Living Sky motion stay silky smooth.
     */
    private fun requestMaxRefreshRate() {
        runCatching {
            val displayManager = getSystemService(DisplayManager::class.java) ?: return
            val currentDisplay = displayManager.getDisplay(Display.DEFAULT_DISPLAY) ?: return
            val currentMode = currentDisplay.mode ?: return
            val bestMode = currentDisplay.supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate }
                ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && bestMode.modeId != currentMode.modeId) {
                val params = window.attributes
                params.preferredDisplayModeId = bestMode.modeId
                params.preferredRefreshRate = bestMode.refreshRate
                window.attributes = params
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun JupitorxAppRoot(
    viewModel: MainViewModel,
    uiState: com.example.viewmodel.MainUiState
) {
    // Persist active overlay across rotation & process death so users stay inside open documents
    var overlayKind by rememberSaveable { mutableStateOf("none") }
    var overlayDocId by rememberSaveable { mutableStateOf(-1L) }
    val activeOverlay: AppOverlay = remember(overlayKind, overlayDocId) {
        when (overlayKind) {
            "search" -> AppOverlay.Search
            "settings" -> AppOverlay.Settings
            "reader" -> if (overlayDocId > 0L) AppOverlay.Reader(overlayDocId) else AppOverlay.None
            else -> AppOverlay.None
        }
    }

    var overlayNavDirection by remember { mutableStateOf(NavDirection.FORWARD) }
    var readerSharedCardKey by remember { mutableStateOf("doc_card_0") }
    var sheetDocument by remember { mutableStateOf<DocumentEntity?>(null) }
    var renameDocument by remember { mutableStateOf<DocumentEntity?>(null) }
    var deleteDocument by remember { mutableStateOf<DocumentEntity?>(null) }
    var detailsDocument by remember { mutableStateOf<DocumentEntity?>(null) }
    var showCreateCollectionDialog by remember { mutableStateOf(false) }
    var pickCollectionDocIds by remember { mutableStateOf<List<Long>?>(null) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var showPdfToolsSheet by remember { mutableStateOf(false) }
    var pdfToolsPreselectIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var pdfToolsInitialMode by remember { mutableStateOf(PdfToolMode.MERGE) }
    val reducedMotion = LocalReducedMotion.current
    val launchProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }

    val pushOverlay: (AppOverlay) -> Unit = { target ->
        overlayNavDirection = NavDirection.FORWARD
        when (target) {
            AppOverlay.None -> {
                overlayKind = "none"
                overlayDocId = -1L
            }
            AppOverlay.Search -> overlayKind = "search"
            AppOverlay.Settings -> {
                viewModel.refreshStorageStats()
                overlayKind = "settings"
            }
            is AppOverlay.Reader -> {
                overlayKind = "reader"
                overlayDocId = target.documentId
            }
        }
    }
    val popOverlay: () -> Unit = {
        overlayNavDirection = NavDirection.BACKWARD
        overlayKind = "none"
        overlayDocId = -1L
    }

    // System Back clears multi-select first, then reverses tab history cleanly
    BackHandler(enabled = activeOverlay == AppOverlay.None && (uiState.selectedDocumentIds.isNotEmpty() || uiState.canPopTab)) {
        viewModel.popTabBack()
    }

    LaunchedEffect(Unit) {
        if (reducedMotion) {
            launchProgress.snapTo(1f)
        } else {
            launchProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = Motion.LAUNCH_REVEAL_MS)
            )
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val hazeState = rememberHazeState()

    val homeListState = rememberLazyListState()
    val filesListState = rememberLazyListState()
    val favouritesListState = rememberLazyListState()

    // Status bar icon contrast: light over dark mode or the dark Jupiter header, dark on light screens
    val density = LocalDensity.current
    val view = LocalView.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val collapseThresholdPx = remember(density, statusBarTop) {
        with(density) { (statusBarTop + 264.dp).toPx() * 0.62f * 0.72f }
    }
    val isHomeHeaderCollapsed by remember(collapseThresholdPx) {
        derivedStateOf {
            homeListState.firstVisibleItemIndex > 0 ||
                homeListState.firstVisibleItemScrollOffset > collapseThresholdPx
        }
    }
    val isDarkTheme = when (uiState.preferences.themeMode) {
        com.example.data.model.ThemeMode.SYSTEM -> isSystemInDarkTheme()
        com.example.data.model.ThemeMode.LIGHT -> false
        com.example.data.model.ThemeMode.DARK -> true
    }
    val isOverJupiterHeader = activeOverlay == AppOverlay.None &&
        uiState.selectedTab == MainTab.HOME &&
        !isHomeHeaderCollapsed
    val useDarkStatusIcons = !isDarkTheme && !isOverJupiterHeader

    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = useDarkStatusIcons
            isAppearanceLightNavigationBars = !isDarkTheme
        }
    }

    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importFileUri(uri, takePermission = true, openAfter = true)
        }
    }

    var pendingRelinkDocId by remember { mutableStateOf<Long?>(null) }

    val relinkFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val docId = pendingRelinkDocId
        pendingRelinkDocId = null
        if (uri != null && docId != null) {
            viewModel.relinkDocument(docId, uri)
        }
    }

    val addFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            viewModel.addFolderUri(treeUri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is UiEvent.OpenDocument -> {
                    readerSharedCardKey = "doc_card_${event.documentId}"
                    pushOverlay(AppOverlay.Reader(event.documentId))
                }
            }
        }
    }

    // Smooth scroll-direction tracking for shrinking the floating glass tab bar
    val currentListState = when (uiState.selectedTab) {
        MainTab.HOME -> homeListState
        MainTab.FILES -> filesListState
        MainTab.FAVOURITES -> favouritesListState
    }

    var isTabBarCompact by remember { mutableStateOf(false) }

    // Observe scroll direction via snapshotFlow so scrolling NEVER recomposes JupitorxAppRoot per pixel
    LaunchedEffect(currentListState) {
        var prevIdx = currentListState.firstVisibleItemIndex
        var prevOffset = currentListState.firstVisibleItemScrollOffset
        snapshotFlow {
            currentListState.firstVisibleItemIndex to currentListState.firstVisibleItemScrollOffset
        }
            .distinctUntilChanged()
            .collect { (idx, offset) ->
                if (idx == 0 && offset < 24) {
                    if (isTabBarCompact) isTabBarCompact = false
                } else if (idx > prevIdx || (idx == prevIdx && offset > prevOffset + 22)) {
                    if (!isTabBarCompact) isTabBarCompact = true
                } else if (idx < prevIdx || (idx == prevIdx && offset < prevOffset - 22)) {
                    if (isTabBarCompact) isTabBarCompact = false
                }
                prevIdx = idx
                prevOffset = offset
            }
    }

    val openSafFile = { openFileLauncher.launch(SafHelper.SUPPORTED_PICKER_MIME_TYPES) }
    val addSafFolder = { addFolderLauncher.launch(null) }
    val openDoc: (DocumentEntity) -> Unit = { doc ->
        readerSharedCardKey = "doc_card_${doc.id}"
        viewModel.onDocumentOpened(doc.id)
        pushOverlay(AppOverlay.Reader(doc.id))
    }
    val openContinueDoc: (DocumentEntity) -> Unit = { doc ->
        readerSharedCardKey = "doc_card_continue_${doc.id}"
        viewModel.onDocumentOpened(doc.id)
        pushOverlay(AppOverlay.Reader(doc.id))
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = 96.dp)
            )
        }
    ) { _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = launchProgress.value
                    alpha = p
                    val s = 0.95f + 0.05f * p
                    scaleX = s
                    scaleY = s
                }
        ) {
            SharedTransitionLayout {
                AnimatedContent(
                    targetState = activeOverlay,
                    transitionSpec = {
                        val isForward = overlayNavDirection == NavDirection.FORWARD
                        val offsetSpec = Motion.navOffsetTween(reducedMotion)
                        val alphaSpec = Motion.navFloatTween(reducedMotion)
                        val transform = if (isForward) {
                            // Forward push: incoming entire page slides RIGHT -> LEFT
                            (slideInHorizontally(offsetSpec) { it } +
                                fadeIn(alphaSpec, initialAlpha = 0.92f)) togetherWith
                                (slideOutHorizontally(offsetSpec) { -it / 4 } +
                                    fadeOut(alphaSpec, targetAlpha = 0.85f))
                        } else {
                            // Backward pop: incoming previous page slides LEFT -> RIGHT
                            (slideInHorizontally(offsetSpec) { -it / 4 } +
                                fadeIn(alphaSpec, initialAlpha = 0.85f)) togetherWith
                                (slideOutHorizontally(offsetSpec) { it } +
                                    fadeOut(alphaSpec, targetAlpha = 0.92f))
                        }
                        transform.apply {
                            targetContentZIndex = if (isForward) 1f else 0f
                        }
                    },
                    label = "app_overlay_transition"
                ) { overlay ->
                    when (overlay) {
                        AppOverlay.None -> {
                            Box(modifier = Modifier.fillMaxSize()) {
                                // Bidirectional full-page horizontal slide (250ms cubic-bezier(0.22, 1, 0.36, 1))
                                // Bottom navigation bar sits outside this container and stays 100% fixed.
                                AnimatedContent(
                                    targetState = uiState.selectedTab,
                                    transitionSpec = {
                                        val isForward = uiState.tabNavDirection == NavDirection.FORWARD
                                        val offsetSpec = Motion.navOffsetTween(reducedMotion)
                                        val alphaSpec = Motion.navFloatTween(reducedMotion)
                                        val transform = if (isForward) {
                                            (slideInHorizontally(offsetSpec) { it } +
                                                fadeIn(alphaSpec, initialAlpha = 0.94f)) togetherWith
                                                (slideOutHorizontally(offsetSpec) { -it / 4 } +
                                                    fadeOut(alphaSpec, targetAlpha = 0.88f))
                                        } else {
                                            (slideInHorizontally(offsetSpec) { -it } +
                                                fadeIn(alphaSpec, initialAlpha = 0.94f)) togetherWith
                                                (slideOutHorizontally(offsetSpec) { it / 4 } +
                                                    fadeOut(alphaSpec, targetAlpha = 0.88f))
                                        }
                                        transform.apply { targetContentZIndex = 1f }
                                    },
                                    label = "tab_content"
                                ) { tab ->
                                    when (tab) {
                                        MainTab.HOME -> {
                                            HomeScreen(
                                                recentDocuments = uiState.filteredHomeDocuments,
                                                continueReading = uiState.continueReading,
                                                activeFilter = uiState.homeFilter,
                                                isLoaded = uiState.isLoaded,
                                                skyAnimationEnabled = uiState.preferences.skyAnimationEnabled,
                                                shouldAnimateEntrance = !viewModel.hasPlayedHomeEntrance,
                                                onEntrancePlayed = { viewModel.hasPlayedHomeEntrance = true },
                                                onFilterSelected = viewModel::setHomeFilter,
                                                onDocumentClick = openDoc,
                                                onContinueClick = openContinueDoc,
                                                onDocumentMoreClick = { sheetDocument = it },
                                                onSeeAllClick = viewModel::openSeeAllFiles,
                                                onOpenFileClick = openSafFile,
                                                onSettingsClick = { pushOverlay(AppOverlay.Settings) },
                                                listState = homeListState,
                                                hazeState = hazeState,
                                                sharedTransitionScope = this@SharedTransitionLayout,
                                                animatedVisibilityScope = this@AnimatedContent
                                            )
                                        }
                                        MainTab.FILES -> {
                                            FilesScreen(
                                                documents = uiState.filteredFilesDocuments,
                                                folders = uiState.folders,
                                                selectedFolderId = uiState.selectedFolderId,
                                                activeFilter = uiState.filesFilter,
                                                sortOption = uiState.preferences.sortOption,
                                                viewMode = uiState.preferences.viewMode,
                                                onSelectFolder = viewModel::selectFolder,
                                                onRemoveFolder = viewModel::removeFolder,
                                                onFilterSelected = viewModel::setFilesFilter,
                                                onSortSelected = viewModel::setSortOption,
                                                onToggleViewMode = viewModel::toggleViewMode,
                                                onOpenFileClick = openSafFile,
                                                onAddFolderClick = addSafFolder,
                                                onDocumentClick = openDoc,
                                                onDocumentMoreClick = { sheetDocument = it },
                                                onSettingsClick = { pushOverlay(AppOverlay.Settings) },
                                                listState = filesListState,
                                                hazeState = hazeState,
                                                sharedTransitionScope = this@SharedTransitionLayout,
                                                animatedVisibilityScope = this@AnimatedContent,
                                                collections = uiState.collections,
                                                selectedCollectionId = uiState.selectedCollectionId,
                                                sortDirection = uiState.preferences.sortDirection,
                                                selectedDocumentIds = uiState.selectedDocumentIds,
                                                isSyncingFolders = uiState.isSyncingFolders,
                                                onSelectCollection = viewModel::selectCollection,
                                                onCreateCollectionClick = { showCreateCollectionDialog = true },
                                                onDeleteCollection = viewModel::deleteCollection,
                                                onResyncFolders = viewModel::resyncFolders,
                                                onToggleSortDirection = viewModel::toggleSortDirection,
                                                onOpenPdfTools = {
                                                    pdfToolsPreselectIds = emptyList()
                                                    pdfToolsInitialMode = PdfToolMode.MERGE
                                                    showPdfToolsSheet = true
                                                },
                                                onDocumentLongClick = { doc -> viewModel.toggleDocumentSelection(doc.id) }
                                            )
                                        }
                                        MainTab.FAVOURITES -> {
                                            FavouritesScreen(
                                                favourites = uiState.favouriteDocuments,
                                                onDocumentClick = openDoc,
                                                onDocumentMoreClick = { sheetDocument = it },
                                                onOpenFileClick = openSafFile,
                                                onSettingsClick = { pushOverlay(AppOverlay.Settings) },
                                                listState = favouritesListState,
                                                hazeState = hazeState,
                                                sharedTransitionScope = this@SharedTransitionLayout,
                                                animatedVisibilityScope = this@AnimatedContent
                                            )
                                        }
                                    }
                                }

                                if (uiState.selectedDocumentIds.isNotEmpty()) {
                                    val selectedPdfs = uiState.allDocuments.filter {
                                        it.id in uiState.selectedDocumentIds && it.documentType == DocumentType.PDF && !it.isSample
                                    }
                                    BatchSelectionBar(
                                        selectedCount = uiState.selectedDocumentIds.size,
                                        canMergePdfs = selectedPdfs.size >= 2,
                                        hazeState = hazeState,
                                        onClose = viewModel::clearSelection,
                                        onSelectAll = viewModel::selectAllVisibleFiles,
                                        onStarSelected = { viewModel.starSelectedDocuments(true) },
                                        onAddToCollection = {
                                            pickCollectionDocIds = uiState.selectedDocumentIds.toList()
                                        },
                                        onMergePdfs = {
                                            pdfToolsPreselectIds = selectedPdfs.map { it.id }
                                            pdfToolsInitialMode = PdfToolMode.MERGE
                                            viewModel.clearSelection()
                                            showPdfToolsSheet = true
                                        },
                                        onDeleteSelected = { showBatchDeleteConfirm = true },
                                        modifier = Modifier.align(Alignment.BottomCenter)
                                    )
                                } else {
                                    FloatingGlassTabBar(
                                        selectedTab = uiState.selectedTab,
                                        onTabSelected = { tab ->
                                            isTabBarCompact = false
                                            viewModel.selectTab(tab)
                                        },
                                        onSearchClick = { pushOverlay(AppOverlay.Search) },
                                        hazeState = hazeState,
                                        isCompact = isTabBarCompact,
                                        modifier = Modifier.align(Alignment.BottomCenter)
                                    )
                                }
                            }
                        }

                        AppOverlay.Search -> {
                            SearchScreen(
                                query = uiState.searchQuery,
                                activeFilter = uiState.searchFilter,
                                results = uiState.searchResults,
                                recentSearches = uiState.recentSearches,
                                onQueryChange = viewModel::setSearchQuery,
                                onSubmitSearch = viewModel::submitSearch,
                                onFilterSelected = viewModel::setSearchFilter,
                                onDeleteSearchHistory = viewModel::deleteSearchHistoryItem,
                                onClearSearchHistory = viewModel::clearSearchHistory,
                                onDocumentClick = openDoc,
                                onDocumentMoreClick = { sheetDocument = it },
                                onBack = popOverlay,
                                sharedTransitionScope = this@SharedTransitionLayout,
                                animatedVisibilityScope = this@AnimatedContent
                            )
                        }

                        AppOverlay.Settings -> {
                            SettingsScreen(
                                themeMode = uiState.preferences.themeMode,
                                skyAnimationEnabled = uiState.preferences.skyAnimationEnabled,
                                glassMode = uiState.preferences.glassMode,
                                totalDocuments = uiState.allDocuments.size,
                                folderCount = uiState.folders.size,
                                hasSamples = uiState.allDocuments.any { it.isSample },
                                storageStats = uiState.storageStats,
                                onThemeModeChange = viewModel::setThemeMode,
                                onSkyAnimationChange = viewModel::setSkyAnimationEnabled,
                                onGlassModeChange = viewModel::setGlassMode,
                                onClearTempCache = viewModel::clearTempCache,
                                onCleanOrphanedCopies = viewModel::cleanOrphanedCopies,
                                onRestoreSamples = viewModel::restoreSampleDocuments,
                                onRemoveSamples = viewModel::removeSampleDocuments,
                                onBack = popOverlay
                            )
                        }

                        is AppOverlay.Reader -> {
                            val doc = uiState.allDocuments.firstOrNull { it.id == overlay.documentId }
                            if (doc != null) {
                                val docBookmarks = remember(uiState.bookmarks, doc.id) {
                                    uiState.bookmarks.filter { it.documentId == doc.id }
                                }
                                DocumentReaderScreen(
                                    document = doc,
                                    hazeState = hazeState,
                                    onProgressChange = { page, total ->
                                        viewModel.updatePageProgressOnly(doc.id, page, total)
                                    },
                                    onToggleFavourite = { viewModel.toggleFavourite(doc) },
                                    onShare = { viewModel.shareDocument(doc) },
                                    onOpenWithAnotherApp = { viewModel.openWithAnotherApp(doc) },
                                    onChooseFileAgain = {
                                        pendingRelinkDocId = doc.id
                                        relinkFileLauncher.launch(SafHelper.SUPPORTED_PICKER_MIME_TYPES)
                                    },
                                    onBack = popOverlay,
                                    sharedTransitionScope = this@SharedTransitionLayout,
                                    animatedVisibilityScope = this@AnimatedContent,
                                    sharedCardKey = readerSharedCardKey,
                                    bookmarks = docBookmarks,
                                    paperMode = uiState.preferences.readerPaperMode,
                                    fontScale = uiState.preferences.readerFontScale,
                                    lineSpacing = uiState.preferences.readerLineSpacing,
                                    keepScreenOn = uiState.preferences.keepScreenOn,
                                    onPaperModeChange = viewModel::setReaderPaperMode,
                                    onFontScaleChange = viewModel::setReaderFontScale,
                                    onLineSpacingChange = viewModel::setReaderLineSpacing,
                                    onKeepScreenOnChange = viewModel::setKeepScreenOn,
                                    onToggleBookmark = { page -> viewModel.toggleBookmarkForPage(doc.id, page) },
                                    onSaveBookmarkNote = { page, note -> viewModel.addOrUpdateBookmark(doc.id, page, note) },
                                    onDeleteBookmark = viewModel::deleteBookmark
                                )
                            } else if (uiState.isLoaded) {
                                LaunchedEffect(Unit) { popOverlay() }
                            }
                        }
                    }
                }
            }

            // Non-blocking floating glass indicator while copying/importing an external file offline
            if (uiState.isImportingFile) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = statusBarTop + 12.dp)
                        .liquidGlass(hazeState = hazeState, shape = CircleShape, shadowElevation = 8.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Saving offline copy…",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = JupitorxTheme.colors.textPrimary
                    )
                }
            }

            sheetDocument?.let { doc ->
                DocumentActionsSheet(
                    document = doc,
                    onDismiss = { sheetDocument = null },
                    onToggleFavourite = { viewModel.toggleFavourite(doc) },
                    onRenameRequest = { renameDocument = doc },
                    onShare = { viewModel.shareDocument(doc) },
                    onDetailsRequest = { detailsDocument = doc },
                    onRemoveFromRecents = { viewModel.removeFromRecents(doc.id) },
                    onDeleteRequest = { deleteDocument = doc },
                    onAddToCollectionRequest = { pickCollectionDocIds = listOf(doc.id) }
                )
            }

            renameDocument?.let { doc ->
                RenameDocumentDialog(
                    document = doc,
                    onDismiss = { renameDocument = null },
                    onConfirm = { newName ->
                        viewModel.renameDocument(doc.id, newName)
                        renameDocument = null
                    }
                )
            }

            deleteDocument?.let { doc ->
                DeleteConfirmDialog(
                    document = doc,
                    onDismiss = { deleteDocument = null },
                    onConfirm = {
                        viewModel.deleteDocument(doc.id)
                        deleteDocument = null
                    }
                )
            }

            detailsDocument?.let { doc ->
                DocumentDetailsDialog(
                    document = doc,
                    onDismiss = { detailsDocument = null }
                )
            }

            if (showCreateCollectionDialog) {
                CreateCollectionDialog(
                    onDismiss = { showCreateCollectionDialog = false },
                    onCreate = { name, hex ->
                        val pending = pickCollectionDocIds.orEmpty()
                        viewModel.createCollection(name, hex, assignDocIds = pending)
                        pickCollectionDocIds = null
                        showCreateCollectionDialog = false
                    }
                )
            }

            pickCollectionDocIds?.let { docIds ->
                PickCollectionDialog(
                    collections = uiState.collections,
                    onDismiss = { pickCollectionDocIds = null },
                    onPickCollection = { col ->
                        viewModel.addDocumentsToCollection(docIds, col.id, col.name)
                        pickCollectionDocIds = null
                    },
                    onCreateNew = {
                        showCreateCollectionDialog = true
                    }
                )
            }

            if (showBatchDeleteConfirm) {
                val count = uiState.selectedDocumentIds.size
                AlertDialog(
                    onDismissRequest = { showBatchDeleteConfirm = false },
                    shape = RoundedCornerShape(24.dp),
                    containerColor = JupitorxTheme.colors.card,
                    title = {
                        Text(
                            text = "Remove $count document${if (count == 1) "" else "s"}?",
                            style = JupitorxTextStyles.SectionTitle.copy(fontSize = 18.sp),
                            color = JupitorxTheme.colors.textPrimary
                        )
                    },
                    text = {
                        Text(
                            text = "Selected entries will be removed from Jupitorx. Original files in your device folders remain untouched.",
                            style = JupitorxTextStyles.FileDetail,
                            color = JupitorxTheme.colors.textSecondary
                        )
                    },
                    dismissButton = {
                        TextButton(onClick = { showBatchDeleteConfirm = false }) {
                            Text("Cancel")
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showBatchDeleteConfirm = false
                                viewModel.deleteSelectedDocuments()
                            }
                        ) {
                            Text("Remove", color = Color(0xFFE5484D))
                        }
                    }
                )
            }

            if (showPdfToolsSheet) {
                val pdfs = remember(uiState.allDocuments) {
                    uiState.allDocuments.filter { it.documentType == DocumentType.PDF }
                }
                PdfToolsSheet(
                    availablePdfs = pdfs,
                    initialMode = pdfToolsInitialMode,
                    preselectedPdfIds = pdfToolsPreselectIds,
                    onPdfGenerated = { file, pages ->
                        viewModel.registerAndOpenGeneratedPdf(file, pages)
                    },
                    onDismiss = { showPdfToolsSheet = false }
                )
            }
        }
    }
}
