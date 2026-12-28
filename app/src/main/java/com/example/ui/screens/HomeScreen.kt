package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Notes
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DocumentEntity
import com.example.data.model.DocumentType
import com.example.data.model.SkyPeriod
import com.example.ui.components.ContinueReadingCard
import com.example.ui.components.DocumentRow
import com.example.ui.components.DocumentRowSkeleton
import com.example.ui.components.FriendlyEmptyState
import com.example.ui.components.JupiterOrbitCanvas
import com.example.ui.components.JupitorxMotion
import com.example.ui.components.LocalReducedMotion
import com.example.ui.components.Motion
import com.example.ui.components.pressScale
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.liquidGlass
import dev.chrisbanes.haze.HazeState

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun HomeScreen(
    recentDocuments: List<DocumentEntity>,
    continueReading: DocumentEntity?,
    activeFilter: DocumentType?,
    isLoaded: Boolean,
    skyAnimationEnabled: Boolean,
    shouldAnimateEntrance: Boolean,
    onEntrancePlayed: () -> Unit,
    onFilterSelected: (DocumentType?) -> Unit,
    onDocumentClick: (DocumentEntity) -> Unit,
    onDocumentMoreClick: (DocumentEntity) -> Unit,
    onSeeAllClick: () -> Unit,
    onOpenFileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    listState: LazyListState,
    hazeState: HazeState,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    modifier: Modifier = Modifier,
    onContinueClick: ((DocumentEntity) -> Unit)? = null
) {
    val colors = JupitorxTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val skyPeriod = remember { SkyPeriod.current() }
    val density = LocalDensity.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val heroSkyHeight = statusBarTop + 264.dp
    val heroSkyHeightPx = with(density) { heroSkyHeight.toPx() }

    val scrollOffsetPx by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex == 0) {
                listState.firstVisibleItemScrollOffset.toFloat()
            } else {
                heroSkyHeightPx
            }
        }
    }

    val collapseFraction by remember {
        derivedStateOf {
            (scrollOffsetPx / (heroSkyHeightPx * 0.62f)).coerceIn(0f, 1f)
        }
    }
    val isHeaderCollapsed by remember {
        derivedStateOf {
            scrollOffsetPx > heroSkyHeightPx * 0.62f * 0.72f
        }
    }

    LaunchedEffect(Unit) {
        if (shouldAnimateEntrance) {
            onEntrancePlayed()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Content layer (no full-screen GPU blur capture pass)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            // Fixed Jupiter space backdrop behind scrolling sheet
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(heroSkyHeight + 52.dp)
            ) {
                JupiterOrbitCanvas(
                    animationEnabled = skyAnimationEnabled,
                    centerYFraction = 0.42f,
                    scrollOffsetProvider = { scrollOffsetPx },
                    isOnScreenProvider = { scrollOffsetPx < heroSkyHeightPx }
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("home_list"),
                contentPadding = PaddingValues(bottom = navBarBottom + 108.dp)
            ) {
                // 1. Jupiter Orbit Header Content (App name, tagline, greeting, settings button)
                item(key = "jupiter_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(heroSkyHeight)
                            .statusBarsPadding()
                            .padding(horizontal = 20.dp)
                            .graphicsLayer {
                                alpha = 1f - (collapseFraction * 0.9f)
                                translationY = scrollOffsetPx * 0.25f
                            },
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = skyPeriod.greeting,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp,
                                color = Color.White.copy(alpha = 0.90f)
                            )

                            val settingsInteraction = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .pressScale(settingsInteraction, targetScale = 0.94f)
                                    .clickable(
                                        interactionSource = settingsInteraction,
                                        indication = androidx.compose.material3.ripple(
                                            bounded = false,
                                            radius = 24.dp,
                                            color = Color.White
                                        ),
                                        onClick = onSettingsClick
                                    )
                                    .semantics { contentDescription = "Settings" }
                                    .testTag("home_settings_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .liquidGlass(
                                            hazeState = null, // avoid glass-on-glass inside sky backdrop; crisp translucent sky glass
                                            shape = CircleShape,
                                            onDarkSky = true
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Settings,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.padding(bottom = 26.dp)) {
                            Text(
                                text = "Jupitorx",
                                style = JupitorxTextStyles.AppName,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Every file, crystal clear.",
                                style = JupitorxTextStyles.Tagline,
                                color = Color.White.copy(alpha = 0.92f)
                            )
                        }
                    }
                }

                // 2. Content sheet with 32dp top radius
                item(key = "content_sheet_top") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                color = colors.background,
                                shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
                            )
                            .padding(top = 24.dp)
                    ) {
                        // Sideways-scrolling shortcuts: All, PDF, Word, Excel, Images, Text
                        FileTypeShortcutStrip(
                            selectedType = activeFilter,
                            onSelectType = onFilterSelected
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        // 3. Continue reading card
                        if (continueReading != null && activeFilter == null) {
                            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                                Text(
                                    text = "Continue reading",
                                    style = JupitorxTextStyles.SectionTitle,
                                    color = colors.textPrimary
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                ContinueReadingCard(
                                    document = continueReading,
                                    onClick = {
                                        if (onContinueClick != null) {
                                            onContinueClick(continueReading)
                                        } else {
                                            onDocumentClick(continueReading)
                                        }
                                    }
                                )
                            }
                            Spacer(modifier = Modifier.height(28.dp))
                        }

                        // 4. Recent documents section header with "See all"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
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
                                color = colors.textPrimary
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val openInteraction = remember { MutableInteractionSource() }
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .pressScale(openInteraction)
                                        .clip(CircleShape)
                                        .clickable(
                                            interactionSource = openInteraction,
                                            indication = androidx.compose.material3.ripple(bounded = true),
                                            onClick = onOpenFileClick
                                        )
                                        .semantics { contentDescription = "Open a file" }
                                        .testTag("home_open_file_icon"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Text(
                                    text = "See all",
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp,
                                    color = colors.accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(onClick = onSeeAllClick)
                                        .padding(horizontal = 8.dp, vertical = 10.dp)
                                        .testTag("home_see_all_button")
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                if (!isLoaded) {
                    items(count = 4, key = { "home_skeleton_$it" }, contentType = { "skeleton" }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.background)
                                .padding(horizontal = 20.dp, vertical = 5.dp)
                        ) {
                            DocumentRowSkeleton()
                        }
                    }
                } else if (recentDocuments.isEmpty()) {
                    item(key = "home_empty", contentType = "empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.background)
                        ) {
                            FriendlyEmptyState(
                                title = if (activeFilter == null) {
                                    "Your reading desk is quiet"
                                } else {
                                    "No ${activeFilter.displayName} files yet"
                                },
                                body = "Open a PDF, Word, Excel, image, or text document to read offline in crystal clarity.",
                                buttonLabel = "Open a file",
                                onButtonClick = onOpenFileClick
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = recentDocuments,
                        key = { _, doc -> "home_doc_${doc.id}" },
                        contentType = { _, _ -> "doc_row" }
                    ) { _, doc ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.background)
                                .padding(horizontal = 20.dp, vertical = 5.dp)
                        ) {
                            DocumentRow(
                                document = doc,
                                onClick = { onDocumentClick(doc) },
                                onMoreClick = { onDocumentMoreClick(doc) }
                            )
                        }
                    }
                }

                // Bottom backdrop continuation for clean scroll area
                item(key = "bottom_spacer") {
                    Spacer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp)
                            .background(colors.background)
                    )
                }
            }
        }

        // Collapsing small glass title bar (appears smoothly on scroll without per-pixel recomposition)
        AnimatedVisibility(
            visible = isHeaderCollapsed,
            enter = fadeIn(animationSpec = Motion.fastSpring(reducedMotion)),
            exit = fadeOut(animationSpec = Motion.fastSpring(reducedMotion)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(
                        hazeState = hazeState,
                        shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
                        shadowElevation = 0.dp
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Jupitorx",
                    style = JupitorxTextStyles.AppName.copy(fontSize = 22.sp, lineHeight = 28.sp),
                    color = colors.textPrimary
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onSettingsClick)
                        .semantics { contentDescription = "Settings" },
                    contentAlignment = Alignment.Center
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
}

private data class ShortcutItem(
    val type: DocumentType?, // null = All
    val label: String,
    val idleIcon: ImageVector,
    val selectedIcon: ImageVector,
    val color: Color
)

@Composable
private fun FileTypeShortcutStrip(
    selectedType: DocumentType?,
    onSelectType: (DocumentType?) -> Unit
) {
    val colors = JupitorxTheme.colors
    val shortcuts = remember(colors.accent) {
        listOf(
            ShortcutItem(null, "All", Icons.Outlined.GridView, Icons.Rounded.GridView, colors.accent),
            ShortcutItem(DocumentType.PDF, "PDF", Icons.Outlined.PictureAsPdf, Icons.Rounded.PictureAsPdf, DocumentType.PDF.accentColor),
            ShortcutItem(DocumentType.WORD, "Word", Icons.Outlined.Description, Icons.Rounded.Description, DocumentType.WORD.accentColor),
            ShortcutItem(DocumentType.EXCEL, "Excel", Icons.Outlined.TableChart, Icons.Rounded.TableChart, DocumentType.EXCEL.accentColor),
            ShortcutItem(DocumentType.SLIDES, "Slides", Icons.Outlined.Slideshow, Icons.Rounded.Slideshow, DocumentType.SLIDES.accentColor),
            ShortcutItem(DocumentType.IMAGE, "Images", Icons.Outlined.Image, Icons.Rounded.Image, DocumentType.IMAGE.accentColor),
            ShortcutItem(DocumentType.TEXT, "Text", Icons.Outlined.Notes, Icons.Rounded.Notes, DocumentType.TEXT.accentColor)
        )
    }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(shortcuts, key = { _, item -> item.label }) { _, item ->
            val isSelected = selectedType == item.type
            val interactionSource = remember { MutableInteractionSource() }
            val containerColor by androidx.compose.animation.animateColorAsState(
                targetValue = if (isSelected) item.color else colors.card,
                animationSpec = JupitorxMotion.uiSpring(),
                label = "shortcut_bg_${item.label}"
            )
            val iconTint by androidx.compose.animation.animateColorAsState(
                targetValue = if (isSelected) Color.White else item.color,
                animationSpec = JupitorxMotion.uiSpring(),
                label = "shortcut_tint_${item.label}"
            )
            val borderColor by androidx.compose.animation.animateColorAsState(
                targetValue = if (isSelected) item.color else colors.cardBorder,
                animationSpec = JupitorxMotion.uiSpring(),
                label = "shortcut_border_${item.label}"
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .pressScale(interactionSource)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = { onSelectType(item.type) }
                    )
                    .testTag("shortcut_${item.label.lowercase()}")
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = containerColor,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isSelected) item.selectedIcon else item.idleIcon,
                            contentDescription = item.label,
                            tint = iconTint,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = item.label,
                    style = JupitorxTextStyles.ShortcutLabel.copy(
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = if (isSelected) colors.textPrimary else colors.textSecondary,
                    maxLines = 1
                )
            }
        }
    }
}
