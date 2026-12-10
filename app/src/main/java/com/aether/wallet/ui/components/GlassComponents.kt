package com.aether.wallet.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.wallet.ui.theme.LocalAetherPalette

/**
 * Minimalist slow-breathing Liquid Glass ambient backdrop.
 * Zero harsh neon clutter — pure refined atmospheric depth.
 */
@Composable
fun LiquidAmbientBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val p = LocalAetherPalette.current
    val transition = rememberInfiniteTransition(label = "ambient")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "drift"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(p.background)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(p.auraPrimary, Color.Transparent),
                    center = Offset(w * (0.18f + 0.12f * drift), h * (0.12f + 0.05f * drift)),
                    radius = w * 0.85f
                ),
                radius = w * 0.85f,
                center = Offset(w * (0.18f + 0.12f * drift), h * (0.12f + 0.05f * drift))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(p.auraSecondary, Color.Transparent),
                    center = Offset(w * (0.86f - 0.10f * drift), h * (0.48f - 0.06f * drift)),
                    radius = w * 0.78f
                ),
                radius = w * 0.78f,
                center = Offset(w * (0.86f - 0.10f * drift), h * (0.48f - 0.06f * drift))
            )
        }
        content()
    }
}

/**
 * iOS-inspired Liquid Glass Panel with refractive vertical translucency,
 * directional specular top-to-bottom hairline border, and subtle top lens glint.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    elevated: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val p = LocalAetherPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 500f),
        label = "cardScale"
    )

    val fillBrush = Brush.verticalGradient(
        colors = if (elevated) {
            listOf(p.glassElevatedTop, p.glassElevatedBottom)
        } else {
            listOf(p.glassFillTop, p.glassFillBottom)
        }
    )

    val borderBrush = Brush.linearGradient(
        colors = listOf(
            p.glassBorderTop,
            p.glassBorderBottom,
            p.glassBorderTop.copy(alpha = p.glassBorderTop.alpha * 0.45f)
        ),
        start = Offset(0f, 0f),
        end = Offset(600f, 900f)
    )

    Column(
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .background(fillBrush)
            .drawBehind {
                // Subtle specular top-edge refraction highlight
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(p.glassSpecHighlight, Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.28f
                    ),
                    cornerRadius = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx())
                )
            }
            .border(width = 0.9.dp, brush = borderBrush, shape = shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun LiquidPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = true,
    enabled: Boolean = true
) {
    val p = LocalAetherPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 520f),
        label = "btnScale"
    )
    val shape = RoundedCornerShape(100.dp)

    val bgModifier = if (primary) {
        Modifier.background(if (enabled) p.pillPrimaryBg else p.pillPrimaryBg.copy(alpha = 0.35f), shape)
    } else {
        Modifier
            .background(
                Brush.verticalGradient(listOf(p.glassElevatedTop, p.glassFillBottom)),
                shape
            )
            .border(0.85.dp, p.glassBorderTop.copy(alpha = 0.65f), shape)
    }

    val fgColor = if (primary) p.pillPrimaryText else p.textPrimary

    Row(
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .then(bgModifier)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            color = fgColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.2).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun LiquidQuickActionOrb(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentTint: Color? = null
) {
    val p = LocalAetherPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
        label = "orbScale"
    )

    Column(
        modifier = modifier
            .scale(scale)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(listOf(p.glassElevatedTop, p.glassFillBottom))
                )
                .border(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(listOf(p.glassBorderTop, p.glassBorderBottom)),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accentTint ?: p.textPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = label,
            color = p.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
fun GlassBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(100.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(color.copy(alpha = 0.14f))
            .border(0.75.dp, color.copy(alpha = 0.35f), shape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.2.sp
        )
    }
}

data class NavTabItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

/**
 * Floating iOS 26-style Liquid Glass Bottom Capsule Navigation Bar.
 */
@Composable
fun LiquidGlassNavBar(
    tabs: List<NavTabItem>,
    selectedRoute: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalAetherPalette.current
    val capsuleShape = RoundedCornerShape(34.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(capsuleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            if (p.isDark) Color(0xCC131926) else Color(0xE8FFFFFF),
                            if (p.isDark) Color(0xE00B0F18) else Color(0xD8F1F5FA)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(listOf(p.glassBorderTop, p.glassBorderBottom)),
                    shape = capsuleShape
                )
                .padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val selected = tab.route == selectedRoute
                val bgColor by animateColorAsState(
                    targetValue = if (selected) {
                        if (p.isDark) Color(0x28FFFFFF) else Color(0x180F172A)
                    } else Color.Transparent,
                    label = "tabBg"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (selected) p.textPrimary else p.textMuted,
                    label = "tabFg"
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(bgColor)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(tab.route) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = contentColor,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = tab.label,
                        color = contentColor,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
