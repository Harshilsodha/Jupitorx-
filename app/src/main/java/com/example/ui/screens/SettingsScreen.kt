package com.example.ui.screens

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import kotlinx.coroutines.CancellationException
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.GlassMode
import com.example.data.model.ThemeMode
import com.example.data.model.formatFileSize
import com.example.data.saf.SafHelper
import com.example.ui.components.JupitorxMotion
import com.example.ui.components.pressScale
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme

@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    skyAnimationEnabled: Boolean,
    glassMode: GlassMode,
    totalDocuments: Int,
    folderCount: Int,
    hasSamples: Boolean,
    storageStats: SafHelper.StorageUsageStats = SafHelper.StorageUsageStats(0L, 0, 0L),
    onThemeModeChange: (ThemeMode) -> Unit,
    onSkyAnimationChange: (Boolean) -> Unit,
    onGlassModeChange: (GlassMode) -> Unit,
    onClearTempCache: () -> Unit = {},
    onCleanOrphanedCopies: () -> Unit = {},
    onRestoreSamples: () -> Unit,
    onRemoveSamples: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    val reducedMotion = com.example.ui.components.LocalReducedMotion.current
    var backProgress by remember { mutableFloatStateOf(0f) }
    var showRemoveSamplesDialog by remember { androidx.compose.runtime.mutableStateOf(false) }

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
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .semantics { contentDescription = "Back" }
                    .testTag("settings_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    tint = colors.textPrimary
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "Settings",
                style = JupitorxTextStyles.AppName.copy(fontSize = 26.sp),
                color = colors.textPrimary
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Appearance group
            item {
                SettingsGroupLabel("Appearance")
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        // Theme picker
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SettingsIconBadge(Icons.Outlined.Palette)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Theme",
                                    style = JupitorxTextStyles.FileName,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "Follow device setting or choose light / dark",
                                    style = JupitorxTextStyles.FileDetail,
                                    color = colors.textSecondary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        SegmentedOptionRow(
                            options = ThemeMode.entries.map { it.label },
                            selectedIndex = themeMode.ordinal,
                            testTagPrefix = "theme_option_",
                            onSelect = { idx -> onThemeModeChange(ThemeMode.entries[idx]) }
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = colors.divider)
                        Spacer(modifier = Modifier.height(16.dp))

                        // Sky animation toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val skyBadgeScale = animateFloatAsState(
                                    targetValue = if (skyAnimationEnabled) 1.06f else 0.94f,
                                    animationSpec = JupitorxMotion.bouncySpring(),
                                    label = "sky_badge_scale"
                                )
                                val skyBadgeRotate = animateFloatAsState(
                                    targetValue = if (skyAnimationEnabled) 0f else -14f,
                                    animationSpec = JupitorxMotion.bouncySpring(),
                                    label = "sky_badge_rot"
                                )
                                Box(
                                    modifier = Modifier.graphicsLayer {
                                        val s = skyBadgeScale.value
                                        scaleX = s
                                        scaleY = s
                                        rotationZ = skyBadgeRotate.value
                                    }
                                ) {
                                    SettingsIconBadge(Icons.Outlined.AutoAwesome)
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Jupiter orbit animation",
                                        style = JupitorxTextStyles.FileName,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "Rotating Jupiter with orbiting document icons",
                                        style = JupitorxTextStyles.FileDetail,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = skyAnimationEnabled,
                                onCheckedChange = onSkyAnimationChange,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = colors.accent,
                                    checkedThumbColor = Color.White
                                ),
                                modifier = Modifier.testTag("settings_sky_toggle")
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = colors.divider)
                        Spacer(modifier = Modifier.height(16.dp))

                        // Glass mode selector (Frosted vs Clear)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SettingsIconBadge(Icons.Outlined.BlurOn)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Glass surface",
                                    style = JupitorxTextStyles.FileName,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "Applies to floating bars and glass controls",
                                    style = JupitorxTextStyles.FileDetail,
                                    color = colors.textSecondary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        SegmentedOptionRow(
                            options = GlassMode.entries.map { it.label },
                            selectedIndex = glassMode.ordinal,
                            testTagPrefix = "glass_option_",
                            onSelect = { idx -> onGlassModeChange(GlassMode.entries[idx]) }
                        )
                    }
                }
            }

            // Library group
            item {
                SettingsGroupLabel("Library")
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Documents indexed",
                                style = JupitorxTextStyles.FileName,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "$totalDocuments",
                                style = JupitorxTextStyles.FileName,
                                color = colors.accent
                            )
                        }
                        HorizontalDivider(color = colors.divider, modifier = Modifier.padding(horizontal = 16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Added folders",
                                style = JupitorxTextStyles.FileName,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "$folderCount",
                                style = JupitorxTextStyles.FileName,
                                color = colors.accent
                            )
                        }
                        HorizontalDivider(color = colors.divider, modifier = Modifier.padding(horizontal = 16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (hasSamples) {
                                        showRemoveSamplesDialog = true
                                    } else {
                                        onRestoreSamples()
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("settings_samples_action"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (hasSamples) Icons.Outlined.DeleteSweep else Icons.Outlined.Restore,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = if (hasSamples) "Remove sample documents" else "Restore sample documents",
                                style = JupitorxTextStyles.FileName,
                                color = colors.accent
                            )
                        }
                    }
                }
            }

            // Storage & Offline Copies group
            item {
                SettingsGroupLabel("Storage & offline copies")
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SettingsIconBadge(Icons.Outlined.Storage)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Offline private copies",
                                        style = JupitorxTextStyles.FileName,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "${storageStats.privateCopiesCount} file${if (storageStats.privateCopiesCount == 1) "" else "s"} saved for reliable offline access",
                                        style = JupitorxTextStyles.FileDetail,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                            Text(
                                text = formatFileSize(storageStats.privateCopiesBytes),
                                style = JupitorxTextStyles.FileName,
                                color = colors.accent
                            )
                        }
                        HorizontalDivider(color = colors.divider, modifier = Modifier.padding(horizontal = 16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Temporary viewer cache",
                                    style = JupitorxTextStyles.FileName,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "Staged office/PDF previews",
                                    style = JupitorxTextStyles.FileDetail,
                                    color = colors.textSecondary
                                )
                            }
                            Text(
                                text = formatFileSize(storageStats.tempCacheBytes),
                                style = JupitorxTextStyles.FileName,
                                color = colors.textSecondary
                            )
                        }
                        HorizontalDivider(color = colors.divider, modifier = Modifier.padding(horizontal = 16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onClearTempCache)
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("settings_clear_cache_button"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Clear temp cache",
                                style = JupitorxTextStyles.FileName,
                                color = colors.accent
                            )
                        }
                        HorizontalDivider(color = colors.divider, modifier = Modifier.padding(horizontal = 16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onCleanOrphanedCopies)
                                .padding(horizontal = 16.dp, vertical = 14.dp)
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

            // About & Privacy
            item {
                SettingsGroupLabel("About")
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        SettingsIconBadge(Icons.Outlined.CloudOff)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Jupitorx",
                                style = JupitorxTextStyles.FileName.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Every file, crystal clear. 100% offline with Storage Access Framework and local Room storage. No account, no ads, and no cloud uploads.",
                                style = JupitorxTextStyles.FileDetail.copy(lineHeight = 19.sp),
                                color = colors.textSecondary
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }

        if (showRemoveSamplesDialog) {
            AlertDialog(
                onDismissRequest = { showRemoveSamplesDialog = false },
                shape = RoundedCornerShape(24.dp),
                containerColor = colors.card,
                title = {
                    Text(
                        text = "Remove sample documents?",
                        style = JupitorxTextStyles.SectionTitle.copy(fontSize = 18.sp),
                        color = colors.textPrimary
                    )
                },
                text = {
                    Text(
                        text = "This removes the built-in preview documents from your library. You can restore them anytime from Settings.",
                        style = JupitorxTextStyles.FileDetail.copy(fontSize = 14.sp, lineHeight = 20.sp),
                        color = colors.textSecondary
                    )
                },
                dismissButton = {
                    TextButton(onClick = { showRemoveSamplesDialog = false }) {
                        Text("Cancel")
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showRemoveSamplesDialog = false
                            onRemoveSamples()
                        },
                        modifier = Modifier.testTag("settings_confirm_remove_samples")
                    ) {
                        Text("Remove", color = colors.accent)
                    }
                }
            )
        }
    }
}

