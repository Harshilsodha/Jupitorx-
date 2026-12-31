package com.example.scanner.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scanner.api.PageAdjustment
import com.example.scanner.api.ScanFilterMode
import com.example.ui.theme.ManropeFontFamily
import kotlin.math.roundToInt

private val EditAccent = Color(0xFF38F2C6)
private val PanelSurface = Color(0xFF10172D)
private val PanelBorder = Color.White.copy(alpha = 0.12f)

fun ScanFilterMode.displayLabel(): String = when (this) {
    ScanFilterMode.ORIGINAL -> "Original"
    ScanFilterMode.CLEAN -> "Clean"
}

@Composable
fun FilterThumbnailStrip(
    selectedFilter: ScanFilterMode,
    thumbnails: Map<ScanFilterMode, Bitmap>,
    onSelectFilter: (ScanFilterMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val ordered = listOf(
        ScanFilterMode.ORIGINAL,
        ScanFilterMode.CLEAN
    )
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(ordered, key = { it.name }) { mode ->
            val isSelected = mode == selectedFilter
            val thumb = thumbnails[mode]
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(66.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectFilter(mode) }
                    .padding(vertical = 4.dp)
                    .testTag("scanner_filter_${mode.name.lowercase()}")
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 58.dp, height = 72.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1B2440))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) EditAccent else Color.White.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(10.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (thumb != null && !thumb.isRecycled) {
                        Image(
                            bitmap = thumb.asImageBitmap(),
                            contentDescription = mode.displayLabel(),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = mode.displayLabel().take(2),
                            fontFamily = ManropeFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = mode.displayLabel(),
                    fontFamily = ManropeFontFamily,
                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                    fontSize = 11.5.sp,
                    color = if (isSelected) EditAccent else Color.White.copy(alpha = 0.78f),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun AdjustmentSlidersPanel(
    adjustment: PageAdjustment,
    pageCount: Int,
    onBrightnessChange: (Float) -> Unit,
    onContrastChange: (Float) -> Unit,
    onRotateRight: () -> Unit,
    onReset: () -> Unit,
    onApplyToAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = PanelSurface,
        border = BorderStroke(1.dp, PanelBorder),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LabeledAdjustmentSlider(
                label = "Brightness",
                valueText = "${(adjustment.brightness * 100f).roundToInt()}",
                value = adjustment.brightness,
                valueRange = -0.6f..0.6f,
                onValueChange = onBrightnessChange,
                tag = "scanner_brightness_slider"
            )
            LabeledAdjustmentSlider(
                label = "Contrast",
                valueText = "${(adjustment.contrast * 100f).roundToInt()}%",
                value = adjustment.contrast,
                valueRange = 0.6f..1.6f,
                onValueChange = onContrastChange,
                tag = "scanner_contrast_slider"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SmallActionChip(
                    icon = Icons.Rounded.RotateRight,
                    label = "Rotate 90°",
                    onClick = onRotateRight,
                    tag = "scanner_adjust_rotate",
                    modifier = Modifier.weight(1f)
                )
                SmallActionChip(
                    icon = Icons.Rounded.Refresh,
                    label = "Reset",
                    onClick = onReset,
                    tag = "scanner_adjust_reset",
                    modifier = Modifier.weight(0.85f)
                )
                if (pageCount > 1) {
                    SmallActionChip(
                        icon = Icons.Rounded.DoneAll,
                        label = "Apply all",
                        accent = true,
                        onClick = onApplyToAll,
                        tag = "scanner_apply_all",
                        modifier = Modifier.weight(1.05f)
                    )
                }
            }
        }
    }
}

@Composable
private fun LabeledAdjustmentSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = label,
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            color = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.width(68.dp)
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = EditAccent,
                activeTrackColor = EditAccent,
                inactiveTrackColor = Color.White.copy(alpha = 0.18f)
            ),
            modifier = Modifier
                .weight(1f)
                .testTag(tag)
        )
        Text(
            text = valueText,
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.5.sp,
            color = EditAccent,
            modifier = Modifier.width(38.dp)
        )
    }
}

@Composable
private fun SmallActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false
) {
    Surface(
        shape = CircleShape,
        color = if (accent) EditAccent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, if (accent) EditAccent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.14f)),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (accent) EditAccent else Color.White,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                fontFamily = ManropeFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                color = if (accent) EditAccent else Color.White,
                maxLines = 1
            )
        }
    }
}
