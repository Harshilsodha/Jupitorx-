package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DocumentEntity
import com.example.data.model.formatFileSize
import com.example.data.model.formatRelativeTime
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme

/**
 * Clean 72dp document row — intentionally NOT glass, keeping the Living Sky and
 * floating controls visually dominant.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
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
    val colors = JupitorxTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val docType = document.documentType

    val metaText = remember(document.id, document.fileType, document.sizeBytes, document.lastOpenedAt, document.folderName) {
        buildList {
            add(docType.badgeLabel)
            if (document.sizeBytes > 0L) add(formatFileSize(document.sizeBytes))
            if (document.lastOpenedAt > 0L) {
                add(formatRelativeTime(document.lastOpenedAt))
            } else if (!document.folderName.isNullOrBlank()) {
                add(document.folderName)
            }
        }.joinToString(" · ")
    }

    val surfaceColor = if (isSelected) colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.10f) else colors.card
    val borderColor = if (isSelected) colors.accent else colors.cardBorder

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp)
            .pressScale(interactionSource)
            .clip(RoundedCornerShape(18.dp))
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
            .testTag("doc_row_${document.id}"),
        color = surfaceColor,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = if (isSelectionMode) 14.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FileTypeIcon(
                type = docType,
                modifier = iconModifier
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val trimmedQuery = highlightQuery.trim()
                    val annotatedTitle = remember(document.displayName, trimmedQuery, colors.accent) {
                        if (trimmedQuery.isEmpty()) {
                            null
                        } else {
                            val lowerName = document.displayName.lowercase()
                            val lowerQ = trimmedQuery.lowercase()
                            val start = lowerName.indexOf(lowerQ)
                            if (start < 0) {
                                null
                            } else {
                                buildAnnotatedString {
                                    append(document.displayName)
                                    addStyle(
                                        style = SpanStyle(
                                            background = colors.accent.copy(alpha = 0.22f),
                                            color = colors.accent,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        start = start,
                                        end = (start + trimmedQuery.length).coerceAtMost(document.displayName.length)
                                    )
                                }
                            }
                        }
                    }
                    if (annotatedTitle != null) {
                        Text(
                            text = annotatedTitle,
                            style = JupitorxTextStyles.FileName,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.MiddleEllipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    } else {
                        Text(
                            text = document.displayName,
                            style = JupitorxTextStyles.FileName,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.MiddleEllipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    if (document.isSample) {
                        SampleBadge()
                    }
                    if (document.isFavourite) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Favourite",
                            tint = Color(0xFFF5A623),
                            modifier = Modifier.size(14.dp)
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
                        .border(2.dp, if (isSelected) colors.accent else colors.textSecondary.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = Color.White,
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
    val docType = document.documentType
    val surfaceColor = if (isSelected) colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.10f) else colors.card
    val borderColor = if (isSelected) colors.accent else colors.cardBorder

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interactionSource)
            .clip(RoundedCornerShape(24.dp))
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
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                FileTypeIcon(
                    type = docType,
                    width = 48.dp,
                    height = 56.dp,
                    modifier = iconModifier
                )
                if (isSelectionMode) {
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp, end = 6.dp)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) colors.accent else Color.Transparent)
                            .border(2.dp, if (isSelected) colors.accent else colors.textSecondary.copy(alpha = 0.5f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                } else {
                    IconButton(
                        onClick = onMoreClick,
                        modifier = Modifier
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

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = document.displayName,
                style = JupitorxTextStyles.FileName.copy(fontSize = 15.sp),
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.MiddleEllipsis,
                minLines = 2
            )

            Spacer(modifier = Modifier.height(6.dp))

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
                if (document.isSample) {
                    SampleBadge()
                }
                Spacer(modifier = Modifier.weight(1f))
                if (document.isFavourite) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = "Favourite",
                        tint = Color(0xFFF5A623),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun ContinueReadingCard(
    document: DocumentEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconModifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val docType = document.documentType
    val pageText = remember(document.lastPage, document.totalPages) {
        if (document.totalPages > 1) {
            "Page ${document.lastPage} of ${document.totalPages}"
        } else {
            "Ready to read"
        }
    }
    val percent = remember(document.progressFraction) { (document.progressFraction * 100).toInt() }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interactionSource)
            .clip(RoundedCornerShape(24.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .testTag("continue_reading_card"),
        color = colors.card,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(
                        color = docType.accentColor.copy(alpha = if (colors.isDark) 0.16f else 0.09f),
                        shape = RoundedCornerShape(16.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                FileTypeIcon(
                    type = docType,
                    width = 40.dp,
                    height = 48.dp,
                    cornerRadius = 10.dp,
                    labelSize = 8.5.sp,
                    modifier = iconModifier
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = document.displayName,
                        style = JupitorxTextStyles.FileName,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (document.isSample) {
                        SampleBadge()
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = pageText,
                        style = JupitorxTextStyles.FileDetail,
                        color = colors.textSecondary
                    )
                    if (document.totalPages > 1) {
                        Text(
                            text = "$percent%",
                            style = JupitorxTextStyles.FileDetail.copy(fontWeight = FontWeight.Medium),
                            color = colors.accent
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                val animatedProgress by animateFloatAsState(
                    targetValue = document.progressFraction.coerceIn(0.05f, 1f),
                    animationSpec = JupitorxMotion.gentleSpring(),
                    label = "continue_progress"
                )
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    color = docType.accentColor,
                    trackColor = docType.accentColor.copy(alpha = if (colors.isDark) 0.22f else 0.14f),
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )
            }
        }
    }
}

@Composable
fun SampleBadge(modifier: Modifier = Modifier) {
    val colors = JupitorxTheme.colors
    Box(
        modifier = modifier
            .background(
                color = colors.accent.copy(alpha = if (colors.isDark) 0.20f else 0.10f),
                shape = RoundedCornerShape(6.dp)
            )
            .border(
                width = 0.5.dp,
                color = colors.accent.copy(alpha = 0.25f),
                shape = RoundedCornerShape(6.dp)
            )
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = "Sample",
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            color = colors.accent,
            maxLines = 1
        )
    }
}

@Composable
fun FriendlyEmptyState(
    title: String,
    body: String,
    buttonLabel: String? = "Open a file",
    onButtonClick: (() -> Unit)? = null,
    isFolderIcon: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .background(
                    color = colors.accent.copy(alpha = if (colors.isDark) 0.16f else 0.10f),
                    shape = RoundedCornerShape(20.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isFolderIcon) Icons.Rounded.FolderOpen else Icons.Rounded.Description,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = JupitorxTextStyles.SectionTitle.copy(fontSize = 18.sp),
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
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onButtonClick,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("empty_state_open_file_button")
            ) {
                Text(
                    text = buttonLabel,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp
                )
            }
        }
    }
}
