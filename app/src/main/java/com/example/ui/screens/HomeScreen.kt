package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.DocumentEntity
import com.example.data.model.DocumentType
import com.example.data.model.SkyPeriod
import com.example.ui.components.DocumentListItem
import com.example.ui.components.DocumentRowSkeleton
import com.example.ui.components.FileTypeIcon
import com.example.ui.components.FriendlyEmptyState
import com.example.ui.components.JupitorxCircleIconButton
import com.example.ui.components.LocalReducedMotion
import com.example.ui.components.Motion
import com.example.ui.components.groupedListRowShape
import com.example.ui.components.pressScale
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxSpacing
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.ManropeFontFamily
import com.example.ui.theme.NewsreaderFontFamily
import com.example.ui.theme.liquidGlass
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun HomeScreen(
    recentDocuments: List<DocumentEntity>,
    allDocuments: List<DocumentEntity>,
    activeFilter: DocumentType?,
    isLoaded: Boolean,
    shouldAnimateEntrance: Boolean,
    onEntrancePlayed: () -> Unit,
    onFilterSelected: (DocumentType?) -> Unit,
    onDocumentClick: (DocumentEntity) -> Unit,
    onDocumentMoreClick: (DocumentEntity) -> Unit,
    onSeeAllClick: () -> Unit,
    onOpenFileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onScanClick: () -> Unit = {},
    listState: LazyListState,
    hazeState: HazeState,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val skyPeriod = remember { SkyPeriod.current() }
    val density = LocalDensity.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val homeScrollHazeState = rememberHazeState()

    val collapseThresholdPx = with(density) { 64.dp.toPx() }
    val isHeaderCollapsed by remember(collapseThresholdPx) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 ||
                listState.firstVisibleItemScrollOffset > collapseThresholdPx
        }
    }

    val categoryCounts = remember(allDocuments) {
        mapOf<DocumentType?, Int>(
            null to allDocuments.size,
            DocumentType.PDF to allDocuments.count { it.documentType == DocumentType.PDF },
            DocumentType.WORD to allDocuments.count { it.documentType == DocumentType.WORD },
            DocumentType.EXCEL to allDocuments.count { it.documentType == DocumentType.EXCEL },
            DocumentType.SLIDES to allDocuments.count { it.documentType == DocumentType.SLIDES }
        )
    }

    LaunchedEffect(Unit) {
        if (shouldAnimateEntrance) {
            onEntrancePlayed()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = homeScrollHazeState)
                .testTag("home_list"),
            contentPadding = PaddingValues(bottom = navBarBottom + 124.dp)
        ) {
            // 1. Brand header: 42dp static banded Jupiter logo + Jupitorx + greeting + Settings button
            item(key = "home_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(
                            start = JupitorxSpacing.ScreenMargin,
                            end = JupitorxSpacing.ScreenMargin,
                            top = 14.dp,
                            bottom = 18.dp
                        ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.5.dp, colors.cardBorder),
                            shadowElevation = 2.dp,
                            color = Color.Transparent,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.jupitorx_app_logo),
                                contentDescription = "Jupitorx logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Column {
                            Text(
                                text = "Jupitorx",
                                style = JupitorxTextStyles.AppName,
                                color = colors.textPrimary,
                                maxLines = 1
                            )
                            Text(
                                text = skyPeriod.greeting,
                                style = JupitorxTextStyles.FileDetail,
                                color = colors.textSecondary,
                                maxLines = 1
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        JupitorxCircleIconButton(
                            icon = Icons.Rounded.DocumentScanner,
                            contentDescription = "Scan document",
                            onClick = onScanClick,
                            modifier = Modifier.testTag("home_scan_button")
                        )
                        JupitorxCircleIconButton(
                            icon = Icons.Outlined.Settings,
                            contentDescription = "Settings",
                            onClick = onSettingsClick,
                            modifier = Modifier.testTag("home_settings_button")
                        )
                    }
                }
            }

            // 2. Five category tiles with live counts: All, PDF, Word, Excel, Slides
            item(key = "home_categories") {
                CategoryTilesRow(
                    selectedType = activeFilter,
                    counts = categoryCounts,
                    onSelectType = onFilterSelected
                )
                Spacer(modifier = Modifier.height(22.dp))
            }

            // 3. Section header: "Recent documents" + (+) button + "See all"
            item(key = "home_recent_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (activeFilter == null) {
                            "Recent documents"
                        } else {
                            "${activeFilter.displayName} documents"
                        },
                        style = JupitorxTextStyles.SectionTitle,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = onOpenFileClick,
                            modifier = Modifier
                                .semantics { contentDescription = "Open a file" }
                                .testTag("home_open_file_icon")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .heightIn(min = JupitorxSpacing.MinTouchTarget)
                                .clip(CircleShape)
                                .clickable(onClick = onSeeAllClick)
                                .padding(horizontal = 8.dp)
                                .testTag("home_see_all_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "See all",
                                fontFamily = ManropeFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = colors.accent
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // 4. Recent documents inside one seamless grouped card with thin inset dividers
            if (!isLoaded) {
                items(count = 4, key = { "home_skeleton_$it" }, contentType = { "skeleton" }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = JupitorxSpacing.ScreenMargin, vertical = 4.dp)
                    ) {
                        DocumentRowSkeleton()
                    }
                }
            } else if (recentDocuments.isEmpty()) {
                item(key = "home_empty", contentType = "empty") {
                    FriendlyEmptyState(
                        title = if (activeFilter == null) {
                            "Your reading desk is quiet"
                        } else {
                            "No ${activeFilter.displayName} files yet"
                        },
                        body = "Open a PDF, Word, Excel, or Slides document to read offline in crystal clarity.",
                        buttonLabel = "Open a file",
                        onButtonClick = onOpenFileClick
                    )
                }
            } else {
                itemsIndexed(
                    items = recentDocuments,
                    key = { _, doc -> "home_doc_${doc.id}" },
                    contentType = { _, _ -> "doc_row" }
                ) { index, doc ->
                    val shape = groupedListRowShape(index, recentDocuments.size)
                    Surface(
                        shape = shape,
                        color = colors.card,
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = JupitorxSpacing.ScreenMargin)
                            .clip(shape)
                    ) {
                        DocumentListItem(
                            document = doc,
                            onClick = { onDocumentClick(doc) },
                            onMoreClick = { onDocumentMoreClick(doc) },
                            showDivider = index < recentDocuments.lastIndex
                        )
                    }
                }
            }
        }

        // Subtle status-bar fade + collapsed liquid-glass floating topbar when scrolling down
        AnimatedVisibility(
            visible = isHeaderCollapsed,
            enter = fadeIn(Motion.fastSpring(reducedMotion)),
            exit = fadeOut(Motion.fastSpring(reducedMotion)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(statusBarTop + 56.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                colors.background.copy(alpha = 0.92f),
                                colors.background.copy(alpha = 0.72f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }

        AnimatedVisibility(
            visible = isHeaderCollapsed,
            enter = fadeIn(Motion.fastSpring(reducedMotion)) +
                slideInVertically(Motion.uiSpring(reducedMotion)) { -it },
            exit = fadeOut(Motion.fastSpring(reducedMotion)) +
                slideOutVertically(Motion.fastSpring(reducedMotion)) { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .liquidGlass(
                        hazeState = homeScrollHazeState,
                        shape = CircleShape,
                        shadowElevation = 4.dp,
                        tintAlpha = 0.45f,
                        blurRadius = 6.dp
                    )
                    .padding(start = 22.dp, end = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(0.5.dp, colors.cardBorder),
                        color = Color.Transparent,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.jupitorx_app_logo),
                            contentDescription = "Jupitorx logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Text(
                        text = "Jupitorx",
                        fontFamily = NewsreaderFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 23.sp,
                        color = colors.textPrimary
                    )
                }
                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier.semantics { contentDescription = "Settings" }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }
}

private data class CategoryTileSpec(
    val type: DocumentType?,
    val label: String
)

private val HomeCategorySpecs = listOf(
    CategoryTileSpec(null, "All"),
    CategoryTileSpec(DocumentType.PDF, "PDF"),
    CategoryTileSpec(DocumentType.WORD, "Word"),
    CategoryTileSpec(DocumentType.EXCEL, "Excel"),
    CategoryTileSpec(DocumentType.SLIDES, "Slides")
)

@Composable
private fun CategoryTilesRow(
    selectedType: DocumentType?,
    counts: Map<DocumentType?, Int>,
    onSelectType: (DocumentType?) -> Unit
) {
    val colors = JupitorxTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = JupitorxSpacing.ScreenMargin),
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        HomeCategorySpecs.forEach { spec ->
            val isSelected = selectedType == spec.type
            val count = counts[spec.type] ?: 0
            val interactionSource = remember { MutableInteractionSource() }

            Surface(
                shape = JupitorxRadius.TileShape,
                color = if (isSelected && spec.type != null) colors.softAccent else colors.card,
                border = when {
                    isSelected && spec.type != null -> BorderStroke(1.5.dp, colors.accent)
                    colors.isDark -> BorderStroke(0.5.dp, colors.cardBorder)
                    else -> null
                },
                shadowElevation = if (colors.isDark) JupitorxSpacing.CardElevationDark else JupitorxSpacing.CardElevationLight,
                modifier = Modifier
                    .weight(1f)
                    .pressScale(interactionSource)
                    .clip(JupitorxRadius.TileShape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(),
                        onClick = {
                            if (spec.type == null) {
                                onSelectType(null)
                            } else {
                                onSelectType(if (isSelected) null else spec.type)
                            }
                        }
                    )
                    .testTag("shortcut_${spec.label.lowercase()}")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 11.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (spec.type == null) {
                        Box(
                            modifier = Modifier.height(28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isSelected) Icons.Rounded.GridView else Icons.Outlined.GridView,
                                contentDescription = null,
                                tint = if (isSelected) colors.accent else colors.textPrimary,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                    } else {
                        FileTypeIcon(
                            type = spec.type,
                            width = 22.dp,
                            height = 28.dp,
                            cornerRadius = 5.dp,
                            labelSize = 6.5.sp
                        )
                    }
                    Text(
                        text = spec.label,
                        style = JupitorxTextStyles.ShortcutLabel,
                        color = if (isSelected && spec.type != null) colors.accent else colors.textPrimary,
                        maxLines = 1
                    )
                    Text(
                        text = "$count",
                        fontFamily = ManropeFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                        lineHeight = 12.sp,
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
