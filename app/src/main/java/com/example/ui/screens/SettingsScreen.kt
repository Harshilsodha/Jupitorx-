package com.example.ui.screens

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ThemeMode
import com.example.data.model.formatFileSize
import com.example.data.saf.SafHelper
import com.example.ui.components.JupitorxCircleIconButton
import com.example.ui.components.JupitorxMotion
import com.example.ui.components.JupitorxScreenHeader
import com.example.ui.components.pressScale
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxSpacing
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.ManropeFontFamily
import com.example.ui.theme.NewsreaderFontFamily
import kotlinx.coroutines.CancellationException

@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    totalDocuments: Int,
    folderCount: Int,
    storageStats: SafHelper.StorageUsageStats = SafHelper.StorageUsageStats(0L, 0, 0L),
    onThemeModeChange: (ThemeMode) -> Unit,
    onClearTempCache: () -> Unit = {},
    onCleanOrphanedCopies: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    val context = LocalContext.current
    val reducedMotion = com.example.ui.components.LocalReducedMotion.current
    var backProgress by remember { mutableFloatStateOf(0f) }
    var showCleanConfirmDialog by remember { mutableStateOf(false) }
    val appVersion = remember(context) {
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
        }.getOrDefault("1.0")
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
            .navigationBarsPadding()
    ) {
        JupitorxScreenHeader(
            title = "Settings",
            leading = {
                JupitorxCircleIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_button")
                )
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = JupitorxSpacing.ScreenMargin, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Appearance group (Theme only)
            item {
                SettingsGroupLabel("Appearance")
                Spacer(modifier = Modifier.height(8.dp))
                SettingsCard {
                    Column(modifier = Modifier.padding(vertical = 14.dp)) {
                        Text(
                            text = "Theme",
                            style = JupitorxTextStyles.FileName,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Follow your phone, or pick one",
                            style = JupitorxTextStyles.FileDetail,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        SegmentedOptionRow(
                            options = ThemeMode.entries.map { it.label },
                            selectedIndex = themeMode.ordinal,
                            testTagPrefix = "theme_option_",
                            onSelect = { idx -> onThemeModeChange(ThemeMode.entries[idx]) }
                        )
                    }
                }
            }

            // Library group
            item {
                SettingsGroupLabel("Library")
                Spacer(modifier = Modifier.height(8.dp))
                SettingsCard {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Documents indexed",
                                style = JupitorxTextStyles.FileName.copy(fontWeight = FontWeight.Medium),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "$totalDocuments",
                                style = JupitorxTextStyles.FileName,
                                color = colors.textPrimary
                            )
                        }
                        HorizontalDivider(thickness = 1.dp, color = colors.divider)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Added folders",
                                style = JupitorxTextStyles.FileName.copy(fontWeight = FontWeight.Medium),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "$folderCount",
                                style = JupitorxTextStyles.FileName,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            }

            // Storage group with two-colour bar
            item {
                val totalStorage = (storageStats.privateCopiesBytes + storageStats.tempCacheBytes)
                val offlineFraction = if (totalStorage > 0L) {
                    (storageStats.privateCopiesBytes.toFloat() / totalStorage.toFloat()).coerceIn(0f, 1f)
                } else 0f
                val cacheFraction = if (totalStorage > 0L) {
                    (storageStats.tempCacheBytes.toFloat() / totalStorage.toFloat()).coerceIn(0f, 1f)
                } else 0f

                SettingsGroupLabel("Storage")
                Spacer(modifier = Modifier.height(8.dp))
                SettingsCard {
                    Column {
                        // Two-colour bar
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(colors.background),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (offlineFraction > 0.005f) {
                                    Box(
                                        modifier = Modifier
                                            .weight(offlineFraction)
                                            .fillMaxHeight()
                                            .background(colors.accent)
                                    )
                                }
                                if (cacheFraction > 0.005f) {
                                    Box(
                                        modifier = Modifier
                                            .weight(cacheFraction)
                                            .fillMaxHeight()
                                            .background(colors.amber)
                                    )
                                }
                                val remaining = (1f - offlineFraction - cacheFraction).coerceAtLeast(0f)
                                if (totalStorage == 0L || remaining > 0.005f) {
                                    Spacer(modifier = Modifier.weight(if (totalStorage == 0L) 1f else remaining))
                                }
                            }
                        }
                        HorizontalDivider(thickness = 1.dp, color = colors.divider)
                        // Offline copies
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(colors.accent)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Offline copies",
                                        style = JupitorxTextStyles.FileName,
                                        color = colors.textPrimary
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${storageStats.privateCopiesCount} file${if (storageStats.privateCopiesCount == 1) "" else "s"} saved for offline use",
                                    style = JupitorxTextStyles.FileDetail,
                                    color = colors.textSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = formatFileSize(storageStats.privateCopiesBytes),
                                style = JupitorxTextStyles.FileName,
                                color = colors.textPrimary
                            )
                        }
                        HorizontalDivider(thickness = 1.dp, color = colors.divider)
                        // Temporary cache
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(colors.amber)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Temporary cache",
                                        style = JupitorxTextStyles.FileName,
                                        color = colors.textPrimary
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Previews of Office and PDF files",
                                    style = JupitorxTextStyles.FileDetail,
                                    color = colors.textSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = formatFileSize(storageStats.tempCacheBytes),
                                style = JupitorxTextStyles.FileName,
                                color = colors.textPrimary
                            )
                        }
                        HorizontalDivider(thickness = 1.dp, color = colors.divider)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = JupitorxSpacing.MinTouchTarget)
                                .clickable(onClick = onClearTempCache)
                                .padding(vertical = 12.dp)
                                .testTag("settings_clear_cache_button"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Clear temporary cache",
                                style = JupitorxTextStyles.FileName,
                                color = colors.accent
                            )
                        }
                        HorizontalDivider(thickness = 1.dp, color = colors.divider)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = JupitorxSpacing.MinTouchTarget)
                                .clickable { showCleanConfirmDialog = true }
                                .padding(vertical = 12.dp)
                                .testTag("settings_clean_orphans_button"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Clean unused offline copies",
                                style = JupitorxTextStyles.FileName,
                                color = colors.accent
                            )
                        }
                    }
                }
            }

            // About group
            item {
                SettingsGroupLabel("About")
                Spacer(modifier = Modifier.height(8.dp))
                SettingsCard {
                    Column(modifier = Modifier.padding(vertical = 14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Jupitorx",
                                fontFamily = NewsreaderFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 22.sp,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Version $appVersion",
                                style = JupitorxTextStyles.FileDetail,
                                color = colors.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Every file, crystal clear. Works 100% offline, with no account, no ads and no cloud uploads.",
                            style = JupitorxTextStyles.FileDetail.copy(lineHeight = 18.sp),
                            color = colors.textSecondary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showCleanConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showCleanConfirmDialog = false },
            shape = JupitorxRadius.DialogShape,
            containerColor = colors.card,
            title = {
                Text(
                    text = "Clean unused offline copies?",
                    style = JupitorxTextStyles.SectionTitle.copy(fontSize = 19.sp),
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = "Jupitorx currently keeps ${storageStats.privateCopiesCount} saved offline cop${if (storageStats.privateCopiesCount == 1) "y" else "ies"} (${formatFileSize(storageStats.privateCopiesBytes)}). Only leftover copies that are no longer linked to your library will be removed. Your original files stay safe.",
                    style = JupitorxTextStyles.FileDetail.copy(lineHeight = 20.sp),
                    color = colors.textSecondary
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showCleanConfirmDialog = false },
                    modifier = Modifier.testTag("clean_copies_cancel_button")
                ) {
                    Text(
                        text = "Cancel",
                        style = JupitorxTextStyles.ButtonLabel,
                        color = colors.textSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCleanConfirmDialog = false
                        onCleanOrphanedCopies()
                    },
                    modifier = Modifier.testTag("clean_copies_confirm_button")
                ) {
                    Text(
                        text = "Clean",
                        style = JupitorxTextStyles.ButtonLabel,
                        color = colors.accent
                    )
                }
            }
        )
    }
}

