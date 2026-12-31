package com.example.ui.screens.pdftools

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DocumentEntity
import com.example.data.pdf.PdfToolOutput
import com.example.ui.components.GroupedListCard
import com.example.ui.components.JupitorxCircleIconButton
import com.example.ui.components.JupitorxScreenHeader
import com.example.ui.components.LocalReducedMotion
import com.example.ui.components.Motion
import com.example.ui.components.pressScale
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxSpacing
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.ManropeFontFamily
import com.example.ui.theme.liquidGlass
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch

/**
 * PDF Tools hub + router into each ready offline tool's flow.
 */
@Composable
fun PdfToolsScreen(
    availablePdfs: List<DocumentEntity>,
    initialTool: PdfToolType? = null,
    preselectedPdfIds: List<Long> = emptyList(),
    initialSignPageIndex: Int = 0,
    isRootTab: Boolean = false,
    onSettingsClick: (() -> Unit)? = null,
    onScanClick: (() -> Unit)? = null,
    onSubToolActiveChange: (Boolean) -> Unit = {},
    onOpenGeneratedPdf: (PdfToolOutput) -> Unit,
    onRegisterGeneratedPdf: (PdfToolOutput) -> Unit,
    onShareFile: (PdfToolOutput) -> Unit,
    onOpenExistingPdf: (Uri) -> Unit = {},
    onBack: () -> Unit
) {
    var activeToolName by rememberSaveable { mutableStateOf(initialTool?.name) }
    val activeTool = remember(activeToolName) {
        activeToolName?.let { name -> runCatching { PdfToolType.valueOf(name) }.getOrNull() }
    }
    val reducedMotion = LocalReducedMotion.current
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val hubHazeState = rememberHazeState()

    LaunchedEffect(activeTool) {
        onSubToolActiveChange(activeTool != null)
    }

    val preselectedDocs = remember(availablePdfs, preselectedPdfIds) {
        if (preselectedPdfIds.isEmpty()) {
            emptyList()
        } else {
            val map = availablePdfs.associateBy { it.id }
            preselectedPdfIds.mapNotNull { map[it] }
        }
    }

    val closeActiveTool: () -> Unit = {
        if (initialTool != null) {
            onBack()
        } else {
            activeToolName = null
        }
    }

    val onSelectTool: (PdfToolType) -> Unit = { selected ->
        if (selected.isReady) {
            activeToolName = selected.name
        } else {
            snackbarScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar("${selected.title} is coming soon")
            }
        }
    }

    BackHandler(enabled = activeTool != null || !isRootTab) {
        if (activeTool != null) {
            closeActiveTool()
        } else {
            onBack()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = activeTool,
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hubHazeState),
            transitionSpec = {
                val isOpeningTool = targetState != null
                val offsetSpec = Motion.navOffsetTween(reducedMotion)
                val alphaSpec = Motion.navFloatTween(reducedMotion)
                if (isOpeningTool) {
                    (slideInHorizontally(offsetSpec) { it } + fadeIn(alphaSpec)) togetherWith
                        (slideOutHorizontally(offsetSpec) { -it / 4 } + fadeOut(alphaSpec))
                } else {
                    (slideInHorizontally(offsetSpec) { -it / 4 } + fadeIn(alphaSpec)) togetherWith
                        (slideOutHorizontally(offsetSpec) { it } + fadeOut(alphaSpec))
                }
            },
            label = "pdf_tools_router"
        ) { tool ->
            when (tool) {
                null -> {
                    PdfToolsHubContent(
                        isRootTab = isRootTab,
                        onSettingsClick = onSettingsClick,
                        onScanClick = onScanClick,
                        onToolClick = onSelectTool,
                        onBack = onBack
                    )
                }
                PdfToolType.MERGE -> {
                    PdfMergeToolScreen(
                        libraryPdfs = availablePdfs,
                        initialDocuments = preselectedDocs,
                        onOpenOutput = onOpenGeneratedPdf,
                        onRegisterOutput = onRegisterGeneratedPdf,
                        onShareOutput = onShareFile,
                        onDone = closeActiveTool,
                        onBack = closeActiveTool
                    )
                }
                PdfToolType.COMPRESS -> {
                    PdfCompressToolScreen(
                        libraryPdfs = availablePdfs,
                        initialDocument = preselectedDocs.firstOrNull(),
                        onOpenOutput = onOpenGeneratedPdf,
                        onRegisterOutput = onRegisterGeneratedPdf,
                        onShareOutput = onShareFile,
                        onDone = closeActiveTool,
                        onBack = closeActiveTool
                    )
                }
                PdfToolType.SPLIT -> {
                    PdfSplitToolScreen(
                        libraryPdfs = availablePdfs,
                        initialDocument = preselectedDocs.firstOrNull(),
                        onOpenOutput = onOpenGeneratedPdf,
                        onRegisterOutput = onRegisterGeneratedPdf,
                        onShareOutput = onShareFile,
                        onDone = closeActiveTool,
                        onBack = closeActiveTool
                    )
                }
                PdfToolType.EDIT_PAGES -> {
                    PdfOrganisePagesScreen(
                        libraryPdfs = availablePdfs,
                        initialDocument = preselectedDocs.firstOrNull(),
                        onOpenOutput = onOpenGeneratedPdf,
                        onRegisterOutput = onRegisterGeneratedPdf,
                        onShareOutput = onShareFile,
                        onDone = closeActiveTool,
                        onBack = closeActiveTool
                    )
                }
                PdfToolType.IMAGES_TO_PDF -> {
                    PdfImagesToPdfScreen(
                        onOpenOutput = onOpenGeneratedPdf,
                        onRegisterOutput = onRegisterGeneratedPdf,
                        onShareOutput = onShareFile,
                        onDone = closeActiveTool,
                        onBack = closeActiveTool
                    )
                }
                PdfToolType.PDF_TO_IMAGES -> {
                    PdfToImagesToolScreen(
                        libraryPdfs = availablePdfs,
                        initialDocument = preselectedDocs.firstOrNull(),
                        onDone = closeActiveTool,
                        onBack = closeActiveTool
                    )
                }
                PdfToolType.LOCK -> {
                    PdfLockToolScreen(
                        libraryPdfs = availablePdfs,
                        initialDocument = preselectedDocs.firstOrNull(),
                        onOpenOutput = onOpenGeneratedPdf,
                        onRegisterOutput = onRegisterGeneratedPdf,
                        onShareOutput = onShareFile,
                        onDone = closeActiveTool,
                        onBack = closeActiveTool
                    )
                }
                PdfToolType.UNLOCK -> {
                    PdfUnlockToolScreen(
                        libraryPdfs = availablePdfs,
                        initialDocument = preselectedDocs.firstOrNull(),
                        onOpenOutput = onOpenGeneratedPdf,
                        onOpenExistingPdf = onOpenExistingPdf,
                        onRegisterOutput = onRegisterGeneratedPdf,
                        onShareOutput = onShareFile,
                        onDone = closeActiveTool,
                        onBack = closeActiveTool
                    )
                }
                PdfToolType.SIGN -> {
                    PdfSignToolScreen(
                        libraryPdfs = availablePdfs,
                        initialDocument = preselectedDocs.firstOrNull(),
                        initialPageIndex = initialSignPageIndex,
                        onOpenOutput = onOpenGeneratedPdf,
                        onRegisterOutput = onRegisterGeneratedPdf,
                        onShareOutput = onShareFile,
                        onDone = closeActiveTool,
                        onBack = closeActiveTool
                    )
                }
                PdfToolType.WATERMARK -> {
                    PdfWatermarkToolScreen(
                        libraryPdfs = availablePdfs,
                        initialDocument = preselectedDocs.firstOrNull(),
                        onOpenOutput = onOpenGeneratedPdf,
                        onRegisterOutput = onRegisterGeneratedPdf,
                        onShareOutput = onShareFile,
                        onDone = closeActiveTool,
                        onBack = closeActiveTool
                    )
                }
                else -> {
                    PdfToolsHubContent(
                        isRootTab = isRootTab,
                        onSettingsClick = onSettingsClick,
                        onScanClick = onScanClick,
                        onToolClick = onSelectTool,
                        onBack = onBack
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = if (isRootTab) 104.dp else 18.dp)
        ) { data ->
            Box(
                modifier = Modifier
                    .liquidGlass(
                        hazeState = hubHazeState,
                        shape = CircleShape,
                        shadowElevation = 6.dp,
                        tintAlpha = 0.50f,
                        blurRadius = 6.dp
                    )
                    .padding(horizontal = 18.dp, vertical = 11.dp)
            ) {
                Text(
                    text = data.visuals.message,
                    fontFamily = ManropeFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = JupitorxTheme.colors.textPrimary
                )
            }
        }
    }
}

