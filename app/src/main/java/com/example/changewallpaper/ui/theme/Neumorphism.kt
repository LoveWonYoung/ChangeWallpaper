package com.example.changewallpaper.ui.theme

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class NeumorphicColors(
    val surface: Color,
    val recessedSurface: Color,
    val lightShadow: Color,
    val darkShadow: Color,
    val topSpecular: Color,
    val bottomRim: Color,
    val isDark: Boolean
)

val LightNeumorphicColors = NeumorphicColors(
    surface = Color(0xFFE8ECF2),
    recessedSurface = Color(0xFFE0E5EC),
    lightShadow = Color(0xF5FFFFFF),
    darkShadow = Color(0xCCBEC7D5),
    topSpecular = Color(0xA6FFFFFF),
    bottomRim = Color(0x389AA6B8),
    isDark = false
)

val DarkNeumorphicColors = NeumorphicColors(
    surface = Color(0xFF22262E),
    recessedSurface = Color(0xFF1B1E25),
    lightShadow = Color(0xBF313744),
    darkShadow = Color(0xE6111318),
    topSpecular = Color(0x28FFFFFF),
    bottomRim = Color(0x66000000),
    isDark = true
)

val LocalNeumorphicColors = staticCompositionLocalOf { LightNeumorphicColors }

/**
 * Raised (extruded) neumorphic surface with dual soft directional shadows
 * (top-left highlight + bottom-right shadow) and a subtle specular rim.
 */
fun Modifier.neumorphicRaised(
    cornerRadius: Dp = 22.dp,
    elevation: Dp = 6.dp,
    blurRadius: Dp = 14.dp,
    surfaceColor: Color? = null
): Modifier = composed {
    val neu = LocalNeumorphicColors.current
    val fill = surfaceColor ?: neu.surface
    val shape = RoundedCornerShape(cornerRadius)
    this
        .drawBehind {
            val radiusPx = cornerRadius.toPx()
            val offsetPx = elevation.toPx()
            val blurPx = blurRadius.toPx().coerceAtLeast(1f)
            val rect = RectF(0f, 0f, size.width, size.height)

            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas

                val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = neu.lightShadow.toArgb()
                    maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                }
                native.save()
                native.translate(-offsetPx, -offsetPx)
                native.drawRoundRect(rect, radiusPx, radiusPx, lightPaint)
                native.restore()

                val darkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = neu.darkShadow.toArgb()
                    maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                }
                native.save()
                native.translate(offsetPx, offsetPx)
                native.drawRoundRect(rect, radiusPx, radiusPx, darkPaint)
                native.restore()
            }
        }
        .clip(shape)
        .background(fill, shape)
        .drawWithContent {
            drawContent()
            val strokePx = 1.dp.toPx()
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(neu.topSpecular, Color.Transparent, neu.bottomRim),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                ),
                topLeft = Offset(strokePx / 2f, strokePx / 2f),
                size = Size(size.width - strokePx, size.height - strokePx),
                cornerRadius = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx()),
                style = Stroke(width = strokePx)
            )
        }
}

/**
 * Concave (inset / pressed-in) neumorphic surface with inner top-left shadow
 * and inner bottom-right highlight.
 */
fun Modifier.neumorphicInset(
    cornerRadius: Dp = 16.dp,
    depth: Dp = 4.dp,
    surfaceColor: Color? = null
): Modifier = composed {
    val neu = LocalNeumorphicColors.current
    val fill = surfaceColor ?: neu.recessedSurface
    val shape = RoundedCornerShape(cornerRadius)
    this
        .clip(shape)
        .background(fill, shape)
        .drawWithContent {
            drawContent()
            val strokePx = depth.toPx()
            val radiusPx = cornerRadius.toPx()
            // Top-left inner shadow
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        neu.darkShadow.copy(alpha = if (neu.isDark) 0.72f else 0.62f),
                        Color.Transparent,
                        Color.Transparent
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width * 0.65f, size.height * 0.65f)
                ),
                topLeft = Offset(-strokePx * 0.35f, -strokePx * 0.35f),
                size = Size(size.width + strokePx * 0.7f, size.height + strokePx * 0.7f),
                cornerRadius = CornerRadius(radiusPx, radiusPx),
                style = Stroke(width = strokePx * 1.4f)
            )
            // Bottom-right inner highlight
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Transparent,
                        neu.lightShadow.copy(alpha = if (neu.isDark) 0.55f else 0.85f)
                    ),
                    start = Offset(size.width * 0.35f, size.height * 0.35f),
                    end = Offset(size.width, size.height)
                ),
                topLeft = Offset(-strokePx * 0.35f, -strokePx * 0.35f),
                size = Size(size.width + strokePx * 0.7f, size.height + strokePx * 0.7f),
                cornerRadius = CornerRadius(radiusPx, radiusPx),
                style = Stroke(width = strokePx * 1.2f)
            )
        }
}

/**
 * Primary tactile neumorphic button with accent fill and soft outer shadow.
 */
@Composable
fun NeumorphicPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    cornerRadius: Dp = 18.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val elevation by animateDpAsState(
        targetValue = when {
            !enabled -> 2.dp
            pressed -> 2.dp
            else -> 5.dp
        },
        animationSpec = tween(120),
        label = "neuPrimaryElevation"
    )
    val bgColor = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
    val fgColor = if (enabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.72f)

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .neumorphicRaised(
                cornerRadius = cornerRadius,
                elevation = elevation,
                blurRadius = if (pressed) 6.dp else 12.dp,
                surfaceColor = bgColor
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides fgColor) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    content = content
                )
            }
        }
    }
}

/**
 * Secondary tactile neumorphic button: extruded from the base surface, presses inward on touch.
 */
@Composable
fun NeumorphicButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    cornerRadius: Dp = 16.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val neu = LocalNeumorphicColors.current
    val fgColor = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)

    val surfaceMod = if (pressed && enabled) {
        Modifier.neumorphicInset(cornerRadius = cornerRadius, depth = 3.dp)
    } else {
        Modifier.neumorphicRaised(
            cornerRadius = cornerRadius,
            elevation = if (enabled) 4.dp else 2.dp,
            blurRadius = if (enabled) 10.dp else 5.dp,
            surfaceColor = neu.surface
        )
    }

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 44.dp)
            .alpha(if (enabled) 1f else 0.65f)
            .then(surfaceMod)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides fgColor) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    content = content
                )
            }
        }
    }
}

/**
 * Neumorphic selectable chip: gently raised when unselected, concave inset when selected.
 */
@Composable
fun NeumorphicChip(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    cornerRadius: Dp = 14.dp,
    label: @Composable () -> Unit
) {
    val neu = LocalNeumorphicColors.current
    val textColor by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            selected -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(150),
        label = "neuChipText"
    )
    val chipMod = if (selected) {
        Modifier.neumorphicInset(
            cornerRadius = cornerRadius,
            depth = 3.dp,
            surfaceColor = neu.recessedSurface
        )
    } else {
        Modifier.neumorphicRaised(
            cornerRadius = cornerRadius,
            elevation = 3.dp,
            blurRadius = 8.dp,
            surfaceColor = neu.surface
        )
    }

    Box(
        modifier = modifier
            .padding(vertical = 3.dp)
            .alpha(if (enabled) 1f else 0.6f)
            .then(chipMod)
            .clickable(
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides textColor) {
            ProvideTextStyle(MaterialTheme.typography.labelMedium) {
                label()
            }
        }
    }
}
