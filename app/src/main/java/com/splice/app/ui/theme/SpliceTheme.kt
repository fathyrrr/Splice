package com.splice.app.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.splice.app.R

/**
 * Pure Monochrome Studio design tokens (Splice v2).
 * OLED obsidian base with crisp high-contrast white type, layered translucent glass,
 * and one disciplined warm champagne precision accent.
 */
object SpliceColors {
    // Primary monochrome ink
    val Primary = Color(0xFFF6F6F8)
    val OnPrimary = Color(0xFF070709)
    val PrimaryContainer = Color(0xFF222228)
    val OnPrimaryContainer = Color(0xFFF6F6F8)

    // Single subtle precision accent (used sparingly: active beam, progress, seam)
    val Secondary = Color(0xFFE5B267)
    val OnSecondary = Color(0xFF0B0906)
    val SecondaryContainer = Color(0xFF241E15)
    val OnSecondaryContainer = Color(0xFFF5D8A8)

    val Tertiary = Color(0xFFA0A0AA)
    val OnTertiary = Color(0xFF070709)
    val TertiaryContainer = Color(0xFF1A1A20)
    val OnTertiaryContainer = Color(0xFFE6E6EC)

    // Semantic statuses (muted, refined, OLED-friendly)
    val Success = Color(0xFF5EE08C)
    val OnSuccess = Color(0xFF042612)
    val SuccessContainer = Color(0xFF122319)
    val OnSuccessContainer = Color(0xFFBBF7D0)

    val Warning = Color(0xFFF2C15A)
    val OnWarning = Color(0xFF281A02)
    val WarningContainer = Color(0xFF241E12)
    val OnWarningContainer = Color(0xFFFDE68A)

    val Error = Color(0xFFFF7A7A)
    val OnError = Color(0xFF2C0606)
    val ErrorContainer = Color(0xFF261214)
    val OnErrorContainer = Color(0xFFFECACA)

    // Deep OLED monochrome canvas
    val Background = Color(0xFF050507)
    val OnBackground = Color(0xFFF6F6F8)
    val Surface = Color(0xFF050507)
    val SurfaceDim = Color(0xFF030305)
    val SurfaceBright = Color(0xFF1D1D23)
    val SurfaceContainerLowest = Color(0xFF0A0A0E)
    val SurfaceContainerLow = Color(0xFF121217)
    val SurfaceContainer = Color(0xFF18181F)
    val SurfaceContainerHigh = Color(0xFF202029)
    val SurfaceContainerHighest = Color(0xFF2A2A34)

    val OnSurface = Color(0xFFF6F6F8)
    val OnSurfaceVariant = Color(0xFF9E9EA8)
    val TextTertiary = Color(0xFF6B6B75)
    val Outline = Color(0xFF4B4B55)
    val OutlineVariant = Color(0xFF23232A)

    val InverseSurface = Color(0xFFF6F6F8)
    val InverseOnSurface = Color(0xFF070709)
    val InversePrimary = Color(0xFF222228)

    // Translucent glass layers (intentionally semi-transparent so studio backdrop shows through!)
    val GlassSurface = Color(0x521C1C23)       // ~32% opacity smoky frosted panel
    val GlassSurfaceElevated = Color(0x7021212A) // ~44% opacity hero / nav glass
    val GlassSurfaceStrong = Color(0x9E14141A)   // ~62% opacity floating dock / sheets
    val GlassBorder = Color(0x22FFFFFF)        // Crisp specular hairline
    val GlassBorderStrong = Color(0x38FFFFFF)  // Stronger rim for hero / nav / primary pills
    val GlassHighlightTop = Color(0x2EFFFFFF)  // Top-edge light catch
    val GlassSubtleFill = Color(0x14FFFFFF)
    val GlassPillFill = Color(0x1CFFFFFF)
    val GlassPillActive = Color(0x2EFFFFFF)
}

/**
 * Bundled real studio fonts — overrides any custom phone system font completely.
 */
object SpliceFonts {
    val PlusJakartaSans = FontFamily(
        Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
        Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
        Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
        Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold)
    )

    val JetBrainsMono = FontFamily(
        Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
        Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
        Font(R.font.jetbrains_mono_semibold, FontWeight.SemiBold)
    )
}

@Immutable
data class SpliceSemanticColors(
    val success: Color = SpliceColors.Success,
    val onSuccess: Color = SpliceColors.OnSuccess,
    val successContainer: Color = SpliceColors.SuccessContainer,
    val onSuccessContainer: Color = SpliceColors.OnSuccessContainer,
    val warning: Color = SpliceColors.Warning,
    val onWarning: Color = SpliceColors.OnWarning,
    val warningContainer: Color = SpliceColors.WarningContainer,
    val onWarningContainer: Color = SpliceColors.OnWarningContainer,
    val monoMd: TextStyle = SpliceTypographyTokens.MonoMd,
    val monoSm: TextStyle = SpliceTypographyTokens.MonoSm,
)

