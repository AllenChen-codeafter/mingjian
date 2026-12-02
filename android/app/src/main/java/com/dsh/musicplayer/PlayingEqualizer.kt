package com.dsh.musicplayer

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import kotlin.math.sin

private const val EqualizerBarCount = 4
private const val EqualizerTurn = 6.2831855f
private const val MinBarHeight = 0.22f
private const val MaxBarHeight = 0.94f

private val BarPhases = floatArrayOf(0.0f, 1.4f, 3.1f, 4.5f)
private val BarFrequenciesHz = floatArrayOf(1.05f, 0.78f, 1.28f, 0.92f)
private val PausedBarHeights = floatArrayOf(0.12f, 0.30f, 0.20f, 0.38f)

/** Decorative playback indicator; callers own its accessibility description. */
@Composable
internal fun PlayingEqualizer(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    // This state is read by Canvas' draw lambda, so frames invalidate drawing rather
    // than recomposing the containing row. Cancelling playback also cancels the clock.
    val animationTimeNanos = remember { mutableLongStateOf(0L) }
    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            val startTimeNanos = withFrameNanos { it }
            while (true) {
                animationTimeNanos.longValue = withFrameNanos { frameTimeNanos ->
                    frameTimeNanos - startTimeNanos
                }
            }
        }
    }

    Canvas(modifier = modifier) {
        val elapsedSeconds = animationTimeNanos.longValue / 1_000_000_000f
        val barWidth = size.width / (EqualizerBarCount * 2 - 1)
        repeat(EqualizerBarCount) { index ->
            val animatedHeight = if (isPlaying) {
                val angle = elapsedSeconds * BarFrequenciesHz[index] * EqualizerTurn +
                    BarPhases[index]
                (sin(angle) + 1f) * 0.5f
            } else {
                PausedBarHeights[index]
            }
            val heightFraction = MinBarHeight + (MaxBarHeight - MinBarHeight) * animatedHeight
            val barHeight = size.height * heightFraction
            drawRoundRect(
                color = color,
                topLeft = Offset(
                    x = index * barWidth * 2f,
                    y = size.height - barHeight,
                ),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f),
            )
        }
    }
}
