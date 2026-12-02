package com.dsh.musicplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.roundToLong

internal fun playbackFraction(position: Long, duration: Long): Float =
    if (duration <= 0L) 0f else (position.coerceIn(0L, duration).toDouble() / duration.toDouble()).toFloat()

internal fun playbackPositionForFraction(fraction: Float, duration: Long): Long {
    if (duration <= 0L) return 0L
    return (fraction.coerceIn(0f, 1f).toDouble() * duration.toDouble()).roundToLong().coerceIn(0L, duration)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaybackSeekBar(
    position: Long,
    duration: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(duration) {
        if (duration <= 0L) dragFraction = null
    }
    val fraction = dragFraction ?: playbackFraction(position, duration)
    val shownPosition = if (dragFraction != null) playbackPositionForFraction(fraction, duration) else position
    val enabled = duration > 0L
    val colors = SliderDefaults.colors(
        activeTrackColor = MaterialTheme.colorScheme.primary,
        inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
        disabledActiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
        disabledInactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    )

    Column(modifier = modifier) {
        Slider(
            value = fraction,
            onValueChange = { if (enabled) dragFraction = it },
            onValueChangeFinished = {
                if (enabled) {
                    val target = playbackPositionForFraction(dragFraction ?: fraction, duration)
                    dragFraction = null
                    onSeek(target)
                }
            },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            colors = colors,
            thumb = {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .shadow(if (dragFraction != null) 6.dp else 3.dp, CircleShape)
                        .background(
                            if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            CircleShape,
                        )
                        .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                )
            },
            track = { state ->
                SliderDefaults.Track(
                    sliderState = state,
                    modifier = Modifier.height(6.dp),
                    colors = colors,
                    thumbTrackGapSize = 0.dp,
                )
            },
        )
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                formatSeekTime(shownPosition),
                color = if (dragFraction != null) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = if (dragFraction != null) FontWeight.SemiBold else FontWeight.Normal,
            )
            Spacer(Modifier.weight(1f))
            Text(
                formatSeekTime(duration),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
        }
    }
}

private fun formatSeekTime(milliseconds: Long): String {
    if (milliseconds <= 0L) return "00:00"
    val totalSeconds = milliseconds / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }
}
