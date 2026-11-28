package com.ravenxud.allegro.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import com.ravenxud.allegro.ui.theme.Motion

/**
 * 按压反馈：0.96 缩放 + 0.9 透明（令牌见 [Motion.Press]）。
 *
 * 用指针手势检测按下/抬起，**不消费事件**，所以可以和 `clickable` 共存，
 * 不需要在每个调用点把 InteractionSource 传给 clickable。
 */
fun Modifier.pressScale(
    enabled: Boolean = true,
    /**
     * 按下时的底色高亮（1.10.1）。
     *
     * 原来按下只有缩放、没有颜色反馈，所以"能按"这件事不明显。
     * 传 `Color.Transparent` 或 null 可关闭。
     *
     * 建议用 `onSurface.copy(alpha = 0.06f)`——淡到只作为反馈，不改变配色观感。
     */
    highlight: androidx.compose.ui.graphics.Color? = null,
    highlightShape: androidx.compose.ui.graphics.Shape =
        androidx.compose.foundation.shape.RoundedCornerShape(0.dp),
): Modifier = composed {
    if (!enabled) return@composed this
    var pressed by remember { mutableStateOf(false) }
    // 1.5.0：缩放改用弹簧——按下/抬起有"弹回"的手感，
    // 原来的 tween 是匀速进匀速出，显得生硬。
    val scale by animateFloatAsState(
        targetValue = if (pressed) Motion.Press.SCALE else 1f,
        animationSpec = Motion.Springs.Snappy,
        label = "pressScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (pressed) Motion.Press.ALPHA else 1f,
        animationSpec = tween(Motion.Press.DURATION),
        label = "pressAlpha",
    )
    // 按下底色的淡入淡出：用同一组 pressed 状态，不额外加指针监听
    val highlightAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = tween(Motion.Press.DURATION),
        label = "pressHighlight",
    )
    // 底色必须在 graphicsLayer 之前：让它跟着内容一起缩放，
    // 否则缩放时会在边缘露出一圈"不缩"的底色。
    val highlightMod = if (highlight != null &&
        highlight != androidx.compose.ui.graphics.Color.Transparent
    ) {
        Modifier.background(
            color = highlight.copy(alpha = highlight.alpha * highlightAlpha),
            shape = highlightShape,
        )
    } else {
        Modifier
    }
    this
        .then(highlightMod)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            this.alpha = alpha
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                pressed = true
                waitForUpOrCancellation()
                pressed = false
            }
        }
}
