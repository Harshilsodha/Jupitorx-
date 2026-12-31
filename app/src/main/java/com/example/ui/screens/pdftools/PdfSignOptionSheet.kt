package com.example.ui.screens.pdftools

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.pdf.PdfSignBitmapHelper
import com.example.data.pdf.SignatureAsset
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxSpacing
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.ManropeFontFamily
import com.example.ui.theme.PdfToolBarPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Clean bottom sheet shown whenever the user taps "Sign":
 * - Saved signatures strip (one-tap reuse from past Draw or Gallery imports)
 * - Draw signature (full-screen smooth canvas)
 * - Upload from gallery (zero-permission Android Photo Picker)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfSignOptionSheet(
    savedSignatures: List<SignatureAsset> = emptyList(),
    onSelectSavedSignature: (SignatureAsset) -> Unit = {},
    onDeleteSavedSignature: (SignatureAsset) -> Unit = {},
    onDrawSignature: () -> Unit,
    onUploadFromGallery: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = JupitorxTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = JupitorxRadius.SheetTopShape,
        containerColor = PdfToolBarPalette.sheetSurface(colors.isDark)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = JupitorxSpacing.ScreenMargin),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Add signature",
                        style = JupitorxTextStyles.SectionTitle,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Reuse a saved sign or create a new one offline",
                        style = JupitorxTextStyles.FileDetail,
                        color = colors.textSecondary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.semantics { contentDescription = "Close sign options" }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = colors.textSecondary
                    )
                }
            }

            if (savedSignatures.isNotEmpty()) {
                SavedSignaturesStrip(
                    savedSignatures = savedSignatures,
                    onSelect = { asset ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectSavedSignature(asset)
                    },
                    onDelete = onDeleteSavedSignature,
                    horizontalPadding = JupitorxSpacing.ScreenMargin
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.card,
                    border = BorderStroke(0.5.dp, colors.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = JupitorxSpacing.ScreenMargin)
                        .testTag("saved_signatures_empty_hint")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkBorder,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Saved signatures appear here automatically after you draw or upload one.",
                            fontFamily = ManropeFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = JupitorxSpacing.ScreenMargin),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SignOptionCard(
                    icon = Icons.Rounded.Draw,
                    title = "Draw signature",
                    subtitle = "Smooth full-screen pen pad with transparent export",
                    testTag = "sign_option_draw",
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDrawSignature()
                    }
                )

                SignOptionCard(
                    icon = Icons.Rounded.PhotoLibrary,
                    title = "Upload from gallery",
                    subtitle = "Crop first, auto-remove background, save as PNG",
                    testTag = "sign_option_gallery",
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onUploadFromGallery()
                    }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

/**
 * Reusable horizontal carousel of saved signature PNGs with one-tap selection and delete control.
 * Shown in both the Sign options sheet and the Draw signature screen.
 */
@Composable
fun SavedSignaturesStrip(
    savedSignatures: List<SignatureAsset>,
    onSelect: (SignatureAsset) -> Unit,
    onDelete: (SignatureAsset) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: androidx.compose.ui.unit.Dp = 14.dp
) {
    val colors = JupitorxTheme.colors
    if (savedSignatures.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Saved signatures",
                fontFamily = ManropeFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                color = colors.textPrimary
            )
            Surface(
                shape = CircleShape,
                color = colors.softAccent
            ) {
                Text(
                    text = "${savedSignatures.size}",
                    fontFamily = ManropeFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = colors.accent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("saved_signatures_row"),
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(
                items = savedSignatures,
                key = { it.pngFile.absolutePath }
            ) { asset ->
                SavedSignatureCard(
                    asset = asset,
                    onClick = { onSelect(asset) },
                    onDelete = { onDelete(asset) }
                )
            }
        }
    }
}

@Composable
private fun SavedSignatureCard(
    asset: SignatureAsset,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = JupitorxTheme.colors
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = asset.pngFile.absolutePath) {
        value = withContext(Dispatchers.IO) {
            PdfSignBitmapHelper.getCachedBitmap(asset.pngFile.absolutePath)
        }
    }

    Box(
        modifier = Modifier
            .width(126.dp)
            .height(72.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .clickable(onClick = onClick)
            .testTag("saved_signature_card_${asset.id}")
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                val bmp = bitmap
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Saved signature",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Delete badge reserving a full 48dp touch target without crowding the thumbnail visually
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(48.dp)
                .clickable(onClick = onDelete)
                .semantics { contentDescription = "Delete saved signature" }
                .testTag("delete_saved_signature_${asset.id}"),
            contentAlignment = Alignment.TopEnd
        ) {
            Box(
                modifier = Modifier
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(0xCC1E293B)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

@Composable
private fun SignOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = JupitorxTheme.colors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        border = BorderStroke(0.5.dp, colors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 74.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.softAccent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = ManropeFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.5.sp,
                    color = colors.textPrimary
                )
                Text(
                    text = subtitle,
                    fontFamily = ManropeFontFamily,
                    fontSize = 12.5.sp,
                    color = colors.textSecondary
                )
            }
        }
    }
}
