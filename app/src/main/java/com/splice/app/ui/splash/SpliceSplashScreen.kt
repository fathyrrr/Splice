package com.splice.app.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.splice.app.ui.components.SpliceLogoMark
import com.splice.app.ui.theme.SpliceColors
import com.splice.app.ui.theme.SpliceFonts
import com.splice.app.ui.theme.SpliceTypographyTokens
import com.splice.app.ui.theme.ambientObsidianBackground
import com.splice.app.ui.theme.glassPanel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Animated monochrome studio cold-launch splash screen.
 * Choreography (~1.4s total):
 * 1. S-cut geometric emblem splits together with spring physics.
 * 2. Diagonal champagne seam slices cleanly across the emblem.
 * 3. Wordmark "SPLICE" & mono tagline fade upward cleanly.
 * 4. Whole curtain lifts and dissolves smoothly into the live Hero Capture screen.
 */
@Composable
fun SpliceSplashScreen(
    onFinished: () -> Unit
) {
    val logoScale = remember { Animatable(0.76f) }
    val logoAlpha = remember { Animatable(0f) }
    val separation = remember { Animatable(1.6f) }
    val seamProgress = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val textOffsetY = remember { Animatable(16f) }
    val exitAlpha = remember { Animatable(1f) }
    val exitScale = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        launch {
            logoAlpha.animateTo(1f, animationSpec = tween(260))
        }
        launch {
            logoScale.animateTo(1f, animationSpec = spring(dampingRatio = 0.62f, stiffness = 280f))
        }
        launch {
            separation.animateTo(0f, animationSpec = spring(dampingRatio = 0.68f, stiffness = 220f))
        }
        delay(220L)
        seamProgress.animateTo(1f, animationSpec = tween(360, easing = FastOutSlowInEasing))
        launch {
            textAlpha.animateTo(1f, animationSpec = tween(300, easing = FastOutSlowInEasing))
        }
        launch {
            textOffsetY.animateTo(0f, animationSpec = tween(340, easing = FastOutSlowInEasing))
        }
        delay(560L)
        launch {
            exitScale.animateTo(1.06f, animationSpec = tween(300, easing = FastOutSlowInEasing))
        }
        exitAlpha.animateTo(0f, animationSpec = tween(300, easing = FastOutSlowInEasing))
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = exitAlpha.value
                scaleX = exitScale.value
                scaleY = exitScale.value
            }
            .ambientObsidianBackground(intensity = 1.25f),
        contentAlignment = Alignment.Center
    ) {
        // Soft central radial studio aura
        Box(
            modifier = Modifier
                .size(260.dp)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.14f),
                            SpliceColors.Secondary.copy(alpha = 0.06f),
                            Color.Transparent
                        )
                    )
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .alpha(logoAlpha.value)
                    .scale(logoScale.value)
                    .glassPanel(
                        shape = RoundedCornerShape(26.dp),
                        containerColor = SpliceColors.GlassSurfaceElevated,
                        borderColor = SpliceColors.GlassBorderStrong
                    ),
                contentAlignment = Alignment.Center
            ) {
                SpliceLogoMark(
                    size = 64.dp,
                    seamProgress = seamProgress.value,
                    separationOffset = separation.value
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    alpha = textAlpha.value
                    translationY = textOffsetY.value
                }
            ) {
                Text(
                    text = "SPLICE",
                    fontFamily = SpliceFonts.PlusJakartaSans,
                    fontWeight = FontWeight.Bold,
                    fontSize = 26.sp,
                    letterSpacing = 6.sp,
                    color = SpliceColors.Primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "PERSONAL MEDIA STUDIO",
                    style = SpliceTypographyTokens.MonoSm.copy(letterSpacing = 2.sp),
                    color = SpliceColors.OnSurfaceVariant
                )
            }
        }
    }
}