val LocalSpliceExtras = staticCompositionLocalOf { SpliceSemanticColors() }

object SpliceSpacing {
    val GutterXs: Dp = 4.dp
    val GutterSm: Dp = 8.dp
    val GutterMd: Dp = 16.dp
    val GutterLg: Dp = 20.dp
    val GutterXl: Dp = 28.dp
    val Section: Dp = 32.dp
    val PageMargin: Dp = 18.dp
}

object SpliceTypographyTokens {
    val DisplayLg = TextStyle(
        fontFamily = SpliceFonts.PlusJakartaSans,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 40.sp,
        letterSpacing = (-1.1).sp
    )
    val DisplayLgMobile = TextStyle(
        fontFamily = SpliceFonts.PlusJakartaSans,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 33.sp,
        letterSpacing = (-0.7).sp
    )
    val HeadlineLg = TextStyle(
        fontFamily = SpliceFonts.PlusJakartaSans,
        fontWeight = FontWeight.Bold,
        fontSize = 23.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.45).sp
    )
    val HeadlineMd = TextStyle(
        fontFamily = SpliceFonts.PlusJakartaSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.3).sp
    )
    val TitleMd = TextStyle(
        fontFamily = SpliceFonts.PlusJakartaSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.1).sp
    )
    val TitleSm = TextStyle(
        fontFamily = SpliceFonts.PlusJakartaSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.05).sp
    )
    val BodyMd = TextStyle(
        fontFamily = SpliceFonts.PlusJakartaSans,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    )
    val BodySm = TextStyle(
        fontFamily = SpliceFonts.PlusJakartaSans,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.05.sp
    )
    val LabelLg = TextStyle(
        fontFamily = SpliceFonts.PlusJakartaSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    )
    val LabelSm = TextStyle(
        fontFamily = SpliceFonts.PlusJakartaSans,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.25.sp
    )
    val MonoMd = TextStyle(
        fontFamily = SpliceFonts.JetBrainsMono,
        fontWeight = FontWeight.Medium,
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
        letterSpacing = (-0.1).sp,
        fontFeatureSettings = "tnum"
    )
    val MonoSm = TextStyle(
        fontFamily = SpliceFonts.JetBrainsMono,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.1.sp,
        fontFeatureSettings = "tnum"
    )
}

private val SpliceDarkColorScheme = darkColorScheme(
    primary = SpliceColors.Primary,
    onPrimary = SpliceColors.OnPrimary,
    primaryContainer = SpliceColors.PrimaryContainer,
    onPrimaryContainer = SpliceColors.OnPrimaryContainer,
    secondary = SpliceColors.Secondary,
    onSecondary = SpliceColors.OnSecondary,
    secondaryContainer = SpliceColors.SecondaryContainer,
    onSecondaryContainer = SpliceColors.OnSecondaryContainer,
    tertiary = SpliceColors.Tertiary,
    onTertiary = SpliceColors.OnTertiary,
    tertiaryContainer = SpliceColors.TertiaryContainer,
    onTertiaryContainer = SpliceColors.OnTertiaryContainer,
    background = SpliceColors.Background,
    onBackground = SpliceColors.OnBackground,
    surface = SpliceColors.Surface,
    onSurface = SpliceColors.OnSurface,
    surfaceVariant = SpliceColors.SurfaceContainer,
    onSurfaceVariant = SpliceColors.OnSurfaceVariant,
    surfaceContainerLowest = SpliceColors.SurfaceContainerLowest,
    surfaceContainerLow = SpliceColors.SurfaceContainerLow,
    surfaceContainer = SpliceColors.SurfaceContainer,
    surfaceContainerHigh = SpliceColors.SurfaceContainerHigh,
    surfaceContainerHighest = SpliceColors.SurfaceContainerHighest,
    outline = SpliceColors.Outline,
    outlineVariant = SpliceColors.OutlineVariant,
    error = SpliceColors.Error,
    onError = SpliceColors.OnError,
    errorContainer = SpliceColors.ErrorContainer,
    onErrorContainer = SpliceColors.OnErrorContainer,
    inverseSurface = SpliceColors.InverseSurface,
    inverseOnSurface = SpliceColors.InverseOnSurface,
    inversePrimary = SpliceColors.InversePrimary
)

private val SpliceMaterialTypography = Typography(
    displayLarge = SpliceTypographyTokens.DisplayLg,
    displayMedium = SpliceTypographyTokens.DisplayLgMobile,
    headlineLarge = SpliceTypographyTokens.HeadlineLg,
    headlineMedium = SpliceTypographyTokens.HeadlineMd,
    titleMedium = SpliceTypographyTokens.TitleMd,
    titleSmall = SpliceTypographyTokens.TitleSm,
    bodyMedium = SpliceTypographyTokens.BodyMd,
    bodySmall = SpliceTypographyTokens.BodySm,
    labelLarge = SpliceTypographyTokens.LabelLg,
    labelSmall = SpliceTypographyTokens.LabelSm
)

val SpliceShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SpliceTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalSpliceExtras provides SpliceSemanticColors()) {
        MaterialTheme(
            colorScheme = SpliceDarkColorScheme,
            typography = SpliceMaterialTypography,
            shapes = SpliceShapes,
            content = content
        )
    }
}

object SpliceThemeExtras {
    val colors: SpliceSemanticColors
        @Composable get() = LocalSpliceExtras.current
}

/**
 * Pure Monochrome Studio atmospheric backdrop.
 * Renders subtle architectural light ribbons, soft monochrome orbs, and faint micro-grid
 * so translucent glass panels, floating nav bars, and the hero card visibly refract depth behind them.
 */
fun Modifier.ambientObsidianBackground(
    baseColor: Color = SpliceColors.Background,
    intensity: Float = 1f
): Modifier = this
    .background(baseColor)
    .drawBehind {
        val w = size.width
        val h = size.height
        val maxDim = maxOf(w, h)

        // Subtle overhead cool-white studio spotlight (makes top hero glass glow cleanly)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.16f * intensity),
                    Color.White.copy(alpha = 0.05f * intensity),
                    Color.Transparent
                ),
                center = Offset(w * 0.5f, h * 0.06f),
                radius = maxDim * 0.44f
            )
        )

        // Soft warm champagne edge bounce on right side
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    SpliceColors.Secondary.copy(alpha = 0.11f * intensity),
                    Color.Transparent
                ),
                center = Offset(w * 0.94f, h * 0.28f),
                radius = maxDim * 0.36f
            )
        )

        // Deep silver orb mid-left for visible glass translucency across cards
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.09f * intensity),
                    Color.Transparent
                ),
                center = Offset(w * 0.1f, h * 0.52f),
                radius = w * 0.55f
            ),
            center = Offset(w * 0.1f, h * 0.52f),
            radius = w * 0.55f
        )

        // Lower ambient glow behind the floating glass bottom navigation dock
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.10f * intensity),
                    Color.Transparent
                ),
                center = Offset(w * 0.5f, h * 0.95f),
                radius = w * 0.72f
            )
        )

        // Architectural diagonal light ribbon (very subtle, pure monochrome glass aesthetic)
        val ribbon = Path().apply {
            moveTo(0f, h * 0.19f)
            lineTo(w, h * 0.07f)
            lineTo(w, h * 0.22f)
            lineTo(0f, h * 0.34f)
            close()
        }
        drawPath(
            path = ribbon,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.0f),
                    Color.White.copy(alpha = 0.055f * intensity),
                    Color.White.copy(alpha = 0.0f)
                ),
                start = Offset(0f, h * 0.26f),
                end = Offset(w, h * 0.12f)
            )
        )

        // Whisper-quiet precision architectural grid lines
        val step = 44.dp.toPx()
        var x = step
        while (x < w) {
            drawLine(
                color = Color.White.copy(alpha = 0.022f * intensity),
                start = Offset(x, 0f),
                end = Offset(x, h),
                strokeWidth = 1f
            )
            x += step
        }
        var y = step
        while (y < h) {
            drawLine(
                color = Color.White.copy(alpha = 0.018f * intensity),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1f
            )
            y += step
        }
    }

/**
 * Refined translucent glass panel: background visibly glows through while a top specular sheen
 * and crisp hairline gradient border keep contrast razor-sharp.
 */
fun Modifier.glassPanel(
    shape: Shape = RoundedCornerShape(22.dp),
    containerColor: Color = SpliceColors.GlassSurface,
    borderColor: Color = SpliceColors.GlassBorder,
    showSpecularHighlight: Boolean = true
): Modifier = this
    .clip(shape)
    .background(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (showSpecularHighlight) 0.09f else 0.04f),
                Color.White.copy(alpha = 0.02f),
                Color.Black.copy(alpha = 0.10f)
            )
        ),
        shape = shape
    )
    .background(containerColor, shape)
    .border(
        width = 0.9.dp,
        brush = Brush.verticalGradient(
            colors = listOf(
                borderColor.copy(alpha = (borderColor.alpha * 1.4f).coerceAtMost(0.5f)),
                borderColor,
                borderColor.copy(alpha = borderColor.alpha * 0.45f)
            )
        ),
        shape = shape
    )
    .drawWithContent {
        drawContent()
        if (showSpecularHighlight) {
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        SpliceColors.GlassHighlightTop,
                        Color.Transparent
                    )
                ),
                topLeft = Offset.Zero,
                size = Size(size.width, 1.4f)
            )
        }
    }

/**
 * Tactile spring scale press animation + subtle haptic tick for modern mobile app feel.
 */
fun Modifier.bounceClick(
    enabled: Boolean = true,
    pressedScale: Float = 0.965f,
    haptic: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 520f),
        label = "bounceScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                if (haptic) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
        )
}
