package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.PictureAsPdf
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.ui.components.DocumentRow
import com.example.ui.components.FriendlyEmptyState
import com.example.ui.components.JupitorxMotion
import com.example.ui.components.LocalReducedMotion
import com.example.ui.components.Motion
import com.example.ui.components.pressScale
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import dev.chrisbanes.haze.HazeState

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3Api::class)
@Composable
fun FilesScreen(
    documents: List<DocumentEntity>,
    folders: List<FolderEntity>,
    selectedFolderId: Long?,
    activeFilter: DocumentType?,
    sortOption: SortOption,
    viewMode: ViewMode,
    onSelectFolder: (Long?) -> Unit,
    onRemoveFolder: (Long) -> Unit,
    onFilterSelected: (DocumentType?) -> Unit,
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
    isSyncingFolders: Boolean = false,
    onSelectCollection: (Long?) -> Unit = {},
    onCreateCollectionClick: () -> Unit = {},
    onDeleteCollection: (Long) -> Unit = {},
    onResyncFolders: (Long?) -> Unit = {},
    onToggleSortDirection: () -> Unit = {},
    onOpenPdfTools: () -> Unit = {},
    onDocumentLongClick: (DocumentEntity) -> Unit = {}
) {
    val colors = JupitorxTheme.colors
    val reducedMotion = LocalReducedMotion.current
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val isSelectionMode = selectedDocumentIds.isNotEmpty()
    val rows = remember(documents) { documents.chunked(2) }
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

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
            contentPadding = PaddingValues(bottom = navBarBottom + 108.dp)
        ) {
            // Top bar
            item(key = "files_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Files",
                            style = JupitorxTextStyles.AppName.copy(fontSize = 30.sp),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "${documents.size} document${if (documents.size == 1) "" else "s"} offline",
                            style = JupitorxTextStyles.FileDetail,
                            color = colors.textSecondary
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onOpenPdfTools,
                            modifier = Modifier
                                .semantics { contentDescription = "PDF tools" }
                                .testTag("files_pdf_tools_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PictureAsPdf,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        IconButton(
                            onClick = onSettingsClick,
                            modifier = Modifier
                                .semantics { contentDescription = "Settings" }
                                .testTag("files_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = null,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // Primary SAF actions: Open file & Add folder
            item(key = "files_actions") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PrimaryActionPill(
                        label = "Open a file",
                        icon = Icons.Rounded.Add,
                        filled = true,
                        onClick = onOpenFileClick,
                        testTag = "files_open_file_button",
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryActionPill(
                        label = "Add folder",
                        icon = Icons.Outlined.CreateNewFolder,
                        filled = false,
                        onClick = onAddFolderClick,
                        testTag = "files_add_folder_button",
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
            }

            // Added folders section
            if (folders.isNotEmpty()) {
                item(key = "folders_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Added folders",
                            style = JupitorxTextStyles.SectionTitle,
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
                    Spacer(modifier = Modifier.height(6.dp))
                }
                item(key = "folders_row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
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
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }

            // Virtual Collections row
            item(key = "collections_row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "col_tools", contentType = "collection_chip") {
                        Surface(
                            shape = CircleShape,
                            color = colors.accent.copy(alpha = if (colors.isDark) 0.18f else 0.10f),
                            border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .height(48.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onOpenPdfTools)
                                .testTag("files_tools_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PictureAsPdf,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "PDF Tools",
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = colors.accent
                                )
                            }
                        }
                    }
                    item(key = "col_add", contentType = "collection_chip") {
                        Surface(
                            shape = CircleShape,
                            color = colors.card,
                            border = BorderStroke(1.dp, colors.cardBorder),
                            modifier = Modifier
                                .height(48.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onCreateCollectionClick)
                                .testTag("files_new_collection_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Collection",
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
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
                        Surface(
                            shape = CircleShape,
                            color = if (isSelected) tint else colors.card,
                            border = BorderStroke(1.dp, if (isSelected) tint else colors.cardBorder),
                            modifier = Modifier
                                .height(48.dp)
                                .clip(CircleShape)
                                .clickable { onSelectCollection(col.id) }
                                .testTag("collection_chip_${col.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp),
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
                                    fontFamily = InterFontFamily,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    fontSize = 13.sp,
                                    color = if (isSelected) Color.White else colors.textPrimary,
                                    maxLines = 1
                                )
                                IconButton(
                                    onClick = { onDeleteCollection(col.id) },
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
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Type Filter Chips
            item(key = "files_filter_chips") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "chip_all", contentType = "filter_chip") {
                        TypeFilterChip(
                            label = "All",
                            selected = activeFilter == null,
                            accentColor = colors.accent,
                            onClick = { onFilterSelected(null) }
                        )
                    }
                    items(
                        items = DocumentType.entries,
                        key = { "chip_${it.name}" },
                        contentType = { "filter_chip" }
                    ) { type ->
                        TypeFilterChip(
                            label = type.displayName,
                            selected = activeFilter == type,
                            accentColor = type.accentColor,
                            onClick = {
                                onFilterSelected(if (activeFilter == type) null else type)
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // All documents header + Sort + List/Grid toggle
            item(key = "all_docs_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val sectionLabel = when {
                        selectedFolderId != null -> folders.firstOrNull { it.id == selectedFolderId }?.displayName ?: "Folder"
                        selectedCollectionId != null -> collections.firstOrNull { it.id == selectedCollectionId }?.name ?: "Collection"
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
                                    .clip(CircleShape)
                                    .clickable { sortMenuExpanded = true }
                                    .padding(horizontal = 12.dp, vertical = 12.dp)
                                    .testTag("files_sort_button"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SortByAlpha,
                                    contentDescription = "Sort documents",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = sortOption.label,
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp,
                                    color = colors.textSecondary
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
                                                fontFamily = InterFontFamily,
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
                                            fontFamily = InterFontFamily,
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
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (documents.isEmpty()) {
                item(key = "files_empty") {
                    FriendlyEmptyState(
                        title = "No documents found",
                        body = "Open a file or add a folder from your device to browse everything here offline.",
                        buttonLabel = "Open a file",
                        onButtonClick = onOpenFileClick,
                        isFolderIcon = true
                    )
                }
            } else if (viewMode == ViewMode.LIST) {
                items(
                    items = documents,
                    key = { "files_row_${it.id}" },
                    contentType = { "doc_row" }
                ) { doc ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 20.dp, vertical = 5.dp)
                            .animateItem(
                                fadeInSpec = JupitorxMotion.fastSpring(),
                                placementSpec = JupitorxMotion.uiSpring(),
                                fadeOutSpec = JupitorxMotion.fastSpring()
                            )
                    ) {
                        DocumentRow(
                            document = doc,
                            onClick = {
                                if (isSelectionMode) onDocumentLongClick(doc) else onDocumentClick(doc)
                            },
                            onMoreClick = { onDocumentMoreClick(doc) },
                            onLongClick = { onDocumentLongClick(doc) },
                            isSelectionMode = isSelectionMode,
                            isSelected = doc.id in selectedDocumentIds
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
                            .padding(horizontal = 20.dp, vertical = 6.dp)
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
}

@Composable
private fun PrimaryActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    filled: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .height(50.dp)
            .pressScale(interactionSource)
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        color = if (filled) colors.accent else colors.card,
        border = if (filled) null else BorderStroke(1.dp, colors.cardBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (filled) Color.White else colors.accent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                color = if (filled) Color.White else colors.textPrimary,
                maxLines = 1
            )
        }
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
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .testTag("folder_card_${folder.id}"),
        shape = RoundedCornerShape(18.dp),
        color = if (isSelected) colors.accent.copy(alpha = 0.14f) else colors.card,
        border = BorderStroke(1.dp, if (isSelected) colors.accent else colors.cardBorder)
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
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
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

@Composable
fun TypeFilterChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    FilterChip(
        selected = selected,
        onClick = onClick,
        interactionSource = interactionSource,
        label = {
            Text(
                text = label,
                fontFamily = InterFontFamily,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 13.sp
            )
        },
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = accentColor,
            selectedLabelColor = Color.White,
            containerColor = colors.card,
            labelColor = colors.textSecondary
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = colors.cardBorder,
            selectedBorderColor = accentColor
        ),
        modifier = modifier
            .height(48.dp)
            .pressScale(interactionSource, targetScale = 0.94f)
            .testTag("filter_chip_${label.lowercase()}")
    )
}
