package com.splice.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.splice.app.ui.theme.SpliceColors
import com.splice.app.ui.theme.SpliceSpacing
import com.splice.app.ui.theme.SpliceTypographyTokens
import com.splice.app.ui.theme.bounceClick
import com.splice.app.ui.theme.glassPanel
import kotlin.math.sin

/**
 * Bespoke monochrome geometric Splice brand emblem rendered cleanly in Canvas.
 * Matches the adaptive launcher icon (offset split capsule planes + precision champagne seam).
 */
@Composable
fun SpliceLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    accentColor: Color = SpliceColors.Secondary,
    primaryColor: Color = SpliceColors.Primary,
    seamProgress: Float = 1f,
    separationOffset: Float = 0f
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = minOf(w, h) / 108f
        val shift = separationOffset * 8f * s

        // Upper-left sliced plane
        val upper = Path().apply {
            moveTo(30f * s - shift, 27f * s - shift * 0.5f)
            lineTo(74f * s - shift, 27f * s - shift * 0.5f)
            cubicTo(78f * s - shift, 27f * s - shift * 0.5f, 80f * s - shift, 31f * s - shift * 0.5f, 77f * s - shift, 34f * s - shift * 0.5f)
            lineTo(42f * s - shift, 56f * s - shift * 0.5f)
            cubicTo(37f * s - shift, 59f * s - shift * 0.5f, 30f * s - shift, 55.5f * s - shift * 0.5f, 30f * s - shift, 49.5f * s - shift * 0.5f)
            close()
        }
        drawPath(path = upper, color = primaryColor)

        // Lower-right sliced plane
        val lower = Path().apply {
            moveTo(78f * s + shift, 81f * s + shift * 0.5f)
            lineTo(34f * s + shift, 81f * s + shift * 0.5f)
            cubicTo(30f * s + shift, 81f * s + shift * 0.5f, 28f * s + shift, 77f * s + shift * 0.5f, 31f * s + shift, 74f * s + shift * 0.5f)
            lineTo(66f * s + shift, 52f * s + shift * 0.5f)
            cubicTo(71f * s + shift, 49f * s + shift * 0.5f, 78f * s + shift, 52.5f * s + shift * 0.5f, 78f * s + shift, 58.5f * s + shift * 0.5f)
            close()
        }
        drawPath(path = lower, color = primaryColor)

        // Diagonal precision splice seam
        if (seamProgress > 0f) {
            val sx = 24f * s
            val sy = 71f * s
            val ex = sx + (84f * s - sx) * seamProgress.coerceIn(0f, 1f)
            val ey = sy + (37f * s - sy) * seamProgress.coerceIn(0f, 1f)
            drawLine(
                color = accentColor,
                start = Offset(sx, sy),
                end = Offset(ex, ey),
                strokeWidth = 3.6f * s,
                cap = StrokeCap.Round
            )
            if (seamProgress > 0.55f) {
                drawCircle(
                    color = accentColor,
                    radius = 3.6f * s * ((seamProgress - 0.55f) / 0.45f).coerceIn(0f, 1f),
                    center = Offset(54f * s, 54f * s)
                )
            }
        }
    }
}

/**
 * Minimal animated equalizer bars indicating active download/processing.
 */
@Composable
fun LiveWaveformPulse(
    modifier: Modifier = Modifier,
    color: Color = SpliceColors.Secondary,
    barCount: Int = 4,
    maxHeight: Dp = 14.dp
) {
    val transition = rememberInfiniteTransition(label = "waveform")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )
    Canvas(
        modifier = modifier
            .height(maxHeight)
            .width((barCount * 5).dp)
    ) {
        val barWidth = 2.6.dp.toPx()
        val gap = (size.width - barCount * barWidth) / (barCount - 1).coerceAtLeast(1)
        for (i in 0 until barCount) {
            val amp = 0.28f + 0.72f * ((sin(phase + i * 1.15f) + 1f) / 2f)
            val bh = size.height * amp
            drawRoundRect(
                color = color,
                topLeft = Offset(i * (barWidth + gap), (size.height - bh) / 2f),
                size = Size(barWidth, bh),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun GlassTopBar(
    modifier: Modifier = Modifier,
    leading: @Composable RowScope.() -> Unit = {},
    title: @Composable RowScope.() -> Unit,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SpliceSpacing.PageMargin, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f, fill = false)
        ) {
            leading()
            title()
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = actions
        )
    }
}

@Composable
fun GlassSectionCard(
    modifier: Modifier = Modifier,
    containerColor: Color = SpliceColors.GlassSurface,
    borderColor: Color = SpliceColors.GlassBorder,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(22.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassPanel(
                shape = shape,
                containerColor = containerColor,
                borderColor = borderColor
            ),
        content = content
    )
}

@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = SpliceColors.OnSurfaceVariant,
    containerColor: Color = Color.Transparent,
    borderColor: Color = Color.Transparent,
    sizeDp: Int = 38
) {
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(containerColor)
            .then(
                if (borderColor != Color.Transparent) {
                    Modifier.border(0.8.dp, borderColor, CircleShape)
                } else {
                    Modifier
                }
            )
            .bounceClick(pressedScale = 0.88f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size((sizeDp * 0.48f).dp)
        )
    }
}

@Composable
fun StatusDot(
    color: Color,
    modifier: Modifier = Modifier,
    pulsing: Boolean = false
) {
    if (pulsing) {
        val transition = rememberInfiniteTransition(label = "dotPulse")
        val alpha by transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(900),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dotAlpha"
        )
        Box(
            modifier = modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = alpha))
        )
    } else {
        Box(
            modifier = modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
    }
}

