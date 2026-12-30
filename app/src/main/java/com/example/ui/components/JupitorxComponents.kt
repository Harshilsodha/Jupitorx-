package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxSpacing
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme

/**
 * Static 42dp banded Jupiter planet emblem (no orbital loops or falling stars).
 */
@Composable
fun StaticJupiterLogo(
    modifier: Modifier = Modifier,
    size: Dp = 42.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val u = this.size.minDimension / 42f
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val radius = 18f * u

        val bandBrush = Brush.verticalGradient(
            0.00f to Color(0xFF8F7A6C),
            0.22f to Color(0xFFE6D3B4),
            0.34f to Color(0xFFB3734A),
            0.48f to Color(0xFFF1E6D0),
            0.66f to Color(0xFFA7663F),
            0.80f to Color(0xFFDCC3A0),
            1.00f to Color(0xFF77655E),
            startY = cy - radius,
            endY = cy + radius
        )

        drawCircle(
            brush = bandBrush,
            radius = radius,
            center = Offset(cx, cy)
        )

        val clipCircle = Path().apply {
            addOval(Rect(cx - radius, cy - radius, cx + radius, cy + radius))
        }
        clipPath(clipCircle) {
            drawOval(
                color = Color(0xFFB0513A),
                topLeft = Offset((27f - 5f) * u, (27f - 2.8f) * u),
                size = Size(10f * u, 5.6f * u)
            )
        }
    }
}

/**
 * 44dp circular solid surface button inside a 48dp accessible touch target.
 */
@Composable
fun JupitorxCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = JupitorxTheme.colors.textPrimary,
    containerColor: Color = JupitorxTheme.colors.card
) {
    val colors = JupitorxTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(JupitorxSpacing.MinTouchTarget)
            .pressScale(interactionSource, targetScale = 0.94f)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = false, radius = 24.dp),
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = containerColor,
            border = if (colors.isDark) BorderStroke(0.5.dp, colors.cardBorder) else null,
            shadowElevation = if (colors.isDark) JupitorxSpacing.CardElevationDark else JupitorxSpacing.CardElevationLight,
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

/**
 * Primary action button — 52dp tall, 18dp rounded corners, with 0.97 press scale.
 */