private data class ToolSection(
    val title: String,
    val tools: List<PdfToolType>
)

@Composable
private fun PdfToolsHubContent(
    isRootTab: Boolean,
    onSettingsClick: (() -> Unit)?,
    onScanClick: (() -> Unit)?,
    onToolClick: (PdfToolType) -> Unit,
    onBack: () -> Unit
) {
    val colors = JupitorxTheme.colors
    val haptics = LocalHapticFeedback.current
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val featuredTools = remember { listOf(PdfToolType.MERGE, PdfToolType.COMPRESS) }
    val sections = remember {
        listOf(
            ToolSection("Organise", listOf(PdfToolType.SPLIT, PdfToolType.EDIT_PAGES)),
            ToolSection("Convert", listOf(PdfToolType.IMAGES_TO_PDF, PdfToolType.PDF_TO_IMAGES)),
            ToolSection("Protect", listOf(PdfToolType.LOCK, PdfToolType.UNLOCK)),
            ToolSection("More editing", listOf(PdfToolType.SIGN, PdfToolType.WATERMARK))
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        JupitorxScreenHeader(
            title = if (isRootTab) "Tools" else "PDF Tools",
            subtitle = "Works offline. Your original files stay as they are.",
            isLargeTitle = isRootTab,
            leading = if (!isRootTab) {
                {
                    JupitorxCircleIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        onClick = onBack,
                        modifier = Modifier.testTag("pdf_tools_hub_back")
                    )
                }
            } else null,
            trailing = if (onSettingsClick != null) {
                {
                    JupitorxCircleIconButton(
                        icon = Icons.Outlined.Settings,
                        contentDescription = "Settings",
                        onClick = onSettingsClick,
                        modifier = Modifier.testTag("tools_settings_button")
                    )
                }
            } else null
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("pdf_tools_list"),
            contentPadding = PaddingValues(
                start = JupitorxSpacing.ScreenMargin,
                end = JupitorxSpacing.ScreenMargin,
                top = 4.dp,
                bottom = if (isRootTab) navBarBottom + 124.dp else 40.dp
            ),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            if (onScanClick != null) {
                item(key = "scanner_hero_card") {
                    Surface(
                        shape = RoundedCornerShape(JupitorxRadius.Card),
                        color = colors.accent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.34f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(JupitorxRadius.Card))
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onScanClick()
                            }
                            .testTag("tools_scan_document_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.accent),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DocumentScanner,
                                    contentDescription = null,
                                    tint = colors.onAccent,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Scan document",
                                    fontFamily = ManropeFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.5.sp,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Live border detection & auto-capture · 100% offline",
                                    fontFamily = ManropeFontFamily,
                                    fontSize = 12.5.sp,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            item(key = "featured_tools_row") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    featuredTools.forEach { tool ->
                        FeaturedToolCard(
                            tool = tool,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToolClick(tool)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }

            sections.forEach { section ->
                item(key = "section_${section.title}") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = section.title,
                            style = JupitorxTextStyles.SubSectionTitle,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                        GroupedListCard {
                            section.tools.forEachIndexed { index, tool ->
                                GroupedToolRow(
                                    tool = tool,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToolClick(tool)
                                    }
                                )
                                if (index < section.tools.lastIndex) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 73.dp, end = 16.dp)
                                            .height(1.dp)
                                            .background(colors.divider)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturedToolCard(
    tool: PdfToolType,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        shape = JupitorxRadius.CardShape,
        color = colors.card,
        border = if (colors.isDark) BorderStroke(0.5.dp, colors.cardBorder) else null,
        shadowElevation = if (colors.isDark) JupitorxSpacing.CardElevationDark else JupitorxSpacing.CardElevationLight,
        modifier = modifier
            .pressScale(interactionSource)
            .clip(JupitorxRadius.CardShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .testTag("pdf_tool_card_${tool.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = tool.icon,
                    contentDescription = null,
                    tint = colors.onAccent,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = tool.title,
                style = JupitorxTextStyles.FileName.copy(fontSize = 15.5.sp),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = tool.subtitle,
                style = JupitorxTextStyles.FileDetail,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GroupedToolRow(
    tool: PdfToolType,
    onClick: () -> Unit
) {
    val colors = JupitorxTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val comingSoon = !tool.isReady

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .alpha(if (comingSoon) 0.78f else 1f)
            .padding(horizontal = 14.dp, vertical = 13.dp)
            .testTag("pdf_tool_card_${tool.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(colors.softAccent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = tool.icon,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = tool.title,
                    style = JupitorxTextStyles.FileName,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (comingSoon) {
                    Surface(
                        shape = CircleShape,
                        color = colors.softAccent
                    ) {
                        Text(
                            text = "Coming soon",
                            fontFamily = ManropeFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            color = colors.accent,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = tool.subtitle,
                style = JupitorxTextStyles.FileDetail,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