@Composable
fun StatusBadgePill(
    label: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
    pulsing: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val clickMod = if (onClick != null) Modifier.bounceClick(onClick = onClick) else Modifier
    Row(
        modifier = modifier
            .then(clickMod)
            .glassPanel(
                shape = CircleShape,
                containerColor = SpliceColors.GlassSurface,
                borderColor = SpliceColors.GlassBorder
            )
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        StatusDot(color = dotColor, pulsing = pulsing)
        Text(
            text = label,
            style = SpliceTypographyTokens.MonoSm,
            color = SpliceColors.OnSurface
        )
    }
}

@Composable
fun SectionHeaderRow(
    title: String,
    trailing: String? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title.uppercase(),
            style = SpliceTypographyTokens.MonoSm,
            color = SpliceColors.OnSurfaceVariant
        )
        if (trailing != null) {
            Text(
                text = trailing,
                style = SpliceTypographyTokens.MonoSm,
                color = SpliceColors.TextTertiary
            )
        }
    }
}

@Composable
fun <T> SegmentedPillSelector(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    iconForOption: ((T) -> ImageVector)? = null
) {
    val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .glassPanel(
                shape = CircleShape,
                containerColor = Color(0x45121218),
                borderColor = SpliceColors.GlassBorder
            )
            .padding(4.dp)
    ) {
        val segmentWidth = maxWidth / options.size.coerceAtLeast(1)
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
            label = "segSlide"
        )

        // Smooth sliding monochrome glass indicator
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(SpliceColors.Primary)
        )

        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEach { (value, label) ->
                val isSelected = value == selected
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) SpliceColors.OnPrimary else SpliceColors.OnSurfaceVariant,
                    animationSpec = tween(160),
                    label = "segColor"
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .clickable { onSelect(value) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    val icon = iconForOption?.invoke(value)
                    if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun GlassSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .glassPanel(shape = RoundedCornerShape(20.dp))
            .bounceClick(pressedScale = 0.985f) { onCheckedChange(!checked) }
            .padding(horizontal = SpliceSpacing.GutterMd, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = SpliceSpacing.GutterMd),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = SpliceColors.OnSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = SpliceColors.OnSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = SpliceColors.OnPrimary,
                checkedTrackColor = SpliceColors.Primary,
                uncheckedThumbColor = SpliceColors.OnSurfaceVariant,
                uncheckedTrackColor = SpliceColors.SurfaceContainerHighest.copy(alpha = 0.65f),
                uncheckedBorderColor = SpliceColors.GlassBorder
            )
        )
    }
}

@Composable
fun PrimaryPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    heightDp: Int = 52
) {
    val bg = if (enabled) SpliceColors.Primary else SpliceColors.SurfaceContainerHigh.copy(alpha = 0.7f)
    val fg = if (enabled) SpliceColors.OnPrimary else SpliceColors.TextTertiary
    Row(
        modifier = modifier
            .height(heightDp.dp)
            .clip(CircleShape)
            .background(bg)
            .bounceClick(enabled = enabled, pressedScale = 0.96f, onClick = onClick)
            .padding(horizontal = SpliceSpacing.GutterLg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SmallPillActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false
) {
    val bg = if (emphasized) SpliceColors.Primary else SpliceColors.GlassPillFill
    val fg = if (emphasized) SpliceColors.OnPrimary else SpliceColors.OnSurface
    Box(
        modifier = modifier
            .height(32.dp)
            .clip(CircleShape)
            .background(bg)
            .border(
                0.7.dp,
                if (emphasized) Color.Transparent else SpliceColors.GlassBorder,
                CircleShape
            )
            .bounceClick(pressedScale = 0.93f, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            maxLines = 1
        )
    }
}

/**
 * Floating translucent glass bottom navigation pill with smooth animated active indicator
 * and optional queue badge count.
 */
data class FloatingNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val badgeCount: Int = 0
)

@Composable
fun FloatingGlassNavBar(
    items: List<FloatingNavItem>,
    selectedRoute: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedIndex = items.indexOfFirst { it.route == selectedRoute }.coerceAtLeast(0)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(66.dp)
            .glassPanel(
                shape = CircleShape,
                containerColor = SpliceColors.GlassSurfaceStrong,
                borderColor = SpliceColors.GlassBorderStrong
            )
            .padding(6.dp)
    ) {
        val itemWidth = maxWidth / items.size.coerceAtLeast(1)
        val slideX by animateDpAsState(
            targetValue = itemWidth * selectedIndex,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 400f),
            label = "navSlide"
        )

        // Crisp frosted active pill behind current destination
        Box(
            modifier = Modifier
                .offset(x = slideX)
                .width(itemWidth)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(SpliceColors.Primary)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val isSelected = item.route == selectedRoute
                val fg by animateColorAsState(
                    targetValue = if (isSelected) SpliceColors.OnPrimary else SpliceColors.OnSurfaceVariant,
                    animationSpec = tween(160),
                    label = "navFg"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .bounceClick(pressedScale = 0.92f) { onSelect(item.route) },
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = fg,
                            modifier = Modifier.size(20.dp)
                        )
                        if (item.badgeCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 8.dp, y = (-4).dp)
                                    .height(15.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) SpliceColors.OnPrimary else SpliceColors.Secondary)
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (item.badgeCount > 9) "9+" else item.badgeCount.toString(),
                                    style = SpliceTypographyTokens.MonoSm.copy(
                                        fontSize = androidx.compose.ui.unit.TextUnit(9f, androidx.compose.ui.unit.TextUnitType.Sp),
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (isSelected) SpliceColors.Primary else SpliceColors.OnSecondary
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = androidx.compose.ui.unit.TextUnit(10f, androidx.compose.ui.unit.TextUnitType.Sp),
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = fg,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