@Composable
fun JupitorxPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    containerColor: Color = JupitorxTheme.colors.accent,
    contentColor: Color = JupitorxTheme.colors.onAccent
) {
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = JupitorxRadius.ControlShape,
        interactionSource = interactionSource,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = JupitorxTheme.colors.softAccent,
            disabledContentColor = JupitorxTheme.colors.textSecondary
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 2.dp,
            pressedElevation = 0.dp
        ),
        modifier = modifier
            .height(JupitorxSpacing.ButtonHeight)
            .pressScale(interactionSource)
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(JupitorxSpacing.Xs))
        }
        Text(
            text = text,
            style = JupitorxTextStyles.ButtonLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Secondary button — 52dp tall, 18dp rounded corners, clean solid card surface.
 */
@Composable
fun JupitorxSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    iconTint: Color = JupitorxTheme.colors.textPrimary
) {
    val colors = JupitorxTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = JupitorxRadius.ControlShape,
        interactionSource = interactionSource,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.card,
            contentColor = colors.textPrimary,
            disabledContainerColor = colors.card.copy(alpha = 0.6f),
            disabledContentColor = colors.textSecondary
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = if (colors.isDark) 0.dp else 2.dp,
            pressedElevation = 0.dp
        ),
        border = if (colors.isDark) BorderStroke(0.5.dp, colors.cardBorder) else null,
        modifier = modifier
            .height(JupitorxSpacing.ButtonHeight)
            .pressScale(interactionSource)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) iconTint else colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(JupitorxSpacing.Xs))
        }
        Text(
            text = text,
            style = JupitorxTextStyles.ButtonLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Outlined quiet button — 44dp visual height wrapped in 48dp touch target, 18dp rounded corners.
 */
@Composable
fun JupitorxQuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    val colors = JupitorxTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = JupitorxRadius.ControlShape,
        interactionSource = interactionSource,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.Transparent,
            contentColor = colors.textPrimary
        ),
        border = BorderStroke(1.dp, colors.divider),
        modifier = modifier
            .height(48.dp)
            .pressScale(interactionSource)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(JupitorxSpacing.Xs))
        }
        Text(
            text = text,
            style = JupitorxTextStyles.ButtonLabel.copy(fontSize = 14.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Text button — 52dp tall, 18dp rounded corners, with 0.97 press scale.
 */
@Composable
fun JupitorxTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    contentColor: Color = JupitorxTheme.colors.accent
) {
    val interactionSource = remember { MutableInteractionSource() }
    TextButton(
        onClick = onClick,
        enabled = enabled,
        shape = JupitorxRadius.ControlShape,
        interactionSource = interactionSource,
        colors = ButtonDefaults.textButtonColors(contentColor = contentColor),
        modifier = modifier
            .height(JupitorxSpacing.ButtonHeight)
            .pressScale(interactionSource)
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(JupitorxSpacing.Xs))
        }
        Text(
            text = text,
            style = JupitorxTextStyles.ButtonLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Equal-height 38dp fully-rounded filter pill wrapped in a 48dp accessible touch target.
 * Supports optional [count] displayed subtly next to the label.
 */
@Composable
fun JupitorxFilterPill(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null,
    leadingIcon: ImageVector? = null,
    useInkSelection: Boolean = true,
    testTag: String? = null
) {
    val colors = JupitorxTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val selectedBg = if (useInkSelection) colors.textPrimary else accentColor
    val selectedFg = if (useInkSelection) colors.background else colors.onAccent

    val bgColor by animateColorAsState(
        targetValue = if (selected) selectedBg else colors.card,
        animationSpec = Motion.fastSpring(reducedMotion),
        label = "pill_bg_$label"
    )
    val fgColor by animateColorAsState(
        targetValue = if (selected) selectedFg else colors.textPrimary,
        animationSpec = Motion.fastSpring(reducedMotion),
        label = "pill_fg_$label"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) selectedBg else colors.divider,
        animationSpec = Motion.fastSpring(reducedMotion),
        label = "pill_border_$label"
    )

    Box(
        modifier = modifier
            .height(JupitorxSpacing.MinTouchTarget)
            .pressScale(interactionSource, targetScale = JupitorxTheme.motion.PRESS_SCALE)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = bgColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.height(JupitorxSpacing.FilterPillHeight)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = if (selected) selectedFg else accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = label,
                    style = JupitorxTextStyles.ChipLabel,
                    color = fgColor,
                    maxLines = 1
                )
                if (count != null) {
                    Text(
                        text = "$count",
                        style = JupitorxTextStyles.ChipLabel,
                        color = fgColor.copy(alpha = 0.55f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Consistent top header shared across Files, Tools, Settings, and secondary screens.
 */
@Composable
fun JupitorxScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    isLargeTitle: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    val colors = JupitorxTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(
                start = if (leading != null) JupitorxSpacing.ScreenMargin else JupitorxSpacing.ScreenMargin,
                end = JupitorxSpacing.ScreenMargin,
                top = 12.dp,
                bottom = 14.dp
            ),
        verticalAlignment = if (leading != null) Alignment.CenterVertically else Alignment.Top
    ) {
        if (leading != null) {
            leading()
            Spacer(modifier = Modifier.width(10.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = if (isLargeTitle) JupitorxTextStyles.LargeTitle else JupitorxTextStyles.ScreenTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = JupitorxTextStyles.FileDetail,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                content = trailing
            )
        }
    }
}

/**
 * Standard Jupitorx surface card wrapper with 24dp radius and soft light shadow.
 */
@Composable
fun JupitorxCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color = JupitorxTheme.colors.card,
    borderColor: Color = JupitorxTheme.colors.cardBorder,
    borderWidth: Dp = 0.5.dp,
    content: @Composable () -> Unit
) {
    val colors = JupitorxTheme.colors
    Surface(
        modifier = modifier,
        shape = JupitorxRadius.CardShape,
        color = backgroundColor,
        border = if (colors.isDark) BorderStroke(borderWidth, borderColor) else null,
        shadowElevation = if (colors.isDark) JupitorxSpacing.CardElevationDark else JupitorxSpacing.CardElevationLight,
        content = content
    )
}
