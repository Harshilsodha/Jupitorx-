package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DocumentEntity
import com.example.data.model.formatFileSize
import com.example.data.model.formatRelativeTime
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxSpacing
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.formatDocumentText

/**
 * Grouped solid white/navy 24dp card wrapping a vertical list of rows separated by inset dividers.
 */
@Composable
fun GroupedListCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = JupitorxTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = JupitorxRadius.CardShape,
        color = colors.card,
        border = if (colors.isDark) BorderStroke(0.5.dp, colors.cardBorder) else null,
        shadowElevation = if (colors.isDark) JupitorxSpacing.CardElevationDark else JupitorxSpacing.CardElevationLight
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
    }
}

fun groupedListRowShape(index: Int, totalCount: Int): androidx.compose.ui.graphics.Shape {
    val r = JupitorxRadius.Card
    return when {
        totalCount <= 1 -> JupitorxRadius.CardShape
        index == 0 -> RoundedCornerShape(topStart = r, topEnd = r)
        index >= totalCount - 1 -> RoundedCornerShape(bottomStart = r, bottomEnd = r)
        else -> androidx.compose.ui.graphics.RectangleShape
    }
}

/**
 * Single row item inside a [GroupedListCard] with 40x50dp icon/PDF thumbnail,
 * 1-line middle-ellipsized bold name, concise metadata, and 48dp three-dot menu.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun DocumentListItem(
    document: DocumentEntity,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconModifier: Modifier = Modifier,
    showDivider: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    highlightQuery: String = ""
) {
    val colors = JupitorxTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val docType = document.documentType

    val metaText = remember(document.id, document.fileType, document.sizeBytes, document.lastOpenedAt, document.dateAdded, document.folderName) {
        val sizeStr = if (document.sizeBytes > 0L) formatFileSize(document.sizeBytes) else docType.badgeLabel
        val timeStr = when {
            document.lastOpenedAt > 0L -> formatRelativeTime(document.lastOpenedAt)
            document.dateAdded > 0L -> formatRelativeTime(document.dateAdded)
            !document.folderName.isNullOrBlank() -> document.folderName
            else -> docType.displayName
        }
        "$sizeStr, $timeStr"
    }

    val rowBg = if (isSelected) colors.softAccent.copy(alpha = 0.7f) else Color.Transparent

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(rowBg)
                .then(
                    if (onLongClick != null) {
                        Modifier.combinedClickable(
                            interactionSource = interactionSource,
                            indication = androidx.compose.material3.ripple(),
                            onClick = onClick,
                            onLongClick = onLongClick
                        )
                    } else {
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = androidx.compose.material3.ripple(),
                            onClick = onClick
                        )
                    }
                )
                .heightIn(min = 74.dp)
                .padding(start = 14.dp, end = if (isSelectionMode) 16.dp else 4.dp, top = 12.dp, bottom = 12.dp)
                .testTag("doc_row_${document.id}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DocumentThumbnail(
                document = document,
                width = 40.dp,
                height = 50.dp,
                cornerRadius = 7.dp,
                modifier = iconModifier
            )

            Spacer(modifier = Modifier.width(13.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    val trimmedQuery = highlightQuery.trim()
                    val displayAnnotated = remember(
                        document.displayName,
                        trimmedQuery,
                        colors.amber,
                        colors.textPrimary
                    ) {
                        formatDocumentText(
                            text = document.displayName,
                            highlightQuery = trimmedQuery,
                            highlightBackground = colors.amber.copy(alpha = 0.30f),
                            highlightTextColor = colors.textPrimary
                        )
                    }
                    Text(
                        text = displayAnnotated,
                        style = JupitorxTextStyles.FileName,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (document.isFavourite) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Favourite",
                            tint = colors.amber,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = metaText,
                    style = JupitorxTextStyles.FileDetail,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isSelectionMode) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) colors.accent else Color.Transparent)
                        .border(
                            2.dp,
                            if (isSelected) colors.accent else colors.textSecondary.copy(alpha = 0.5f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = colors.onAccent,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            } else {
                IconButton(
                    onClick = onMoreClick,
                    modifier = Modifier
                        .testTag("doc_more_${document.id}")
                        .semantics { contentDescription = "More options for ${document.displayName}" }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (showDivider) {
            HorizontalDivider(
                thickness = 1.dp,
                color = colors.divider,
                modifier = Modifier.padding(start = 67.dp, end = 16.dp)
            )
        }
    }
}

/**
 * Standalone card row wrapper for callers rendering individual items outside a [GroupedListCard].
 */
