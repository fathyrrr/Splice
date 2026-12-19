package com.splice.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Exact design tokens extracted from the Stitch Obsidian Glass design system.
 */
object SpliceColors {
    val Primary = Color(0xFFF4F4F5)
    val OnPrimary = Color(0xFF0D0D0F)
    val PrimaryContainer = Color(0xFF27272E)
    val OnPrimaryContainer = Color(0xFFF4F4F5)

    val Secondary = Color(0xFFE4A853)
    val OnSecondary = Color(0xFF0D0D0F)
    val SecondaryContainer = Color(0xFF262118)
    val OnSecondaryContainer = Color(0xFFF3D399)

    val Tertiary = Color(0xFFA1A1AA)
    val OnTertiary = Color(0xFF0D0D0F)
    val TertiaryContainer = Color(0xFF1F1F26)
    val OnTertiaryContainer = Color(0xFFE4E4E7)

    val Success = Color(0xFF4ADE80)
    val OnSuccess = Color(0xFF052E16)
    val SuccessContainer = Color(0xFF14261C)
    val OnSuccessContainer = Color(0xFFBBF7D0)

    val Warning = Color(0xFFFBBF24)
    val OnWarning = Color(0xFF291800)
    val WarningContainer = Color(0xFF261F12)
    val OnWarningContainer = Color(0xFFFDE68A)

    val Error = Color(0xFFF87171)
    val OnError = Color(0xFF2D0606)
    val ErrorContainer = Color(0xFF2A1517)
    val OnErrorContainer = Color(0xFFFECACA)

    val Background = Color(0xFF0D0D0F)
    val OnBackground = Color(0xFFF4F4F5)

    val Surface = Color(0xFF0D0D0F)
    val SurfaceDim = Color(0xFF09090B)
    val SurfaceBright = Color(0xFF1D1D22)
    val SurfaceContainerLowest = Color(0xFF121215)
    val SurfaceContainerLow = Color(0xFF17171B)
    val SurfaceContainer = Color(0xFF1D1D22)
    val SurfaceContainerHigh = Color(0xFF24242A)
    val SurfaceContainerHighest = Color(0xFF2D2D35)

    val OnSurface = Color(0xFFF4F4F5)
    val OnSurfaceVariant = Color(0xFFA1A1AA)
    val Outline = Color(0xFF52525B)
    val OutlineVariant = Color(0xFF27272E)

    val InverseSurface = Color(0xFFF4F4F5)
    val InverseOnSurface = Color(0xFF0D0D0F)
    val InversePrimary = Color(0xFF27272E)

    // Translucent glass borders & fills matching Stitch Tailwind tokens
    val GlassSurface = Color(0x9917171B)       // surface-container-low/60
    val GlassSurfaceStrong = Color(0xBF1D1D22) // surface-container/75
    val GlassBorder = Color(0x1AF4F4F5)        // on-surface/10
    val GlassBorderStrong = Color(0x26F4F4F5)  // on-surface/15
    val GlassHighlightTop = Color(0x12FFFFFF)  // inset top 1px shimmer
    val GlassSubtleFill = Color(0x14F4F4F5)    // on-surface/8
    val GlassPillFill = Color(0x1AF4F4F5)      // on-surface/10
    val GlassPillActive = Color(0x26F4F4F5)    // on-surface/15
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
    val PageMargin: Dp = 16.dp
}

object SpliceTypographyTokens {
    private val DisplayFamily = FontFamily.SansSerif
    private val MonoFamily = FontFamily.Monospace

    val DisplayLg = TextStyle(
        fontFamily = DisplayFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp
    )
    val DisplayLgMobile = TextStyle(
        fontFamily = DisplayFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.3).sp
    )
    val HeadlineLg = TextStyle(
        fontFamily = DisplayFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp
    )
    val HeadlineMd = TextStyle(
        fontFamily = DisplayFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.15).sp
    )
    val TitleMd = TextStyle(
        fontFamily = DisplayFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.sp
    )
    val TitleSm = TextStyle(
        fontFamily = DisplayFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    )
    val BodyMd = TextStyle(
        fontFamily = DisplayFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    )
    val BodySm = TextStyle(
        fontFamily = DisplayFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp
    )
    val LabelLg = TextStyle(
        fontFamily = DisplayFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    )
    val LabelSm = TextStyle(
        fontFamily = DisplayFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp
    )
    val MonoMd = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum"
    )
    val MonoSm = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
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
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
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
 * Ambient obsidian radial glow background matching the Stitch HTML specification.
 */
fun Modifier.ambientObsidianBackground(
    baseColor: Color = SpliceColors.Surface
): Modifier = this
    .background(baseColor)
    .drawBehind {
        val w = size.width
        val h = size.height
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x14F4F4F5), Color.Transparent),
                center = Offset(w * 0.15f, h * 0.08f),
                radius = maxOf(w, h) * 0.48f
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x12E4A853), Color.Transparent),
                center = Offset(w * 0.88f, h * 0.36f),
                radius = maxOf(w, h) * 0.50f
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x0DF4F4F5), Color.Transparent),
                center = Offset(w * 0.25f, h * 0.82f),
                radius = maxOf(w, h) * 0.52f
            )
        )
    }

/**
 * Translucent obsidian glass card styling with 1dp border and subtle top highlight.
 */
fun Modifier.glassPanel(
    shape: Shape = RoundedCornerShape(16.dp),
    containerColor: Color = SpliceColors.GlassSurface,
    borderColor: Color = SpliceColors.GlassBorder
): Modifier = this
    .clip(shape)
    .background(containerColor, shape)
    .border(1.dp, borderColor, shape)
    .drawBehind {
        drawLine(
            color = SpliceColors.GlassHighlightTop,
            start = Offset(0f, 1f),
            end = Offset(size.width, 1f),
            strokeWidth = 1.5f
        )
    }
