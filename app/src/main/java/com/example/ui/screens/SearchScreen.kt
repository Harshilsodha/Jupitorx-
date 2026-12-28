package com.example.ui.screens

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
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
import com.example.ui.components.DocumentRow
import com.example.ui.components.FriendlyEmptyState
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SearchScreen(
    query: String,
    activeFilter: DocumentType?,
    results: List<DocumentEntity>,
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
        // Search Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .semantics { contentDescription = "Back" }
                    .testTag("search_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    tint = colors.textPrimary
                )
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp),
                shape = CircleShape,
                color = colors.card,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Search file names…",
                                style = JupitorxTextStyles.FileName.copy(fontWeight = FontWeight.Normal),
                                color = colors.textSecondary
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = InterFontFamily,
                                fontSize = 16.sp,
                                color = colors.textPrimary
                            ),
                            cursorBrush = SolidColor(colors.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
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

        // Type Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "search_chip_all", contentType = "filter_chip") {
                TypeFilterChip(
                    label = "All",
                    selected = activeFilter == null,
                    accentColor = colors.accent,
                    onClick = { onFilterSelected(null) }
                )
            }
            items(
                items = DocumentType.entries,
                key = { "search_chip_${it.name}" },
                contentType = { "filter_chip" }
            ) { type ->
                TypeFilterChip(
                    label = type.displayName,
                    selected = activeFilter == type,
                    accentColor = type.accentColor,
                    onClick = { onFilterSelected(if (activeFilter == type) null else type) }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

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
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent searches",
                            style = JupitorxTextStyles.SectionTitle.copy(fontSize = 17.sp),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Clear",
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            color = colors.accent,
                            modifier = Modifier
                                .clickable(onClick = onClearSearchHistory)
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                        )
                    }
                }
                items(
                    items = recentSearches,
                    key = { "history_${it.query}" },
                    contentType = { "history_row" }
                ) { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onQueryChange(entry.query) }
                            .padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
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
                            style = JupitorxTextStyles.FileName.copy(fontSize = 15.sp, fontWeight = FontWeight.Normal),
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
                }
                item(key = "history_spacer") { Spacer(modifier = Modifier.height(12.dp)) }
            }

            if (results.isEmpty()) {
                item(key = "search_empty") {
                    FriendlyEmptyState(
                        title = "No matching files",
                        body = "Try another file name or switch the type filter above.",
                        buttonLabel = null,
                        onButtonClick = null
                    )
                }
            } else {
                item(key = "results_count") {
                    Text(
                        text = "${results.size} result${if (results.size == 1) "" else "s"}",
                        style = JupitorxTextStyles.FileDetail,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                    )
                }
                items(results, key = { "search_doc_${it.id}" }, contentType = { "search_doc" }) { doc ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 20.dp, vertical = 5.dp)
                            .animateItem(
                                fadeInSpec = com.example.ui.components.JupitorxMotion.uiSpring(),
                                placementSpec = com.example.ui.components.JupitorxMotion.uiSpring(),
                                fadeOutSpec = com.example.ui.components.JupitorxMotion.uiSpring()
                            )
                    ) {
                        DocumentRow(
                            document = doc,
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
