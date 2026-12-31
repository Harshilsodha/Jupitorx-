package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.ui.components.LocalReducedMotion
import com.example.ui.screens.pdftools.PdfToolGroup
import com.example.ui.screens.pdftools.PdfToolType
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxSpacing
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.ManropeFontFamily
import com.example.ui.theme.NewsreaderFontFamily
import com.example.ui.theme.PdfToolBarPalette
import com.example.ui.theme.formatDocumentText
import com.example.ui.theme.liquidGlass
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/** Slim floating glass bar height and margins used across document viewers. */
internal val PdfTopBarHeight: Dp = 54.dp
internal val PdfTopBarTopMargin: Dp = 8.dp
internal val PdfTopBarSideMargin: Dp = 12.dp
internal val PdfTopBarCornerRadius: Dp = 27.dp
internal val PdfTopBarContentClearance: Dp = PdfTopBarTopMargin + PdfTopBarHeight + 8.dp // 70.dp

internal sealed interface PdfSearchState {
    data object Idle : PdfSearchState
    data class Searching(val currentPage: Int = 0, val totalPages: Int = 0) : PdfSearchState
    data class Matches(
        val pages: List<Int>,
        val activeIndex: Int,
        val isStillSearching: Boolean = false,
        val currentPage: Int = 0,
        val totalPages: Int = 0
    ) : PdfSearchState
    data class Empty(val message: String) : PdfSearchState
}

/**
 * Offline page-by-page PDF text search powered by PdfBox-Android with temp-file-only memory
 * so large PDFs stay safe on low-end phones. Emits matches incrementally as each page is scanned.
 */
internal object PdfSearchHelper {
    fun searchPagesFlow(
        context: Context,
        uriString: String,
        localFilePath: String?,
        query: String
    ): kotlinx.coroutines.flow.Flow<PdfSearchState> = kotlinx.coroutines.flow.flow {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) {
            emit(PdfSearchState.Idle)
            return@flow
        }

        emit(PdfSearchState.Searching())

        com.example.data.pdf.PdfToolsEngine.ensurePdfBoxInitialized(context)
        val tempDir = File(context.cacheDir, "pdf_search_tmp").apply { mkdirs() }
        val memSetting = MemoryUsageSetting.setupTempFileOnly().setTempDir(tempDir)
        var doc: PDDocument? = null
        var ownedCopy: File? = null
        try {
            val uri = Uri.parse(uriString)
            val directFile = when {
                !localFilePath.isNullOrBlank() -> File(localFilePath).takeIf { it.exists() && it.canRead() }
                uri.scheme.equals("file", ignoreCase = true) -> uri.path?.let { File(it) }?.takeIf { it.exists() && it.canRead() }
                else -> null
            }

            doc = if (directFile != null) {
                PDDocument.load(directFile, memSetting)
            } else {
                // Stream to a temporary seekable file first if content:// so PDFBox reads via RandomAccessFile
                // instead of buffering unbounded compressed streams in RAM
                val copy = File.createTempFile("jpx_search_", ".pdf", tempDir)
                ownedCopy = copy
                val input = context.contentResolver.openInputStream(uri)
                    ?: run {
                        emit(PdfSearchState.Empty("Couldn't read text from this PDF."))
                        return@flow
                    }
                input.use { src -> copy.outputStream().use { dst -> src.copyTo(dst, 32 * 1024) } }
                if (copy.length() == 0L) {
                    emit(PdfSearchState.Empty("This PDF file is empty."))
                    return@flow
                }
                PDDocument.load(copy, memSetting)
            }

            if (doc.isEncrypted) {
                emit(PdfSearchState.Empty("This PDF is locked."))
                return@flow
            }

            val total = doc.numberOfPages
            if (total <= 0) {
                emit(PdfSearchState.Empty("No pages found."))
                return@flow
            }

            val stripper = PDFTextStripper()
            val hits = ArrayList<Int>()
            var sawAnyText = false

            for (page in 1..total) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                stripper.startPage = page
                stripper.endPage = page
                val text = runCatching { stripper.getText(doc) }.getOrDefault("")
                if (!sawAnyText && text.any { !it.isWhitespace() }) {
                    sawAnyText = true
                }
                if (text.lowercase().contains(needle)) {
                    hits.add(page)
                    emit(
                        PdfSearchState.Matches(
                            pages = hits.toList(),
                            activeIndex = 0,
                            isStillSearching = page < total,
                            currentPage = page,
                            totalPages = total
                        )
                    )
                } else if (page % 10 == 0 || page == 1) {
                    if (hits.isNotEmpty()) {
                        emit(
                            PdfSearchState.Matches(
                                pages = hits.toList(),
                                activeIndex = 0,
                                isStillSearching = true,
                                currentPage = page,
                                totalPages = total
                            )
                        )
                    } else {
                        emit(PdfSearchState.Searching(currentPage = page, totalPages = total))
                    }
                }
            }

