package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.BookmarkEntity
import com.example.data.model.ReaderPaperMode
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxSpacing
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.ManropeFontFamily
import com.example.ui.theme.SubtleScrim
import com.example.ui.theme.liquidGlass
import dev.chrisbanes.haze.HazeState
import kotlin.math.roundToInt

/**
 * Floating Liquid Glass in-document search bar with match counter and prev/next navigation.
 */
@Composable
fun ReaderFindBar(
    query: String,
    activeMatch: Int,
    totalMatches: Int,
    statusNote: String?,
    hazeState: HazeState,
    onQueryChange: (String) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .liquidGlass(hazeState = hazeState, shape = JupitorxRadius.CardShape, shadowElevation = 8.dp)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("reader_find_bar")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = "Find in document…",
                        style = JupitorxTextStyles.FileDetail.copy(fontSize = 14.sp),
                        color = colors.textSecondary
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = ManropeFontFamily,
                        fontSize = 14.sp,
                        color = colors.textPrimary
                    ),
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onNext() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reader_find_input")
                )
            }
            if (query.isNotEmpty() && statusNote == null) {
                Text(
                    text = if (totalMatches > 0) "$activeMatch/$totalMatches" else "0",
                    fontFamily = ManropeFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (totalMatches > 0) colors.accent else colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }
            IconButton(
                onClick = onPrevious,
                enabled = totalMatches > 0,
                modifier = Modifier.semantics { contentDescription = "Previous match" }
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = null,
                    tint = if (totalMatches > 0) colors.textPrimary else colors.textSecondary.copy(alpha = 0.4f)
                )
            }
            IconButton(
                onClick = onNext,
                enabled = totalMatches > 0,
                modifier = Modifier.semantics { contentDescription = "Next match" }
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = if (totalMatches > 0) colors.textPrimary else colors.textSecondary.copy(alpha = 0.4f)
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .semantics { contentDescription = "Close find bar" }
                    .testTag("reader_find_close")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = null,
                    tint = colors.textPrimary
                )
            }
        }
        if (!statusNote.isNullOrBlank()) {
            Text(
                text = statusNote,
                fontFamily = ManropeFontFamily,
                fontSize = 11.sp,
                color = colors.textSecondary,
                modifier = Modifier.padding(start = 26.dp, bottom = 4.dp)
            )
        }
    }
}

