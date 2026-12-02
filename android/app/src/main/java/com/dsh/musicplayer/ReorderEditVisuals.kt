package com.dsh.musicplayer

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** One short spring entrance per edit session, including for Lazy rows composed later. */
@Composable
internal fun rememberReorderEntranceScale(
    reorderMode: Boolean,
    entryGeneration: Int,
    identity: Any,
    position: Int,
): Animatable<Float, AnimationVector1D> {
    val context = LocalContext.current
    val animationsEnabled = remember(context, reorderMode) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) > 0f
    }
    val scale = remember(identity) { Animatable(1f) }
    val lastAnimatedGeneration = remember(identity) { mutableIntStateOf(entryGeneration) }
    LaunchedEffect(reorderMode, entryGeneration, identity) {
        if (reorderMode && animationsEnabled && lastAnimatedGeneration.intValue != entryGeneration) {
            lastAnimatedGeneration.intValue = entryGeneration
            scale.snapTo(0.96f)
            delay((position - 1).coerceIn(0, 10).toLong() * 24L)
            scale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.62f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        } else {
            scale.snapTo(1f)
        }
    }
    return scale
}

internal fun Modifier.reorderEditScale(
    entranceScale: Animatable<Float, AnimationVector1D>,
    dragging: Boolean,
): Modifier = graphicsLayer {
    val scale = if (dragging) 1.02f else entranceScale.value
    scaleX = scale
    scaleY = scale
}

@Composable
internal fun reorderEditBorder(reorderMode: Boolean, dragging: Boolean): BorderStroke? =
    if (reorderMode) {
        BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.primary.copy(alpha = if (dragging) 0.85f else 0.42f),
        )
    } else {
        null
    }

@Composable
internal fun reorderEditHandleColor(dragging: Boolean): Color =
    MaterialTheme.colorScheme.primary.copy(alpha = if (dragging) 1f else 0.78f)
