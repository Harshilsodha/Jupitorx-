package com.example.ui.screens

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DocumentEntity
import com.example.data.local.SearchHistoryEntity
import com.example.data.model.DocumentType
import com.example.ui.components.DocumentListItem
import com.example.ui.components.FriendlyEmptyState
import com.example.ui.components.GroupedListCard
import com.example.ui.components.JupitorxCircleIconButton
import com.example.ui.components.JupitorxFilterPill
import com.example.ui.components.JupitorxMotion
import com.example.ui.components.groupedListRowShape
import com.example.ui.theme.JupitorxSpacing
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.ManropeFontFamily
import kotlinx.coroutines.CancellationException

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SearchScreen(
    query: String,
    activeFilter: DocumentType?,
    results: List<DocumentEntity>,
    allDocuments: List<DocumentEntity> = results,
    recentSearches: List<SearchHistoryEntity>,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onFilterSelected: (DocumentType?) -> Unit,
    onDeleteSearchHistory: (String) -> Unit,
    onClearSearchHistory: () -> Unit,
    onDocumentClick: (DocumentEntity) -> Unit,
    onDocumentMoreClick: (DocumentEntity) -> Unit,
    onBack: () -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    val focusRequester = remember { FocusRequester() }
    val reducedMotion = com.example.ui.components.LocalReducedMotion.current
    var backProgress by remember { mutableFloatStateOf(0f) }
    var isInputFocused by remember { mutableStateOf(false) }

    val typeCounts = remember(allDocuments) {
        DocumentType.entries.associateWith { type -> allDocuments.count { it.documentType == type } }
    }

    PredictiveBackHandler { progressFlow ->
        try {
            progressFlow.collect { event ->
                backProgress = if (reducedMotion) 0f else event.progress
            }
            onBack()
        } catch (_: CancellationException) {
            backProgress = 0f
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                if (backProgress > 0f) {
                    translationX = size.width * (backProgress * 0.28f)
                    alpha = 1f - backProgress * 0.16f
                }
            }
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Back circle + pill search field
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = JupitorxSpacing.ScreenMargin, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            JupitorxCircleIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = onBack,
                modifier = Modifier.testTag("search_back_button")
            )

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = CircleShape,
                color = colors.card,
                border = when {
                    isInputFocused -> BorderStroke(2.dp, colors.accent)
                    colors.isDark -> BorderStroke(0.5.dp, colors.cardBorder)
                    else -> null
                },
                shadowElevation = if (colors.isDark) 0.dp else JupitorxSpacing.CardElevationLight
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 16.dp, end = if (query.isNotEmpty()) 4.dp else 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Search file names",
                                style = JupitorxTextStyles.FileName.copy(
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Normal
                                ),
                                color = colors.textSecondary
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = ManropeFontFamily,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.textPrimary
                            ),
                            cursorBrush = SolidColor(colors.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .onFocusChanged { isInputFocused = it.isFocused }
                                .testTag("search_input")
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier = Modifier
                                .semantics { contentDescription = "Clear search" }
                                .testTag("search_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Filter Chips with live counts
        LazyRow(
            contentPadding = PaddingValues(horizontal = JupitorxSpacing.ScreenMargin),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            item(key = "search_chip_all", contentType = "filter_chip") {
                JupitorxFilterPill(
                    label = "All",
                    count = allDocuments.size,
                    selected = activeFilter == null,
                    accentColor = colors.accent,
                    onClick = { onFilterSelected(null) },
                    testTag = "filter_chip_all"
                )
            }
            items(
                items = DocumentType.entries,
                key = { "search_chip_${it.name}" },
                contentType = { "filter_chip" }
            ) { type ->
                JupitorxFilterPill(
                    label = type.displayName,
                    count = typeCounts[type] ?: 0,
                    selected = activeFilter == type,
                    accentColor = type.accentColor,
                    onClick = { onFilterSelected(if (activeFilter == type) null else type) },
                    testTag = "filter_chip_${type.displayName.lowercase()}"
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("search_results_list"),
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
            // Recent searches (shown when query is empty)
            if (query.isBlank() && recentSearches.isNotEmpty()) {
                item(key = "recent_searches_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 26.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent searches",
                            style = JupitorxTextStyles.SubSectionTitle.copy(fontSize = 19.sp),
                            color = colors.textPrimary
                        )
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable(onClick = onClearSearchHistory)
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Clear",
                                fontFamily = ManropeFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = colors.accent
                            )
                        }
                    }
                }
                item(key = "recent_searches_card") {
                    GroupedListCard(
                        modifier = Modifier.padding(horizontal = JupitorxSpacing.ScreenMargin)
                    ) {
                        recentSearches.forEachIndexed { index, entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { onQueryChange(entry.query) }
                                    .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = entry.query,
                                    style = JupitorxTextStyles.FileName.copy(
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onDeleteSearchHistory(entry.query) },
                                    modifier = Modifier.semantics { contentDescription = "Remove ${entry.query}" }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            if (index < recentSearches.lastIndex) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 46.dp, end = 16.dp)
                                        .height(1.dp)
                                        .background(colors.divider)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            item(key = "results_count") {
                Text(
                    text = "${results.size} result${if (results.size == 1) "" else "s"}",
                    style = JupitorxTextStyles.FileDetail,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(start = 26.dp, end = 26.dp, top = 4.dp, bottom = 10.dp)
                )
            }

            if (results.isEmpty()) {
                item(key = "search_empty") {
                    FriendlyEmptyState(
                        title = "No matching files",
                        body = "Try another file name or switch the filter above.",
                        buttonLabel = null,
                        onButtonClick = null,
                        isSearchIcon = true
                    )
                }
            } else {
                itemsIndexed(
                    items = results,
                    key = { _, doc -> "search_doc_${doc.id}" },
                    contentType = { _, _ -> "search_doc" }
                ) { index, doc ->
                    val rowShape = groupedListRowShape(index, results.size)
                    Surface(
                        shape = rowShape,
                        color = colors.card,
                        shadowElevation = if (colors.isDark) JupitorxSpacing.CardElevationDark else JupitorxSpacing.CardElevationLight,
                        modifier = Modifier
                            .padding(horizontal = JupitorxSpacing.ScreenMargin)
                            .animateItem(
                                fadeInSpec = JupitorxMotion.uiSpring(),
                                placementSpec = JupitorxMotion.uiSpring(),
                                fadeOutSpec = JupitorxMotion.uiSpring()
                            )
                    ) {
                        DocumentListItem(
                            document = doc,
                            showDivider = index < results.lastIndex,
                            onClick = {
                                onSubmitSearch()
                                onDocumentClick(doc)
                            },
                            onMoreClick = { onDocumentMoreClick(doc) },
                            highlightQuery = query
                        )
                    }
                }
            }
        }
    }
}
