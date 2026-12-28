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
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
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
            .liquidGlass(hazeState = hazeState, shape = RoundedCornerShape(22.dp), shadowElevation = 8.dp)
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
                        fontFamily = InterFontFamily,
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
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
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
                fontFamily = InterFontFamily,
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
    onDismiss: () -> Unit
) {
    val colors = JupitorxTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sliderPage by remember(currentPage) { mutableFloatStateOf(currentPage.toFloat()) }
    var textValue by remember(currentPage) { mutableStateOf(currentPage.toString()) }
    var inputError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = if (colors.isDark) Color(0xFF141B35) else Color.White,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Jump to page",
                    style = JupitorxTextStyles.SectionTitle.copy(fontSize = 18.sp),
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
                    Text("Bookmark p.$currentPage", fontFamily = InterFontFamily, fontWeight = FontWeight.Medium)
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
                Button(
                    onClick = {
                        val parsed = textValue.toIntOrNull()
                        if (parsed == null || parsed !in 1..totalPages) {
                            inputError = "Enter 1 to $totalPages"
                        } else {
                            onJumpToPage(parsed)
                            onDismiss()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("jump_page_go_button")
                ) {
                    Text("Go", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold)
                }
            }

            if (bookmarks.isNotEmpty()) {
                HorizontalDivider(color = colors.divider)
                Text(
                    text = "Bookmarks (${bookmarks.size})",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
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
                            color = colors.accent.copy(alpha = if (colors.isDark) 0.18f else 0.10f),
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
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        color = colors.textPrimary
                                    )
                                    if (bm.note.isNotBlank()) {
                                        Text(
                                            text = bm.note,
                                            fontFamily = InterFontFamily,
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
    onShare: (() -> Unit)? = null
) {
    val colors = JupitorxTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = if (colors.isDark) Color(0xFF141B35) else Color.White,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Reading tools",
                style = JupitorxTextStyles.SectionTitle.copy(fontSize = 18.sp),
                color = colors.textPrimary
            )

            // Paper / Reading Mode
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.LightMode, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Paper mode", style = JupitorxTextStyles.FileName, color = colors.textPrimary)
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ReaderPaperMode.entries) { mode ->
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
                    Surface(
                        shape = CircleShape,
                        color = previewBg,
                        border = BorderStroke(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) colors.accent else colors.cardBorder
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .clip(CircleShape)
                            .clickable { onPaperModeChange(mode) }
                            .testTag("paper_mode_${mode.name.lowercase()}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                fontFamily = InterFontFamily,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                fontSize = 13.sp,
                                color = previewFg
                            )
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
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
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
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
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
                Switch(
                    checked = keepScreenOn,
                    onCheckedChange = onKeepScreenOnChange,
                    colors = SwitchDefaults.colors(checkedTrackColor = colors.accent, checkedThumbColor = Color.White),
                    modifier = Modifier.testTag("reader_keep_screen_on_toggle")
                )
            }

            if (showExternalActions) {
                HorizontalDivider(color = colors.divider)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            onDismiss()
                            onPrint()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.subtleChipSurface,
                            contentColor = colors.textPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("reader_print_button")
                    ) {
                        Text("Print", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            onDismiss()
                            onOpenWithAnotherApp()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("reader_open_external_button")
                    ) {
                        Text("Open with…", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (onShare != null) {
                    Button(
                        onClick = {
                            onDismiss()
                            onShare()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.subtleChipSurface,
                            contentColor = colors.textPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("reader_share_button")
                    ) {
                        Text("Share file", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold)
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
        shape = RoundedCornerShape(24.dp),
        title = { Text("Bookmark page $pageNumber", style = JupitorxTextStyles.SectionTitle) },
        text = {
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(120) },
                label = { Text("Optional note") },
                placeholder = { Text("e.g., Key formula or summary") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bookmark_note_input")
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(note) },
                modifier = Modifier.testTag("bookmark_save_button")
            ) {
                Text("Save", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", fontFamily = InterFontFamily)
            }
        }
    )
}
