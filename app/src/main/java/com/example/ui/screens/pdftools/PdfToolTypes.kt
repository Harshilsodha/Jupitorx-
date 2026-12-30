package com.example.ui.screens.pdftools

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector

enum class PdfToolGroup(val title: String) {
    ORGANISE("Organise"),
    EDIT("Edit"),
    CONVERT("Convert"),
    OPTIMISE_PROTECT("Optimise and protect")
}

@Immutable
enum class PdfToolType(
    val title: String,
    val subtitle: String,
    val group: PdfToolGroup,
    val icon: ImageVector,
    val isReady: Boolean
) {
    MERGE(
        title = "Merge",
        subtitle = "Combine multiple PDFs into one",
        group = PdfToolGroup.ORGANISE,
        icon = Icons.Rounded.MergeType,
        isReady = true
    ),
    SPLIT(
        title = "Split",
        subtitle = "Extract chosen pages cleanly",
        group = PdfToolGroup.ORGANISE,
        icon = Icons.Rounded.ContentCut,
        isReady = true
    ),
    EDIT_PAGES(
        title = "Organise pages",
        subtitle = "Reorder, rotate or remove pages",
        group = PdfToolGroup.ORGANISE,
        icon = Icons.Rounded.GridView,
        isReady = true
    ),
    SIGN(
        title = "Sign",
        subtitle = "Draw or stamp your signature",
        group = PdfToolGroup.EDIT,
        icon = Icons.Rounded.Draw,
        isReady = true
    ),
    WATERMARK(
        title = "Watermark",
        subtitle = "Add text or tiled marks",
        group = PdfToolGroup.EDIT,
        icon = Icons.Rounded.AutoFixHigh,
        isReady = true
    ),
    IMAGES_TO_PDF(
        title = "Images to PDF",
        subtitle = "Turn photos into a clean PDF",
        group = PdfToolGroup.CONVERT,
        icon = Icons.Rounded.PictureAsPdf,
        isReady = true
    ),
    PDF_TO_IMAGES(
        title = "PDF to images",
        subtitle = "Save pages as crisp images",
        group = PdfToolGroup.CONVERT,
        icon = Icons.Rounded.Collections,
        isReady = true
    ),
    COMPRESS(
        title = "Compress",
        subtitle = "Shrink size, keep text sharp",
        group = PdfToolGroup.OPTIMISE_PROTECT,
        icon = Icons.Rounded.Compress,
        isReady = true
    ),
    LOCK(
        title = "Lock",
        subtitle = "Protect with AES-256 password",
        group = PdfToolGroup.OPTIMISE_PROTECT,
        icon = Icons.Rounded.Lock,
        isReady = true
    ),
    UNLOCK(
        title = "Unlock",
        subtitle = "Remove password if you know it",
        group = PdfToolGroup.OPTIMISE_PROTECT,
        icon = Icons.Rounded.LockOpen,
        isReady = true
    );

    companion object {
        fun toolsIn(group: PdfToolGroup): List<PdfToolType> =
            entries.filter { it.group == group }
    }
}
