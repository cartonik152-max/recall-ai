package com.recallai.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.recallai.app.ui.theme.LocalRecallPrefs
import kotlinx.coroutines.delay
import kotlin.math.min

/**
 * Recall's motion language — calm, short, never looping while studying:
 *  - [appear]: content fades in and rises 16 dp when a screen opens, staggered by [index] (max ~0.4 s total).
 *  - [shakeOnChange]: a short horizontal shake (wrong answer).
 *  - [popOnChange]: a quick scale pop (correct answer, flipped card).
 * Everything is skipped when "Reduce motion" (or the system animation setting) is on.
 */
@Composable
fun Modifier.appear(index: Int = 0): Modifier {
    if (LocalRecallPrefs.current.reducedMotion) return this
    val progress = remember { Animatable(0f) }
    val rise = with(LocalDensity.current) { 16.dp.toPx() }
    LaunchedEffect(Unit) {
        delay(min(index, 8) * 45L)
        progress.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
    }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * rise
    }
}

/** Shakes horizontally once each time [key] changes to a non-null value. */
@Composable
fun Modifier.shakeOnChange(key: Any?): Modifier {
    if (LocalRecallPrefs.current.reducedMotion) return this
    val offset = remember { Animatable(0f) }
    val amp = with(LocalDensity.current) { 7.dp.toPx() }
    LaunchedEffect(key) {
        if (key == null) return@LaunchedEffect
        for (f in listOf(1f, -0.8f, 0.55f, -0.3f, 0f)) offset.animateTo(f * amp, tween(55))
    }
    return graphicsLayer { translationX = offset.value }
}

/** A quick, springy scale pop each time [key] changes to a non-null value. */
@Composable
fun Modifier.popOnChange(key: Any?): Modifier {
    if (LocalRecallPrefs.current.reducedMotion) return this
    val scale = remember { Animatable(1f) }
    LaunchedEffect(key) {
        if (key == null) return@LaunchedEffect
        scale.snapTo(0.94f)
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
    }
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}