/**
 * Jump-to-Page bottom sheet with tactile slider, validated page input, and saved bookmarks strip.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JumpToPageSheet(
    currentPage: Int,
    totalPages: Int,
    bookmarks: List<BookmarkEntity>,
    onJumpToPage: (Int) -> Unit,
    onAddBookmarkClick: () -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onDismiss: () -> Unit,
    hazeState: HazeState? = null
) {
    val colors = JupitorxTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sliderPage by remember(currentPage) { mutableFloatStateOf(currentPage.toFloat()) }
    var textValue by remember(currentPage) { mutableStateOf(currentPage.toString()) }
    var inputError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = JupitorxRadius.SheetTopShape,
        containerColor = Color.Transparent,
        contentColor = colors.textPrimary,
        dragHandle = null,
        scrimColor = SubtleScrim
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp)
                .liquidGlass(
                    hazeState = hazeState,
                    shape = JupitorxRadius.SheetFloatingShape,
                    shadowElevation = 10.dp,
                    tintAlpha = 0.55f,
                    blurRadius = 9.dp
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 38.dp, height = 5.dp)
                        .clip(CircleShape)
                        .background(colors.textSecondary.copy(alpha = 0.45f))
                )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Jump to page",
                    style = JupitorxTextStyles.SubSectionTitle,
                    color = colors.textPrimary
                )
                TextButton(
                    onClick = {
                        onDismiss()
                        onAddBookmarkClick()
                    },
                    modifier = Modifier.testTag("jump_sheet_add_bookmark")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Bookmark p.$currentPage", fontFamily = ManropeFontFamily, fontWeight = FontWeight.Bold)
                }
            }

            if (totalPages > 1) {
                Slider(
                    value = sliderPage.coerceIn(1f, totalPages.toFloat()),
                    onValueChange = {
                        sliderPage = it
                        textValue = it.roundToInt().toString()
                        inputError = null
                    },
                    valueRange = 1f..totalPages.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accent,
                        activeTrackColor = colors.accent
                    ),
                    modifier = Modifier.testTag("jump_page_slider")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = textValue,
                    onValueChange = { raw ->
                        textValue = raw.filter { it.isDigit() }
                        inputError = null
                    },
                    label = { Text("Page (1–$totalPages)") },
                    isError = inputError != null,
                    supportingText = inputError?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            val parsed = textValue.toIntOrNull()
                            if (parsed == null || parsed !in 1..totalPages) {
                                inputError = "Enter 1 to $totalPages"
                            } else {
                                onJumpToPage(parsed)
                                onDismiss()
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("jump_page_input")
                )
                JupitorxPrimaryButton(
                    text = "Go",
                    onClick = {
                        val parsed = textValue.toIntOrNull()
                        if (parsed == null || parsed !in 1..totalPages) {
                            inputError = "Enter 1 to $totalPages"
                        } else {
                            onJumpToPage(parsed)
                            onDismiss()
                        }
                    },
                    modifier = Modifier.testTag("jump_page_go_button")
                )
            }

            if (bookmarks.isNotEmpty()) {
                HorizontalDivider(color = colors.divider)
                Text(
                    text = "Bookmarks (${bookmarks.size})",
                    fontFamily = ManropeFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = colors.textSecondary
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    items(items = bookmarks, key = { it.id }) { bm ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.softAccent,
                            border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onJumpToPage(bm.pageNumber)
                                    onDismiss()
                                }
                                .testTag("bookmark_chip_${bm.pageNumber}")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bookmark,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = "Page ${bm.pageNumber}",
                                        fontFamily = ManropeFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = colors.textPrimary
                                    )
                                    if (bm.note.isNotBlank()) {
                                        Text(
                                            text = bm.note,
                                            fontFamily = ManropeFontFamily,
                                            fontSize = 11.sp,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onDeleteBookmark(bm.id) },
                                    modifier = Modifier.semantics { contentDescription = "Delete bookmark" }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(16.dp)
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
}

/**
 * Reading mode, typography, and keep-screen-on settings bottom sheet inside the reader.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderPreferencesSheet(
    paperMode: ReaderPaperMode,
    fontScale: Float,
    lineSpacing: Float,
    keepScreenOn: Boolean,
    showTypographyControls: Boolean,
    onPaperModeChange: (ReaderPaperMode) -> Unit,
    onFontScaleChange: (Float) -> Unit,
    onLineSpacingChange: (Float) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onPrint: () -> Unit,
    onOpenWithAnotherApp: () -> Unit,
    showExternalActions: Boolean,
    onDismiss: () -> Unit,
    onShare: (() -> Unit)? = null,
    hazeState: HazeState? = null
) {
    val colors = JupitorxTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = JupitorxRadius.SheetTopShape,
        containerColor = Color.Transparent,
        contentColor = colors.textPrimary,
        dragHandle = null,
        scrimColor = SubtleScrim
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp)
                .liquidGlass(
                    hazeState = hazeState,
                    shape = JupitorxRadius.SheetFloatingShape,
                    shadowElevation = 10.dp,
                    tintAlpha = 0.55f,
                    blurRadius = 9.dp
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 38.dp, height = 5.dp)
                        .clip(CircleShape)
                        .background(colors.textSecondary.copy(alpha = 0.45f))
                )
                Text(
                    text = "Reading tools",
                    style = JupitorxTextStyles.SubSectionTitle,
                    color = colors.textPrimary
                )

            // Paper / Reading Mode
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.LightMode, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Paper mode", style = JupitorxTextStyles.FileName, color = colors.textPrimary)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReaderPaperMode.entries.forEach { mode ->
                    val selected = mode == paperMode
                    val previewBg = when (mode) {
                        ReaderPaperMode.MATCH_APP -> colors.subtleChipSurface
                        ReaderPaperMode.LIGHT -> Color(0xFFF3F6FD)
                        ReaderPaperMode.SEPIA -> Color(0xFFF6EFE2)
                        ReaderPaperMode.DARK -> Color(0xFF121830)
                        ReaderPaperMode.OLED -> Color(0xFF000000)
                    }
                    val previewFg = when (mode) {
                        ReaderPaperMode.LIGHT -> Color(0xFF0C1636)
                        ReaderPaperMode.SEPIA -> Color(0xFF3B2F23)
                        ReaderPaperMode.DARK, ReaderPaperMode.OLED -> Color(0xFFEEF2FF)
                        ReaderPaperMode.MATCH_APP -> colors.textPrimary
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(JupitorxSpacing.MinTouchTarget)
                            .clickable { onPaperModeChange(mode) }
                            .testTag("paper_mode_${mode.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = previewBg,
                            border = BorderStroke(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) colors.accent else colors.cardBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(JupitorxSpacing.FilterPillHeight)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    fontFamily = ManropeFontFamily,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    color = previewFg
                                )
                            }
                        }
                    }
                }
            }

            if (showTypographyControls) {
                HorizontalDivider(color = colors.divider)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.FormatSize, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Text size", style = JupitorxTextStyles.FileName, color = colors.textPrimary)
                    }
                    Text(
                        text = "${(fontScale * 100).roundToInt()}%",
                        fontFamily = ManropeFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = colors.accent
                    )
                }
                Slider(
                    value = fontScale,
                    onValueChange = onFontScaleChange,
                    valueRange = 0.8f..1.4f,
                    colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Line spacing", style = JupitorxTextStyles.FileDetail, color = colors.textSecondary)
                    Text(
                        text = String.format("%.1f×", lineSpacing),
                        fontFamily = ManropeFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = colors.accent
                    )
                }
                Slider(
                    value = lineSpacing,
                    onValueChange = onLineSpacingChange,
                    valueRange = 1.25f..2.0f,
                    colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent)
                )
            }

            HorizontalDivider(color = colors.divider)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Keep screen on", style = JupitorxTextStyles.FileName, color = colors.textPrimary)
                    Text(
                        "Prevent display sleep while reading",
                        style = JupitorxTextStyles.FileDetail,
                        color = colors.textSecondary
                    )
                }
                val toggleHaptic = LocalHapticFeedback.current
                Switch(
                    checked = keepScreenOn,
                    onCheckedChange = { enabled ->
                        toggleHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onKeepScreenOnChange(enabled)
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = colors.accent, checkedThumbColor = Color.White),
                    modifier = Modifier.testTag("reader_keep_screen_on_toggle")
                )
            }

            if (showExternalActions) {
                HorizontalDivider(color = colors.divider)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    JupitorxSecondaryButton(
                        text = "Print",
                        onClick = {
                            onDismiss()
                            onPrint()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reader_print_button")
                    )
                    JupitorxPrimaryButton(
                        text = "Open with…",
                        onClick = {
                            onDismiss()
                            onOpenWithAnotherApp()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reader_open_external_button")
                    )
                }
                if (onShare != null) {
                    JupitorxSecondaryButton(
                        text = "Share file",
                        onClick = {
                            onDismiss()
                            onShare()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reader_share_button")
                    )
                }
            }
        }
        }
    }
}

@Composable
fun BookmarkNoteDialog(
    pageNumber: Int,
    initialNote: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var note by remember { mutableStateOf(initialNote) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = JupitorxRadius.DialogShape,
        containerColor = JupitorxTheme.colors.card,
        title = { Text("Bookmark page $pageNumber", style = JupitorxTextStyles.SectionTitle, color = JupitorxTheme.colors.textPrimary) },
        text = {
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(120) },
                label = { Text("Optional note") },
                placeholder = { Text("e.g., Key formula or summary") },
                singleLine = true,
                shape = RoundedCornerShape(JupitorxRadius.Control),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bookmark_note_input")
            )
        },
        confirmButton = {
            JupitorxPrimaryButton(
                text = "Save",
                onClick = { onSave(note) },
                modifier = Modifier.testTag("bookmark_save_button")
            )
        },
        dismissButton = {
            JupitorxTextButton(text = "Cancel", onClick = onDismiss)
        }
    )
}