            when {
                hits.isNotEmpty() -> emit(
                    PdfSearchState.Matches(
                        pages = hits.toList(),
                        activeIndex = 0,
                        isStillSearching = false,
                        currentPage = total,
                        totalPages = total
                    )
                )
                !sawAnyText -> emit(PdfSearchState.Empty("Scanned PDF — no selectable text."))
                else -> emit(PdfSearchState.Empty("No matches found."))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: OutOfMemoryError) {
            emit(PdfSearchState.Empty("Low memory while searching this PDF."))
        } catch (_: Throwable) {
            emit(PdfSearchState.Empty("Couldn't search this PDF."))
        } finally {
            runCatching { doc?.close() }
            runCatching { ownedCopy?.delete() }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun searchPages(
        context: Context,
        uriString: String,
        localFilePath: String?,
        isTempFile: Boolean,
        query: String
    ): PdfSearchState = withContext(Dispatchers.IO) {
        var latest: PdfSearchState = PdfSearchState.Empty("No matches found.")
        searchPagesFlow(
            context = context,
            uriString = uriString,
            localFilePath = localFilePath,
            query = query
        ).collect { latest = it }
        latest
    }
}

/**
 * Slim floating iOS-style frosted glass top bar for the PDF viewer:
 * - ~52dp height, 16dp corner radius, 8dp side margin below status bar.
 * - Normal mode: Back button, middle-ellipsized tappable file name, 3-dot menu ONLY.
 * - Search mode: replaces content inside the SAME slim bar with input, prev/next, and close.
 */
@Composable
internal fun PdfFloatingTopBar(
    fileName: String,
    hazeState: HazeState,
    showSearchBar: Boolean,
    searchQuery: String,
    searchState: PdfSearchState,
    showMoreMenu: Boolean,
    isCurrentPageBookmarked: Boolean,
    currentPage: Int,
    isFavourite: Boolean,
    onBack: () -> Unit,
    onTitleClick: () -> Unit,
    onMoreMenuExpandedChange: (Boolean) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenAdjust: () -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleFavourite: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchPrev: () -> Unit,
    onSearchNext: () -> Unit,
    onCloseSearch: () -> Unit,
    onStartEditPdf: (() -> Unit)? = null,
    onOpenPdfTool: ((PdfToolType) -> Unit)? = null,
    onOpenAllPdfTools: (() -> Unit)? = null,
    isDecryptedLockedPdf: Boolean = false,
    searchPlaceholder: String = "Search in document…",
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    val focusRequester = remember { FocusRequester() }
    val formattedTitle = remember(fileName) { formatDocumentText(fileName) }

    LaunchedEffect(showSearchBar) {
        if (showSearchBar) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(
                top = PdfTopBarTopMargin,
                start = PdfTopBarSideMargin,
                end = PdfTopBarSideMargin
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val isDark = colors.isDark
        val barBgBrush = remember(isDark) { PdfToolBarPalette.backgroundBrush(isDark) }
        val barBorderBrush = remember(isDark) { PdfToolBarPalette.borderBrush(isDark) }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(PdfTopBarHeight)
                .shadow(
                    elevation = if (isDark) 10.dp else 8.dp,
                    shape = CircleShape,
                    ambientColor = colors.softShadow,
                    spotColor = colors.softShadow,
                    clip = false
                )
                .clip(CircleShape)
                .background(brush = barBgBrush, shape = CircleShape)
                .border(
                    width = if (isDark) 1.dp else 1.25.dp,
                    brush = barBorderBrush,
                    shape = CircleShape
                )
        ) {
            AnimatedContent(
                targetState = showSearchBar,
                transitionSpec = {
                    if (reducedMotion) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        fadeIn(tween(180, easing = FastOutSlowInEasing)) togetherWith
                            fadeOut(tween(140, easing = FastOutSlowInEasing))
                    }
                },
                label = "pdf_top_bar_mode"
            ) { isSearching ->
                if (!isSearching) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .semantics { contentDescription = "Back" }
                                .testTag("reader_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = null,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onTitleClick)
                                .padding(horizontal = 6.dp)
                                .semantics { contentDescription = "$fileName. Tap to view full file name" }
                                .testTag("reader_pdf_title"),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = formattedTitle,
                                style = JupitorxTextStyles.FileName,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.MiddleEllipsis
                            )
                        }

                        Box {
                            IconButton(
                                onClick = { onMoreMenuExpandedChange(true) },
                                modifier = Modifier
                                    .semantics { contentDescription = "More options" }
                                    .testTag("reader_more_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = null,
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }

                            DropdownMenu(
                                expanded = showMoreMenu,
                                onDismissRequest = { onMoreMenuExpandedChange(false) },
                                shape = RoundedCornerShape(20.dp),
                                containerColor = colors.card
                            ) {
                                if (onStartEditPdf != null) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Edit PDF",
                                                fontFamily = ManropeFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.accent
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.Edit,
                                                contentDescription = null,
                                                tint = colors.accent
                                            )
                                        },
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onMoreMenuExpandedChange(false)
                                            onStartEditPdf()
                                        },
                                        modifier = Modifier.testTag("reader_edit_pdf_button")
                                    )
                                }
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Search",
                                            fontFamily = ManropeFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textPrimary
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Search,
                                            contentDescription = null,
                                            tint = colors.textPrimary
                                        )
                                    },
                                    onClick = {
                                        onMoreMenuExpandedChange(false)
                                        onOpenSearch()
                                    },
                                    modifier = Modifier.testTag("reader_find_toggle")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (onStartEditPdf != null) "Reading settings" else "Edit / Adjust",
                                            fontFamily = ManropeFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textPrimary
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Tune,
                                            contentDescription = null,
                                            tint = colors.textPrimary
                                        )
                                    },
                                    onClick = {
                                        onMoreMenuExpandedChange(false)
                                        onOpenAdjust()
                                    },
                                    modifier = Modifier.testTag("reader_tools_button")
                                )
                                if (onOpenPdfTool != null) {
                                    HorizontalDivider(
                                        color = colors.divider,
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                    Text(
                                        text = "PDF TOOLS",
                                        fontFamily = ManropeFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.5.sp,
                                        letterSpacing = 0.8.sp,
                                        color = colors.textSecondary,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Sign",
                                                fontFamily = ManropeFontFamily,
                                                fontWeight = FontWeight.Medium,
                                                color = colors.textPrimary
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Draw,
                                                contentDescription = null,
                                                tint = colors.accent
                                            )
                                        },
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onMoreMenuExpandedChange(false)
                                            onOpenPdfTool(PdfToolType.SIGN)
                                        },
                                        modifier = Modifier.testTag("reader_menu_tool_sign")
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Watermark",
                                                fontFamily = ManropeFontFamily,
                                                fontWeight = FontWeight.Medium,
                                                color = colors.textPrimary
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.AutoFixHigh,
                                                contentDescription = null,
                                                tint = colors.accent
                                            )
                                        },
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onMoreMenuExpandedChange(false)
                                            onOpenPdfTool(PdfToolType.WATERMARK)
                                        },
                                        modifier = Modifier.testTag("reader_menu_tool_watermark")
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Compress",
                                                fontFamily = ManropeFontFamily,
                                                fontWeight = FontWeight.Medium,
                                                color = colors.textPrimary
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Compress,
                                                contentDescription = null,
                                                tint = colors.accent
                                            )
                                        },
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onMoreMenuExpandedChange(false)
                                            onOpenPdfTool(PdfToolType.COMPRESS)
                                        },
                                        modifier = Modifier.testTag("reader_menu_tool_compress")
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (isDecryptedLockedPdf) "Unlock permanently" else "Lock",
                                                fontFamily = ManropeFontFamily,
                                                fontWeight = FontWeight.Medium,
                                                color = colors.textPrimary
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (isDecryptedLockedPdf) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                                contentDescription = null,
                                                tint = colors.accent
                                            )
                                        },
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onMoreMenuExpandedChange(false)
                                            onOpenPdfTool(if (isDecryptedLockedPdf) PdfToolType.UNLOCK else PdfToolType.LOCK)
                                        },
                                        modifier = Modifier.testTag(if (isDecryptedLockedPdf) "reader_menu_tool_unlock" else "reader_menu_tool_lock")
                                    )
                                    if (onOpenAllPdfTools != null) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "All PDF tools…",
                                                    fontFamily = ManropeFontFamily,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.accent
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.GridView,
                                                    contentDescription = null,
                                                    tint = colors.accent
                                                )
                                            },
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onMoreMenuExpandedChange(false)
                                                onOpenAllPdfTools()
                                            },
                                            modifier = Modifier.testTag("reader_menu_all_pdf_tools")
                                        )
                                    }
                                }
                                HorizontalDivider(
                                    color = colors.divider,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (isCurrentPageBookmarked) {
                                                "Remove bookmark"
                                            } else {
                                                "Bookmark page $currentPage"
                                            },
                                            fontFamily = ManropeFontFamily,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.textPrimary
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (isCurrentPageBookmarked) {
                                                Icons.Rounded.Bookmark
                                            } else {
                                                Icons.Outlined.BookmarkBorder
                                            },
                                            contentDescription = null,
                                            tint = if (isCurrentPageBookmarked) colors.accent else colors.textPrimary
                                        )
                                    },
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onMoreMenuExpandedChange(false)
                                        onToggleBookmark()
                                    },
                                    modifier = Modifier.testTag("reader_bookmark_button")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (isFavourite) {
                                                "Remove favourite"
                                            } else {
                                                "Add to favourites"
                                            },
                                            fontFamily = ManropeFontFamily,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.textPrimary
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (isFavourite) {
                                                Icons.Rounded.Star
                                            } else {
                                                Icons.Outlined.StarBorder
                                            },
                                            contentDescription = null,
                                            tint = if (isFavourite) colors.amber else colors.textPrimary
                                        )
                                    },
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onMoreMenuExpandedChange(false)
                                        onToggleFavourite()
                                    },
                                    modifier = Modifier.testTag("reader_favourite_button")
                                )
                            }
                        }
                    }
                } else {
                    val hasMatches = searchState is PdfSearchState.Matches && searchState.pages.isNotEmpty()
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 14.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = searchPlaceholder,
                                    fontFamily = ManropeFontFamily,
                                    fontSize = 15.sp,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontFamily = ManropeFontFamily,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textPrimary
                                ),
                                cursorBrush = SolidColor(colors.accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { if (hasMatches) onSearchNext() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .testTag("reader_find_input")
                            )
                        }

                        when (searchState) {
                            is PdfSearchState.Searching -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                ) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = colors.accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    if (searchState.totalPages > 0) {
                                        Text(
                                            text = "${searchState.currentPage}/${searchState.totalPages}",
                                            fontFamily = ManropeFontFamily,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textSecondary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            is PdfSearchState.Matches -> {
                                Text(
                                    text = if (searchState.isStillSearching) {
                                        "${searchState.activeIndex + 1}/${searchState.pages.size}+"
                                    } else {
                                        "${searchState.activeIndex + 1}/${searchState.pages.size}"
                                    },
                                    fontFamily = ManropeFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }
                            is PdfSearchState.Empty -> {
                                Text(
                                    text = "0",
                                    fontFamily = ManropeFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }
                            PdfSearchState.Idle -> Unit
                        }

                        IconButton(
                            onClick = onSearchPrev,
                            enabled = hasMatches,
                            modifier = Modifier
                                .semantics { contentDescription = "Previous match" }
                                .testTag("reader_find_prev")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = null,
                                tint = if (hasMatches) colors.textPrimary else colors.textSecondary.copy(alpha = 0.35f),
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        IconButton(
                            onClick = onSearchNext,
                            enabled = hasMatches,
                            modifier = Modifier
                                .semantics { contentDescription = "Next match" }
                                .testTag("reader_find_next")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = if (hasMatches) colors.textPrimary else colors.textSecondary.copy(alpha = 0.35f),
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        IconButton(
                            onClick = onCloseSearch,
                            modifier = Modifier
                                .semantics { contentDescription = "Close search" }
                                .testTag("reader_find_close")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Concise status pill below the slim bar only for empty / scanned / locked PDF search notices
        val statusNotice = (searchState as? PdfSearchState.Empty)?.message
        AnimatedVisibility(
            visible = showSearchBar && searchQuery.isNotBlank() && statusNotice != null,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(140))
        ) {
            Surface(
                shape = CircleShape,
                color = PdfToolBarPalette.controlSurface(colors.isDark),
                border = BorderStroke(1.dp, PdfToolBarPalette.controlBorder(colors.isDark)),
                shadowElevation = 3.dp,
                modifier = Modifier.padding(top = 6.dp)
            ) {
                Text(
                    text = statusNotice.orEmpty(),
                    fontFamily = ManropeFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

/** Clean dialog showing the full PDF file name when the user taps the truncated title. */
@Composable
internal fun PdfFullNameDialog(
    fileName: String,
    onDismiss: () -> Unit
) {
    val colors = JupitorxTheme.colors
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = JupitorxRadius.CardShape,
            color = colors.card,
            border = BorderStroke(0.5.dp, colors.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .testTag("reader_full_name_dialog")
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "File name",
                    fontFamily = NewsreaderFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 18.sp,
                    color = colors.textSecondary
                )
                SelectionContainer {
                    Text(
                        text = fileName,
                        fontFamily = ManropeFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        lineHeight = 22.sp,
                        color = colors.textPrimary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("reader_full_name_dismiss")
                    ) {
                        Text(
                            text = "Done",
                            fontFamily = ManropeFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = colors.accent
                        )
                    }
                }
            }
        }
    }
}

/**
 * Smooth continuous right-edge fast scroll bar for PDF, text, and WebView documents:
 * - Tracks pixel-exact progress inside [listState] (or [externalScrollFraction] for WebView)
 *   so the thumb glides continuously with zero discrete page-jump stutter.
 * - While dragging, scrubs smoothly through page interiors and shows a frosted glass "3 / 12" bubble.
 * - Displays a subtle hairline track rail, expanding pill thumb with soft grip lines, and smooth fade/slide transitions.
 * - Automatically steps aside when zoomed in so panning near the right edge is uninterrupted.
 */
@Composable
internal fun PdfFastScrollBar(
    listState: LazyListState,
    currentPage: Int,
    totalPages: Int,
    topInset: Dp,
    bottomInset: Dp,
    hazeState: HazeState,
    isEnabled: Boolean,
    scrollActivityTrigger: Int = 0,
    externalScrollFraction: Float? = null,
    onJumpToFraction: ((Float) -> Unit)? = null,
    onJumpToPage: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (totalPages <= 1) return

    val colors = JupitorxTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var dragPage by remember { mutableIntStateOf(currentPage) }
    var isVisible by remember { mutableStateOf(false) }
    var hideTrigger by remember { mutableIntStateOf(0) }

    // Continuous fractional scroll progress computed from actual pixel offsets in LazyColumn
    val continuousListFraction by remember(totalPages, listState) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            val count = layoutInfo.totalItemsCount.takeIf { it > 0 } ?: totalPages
            if (visibleItems.isEmpty() || count <= 1) {
                ((currentPage - 1).toFloat() / (totalPages - 1).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            } else {
                val first = visibleItems.first()
                val spacing = layoutInfo.mainAxisItemSpacing.toFloat()
                val avgItemSpan = (visibleItems.map { it.size.toFloat() }.average().toFloat() + spacing)
                    .coerceAtLeast(1f)
                val viewportPx = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset -
                    layoutInfo.beforeContentPadding - layoutInfo.afterContentPadding)
                    .toFloat()
                    .coerceAtLeast(avgItemSpan * 0.5f)
                val estimatedTotalPx = avgItemSpan * count - spacing +
                    layoutInfo.beforeContentPadding + layoutInfo.afterContentPadding
                val maxScrollPx = (estimatedTotalPx - (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset))
                    .coerceAtLeast(1f)
                val currentScrollPx = (first.index * avgItemSpan) +
                    (layoutInfo.beforeContentPadding - first.offset).coerceAtLeast(0).toFloat()
                val raw = currentScrollPx / maxScrollPx
                // Pin cleanly to 1f when the very last item's bottom is visible inside viewport
                val last = visibleItems.last()
                if (last.index >= count - 1 && (last.offset + last.size) <= layoutInfo.viewportEndOffset + 4) {
                    1f
                } else if (first.index == 0 && first.offset >= layoutInfo.viewportStartOffset + layoutInfo.beforeContentPadding - 4) {
                    0f
                } else {
                    raw.coerceIn(0f, 1f)
                }
            }
        }
    }

    val rawFraction = when {
        isDragging -> dragFraction
        externalScrollFraction != null -> externalScrollFraction.coerceIn(0f, 1f)
        else -> continuousListFraction
    }

    // Gentle smoothing while scrolling programmatically/with momentum; 1:1 instant response while dragging
    val smoothFraction by animateFloatAsState(
        targetValue = rawFraction,
        animationSpec = if (isDragging || reducedMotion) {
            tween(durationMillis = 0)
        } else {
            tween(durationMillis = 70, easing = FastOutSlowInEasing)
        },
        label = "pdf_smooth_scroll_frac"
    )
    val displayFraction = if (isDragging) dragFraction else smoothFraction

    // Keep visible whenever scrolling or dragging (Compose LazyListState or external WebView scroll)
    LaunchedEffect(listState.isScrollInProgress, isDragging, externalScrollFraction, scrollActivityTrigger) {
        if (listState.isScrollInProgress || isDragging || scrollActivityTrigger > 0) {
            isVisible = true
            hideTrigger++
        }
    }

    // Wake briefly when jumping programmatically (e.g. search hit or resume page)
    LaunchedEffect(currentPage) {
        if (currentPage > 1) {
            isVisible = true
            hideTrigger++
        }
    }

    // Fade out 1.6s after scrolling/dragging stops
    LaunchedEffect(hideTrigger, isDragging, listState.isScrollInProgress) {
        if (!isDragging && !listState.isScrollInProgress && hideTrigger > 0) {
            kotlinx.coroutines.delay(1600L)
            isVisible = false
        }
    }

    val bubblePage = if (isDragging) dragPage else currentPage

    val thumbWidth by animateDpAsState(
        targetValue = if (isDragging) 8.dp else 4.5.dp,
        animationSpec = tween(if (reducedMotion) 0 else 150, easing = FastOutSlowInEasing),
        label = "pdf_scroll_thumb_w"
    )
    val thumbHeight by animateDpAsState(
        targetValue = if (isDragging) 58.dp else 44.dp,
        animationSpec = tween(if (reducedMotion) 0 else 150, easing = FastOutSlowInEasing),
        label = "pdf_scroll_thumb_h"
    )
    val railAlpha by animateFloatAsState(
        targetValue = if (isDragging) 0.22f else 0.08f,
        animationSpec = tween(if (reducedMotion) 0 else 160),
        label = "pdf_scroll_rail_alpha"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .padding(top = topInset, bottom = bottomInset)
            .width(128.dp),
        contentAlignment = Alignment.TopEnd
    ) {
        val trackHeightPx = with(density) { maxHeight.toPx() }
        val thumbHeightPx = with(density) { thumbHeight.toPx() }
        val usableTrackPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val thumbOffsetY = (usableTrackPx * displayFraction).roundToInt()

        val jumpToFraction: (Float) -> Unit = { rawFrac ->
            val clamped = rawFrac.coerceIn(0f, 1f)
            dragFraction = clamped
            val nextPage = (1 + (clamped * (totalPages - 1)).roundToInt()).coerceIn(1, totalPages)
            if (nextPage != dragPage) {
                dragPage = nextPage
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            when {
                onJumpToFraction != null -> {
                    onJumpToFraction(clamped)
                }
                onJumpToPage != null -> {
                    onJumpToPage(nextPage)
                }
                else -> {
                    scope.launch {
                        val layoutInfo = listState.layoutInfo
                        val visibleItems = layoutInfo.visibleItemsInfo
                        val count = layoutInfo.totalItemsCount.takeIf { it > 0 } ?: totalPages
                        if (visibleItems.isNotEmpty() && count > 1) {
                            val spacing = layoutInfo.mainAxisItemSpacing.toFloat()
                            val avgItemSpan = (visibleItems.map { it.size.toFloat() }.average().toFloat() + spacing)
                                .coerceAtLeast(1f)
                            val estimatedTotalPx = (avgItemSpan * count - spacing)
                                .coerceAtLeast(avgItemSpan)
                            val viewportSpan = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset)
                                .toFloat()
                                .coerceAtLeast(1f)
                            val maxScrollPx = (estimatedTotalPx - viewportSpan).coerceAtLeast(0f)
                            val targetScrollPx = (clamped * maxScrollPx).coerceIn(0f, maxScrollPx)
                            val targetIndex = (targetScrollPx / avgItemSpan).toInt().coerceIn(0, count - 1)
                            val offsetInItem = (targetScrollPx - targetIndex * avgItemSpan).roundToInt().coerceAtLeast(0)
                            runCatching { listState.scrollToItem(targetIndex, offsetInItem) }
                        } else {
                            runCatching { listState.scrollToItem(nextPage - 1) }
                        }
                    }
                }
            }
        }

        // Right-edge touch strip (only captures vertical drags when not zoomed in;
        // taps jump smoothly when the handle is visible so hidden edges still toggle the top bar)
        if (isEnabled) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .fillMaxHeight()
                    .width(40.dp)
                    .pointerInput(totalPages, usableTrackPx, thumbHeightPx, onJumpToFraction, onJumpToPage) {
                        detectVerticalDragGestures(
                            onDragStart = { offset ->
                                isDragging = true
                                isVisible = true
                                val frac = (offset.y - thumbHeightPx / 2f) / usableTrackPx
                                jumpToFraction(frac)
                            },
                            onVerticalDrag = { change, _ ->
                                change.consume()
                                val frac = (change.position.y - thumbHeightPx / 2f) / usableTrackPx
                                jumpToFraction(frac)
                            },
                            onDragEnd = {
                                isDragging = false
                                hideTrigger++
                            },
                            onDragCancel = {
                                isDragging = false
                                hideTrigger++
                            }
                        )
                    }
                    .then(
                        if (isVisible) {
                            Modifier.pointerInput(totalPages, usableTrackPx, thumbHeightPx, onJumpToFraction, onJumpToPage) {
                                detectTapGestures(
                                    onTap = { offset ->
                                        isVisible = true
                                        val frac = (offset.y - thumbHeightPx / 2f) / usableTrackPx
                                        jumpToFraction(frac)
                                        hideTrigger++
                                    }
                                )
                            }
                        } else {
                            Modifier
                        }
                    )
                    .testTag("pdf_fast_scrollbar")
            )
        }

        // Visual track + smooth pill handle + floating "3 / 12" glass bubble
        AnimatedVisibility(
            visible = isVisible && isEnabled,
            enter = fadeIn(tween(if (reducedMotion) 0 else 150, easing = FastOutSlowInEasing)) +
                slideInHorizontally(tween(if (reducedMotion) 0 else 180, easing = FastOutSlowInEasing)) { it / 4 },
            exit = fadeOut(tween(if (reducedMotion) 0 else 280, easing = FastOutSlowInEasing)) +
                slideOutHorizontally(tween(if (reducedMotion) 0 else 240, easing = FastOutSlowInEasing)) { it / 4 },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Subtle hairline track rail behind the thumb
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 6.dp)
                        .width(2.dp)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(colors.textPrimary.copy(alpha = railAlpha))
                )

                // Smooth gliding handle pill on the right edge
                Surface(
                    shape = CircleShape,
                    color = if (isDragging) colors.accent else colors.textPrimary.copy(alpha = 0.46f),
                    shadowElevation = if (isDragging) 4.dp else 0.dp,
                    border = if (isDragging) {
                        BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
                    } else {
                        null
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset { IntOffset(x = 0, y = thumbOffsetY) }
                        .padding(end = 4.dp)
                        .width(thumbWidth)
                        .height(thumbHeight)
                ) {
                    if (isDragging) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            repeat(3) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(1.5.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.7f))
                                )
                            }
                        }
                    }
                }

                // Frosted glass "3 / 12" bubble — visible while dragging
                AnimatedVisibility(
                    visible = isDragging,
                    enter = fadeIn(tween(if (reducedMotion) 0 else 110)),
                    exit = fadeOut(tween(if (reducedMotion) 0 else 190)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset {
                            val bubbleHalf = with(density) { 18.dp.roundToPx() }
                            val centerY = thumbOffsetY + (thumbHeightPx / 2f).roundToInt() - bubbleHalf
                            val maxBubbleY = (trackHeightPx - bubbleHalf * 2f).roundToInt().coerceAtLeast(0)
                            IntOffset(
                                x = -with(density) { 22.dp.roundToPx() },
                                y = centerY.coerceIn(0, maxBubbleY)
                            )
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .liquidGlass(
                                hazeState = hazeState,
                                shape = CircleShape,
                                shadowElevation = 4.dp,
                                tintAlpha = 0.48f,
                                blurRadius = 8.dp
                            )
                            .padding(horizontal = 13.dp, vertical = 7.dp)
                            .testTag("pdf_scroll_bubble")
                    ) {
                        Text(
                            text = "$bubblePage / $totalPages",
                            fontFamily = ManropeFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = colors.textPrimary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Clean modal sheet listing all offline PDF tools for the currently open PDF.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PdfViewerToolsSheet(
    fileName: String,
    isDecryptedLockedPdf: Boolean,
    onSelectTool: (PdfToolType) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = JupitorxTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current

    val orderedTools = remember(isDecryptedLockedPdf) {
        buildList {
            add(PdfToolType.SIGN)
            add(PdfToolType.WATERMARK)
            add(PdfToolType.COMPRESS)
            if (isDecryptedLockedPdf) {
                add(PdfToolType.UNLOCK)
                add(PdfToolType.LOCK)
            } else {
                add(PdfToolType.LOCK)
                add(PdfToolType.UNLOCK)
            }
            add(PdfToolType.SPLIT)
            add(PdfToolType.EDIT_PAGES)
            add(PdfToolType.MERGE)
            add(PdfToolType.PDF_TO_IMAGES)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = JupitorxRadius.SheetTopShape,
        containerColor = PdfToolBarPalette.sheetSurface(colors.isDark)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = JupitorxSpacing.ScreenMargin)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PDF tools",
                        style = JupitorxTextStyles.SectionTitle,
                        color = colors.textPrimary
                    )
                    Text(
                        text = fileName,
                        style = JupitorxTextStyles.FileDetail,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.semantics { contentDescription = "Close PDF tools" }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = colors.textSecondary
                    )
                }
            }

            orderedTools.chunked(2).forEach { rowTools ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowTools.forEach { tool ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = colors.card,
                            border = BorderStroke(0.5.dp, colors.cardBorder),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 76.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectTool(tool)
                                }
                                .testTag("viewer_sheet_tool_${tool.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.softAccent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = tool.icon,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isDecryptedLockedPdf && tool == PdfToolType.UNLOCK) "Unlock" else tool.title,
                                        fontFamily = ManropeFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = tool.subtitle,
                                        fontFamily = ManropeFontFamily,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        color = colors.textSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    if (rowTools.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

