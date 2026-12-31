package com.example.scanner.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scanner.export.ScanExportFormat
import com.example.scanner.export.ScanSizePreset
import com.example.ui.theme.ManropeFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SheetBg = Color(0xFF0E1429)
private val SheetBorder = Color.White.copy(alpha = 0.14f)
private val SheetAccent = Color(0xFF38F2C6)

@Composable
fun ScannerExportSheet(
    pageCount: Int,
    lowStorageWarning: Boolean,
    isExporting: Boolean,
    exportCurrentPage: Int,
    exportTotalPages: Int,
    onExport: (
        fileName: String,
        format: ScanExportFormat,
        preset: ScanSizePreset,
        exportAllJpg: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val defaultName = remember {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        "Scan_$stamp"
    }
    var fileName by remember { mutableStateOf(defaultName) }
    var format by remember { mutableStateOf(ScanExportFormat.PDF) }
    var preset by remember { mutableStateOf(ScanSizePreset.BALANCED) }
    var exportAllJpg by remember { mutableStateOf(true) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(enabled = !isExporting, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            color = SheetBg,
            border = BorderStroke(1.dp, SheetBorder),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = false, onClick = {})
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Export Scan",
                            fontFamily = ManropeFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp,
                            color = Color.White
                        )
                        Text(
                            text = "$pageCount ${if (pageCount == 1) "page" else "pages"} · Saved offline in Jupitorx",
                            fontFamily = ManropeFontFamily,
                            fontSize = 12.5.sp,
                            color = Color.White.copy(alpha = 0.65f)
                        )
                    }
                    IconButton(
                        enabled = !isExporting,
                        onClick = onDismiss,
                        modifier = Modifier.testTag("scanner_export_close")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close export", tint = Color.White)
                    }
                }

                if (lowStorageWarning) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFBBF24).copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = Color(0xFFFBBF24),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Low device storage. Choose Under 200 KB or free up space.",
                                fontFamily = ManropeFontFamily,
                                fontSize = 12.sp,
                                color = Color(0xFFFDE68A)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = fileName,
                    onValueChange = { if (it.length <= 48) fileName = it },
                    enabled = !isExporting,
                    singleLine = true,
                    label = { Text("File name", fontFamily = ManropeFontFamily) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SheetAccent,
                        unfocusedBorderColor = SheetBorder,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = SheetAccent,
                        unfocusedLabelColor = Color.White.copy(alpha = 0.6f),
                        cursorColor = SheetAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scanner_export_filename")
                )

                // Format toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FormatChoiceChip(
                        icon = Icons.Rounded.PictureAsPdf,
                        label = "PDF",
                        selected = format == ScanExportFormat.PDF,
                        enabled = !isExporting,
                        onClick = { format = ScanExportFormat.PDF },
                        tag = "scanner_export_format_pdf",
                        modifier = Modifier.weight(1f)
                    )
                    FormatChoiceChip(
                        icon = Icons.Rounded.Image,
                        label = "JPG",
                        selected = format == ScanExportFormat.JPG,
                        enabled = !isExporting,
                        onClick = { format = ScanExportFormat.JPG },
                        tag = "scanner_export_format_jpg",
                        modifier = Modifier.weight(1f)
                    )
                }

                if (format == ScanExportFormat.JPG && pageCount > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PresetMiniChip(
                            label = "All $pageCount pages",
                            subtitle = "Separate JPGs",
                            selected = exportAllJpg,
                            enabled = !isExporting,
                            onClick = { exportAllJpg = true },
                            tag = "scanner_export_jpg_all",
                            modifier = Modifier.weight(1f)
                        )
                        PresetMiniChip(
                            label = "Selected page",
                            subtitle = "Single JPG",
                            selected = !exportAllJpg,
                            enabled = !isExporting,
                            onClick = { exportAllJpg = false },
                            tag = "scanner_export_jpg_one",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Size presets
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Size preset",
                        fontFamily = ManropeFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ScanSizePreset.entries.forEach { option ->
                            PresetMiniChip(
                                label = option.label,
                                subtitle = option.subtitle,
                                selected = preset == option,
                                enabled = !isExporting,
                                onClick = { preset = option },
                                tag = "scanner_preset_${option.name.lowercase()}",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (isExporting) {
                    val progress = if (exportTotalPages > 0) {
                        (exportCurrentPage.toFloat() / exportTotalPages.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { progress },
                            color = SheetAccent,
                            trackColor = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                        Text(
                            text = "Processing page $exportCurrentPage / $exportTotalPages…",
                            fontFamily = ManropeFontFamily,
                            fontSize = 12.sp,
                            color = SheetAccent
                        )
                    }
                }

                Button(
                    enabled = !isExporting && pageCount > 0,
                    onClick = { onExport(fileName, format, preset, exportAllJpg) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SheetAccent,
                        contentColor = Color(0xFF07131A)
                    ),
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("scanner_export_confirm_button")
                ) {
                    Text(
                        text = when {
                            isExporting -> "Saving…"
                            format == ScanExportFormat.PDF -> "Save & Open PDF"
                            exportAllJpg && pageCount > 1 -> "Save $pageCount JPGs"
                            else -> "Save JPG"
                        },
                        fontFamily = ManropeFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun FormatChoiceChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) SheetAccent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, if (selected) SheetAccent else SheetBorder),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) SheetAccent else Color.White,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontFamily = ManropeFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = if (selected) SheetAccent else Color.White
            )
        }
    }
}

@Composable
private fun PresetMiniChip(
    label: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) SheetAccent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, if (selected) SheetAccent else SheetBorder),
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                fontFamily = ManropeFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                color = if (selected) SheetAccent else Color.White,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontFamily = ManropeFontFamily,
                fontSize = 9.5.sp,
                color = Color.White.copy(alpha = 0.62f),
                maxLines = 1
            )
        }
    }
}
