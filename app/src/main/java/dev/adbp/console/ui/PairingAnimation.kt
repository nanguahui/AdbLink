package dev.adbp.console.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 配对等待时的扩散圆圈动画：三圈依次向外扩散并淡出，中间一个小实心点。
 */
@Composable
fun PairingPulse(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
) {
    val transition = rememberInfiniteTransition(label = "pairingPulse")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pairingPulseProgress",
    )
    Canvas(modifier = modifier.size(size)) {
        val maxRadius = this.size.minDimension / 2f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        for (i in 0 until 3) {
            val phase = (progress + i / 3f) % 1f
            val radius = maxRadius * (0.25f + 0.75f * phase)
            val alpha = (1f - phase).coerceIn(0f, 1f)
            drawCircle(
                color = color.copy(alpha = alpha * 0.8f),
                radius = radius,
                center = center,
                style = Stroke(width = (maxRadius * 0.08f).coerceAtLeast(1f)),
            )
        }
        drawCircle(color = color.copy(alpha = 0.9f), radius = maxRadius * 0.12f, center = center)
    }
}
