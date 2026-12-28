package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DocumentEntity
import com.example.ui.components.DocumentRow
import com.example.ui.components.FriendlyEmptyState
import com.example.ui.components.LocalReducedMotion
import com.example.ui.components.Motion
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import dev.chrisbanes.haze.HazeState

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun FavouritesScreen(
    favourites: List<DocumentEntity>,
    onDocumentClick: (DocumentEntity) -> Unit,
    onDocumentMoreClick: (DocumentEntity) -> Unit,
    onOpenFileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    listState: LazyListState,
    hazeState: HazeState,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("favourites_list"),
            contentPadding = PaddingValues(bottom = navBarBottom + 108.dp)
        ) {
            item(key = "favourites_header") {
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
                            text = "Favourites",
                            style = JupitorxTextStyles.AppName.copy(fontSize = 30.sp),
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (favourites.isEmpty()) {
                                "Starred documents stay pinned here"
                            } else {
                                "${favourites.size} starred document${if (favourites.size == 1) "" else "s"}"
                            },
                            style = JupitorxTextStyles.FileDetail,
                            color = colors.textSecondary
                        )
                    }
                    IconButton(
                        onClick = onSettingsClick,
                        modifier = Modifier
                            .semantics { contentDescription = "Settings" }
                            .testTag("favourites_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = null,
                            tint = colors.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (favourites.isEmpty()) {
                item(key = "favourites_empty") {
                    FriendlyEmptyState(
                        title = "No favourites yet",
                        body = "Star any document from its menu to keep it pinned here for instant offline access.",
                        buttonLabel = "Open a file",
                        onButtonClick = onOpenFileClick
                    )
                }
            } else {
                items(
                    items = favourites,
                    key = { "fav_doc_${it.id}" },
                    contentType = { "doc_row" }
                ) { doc ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 20.dp, vertical = 5.dp)
                            .animateItem(
                                fadeInSpec = com.example.ui.components.JupitorxMotion.fastSpring(),
                                placementSpec = com.example.ui.components.JupitorxMotion.uiSpring(),
                                fadeOutSpec = com.example.ui.components.JupitorxMotion.fastSpring()
                            )
                    ) {
                        DocumentRow(
                            document = doc,
                            onClick = { onDocumentClick(doc) },
                            onMoreClick = { onDocumentMoreClick(doc) }
                        )
                    }
                }
            }
        }
    }
}
