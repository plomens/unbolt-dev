package com.unbolt.dev

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput

object OneUiMotion {
    val snappySpring = spring<Float>(
        dampingRatio = 0.72f,
        stiffness = Spring.StiffnessMedium
    )
    val gentleSpring = spring<Float>(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessMediumLow
    )
}

@Composable
fun rememberOneUiSpring(
    target: Float,
    dampingRatio: Float = 0.72f,
    stiffness: Float = Spring.StiffnessMedium
): Float {
    val value by animateFloatAsState(
        targetValue = target,
        animationSpec = spring(dampingRatio = dampingRatio, stiffness = stiffness),
        label = "oneUiSpringValue"
    )
    return value
}

fun Modifier.oneUiPressScale(pressedScale: Float = 0.96f): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = OneUiMotion.snappySpring,
        label = "oneUiPressScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    try {
                        tryAwaitRelease()
                    } finally {
                        pressed = false
                    }
                }
            )
        }
}

@Composable
fun OneUiAnimatedText(
    text: String,
    modifier: Modifier = Modifier,
    content: @Composable (String) -> Unit
) {
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            fadeIn(animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)) togetherWith
                fadeOut(animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium))
        },
        label = "oneUiAnimatedText",
        modifier = modifier
    ) { target ->
        content(target)
    }
}
