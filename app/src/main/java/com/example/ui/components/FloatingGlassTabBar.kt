package com.example.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.example.data.model.MainTab
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.liquidGlass
import dev.chrisbanes.haze.HazeState

/**
 * 66dp floating clear liquid-glass capsule dock (Home, Files, Tools) + detached round Search button.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun FloatingGlassTabBar(
    selectedTab: MainTab,
    onTabSelected: (MainTab) -> Unit,
    onSearchClick: () -> Unit,
    hazeState: HazeState?,
    isCompact: Boolean = false,
    modifier: Modifier = Modifier,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null
) {
    val colors = JupitorxTheme.colors
    val reducedMotion = LocalReducedMotion.current

    var previousIndex by remember { mutableIntStateOf(selectedTab.ordinal) }
    val movingRight = selectedTab.ordinal >= previousIndex
    LaunchedEffect(selectedTab) {
        previousIndex = selectedTab.ordinal
    }

    val leadingSpring = Motion.pillLeadingSpring(reducedMotion)
    val trailingSpring = Motion.pillTrailingSpring(reducedMotion)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Capsule tab bar
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .height(66.dp)
                .liquidGlass(
                    hazeState = hazeState,
                    shape = CircleShape,
                    shadowElevation = 6.dp,
                    tintAlpha = 0.42f,
                    blurRadius = 6.dp
                )
                .padding(5.dp)
                .testTag("floating_tab_bar")
        ) {
            val tabCount = MainTab.entries.size
            val slotWidth = maxWidth / tabCount
            val selectedIndex = selectedTab.ordinal

            val startTarget = slotWidth * selectedIndex
            val endTarget = slotWidth * (selectedIndex + 1)

            val pillLeftState = animateDpAsState(
                targetValue = startTarget,
                animationSpec = if (movingRight) trailingSpring else leadingSpring,
                label = "pill_left"
            )
            val pillRightState = animateDpAsState(
                targetValue = endTarget,
                animationSpec = if (movingRight) leadingSpring else trailingSpring,
                label = "pill_right"
            )

            // Active pill sliding smoothly between tabs
            val pillBgColor = remember(colors.isDark, colors.accent) {
                if (colors.isDark) colors.accent.copy(alpha = 0.22f) else Color(0xFF4B64E6).copy(alpha = 0.15f)
            }
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .layout { measurable, constraints ->
                        val leftPx = pillLeftState.value.roundToPx()
                        val rightPx = pillRightState.value.roundToPx()
                        val slotPx = slotWidth.roundToPx().coerceAtLeast(1)
                        val widthPx = (rightPx - leftPx).coerceAtLeast(slotPx)
                        val placeable = measurable.measure(
                            Constraints.fixed(width = widthPx, height = constraints.maxHeight)
                        )
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.placeRelative(x = leftPx, y = 0)
                        }
                    }
                    .graphicsLayer {
                        if (!reducedMotion) {
                            val slotPx = slotWidth.toPx().coerceAtLeast(1f)
                            val widthPx = (pillRightState.value.toPx() - pillLeftState.value.toPx()).coerceAtLeast(slotPx)
                            val stretch = ((widthPx - slotPx) / slotPx).coerceIn(0f, 1f)
                            scaleY = 1f - (stretch * 0.10f)
                        }
                    }
                    .clip(CircleShape)
                    .background(pillBgColor)
            )

            Row(modifier = Modifier.fillMaxWidth()) {
                MainTab.entries.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val interactionSource = remember { MutableInteractionSource() }
                    val icon = when (tab) {
                        MainTab.HOME -> if (isSelected) Icons.Rounded.Home else Icons.Outlined.Home
                        MainTab.FILES -> if (isSelected) Icons.Rounded.Folder else Icons.Outlined.Folder
                        MainTab.TOOLS -> if (isSelected) Icons.Rounded.Build else Icons.Outlined.Build
                    }
                    val tint by animateColorAsState(
                        targetValue = if (isSelected) colors.accent else colors.textPrimary,
                        animationSpec = Motion.fastSpring(reducedMotion),
                        label = "tab_tint_${tab.route}"
                    )
                    val iconScaleState = animateFloatAsState(
                        targetValue = if (isSelected && !reducedMotion) 1.06f else 1f,
                        animationSpec = Motion.bouncySpring(reducedMotion),
                        label = "tab_icon_scale_${tab.route}"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .pressScale(interactionSource, targetScale = Motion.PRESS_SCALE)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab,
                                onClick = { onTabSelected(tab) }
                            )
                            .semantics { selected = isSelected }
                            .testTag("tab_${tab.route}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = tab.label,
                            tint = tint,
                            modifier = Modifier
                                .size(21.dp)
                                .graphicsLayer {
                                    val s = iconScaleState.value
                                    scaleX = s
                                    scaleY = s
                                }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            style = JupitorxTextStyles.TabLabel,
                            color = tint,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Detached round frosted Search button
        val searchInteraction = remember { MutableInteractionSource() }
        val searchPressed by searchInteraction.collectIsPressedAsState()
        val lensScaleState = animateFloatAsState(
            targetValue = if (searchPressed && !reducedMotion) 1.12f else 1f,
            animationSpec = Motion.bouncySpring(reducedMotion),
            label = "search_lens_scale"
        )
        Box(
            modifier = Modifier
                .size(66.dp)
                .pressScale(searchInteraction, targetScale = 0.94f)
                .liquidGlass(
                    hazeState = hazeState,
                    shape = CircleShape,
                    shadowElevation = 6.dp,
                    tintAlpha = 0.42f,
                    blurRadius = 6.dp
                )
                .clickable(
                    interactionSource = searchInteraction,
                    indication = androidx.compose.material3.ripple(bounded = true),
                    onClick = onSearchClick
                )
                .semantics { contentDescription = "Search documents" }
                .testTag("floating_search_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier
                    .size(23.dp)
                    .graphicsLayer {
                        val s = lensScaleState.value
                        scaleX = s
                        scaleY = s
                    }
            )
        }
    }
}
