package com.dsh.musicplayer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember

/** Smooth cover rotation that freezes at its current angle when playback pauses. */
@Composable
internal fun rememberPlayingRotation(active: Boolean): Float {
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(active) {
        if (active) {
            while (true) {
                val start = rotation.value
                rotation.animateTo(
                    targetValue = start + 360f,
                    animationSpec = tween(durationMillis = 14_000, easing = LinearEasing),
                )
                rotation.snapTo(start)
            }
        }
    }
    return rotation.value
}