@Composable
fun DocumentRow(
    document: DocumentEntity,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconModifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    highlightQuery: String = ""
) {
    GroupedListCard(modifier = modifier) {
        DocumentListItem(
            document = document,
            onClick = onClick,
            onMoreClick = onMoreClick,
            iconModifier = iconModifier,
            showDivider = false,
            onLongClick = onLongClick,
            isSelectionMode = isSelectionMode,
            isSelected = isSelected,
            highlightQuery = highlightQuery
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun DocumentGridCard(
    document: DocumentEntity,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconModifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false
) {
    val colors = JupitorxTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val surfaceColor = if (isSelected) colors.softAccent else colors.card
    val borderColor = if (isSelected) colors.accent else colors.cardBorder

    val formattedName = remember(document.displayName) {
        formatDocumentText(document.displayName)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interactionSource)
            .clip(JupitorxRadius.GridTileShape)
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(),
                        onClick = onClick,
                        onLongClick = onLongClick
                    )
                } else {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(),
                        onClick = onClick
                    )
                }
            )
            .testTag("doc_grid_${document.id}"),
        color = surfaceColor,
        shape = JupitorxRadius.GridTileShape,
        border = if (isSelected || colors.isDark) BorderStroke(if (isSelected) 1.5.dp else 0.5.dp, borderColor) else null,
        shadowElevation = if (colors.isDark) JupitorxSpacing.CardElevationDark else JupitorxSpacing.CardElevationLight
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.background),
                    contentAlignment = Alignment.Center
                ) {
                    DocumentThumbnail(
                        document = document,
                        width = 56.dp,
                        height = 70.dp,
                        cornerRadius = 9.dp,
                        labelSize = 11.sp,
                        modifier = iconModifier
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = formattedName,
                    style = JupitorxTextStyles.FileName,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis
                )

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = formatFileSize(document.sizeBytes),
                        style = JupitorxTextStyles.FileDetail,
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    if (document.isFavourite) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Favourite",
                            tint = colors.amber,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            if (isSelectionMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) colors.accent else colors.card.copy(alpha = 0.85f))
                        .border(
                            2.dp,
                            if (isSelected) colors.accent else colors.textSecondary.copy(alpha = 0.5f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = colors.onAccent,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            } else {
                IconButton(
                    onClick = onMoreClick,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                        .testTag("doc_grid_more_${document.id}")
                        .semantics { contentDescription = "More options for ${document.displayName}" }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun FriendlyEmptyState(
    title: String,
    body: String,
    buttonLabel: String? = "Open a file",
    onButtonClick: (() -> Unit)? = null,
    isFolderIcon: Boolean = false,
    isStarIcon: Boolean = false,
    isSearchIcon: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Static banded Jupiter empty-state illustration matching redesign mockup
        Canvas(modifier = Modifier.size(width = 132.dp, height = 104.dp)) {
            val sx = size.width / 132f
            val sy = size.height / 104f
            val u = minOf(sx, sy)
            val cx = size.width / 2f
            val cy = size.height / 2f

            drawCircle(
                color = colors.softAccent,
                radius = 30f * u,
                center = Offset(cx, cy)
            )
            val bandColor = colors.amber.copy(alpha = 0.55f)
            val sw = 5f * u
            drawLine(bandColor, Offset(cx - 24f * u, cy - 12f * u), Offset(cx + 24f * u, cy - 12f * u), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(bandColor, Offset(cx - 29f * u, cy + 3f * u), Offset(cx + 26f * u, cy + 3f * u), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(bandColor, Offset(cx - 22f * u, cy + 16f * u), Offset(cx + 18f * u, cy + 16f * u), strokeWidth = sw, cap = StrokeCap.Round)

            rotate(degrees = -12f, pivot = Offset(cx, cy + 2f * u)) {
                drawOval(
                    color = colors.accent,
                    topLeft = Offset(cx - 60f * u, cy + 2f * u - 17f * u),
                    size = androidx.compose.ui.geometry.Size(120f * u, 34f * u),
                    style = Stroke(width = 1.5f * u)
                )
            }
            drawCircle(
                color = colors.accent,
                radius = 7f * u,
                center = Offset(cx + 54f * u, cy - 18f * u)
            )
        }

        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = title,
            style = JupitorxTextStyles.SectionTitle.copy(fontSize = 26.sp, lineHeight = 32.sp),
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = body,
            style = JupitorxTextStyles.FileDetail.copy(fontSize = 14.sp, lineHeight = 20.sp),
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
        if (buttonLabel != null && onButtonClick != null) {
            Spacer(modifier = Modifier.height(22.dp))
            JupitorxPrimaryButton(
                text = buttonLabel,
                onClick = onButtonClick,
                modifier = Modifier
                    .width(196.dp)
                    .testTag("empty_state_open_file_button")
            )
        }
    }
}
