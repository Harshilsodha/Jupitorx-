package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CollectionEntity
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxSpacing
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.liquidGlass
import dev.chrisbanes.haze.HazeState

/**
 * Floating Liquid Glass batch action bar shown during long-press multi-select mode on Files.
 */
@Composable
fun BatchSelectionBar(
    selectedCount: Int,
    canMergePdfs: Boolean,
    hazeState: HazeState,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onStarSelected: () -> Unit,
    onAddToCollection: () -> Unit,
    onMergePdfs: () -> Unit,
    onDeleteSelected: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .liquidGlass(hazeState = hazeState, shape = CircleShape, shadowElevation = 8.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("batch_selection_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .semantics { contentDescription = "Cancel selection" }
                    .testTag("batch_cancel_button")
            ) {
                Icon(Icons.Outlined.Close, contentDescription = null, tint = colors.textPrimary)
            }
            Text(
                text = "$selectedCount",
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = colors.accent,
                modifier = Modifier.padding(end = 6.dp)
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onSelectAll,
                modifier = Modifier
                    .semantics { contentDescription = "Select all" }
                    .testTag("batch_select_all_button")
            ) {
                Icon(Icons.Outlined.SelectAll, contentDescription = null, tint = colors.textPrimary)
            }
            IconButton(
                onClick = onStarSelected,
                modifier = Modifier
                    .semantics { contentDescription = "Star selected" }
                    .testTag("batch_star_button")
            ) {
                Icon(Icons.Outlined.StarOutline, contentDescription = null, tint = colors.textPrimary)
            }
            IconButton(
                onClick = onAddToCollection,
                modifier = Modifier
                    .semantics { contentDescription = "Add to collection" }
                    .testTag("batch_collection_button")
            ) {
                Icon(Icons.Outlined.CreateNewFolder, contentDescription = null, tint = colors.textPrimary)
            }
            if (canMergePdfs) {
                IconButton(
                    onClick = onMergePdfs,
                    modifier = Modifier
                        .semantics { contentDescription = "Merge selected PDFs" }
                        .testTag("batch_merge_button")
                ) {
                    Icon(Icons.Outlined.MergeType, contentDescription = null, tint = colors.accent)
                }
            }
            IconButton(
                onClick = onDeleteSelected,
                modifier = Modifier
                    .semantics { contentDescription = "Remove selected" }
                    .testTag("batch_delete_button")
            ) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = Color(0xFFE5484D))
            }
        }
    }
}

@Composable
fun CreateCollectionDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit
) {
    val swatches = remember { listOf("#2563EB", "#1F9D63", "#D94826", "#7A5AF8", "#E5484D", "#F08C00") }
    var name by remember { mutableStateOf("") }
    var selectedHex by remember { mutableStateOf(swatches.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = JupitorxRadius.DialogShape,
        containerColor = JupitorxTheme.colors.card,
        title = { Text("New collection", style = JupitorxTextStyles.SectionTitle, color = JupitorxTheme.colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text("Collection name") },
                    placeholder = { Text("e.g., Assignments, Receipts") },
                    singleLine = true,
                    shape = RoundedCornerShape(JupitorxRadius.Control),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("collection_name_input")
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    swatches.forEach { hex ->
                        val color = Color(android.graphics.Color.parseColor(hex))
                        val isSelected = hex == selectedHex
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(if (isSelected) 32.dp else 28.dp)
                                .clip(CircleShape)
                                .background(color)
                                .clickable { selectedHex = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            JupitorxPrimaryButton(
                text = "Create",
                enabled = name.isNotBlank(),
                onClick = { if (name.isNotBlank()) onCreate(name.trim(), selectedHex) },
                modifier = Modifier.testTag("collection_create_confirm")
            )
        },
        dismissButton = {
            JupitorxTextButton(text = "Cancel", onClick = onDismiss)
        }
    )
}

@Composable
fun PickCollectionDialog(
    collections: List<CollectionEntity>,
    onDismiss: () -> Unit,
    onPickCollection: (CollectionEntity) -> Unit,
    onCreateNew: () -> Unit
) {
    val colors = JupitorxTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = JupitorxRadius.DialogShape,
        containerColor = colors.card,
        title = { Text("Add to collection", style = JupitorxTextStyles.SectionTitle, color = colors.textPrimary) },
        text = {
            if (collections.isEmpty()) {
                Text(
                    text = "Create your first offline collection to group documents from folders and WhatsApp.",
                    style = JupitorxTextStyles.FileDetail,
                    color = colors.textSecondary
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height((collections.size * 58).coerceAtMost(240).dp)
                ) {
                    items(collections, key = { it.id }) { col ->
                        val tint = runCatching { Color(android.graphics.Color.parseColor(col.accentHex)) }
                            .getOrDefault(colors.accent)
                        Surface(
                            shape = RoundedCornerShape(JupitorxRadius.Control),
                            color = colors.subtleChipSurface,
                            border = BorderStroke(1.dp, colors.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(JupitorxRadius.Control))
                                .clickable { onPickCollection(col) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderSpecial,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = col.name,
                                    style = JupitorxTextStyles.FileName,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            JupitorxPrimaryButton(text = "New collection", onClick = onCreateNew)
        },
        dismissButton = {
            JupitorxTextButton(text = "Close", onClick = onDismiss)
        }
    )
}
