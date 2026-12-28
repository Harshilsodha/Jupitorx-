package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.HistoryToggleOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DocumentEntity
import com.example.data.model.formatFileSize
import com.example.data.model.formatRelativeTime
import com.example.ui.theme.FilePdfColor
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentActionsSheet(
    document: DocumentEntity,
    onDismiss: () -> Unit,
    onToggleFavourite: () -> Unit,
    onRenameRequest: () -> Unit,
    onShare: () -> Unit,
    onDetailsRequest: () -> Unit,
    onRemoveFromRecents: () -> Unit,
    onDeleteRequest: () -> Unit,
    onAddToCollectionRequest: (() -> Unit)? = null
) {
    val colors = JupitorxTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = if (colors.isDark) Color(0xFF141B35) else Color.White.copy(alpha = 0.96f),
        contentColor = colors.textPrimary,
        scrimColor = Color(0xFF070B18).copy(alpha = 0.36f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 16.dp)
            ) {
                FileTypeIcon(type = document.documentType, width = 40.dp, height = 48.dp, cornerRadius = 10.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = document.displayName,
                        style = JupitorxTextStyles.FileName,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${document.documentType.displayName} · ${formatFileSize(document.sizeBytes)}",
                        style = JupitorxTextStyles.FileDetail,
                        color = colors.textSecondary
                    )
                }
            }

            HorizontalDivider(color = colors.divider)
            Spacer(modifier = Modifier.height(8.dp))

            val haptic = LocalHapticFeedback.current
            val reducedMotion = LocalReducedMotion.current
            var starPopped by remember { mutableStateOf(false) }
            val starScaleState = animateFloatAsState(
                targetValue = if (starPopped && !reducedMotion) 1.30f else 1f,
                animationSpec = Motion.bouncySpring(reducedMotion),
                label = "sheet_star_pop"
            )
            LaunchedEffect(starPopped) {
                if (starPopped) {
                    kotlinx.coroutines.delay(140)
                    onDismiss()
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleFavourite()
                        if (reducedMotion) onDismiss() else starPopped = true
                    }
                    .padding(vertical = 14.dp)
                    .testTag("sheet_action_favourite"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (document.isFavourite || starPopped) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                    contentDescription = null,
                    tint = if (document.isFavourite || starPopped) Color(0xFFF5A623) else colors.textPrimary,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            val s = starScaleState.value
                            scaleX = s
                            scaleY = s
                        }
                )
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = if (document.isFavourite) "Remove favourite" else "Favourite",
                    style = JupitorxTextStyles.FileName.copy(fontSize = 15.sp),
                    color = colors.textPrimary
                )
            }
            SheetActionRow(
                icon = Icons.Outlined.DriveFileRenameOutline,
                label = "Rename",
                testTag = "sheet_action_rename",
                onClick = {
                    onDismiss()
                    onRenameRequest()
                }
            )
            if (onAddToCollectionRequest != null) {
                SheetActionRow(
                    icon = Icons.Outlined.CreateNewFolder,
                    label = "Add to collection",
                    testTag = "sheet_action_collection",
                    onClick = {
                        onDismiss()
                        onAddToCollectionRequest()
                    }
                )
            }
            SheetActionRow(
                icon = Icons.Outlined.Share,
                label = "Share",
                testTag = "sheet_action_share",
                onClick = {
                    onDismiss()
                    onShare()
                }
            )
            SheetActionRow(
                icon = Icons.Outlined.Info,
                label = "Details",
                testTag = "sheet_action_details",
                onClick = {
                    onDismiss()
                    onDetailsRequest()
                }
            )
            if (document.isRecent) {
                SheetActionRow(
                    icon = Icons.Outlined.HistoryToggleOff,
                    label = "Remove from recents",
                    testTag = "sheet_action_remove_recent",
                    onClick = {
                        onRemoveFromRecents()
                        onDismiss()
                    }
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            HorizontalDivider(color = colors.divider)
            Spacer(modifier = Modifier.height(4.dp))

            SheetActionRow(
                icon = Icons.Outlined.Delete,
                label = "Delete",
                iconTint = FilePdfColor,
                labelColor = FilePdfColor,
                testTag = "sheet_action_delete",
                onClick = {
                    onDismiss()
                    onDeleteRequest()
                }
            )
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit,
    iconTint: Color = JupitorxTheme.colors.textPrimary,
    labelColor: Color = JupitorxTheme.colors.textPrimary
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
            color = labelColor
        )
    }
}

@Composable
fun RenameDocumentDialog(
    document: DocumentEntity,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(document.id) { mutableStateOf(document.displayName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = JupitorxTheme.colors.card,
        title = {
            Text(
                text = "Rename document",
                style = JupitorxTextStyles.SectionTitle.copy(fontSize = 18.sp),
                color = JupitorxTheme.colors.textPrimary
            )
        },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_input")
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text.trim()) },
                enabled = text.isNotBlank(),
                modifier = Modifier.testTag("rename_confirm_button")
            ) {
                Text("Save")
            }
        }
    )
}

@Composable
fun DeleteConfirmDialog(
    document: DocumentEntity,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = JupitorxTheme.colors.card,
        title = {
            Text(
                text = "Delete document?",
                style = JupitorxTextStyles.SectionTitle.copy(fontSize = 18.sp),
                color = JupitorxTheme.colors.textPrimary
            )
        },
        text = {
            Text(
                text = "This removes \"${document.displayName}\" from Jupitorx. Your original device file stays untouched.",
                style = JupitorxTextStyles.FileDetail.copy(fontSize = 14.sp, lineHeight = 20.sp),
                color = JupitorxTheme.colors.textSecondary
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("delete_confirm_button")
            ) {
                Text("Delete", color = FilePdfColor)
            }
        }
    )
}

@Composable
fun DocumentDetailsDialog(
    document: DocumentEntity,
    onDismiss: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.getDefault()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = JupitorxTheme.colors.card,
        title = {
            Text(
                text = "Document details",
                style = JupitorxTextStyles.SectionTitle.copy(fontSize = 18.sp),
                color = JupitorxTheme.colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DetailRow("Name", document.displayName)
                DetailRow("Format", "${document.documentType.displayName} (${document.documentType.badgeLabel})")
                DetailRow("Size", formatFileSize(document.sizeBytes))
                if (document.totalPages > 1) {
                    DetailRow("Progress", "Page ${document.lastPage} of ${document.totalPages}")
                }
                DetailRow("Added", dateFormat.format(Date(document.dateAdded)))
                DetailRow("Last opened", formatRelativeTime(document.lastOpenedAt))
                if (!document.folderName.isNullOrBlank()) {
                    DetailRow("Folder", document.folderName)
                }
                if (document.isSample) {
                    DetailRow("Origin", "Built-in Sample preview")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = JupitorxTheme.colors.textSecondary
        )
        Text(
            text = value,
            fontFamily = InterFontFamily,
            fontSize = 14.sp,
            color = JupitorxTheme.colors.textPrimary
        )
    }
}
