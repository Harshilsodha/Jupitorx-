package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.ManropeFontFamily
import com.example.ui.theme.SubtleScrim
import com.example.ui.theme.formatDocumentText
import com.example.ui.theme.liquidGlass
import dev.chrisbanes.haze.HazeState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentActionsSheet(
    document: DocumentEntity,
    hazeState: HazeState? = null,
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
    val reducedMotion = LocalReducedMotion.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val contentAlpha = animateFloatAsState(
        targetValue = if (entered || reducedMotion) 1f else 0f,
        animationSpec = Motion.fastSpring(reducedMotion),
        label = "doc_sheet_alpha"
    )
    val contentTy = animateFloatAsState(
        targetValue = if (entered || reducedMotion) 0f else 28f,
        animationSpec = Motion.sheetSpring(reducedMotion),
        label = "doc_sheet_ty"
    )

    val formattedName = remember(document.displayName) {
        formatDocumentText(document.displayName)
    }
    val metaText = remember(document.id, document.sizeBytes, document.lastOpenedAt, document.dateAdded) {
        val sizeStr = if (document.sizeBytes > 0L) formatFileSize(document.sizeBytes) else document.documentType.badgeLabel
        val timeStr = when {
            document.lastOpenedAt > 0L -> formatRelativeTime(document.lastOpenedAt)
            document.dateAdded > 0L -> formatRelativeTime(document.dateAdded)
            else -> document.documentType.displayName
        }
        "$sizeStr, $timeStr"
    }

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
                .graphicsLayer {
                    alpha = contentAlpha.value
                    translationY = contentTy.value
                }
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
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                // Pill grabber
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 12.dp)
                        .size(width = 38.dp, height = 5.dp)
                        .clip(CircleShape)
                        .background(colors.textSecondary.copy(alpha = 0.45f))
                )

                // File summary header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp)
                        .padding(bottom = 12.dp)
                ) {
                    DocumentThumbnail(
                        document = document,
                        width = 38.dp,
                        height = 48.dp,
                        cornerRadius = 7.dp
                    )
                    Spacer(modifier = Modifier.width(13.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = formattedName,
                            style = JupitorxTextStyles.FileName,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.MiddleEllipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = metaText,
                            style = JupitorxTextStyles.FileDetail,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = colors.divider)
                Spacer(modifier = Modifier.height(4.dp))

                val haptic = LocalHapticFeedback.current
                var starPopped by remember { mutableStateOf(false) }
                val starScaleState = animateFloatAsState(
                    targetValue = if (starPopped && !reducedMotion) 1.25f else 1f,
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
                        .height(50.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleFavourite()
                            if (reducedMotion) onDismiss() else starPopped = true
                        }
                        .padding(horizontal = 10.dp)
                        .testTag("sheet_action_favourite"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (document.isFavourite || starPopped) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                        contentDescription = null,
                        tint = if (document.isFavourite || starPopped) colors.amber else colors.textPrimary,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                val s = starScaleState.value
                                scaleX = s
                                scaleY = s
                            }
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Text(
                        text = if (document.isFavourite) "Remove favourite" else "Favourite",
                        style = JupitorxTextStyles.FileName,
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
                HorizontalDivider(thickness = 1.dp, color = colors.divider)
                Spacer(modifier = Modifier.height(4.dp))

                SheetActionRow(
                    icon = Icons.Outlined.Delete,
                    label = "Delete",
                    iconTint = colors.danger,
                    labelColor = colors.danger,
                    testTag = "sheet_action_delete",
                    onClick = {
                        onDismiss()
                        onDeleteRequest()
                    }
                )
            }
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
            .height(50.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            style = JupitorxTextStyles.FileName,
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
        shape = JupitorxRadius.DialogShape,
        containerColor = JupitorxTheme.colors.card,
        title = {
            Text(
                text = "Rename document",
                style = JupitorxTextStyles.SectionTitle.copy(fontSize = 19.sp),
                color = JupitorxTheme.colors.textPrimary
            )
        },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                shape = RoundedCornerShape(JupitorxRadius.Control),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_input")
            )
        },
        dismissButton = {
            JupitorxTextButton(text = "Cancel", onClick = onDismiss)
        },
        confirmButton = {
            JupitorxPrimaryButton(
                text = "Save",
                enabled = text.isNotBlank(),
                onClick = { onConfirm(text.trim()) },
                modifier = Modifier.testTag("rename_confirm_button")
            )
        }
    )
}

@Composable
fun DeleteConfirmDialog(
    document: DocumentEntity,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val colors = JupitorxTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = JupitorxRadius.DialogShape,
        containerColor = colors.card,
        title = {
            Text(
                text = "Delete document?",
                style = JupitorxTextStyles.SectionTitle.copy(fontSize = 19.sp),
                color = colors.textPrimary
            )
        },
        text = {
            Text(
                text = "This removes \"${document.displayName}\" from Jupitorx. Your original device file stays untouched.",
                style = JupitorxTextStyles.FileDetail.copy(fontSize = 14.sp, lineHeight = 20.sp),
                color = colors.textSecondary
            )
        },
        dismissButton = {
            JupitorxTextButton(text = "Cancel", onClick = onDismiss)
        },
        confirmButton = {
            JupitorxPrimaryButton(
                text = "Delete",
                containerColor = colors.danger,
                onClick = onConfirm,
                modifier = Modifier.testTag("delete_confirm_button")
            )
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
        shape = JupitorxRadius.DialogShape,
        containerColor = JupitorxTheme.colors.card,
        title = {
            Text(
                text = "Document details",
                style = JupitorxTextStyles.SectionTitle.copy(fontSize = 19.sp),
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
            }
        },
        confirmButton = {
            JupitorxPrimaryButton(text = "Done", onClick = onDismiss)
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(
            text = label,
            fontFamily = ManropeFontFamily,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = JupitorxTheme.colors.textSecondary
        )
        Text(
            text = value,
            fontFamily = ManropeFontFamily,
            fontSize = 14.sp,
            color = JupitorxTheme.colors.textPrimary
        )
    }
}
