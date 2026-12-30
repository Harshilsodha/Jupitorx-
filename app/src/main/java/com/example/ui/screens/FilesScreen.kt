package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CollectionEntity
import com.example.data.local.DocumentEntity
import com.example.data.local.FolderEntity
import com.example.data.model.DocumentType
import com.example.data.model.SortDirection
import com.example.data.model.SortOption
import com.example.data.model.ViewMode
import com.example.ui.components.DocumentGridCard
import com.example.ui.components.DocumentListItem
import com.example.ui.components.DocumentRowSkeleton
import com.example.ui.components.FriendlyEmptyState
import com.example.ui.components.JupitorxCircleIconButton
import com.example.ui.components.JupitorxFilterPill
import com.example.ui.components.JupitorxMotion
import com.example.ui.components.JupitorxPrimaryButton
import com.example.ui.components.JupitorxQuietButton
import com.example.ui.components.JupitorxScreenHeader
import com.example.ui.components.JupitorxSecondaryButton
import com.example.ui.components.groupedListRowShape
import com.example.ui.components.pressScale
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxSpacing
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.ManropeFontFamily
import dev.chrisbanes.haze.HazeState

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3Api::class)
@Composable
fun FilesScreen(
    documents: List<DocumentEntity>,
    allDocuments: List<DocumentEntity>,
    folders: List<FolderEntity>,
    selectedFolderId: Long?,
    activeFilter: DocumentType?,
    isFavouritesOnly: Boolean,
    sortOption: SortOption,
    viewMode: ViewMode,
    onSelectFolder: (Long?) -> Unit,
    onRemoveFolder: (Long) -> Unit,
    onFilterSelected: (DocumentType?) -> Unit,
    onFavouritesSelected: (Boolean) -> Unit,
    onSortSelected: (SortOption) -> Unit,
    onToggleViewMode: () -> Unit,
    onOpenFileClick: () -> Unit,
    onAddFolderClick: () -> Unit,
    onDocumentClick: (DocumentEntity) -> Unit,
    onDocumentMoreClick: (DocumentEntity) -> Unit,
    onSettingsClick: () -> Unit,
    listState: LazyListState,
    hazeState: HazeState,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    modifier: Modifier = Modifier,
    collections: List<CollectionEntity> = emptyList(),
    selectedCollectionId: Long? = null,
    sortDirection: SortDirection = SortDirection.DESC,
    selectedDocumentIds: Set<Long> = emptySet(),
    isLoaded: Boolean = true,
    isSyncingFolders: Boolean = false,
    onSelectCollection: (Long?) -> Unit = {},
    onCreateCollectionClick: () -> Unit = {},
    onDeleteCollection: (Long) -> Unit = {},
    onResyncFolders: (Long?) -> Unit = {},
    onToggleSortDirection: () -> Unit = {},
    onDocumentLongClick: (DocumentEntity) -> Unit = {}
) {
    val colors = JupitorxTheme.colors
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var collectionPendingDelete by remember { mutableStateOf<CollectionEntity?>(null) }

    val isSelectionMode = selectedDocumentIds.isNotEmpty()
    val rows = remember(documents) { documents.chunked(2) }
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val favCount = remember(allDocuments) { allDocuments.count { it.isFavourite } }
    val typeCounts = remember(allDocuments) {
        DocumentType.entries.associateWith { t -> allDocuments.count { it.documentType == t } }
    }

    PullToRefreshBox(
        isRefreshing = isSyncingFolders,
        onRefresh = { onResyncFolders(selectedFolderId) },
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("files_list"),
            contentPadding = PaddingValues(bottom = navBarBottom + 124.dp)
        ) {
            // 1. Large 40sp Title + total document count + Settings circular button
            item(key = "files_header") {
                val totalCount = allDocuments.size
                JupitorxScreenHeader(
                    title = "Files",
                    subtitle = "$totalCount document${if (totalCount == 1) "" else "s"} on this phone",
                    isLargeTitle = true,
                    trailing = {
                        JupitorxCircleIconButton(
                            icon = Icons.Outlined.Settings,
                            contentDescription = "Settings",
                            onClick = onSettingsClick,
                            modifier = Modifier.testTag("files_settings_button")
                        )
                    }
                )
            }

            // 2. Side-by-side 52dp buttons ("Open a file" filled, "Add folder" solid) + outlined "New collection"
            item(key = "files_actions") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = JupitorxSpacing.ScreenMargin),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        JupitorxPrimaryButton(
                            text = "Open a file",
                            icon = Icons.Rounded.Add,
                            onClick = onOpenFileClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("files_open_file_button")
                        )
                        JupitorxSecondaryButton(
                            text = "Add folder",
                            icon = Icons.Outlined.CreateNewFolder,
                            onClick = onAddFolderClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("files_add_folder_button")
                        )
                    }
                    JupitorxQuietButton(
                        text = "New collection",
                        icon = Icons.Rounded.Add,
                        onClick = onCreateCollectionClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("files_new_collection_chip")
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Existing user collections (only when created)
            if (collections.isNotEmpty()) {
                item(key = "collections_row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = JupitorxSpacing.ScreenMargin),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = collections,
                            key = { "col_${it.id}" },
                            contentType = { "collection_chip" }
                        ) { col ->
                            val isSelected = selectedCollectionId == col.id
                            val tint = remember(col.accentHex, colors.accent) {
                                runCatching { Color(android.graphics.Color.parseColor(col.accentHex)) }
                                    .getOrDefault(colors.accent)
                            }
                            Box(
                                modifier = Modifier
                                    .height(JupitorxSpacing.MinTouchTarget)
                                    .clickable { onSelectCollection(col.id) }
                                    .testTag("collection_chip_${col.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isSelected) tint else colors.card,
                                    border = BorderStroke(1.dp, if (isSelected) tint else colors.divider),
                                    modifier = Modifier.height(JupitorxSpacing.FilterPillHeight)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 12.dp, end = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.FolderSpecial,
                                            contentDescription = null,
                                            tint = if (isSelected) Color.White else tint,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = col.name,
                                            style = JupitorxTextStyles.ChipLabel,
                                            color = if (isSelected) Color.White else colors.textPrimary,
                                            maxLines = 1
                                        )
                                        IconButton(
                                            onClick = { collectionPendingDelete = col },
                                            modifier = Modifier.semantics { contentDescription = "Delete collection ${col.name}" }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = null,
                                                tint = if (isSelected) Color.White.copy(alpha = 0.85f) else colors.textSecondary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }

            // Added folders section (when linked)
            if (folders.isNotEmpty()) {
                item(key = "folders_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 24.dp, end = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Added folders",
                            style = JupitorxTextStyles.SubSectionTitle,
                            color = colors.textPrimary
                        )
                        IconButton(
                            onClick = { onResyncFolders(selectedFolderId) },
                            enabled = !isSyncingFolders,
                            modifier = Modifier
                                .semantics { contentDescription = "Sync folders" }
                                .testTag("files_sync_folders_button")
                        ) {
                            if (isSyncingFolders) {
                                CircularProgressIndicator(
                                    color = colors.accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
                item(key = "folders_row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = JupitorxSpacing.ScreenMargin),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = folders,
                            key = { "folder_${it.id}" },
                            contentType = { "folder_card" }
                        ) { folder ->
                            val isSelected = selectedFolderId == folder.id
                            FolderCard(
                                folder = folder,
                                isSelected = isSelected,
                                onClick = { onSelectFolder(folder.id) },
                                onRemove = { onRemoveFolder(folder.id) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            // 3. Filter chips with live counts: All, Favourites, PDF, Word, Excel, Slides, Images, Text
            item(key = "files_filter_chips") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = JupitorxSpacing.ScreenMargin),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    item(key = "chip_all", contentType = "filter_chip") {
                        JupitorxFilterPill(
                            label = "All",
                            count = allDocuments.size,
                            selected = activeFilter == null && !isFavouritesOnly,
                            accentColor = colors.accent,
                            onClick = { onFilterSelected(null) },
                            testTag = "filter_chip_all"
                        )
                    }
                    item(key = "chip_favourites", contentType = "filter_chip") {
                        JupitorxFilterPill(
                            label = "Favourites",
                            count = favCount,
                            selected = isFavouritesOnly,
                            accentColor = colors.amber,
                            onClick = { onFavouritesSelected(!isFavouritesOnly) },
                            testTag = "filter_chip_favourites"
                        )
                    }
                    items(
                        items = DocumentType.entries,
                        key = { "chip_${it.name}" },
                        contentType = { "filter_chip" }
                    ) { type ->
                        JupitorxFilterPill(
                            label = type.displayName,
                            count = typeCounts[type] ?: 0,
                            selected = activeFilter == type && !isFavouritesOnly,
                            accentColor = type.accentColor,
                            onClick = {
                                onFilterSelected(if (activeFilter == type) null else type)
                            },
                            testTag = "filter_chip_${type.displayName.lowercase()}"
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            // 4. Section bar: title + Sort + List/Grid toggle
            item(key = "all_docs_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val sectionLabel = when {
                        selectedFolderId != null -> folders.firstOrNull { it.id == selectedFolderId }?.displayName ?: "Folder"
                        selectedCollectionId != null -> collections.firstOrNull { it.id == selectedCollectionId }?.name ?: "Collection"
                        isFavouritesOnly -> "Favourites"
                        activeFilter != null -> "${activeFilter.displayName} files"
                        else -> "All documents"
                    }
                    Text(
                        text = sectionLabel,
                        style = JupitorxTextStyles.SectionTitle,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            Row(
                                modifier = Modifier
                                    .heightIn(min = JupitorxSpacing.MinTouchTarget)
                                    .clip(CircleShape)
                                    .clickable { sortMenuExpanded = true }
                                    .padding(horizontal = 12.dp)
                                    .testTag("files_sort_button"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SortByAlpha,
                                    contentDescription = "Sort documents",
                                    tint = colors.accent,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = sortOption.label,
                                    fontFamily = ManropeFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = colors.accent
                                )
                            }
                            DropdownMenu(
                                expanded = sortMenuExpanded,
                                onDismissRequest = { sortMenuExpanded = false },
                                containerColor = colors.card
                            ) {
                                SortOption.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = option.label,
                                                fontFamily = ManropeFontFamily,
                                                color = colors.textPrimary
                                            )
                                        },
                                        trailingIcon = {
                                            if (option == sortOption) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = colors.accent,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        },
                                        onClick = {
                                            onSortSelected(option)
                                            sortMenuExpanded = false
                                        }
                                    )
                                }
                                HorizontalDivider(color = colors.divider)
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (sortDirection == SortDirection.DESC) "Order: Descending" else "Order: Ascending",
                                            fontFamily = ManropeFontFamily,
                                            color = colors.accent
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = if (sortDirection == SortDirection.DESC) {
                                                Icons.Rounded.ArrowDownward
                                            } else {
                                                Icons.Rounded.ArrowUpward
                                            },
                                            contentDescription = null,
                                            tint = colors.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        onToggleSortDirection()
                                        sortMenuExpanded = false
                                    }
                                )
                            }
                        }

                        IconButton(
                            onClick = onToggleViewMode,
                            modifier = Modifier
                                .testTag("files_view_toggle")
                                .semantics { contentDescription = "Switch between list and grid view" }
                        ) {
                            AnimatedContent(
                                targetState = viewMode,
                                transitionSpec = {
                                    (scaleIn(JupitorxMotion.bouncySpring(), initialScale = 0.72f) + fadeIn(JupitorxMotion.fastSpring())) togetherWith
                                        (scaleOut(JupitorxMotion.fastSpring(), targetScale = 0.72f) + fadeOut(JupitorxMotion.fastSpring()))
                                },
                                label = "view_mode_icon"
                            ) { mode ->
                                Icon(
                                    imageVector = if (mode == ViewMode.LIST) {
                                        Icons.Rounded.GridView
                                    } else {
                                        Icons.Rounded.ViewAgenda
                                    },
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (!isLoaded) {
                items(
                    count = 5,
                    key = { "files_skeleton_$it" },
                    contentType = { "skeleton" }
                ) {
                    Box(modifier = Modifier.padding(horizontal = JupitorxSpacing.ScreenMargin, vertical = 4.dp)) {
                        DocumentRowSkeleton()
                    }
                }
            } else if (documents.isEmpty()) {
                val hasActiveFilter = activeFilter != null || isFavouritesOnly || selectedFolderId != null || selectedCollectionId != null
                item(key = "files_empty") {
                    FriendlyEmptyState(
                        title = when {
                            isFavouritesOnly -> "No favourites yet"
                            hasActiveFilter -> "No matching documents"
                            else -> "No documents found"
                        },
                        body = when {
                            isFavouritesOnly -> "Open a document’s ⋮ menu and choose Add to favourites."
                            hasActiveFilter -> "Try clearing the active filter or choosing another folder to see more files."
                            else -> "Open a file or add a folder from your device to browse everything here offline."
                        },
                        buttonLabel = if (hasActiveFilter) "Show all files" else "Open a file",
                        onButtonClick = {
                            if (hasActiveFilter) {
                                onFilterSelected(null)
                                onFavouritesSelected(false)
                                onSelectFolder(null)
                                onSelectCollection(null)
                            } else {
                                onOpenFileClick()
                            }
                        }
                    )
                }
            } else if (viewMode == ViewMode.LIST) {
                itemsIndexed(
                    items = documents,
                    key = { _, it -> "files_row_${it.id}" },
                    contentType = { _, _ -> "doc_row" }
                ) { index, doc ->
                    val shape = groupedListRowShape(index, documents.size)
                    Surface(
                        shape = shape,
                        color = colors.card,
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = JupitorxSpacing.ScreenMargin)
                            .clip(shape)
                            .animateItem(
                                fadeInSpec = JupitorxMotion.fastSpring(),
                                placementSpec = JupitorxMotion.uiSpring(),
                                fadeOutSpec = JupitorxMotion.fastSpring()
                            )
                    ) {
                        DocumentListItem(
                            document = doc,
                            onClick = {
                                if (isSelectionMode) onDocumentLongClick(doc) else onDocumentClick(doc)
                            },
                            onMoreClick = { onDocumentMoreClick(doc) },
                            onLongClick = { onDocumentLongClick(doc) },
                            isSelectionMode = isSelectionMode,
                            isSelected = doc.id in selectedDocumentIds,
                            showDivider = index < documents.lastIndex
                        )
                    }
                }
            } else {
                items(
                    count = rows.size,
                    key = { "files_grid_row_${rows[it].first().id}" },
                    contentType = { "doc_grid_row" }
                ) { rowIndex ->
                    val pair = rows[rowIndex]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = JupitorxSpacing.ScreenMargin, vertical = 6.dp)
                            .animateItem(
                                fadeInSpec = JupitorxMotion.fastSpring(),
                                placementSpec = JupitorxMotion.uiSpring(),
                                fadeOutSpec = JupitorxMotion.fastSpring()
                            ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { doc ->
                            DocumentGridCard(
                                document = doc,
                                onClick = {
                                    if (isSelectionMode) onDocumentLongClick(doc) else onDocumentClick(doc)
                                },
                                onMoreClick = { onDocumentMoreClick(doc) },
                                onLongClick = { onDocumentLongClick(doc) },
                                isSelectionMode = isSelectionMode,
                                isSelected = doc.id in selectedDocumentIds,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    collectionPendingDelete?.let { col ->
        AlertDialog(
            onDismissRequest = { collectionPendingDelete = null },
            containerColor = colors.card,
            title = {
                Text(
                    text = "Delete collection?",
                    style = JupitorxTextStyles.SectionTitle,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = "Remove \"${col.name}\"? Your documents will stay safe in your library.",
                    style = JupitorxTextStyles.FileDetail,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteCollection(col.id)
                        collectionPendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_collection_button")
                ) {
                    Text(
                        text = "Delete",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { collectionPendingDelete = null }) {
                    Text(
                        text = "Cancel",
                        color = colors.textSecondary
                    )
                }
            }
        )
    }
}

@Composable
private fun FolderCard(
    folder: FolderEntity,
    isSelected: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    val colors = JupitorxTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = Modifier
            .pressScale(interactionSource)
            .clip(JupitorxRadius.TileShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .testTag("folder_card_${folder.id}"),
        shape = JupitorxRadius.TileShape,
        color = if (isSelected) colors.softAccent else colors.card,
        border = when {
            isSelected -> BorderStroke(1.5.dp, colors.accent)
            colors.isDark -> BorderStroke(0.5.dp, colors.cardBorder)
            else -> null
        },
        shadowElevation = if (colors.isDark) JupitorxSpacing.CardElevationDark else JupitorxSpacing.CardElevationLight
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Folder,
                contentDescription = null,
                tint = if (isSelected) colors.accent else colors.textSecondary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = folder.displayName,
                    style = JupitorxTextStyles.FileName.copy(fontSize = 14.sp),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${folder.fileCount} file${if (folder.fileCount == 1) "" else "s"}",
                    style = JupitorxTextStyles.FileDetail.copy(fontSize = 12.sp),
                    color = colors.textSecondary
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.semantics { contentDescription = "Remove folder ${folder.displayName}" }
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