@Composable
private fun SettingsGroupLabel(text: String) {
    Text(
        text = text,
        style = JupitorxTextStyles.SubSectionTitle,
        color = JupitorxTheme.colors.textPrimary,
        modifier = Modifier.padding(horizontal = 6.dp)
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    val colors = JupitorxTheme.colors
    Surface(
        shape = JupitorxRadius.CardShape,
        color = colors.card,
        border = if (colors.isDark) BorderStroke(0.5.dp, colors.cardBorder) else null,
        shadowElevation = if (colors.isDark) JupitorxSpacing.CardElevationDark else JupitorxSpacing.CardElevationLight
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun SegmentedOptionRow(
    options: List<String>,
    selectedIndex: Int,
    testTagPrefix: String,
    onSelect: (Int) -> Unit
) {
    val colors = JupitorxTheme.colors
    val haptic = LocalHapticFeedback.current
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(
                color = colors.background,
                shape = RoundedCornerShape(16.dp)
            )
            .padding(4.dp)
    ) {
        val count = options.size.coerceAtLeast(1)
        val slotWidth = maxWidth / count
        val thumbOffsetState = animateDpAsState(
            targetValue = slotWidth * selectedIndex.coerceIn(0, count - 1),
            animationSpec = JupitorxMotion.fastSpring(),
            label = "segment_thumb_offset"
        )

        Box(
            modifier = Modifier
                .fillMaxHeight()
                .layout { measurable, constraints ->
                    val slotPx = slotWidth.roundToPx().coerceAtLeast(1)
                    val offsetPx = thumbOffsetState.value.roundToPx()
                    val placeable = measurable.measure(
                        Constraints.fixed(width = slotPx, height = constraints.maxHeight)
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.placeRelative(x = offsetPx, y = 0)
                    }
                }
                .shadow(
                    elevation = if (colors.isDark) 0.dp else 2.dp,
                    shape = RoundedCornerShape(12.dp),
                    ambientColor = colors.softShadow,
                    spotColor = colors.softShadow
                )
                .clip(RoundedCornerShape(12.dp))
                .background(colors.card)
        )

        Row(modifier = Modifier.fillMaxSize()) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val interactionSource = remember { MutableInteractionSource() }
                val labelColor by animateColorAsState(
                    targetValue = if (selected) colors.accent else colors.textPrimary,
                    animationSpec = JupitorxMotion.fastSpring(),
                    label = "segment_label_$label"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pressScale(interactionSource, targetScale = 0.96f, enableHaptic = false)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null
                        ) {
                            if (!selected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(index)
                            }
                        }
                        .testTag("$testTagPrefix${label.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontFamily = ManropeFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = labelColor
                    )
                }
            }
        }
    }
}