@Composable
private fun SettingsGroupLabel(text: String) {
    Text(
        text = text,
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        letterSpacing = 0.2.sp,
        color = JupitorxTheme.colors.textSecondary,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun SettingsIconBadge(icon: ImageVector) {
    val colors = JupitorxTheme.colors
    Box(
        modifier = Modifier
            .size(38.dp)
            .background(
                color = colors.accent.copy(alpha = if (colors.isDark) 0.18f else 0.10f),
                shape = RoundedCornerShape(12.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(20.dp)
        )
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
                color = colors.subtleChipSurface,
                shape = CircleShape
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

        // Sliding pill thumb rendered in layout phase for zero-recomposition glide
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
                .clip(CircleShape)
                .background(colors.card)
        )

        Row(modifier = Modifier.fillMaxSize()) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val interactionSource = remember { MutableInteractionSource() }
                val labelColor by animateColorAsState(
                    targetValue = if (selected) colors.textPrimary else colors.textSecondary,
                    animationSpec = JupitorxMotion.fastSpring(),
                    label = "segment_label_$label"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pressScale(interactionSource, targetScale = 0.94f, enableHaptic = false)
                        .clip(CircleShape)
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
                        fontFamily = InterFontFamily,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = 13.sp,
                        color = labelColor
                    )
                }
            }
        }
    }
}
