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
import androidx.compose.ui.draw.drawWithContent
import kotlinx.coroutines.launch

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
    /**
     * 1.24.0：**Canvas 涟漪**（从触点扩散）。
     *
     * 与 Material ripple 的区别：零布局、支持多点、结束时收缩。
     * 默认关闭——不是所有按压都需要涟漪（小图标会显得吵），
     * 卡片/大行建议打开。
     */
    ripple: Boolean = false,
    rippleColor: androidx.compose.ui.graphics.Color =
        androidx.compose.ui.graphics.Color.Unspecified,
): Modifier = composed {
    if (!enabled) return@composed this
    var pressed by remember { mutableStateOf(false) }

    // 1.28.0 性能（M5）：**ripple 相关状态只在需要时创建**。
    // 原来无论 ripple 开关都建 Animatable + rememberCoroutineScope +
    // 一个 nullable Offset State —— 长列表里每个可点项都白占一份。
    val rippleState = if (ripple) remember { RippleState() } else null
    val rippleScope = if (ripple) {
        androidx.compose.runtime.rememberCoroutineScope()
    } else {
        null
    }
    val effectiveRippleColor = if (rippleColor == androidx.compose.ui.graphics.Color.Unspecified) {
        top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.primary
    } else {
        rippleColor
    }

    // 1.5.0：缩放改用弹簧——按下/抬起有"弹回"的手感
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
    val highlightAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = tween(Motion.Press.DURATION),
        label = "pressHighlight",
    )
    // 底色必须在 graphicsLayer 之前：让它跟着内容一起缩放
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
        .then(
            if (rippleState != null) {
                Modifier.drawWithContent {
                    drawContent()
                    val c = rippleState.center.value ?: return@drawWithContent
                    val p = rippleState.anim.value
                    if (p <= 0.001f || p >= 0.999f) return@drawWithContent
                    val maxR = kotlin.math.hypot(
                        size.width.toDouble(),
                        size.height.toDouble(),
                    ).toFloat()
                    val radius = androidx.compose.animation.core.FastOutSlowInEasing
                        .transform(p.coerceIn(0f, 1f)) * maxR
                    val a = if (p < 0.15f) {
                        0.16f * (p / 0.15f)
                    } else {
                        0.16f * (1f - (p - 0.15f) / 0.85f)
                    }
                    if (a > 0.004f) {
                        drawCircle(
                            color = effectiveRippleColor.copy(alpha = a),
                            radius = radius,
                            center = c,
                        )
                    }
                }
            } else {
                Modifier
            },
        )
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                pressed = true
                if (rippleState != null && rippleScope != null) {
                    rippleState.center.value = down.position
                    rippleScope.launch {
                        rippleState.anim.snapTo(0f)
                        rippleState.anim.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = 420,
                                easing = androidx.compose.animation.core.FastOutSlowInEasing,
                            ),
                        )
                    }
                }
                waitForUpOrCancellation()
                pressed = false
            }
        }
}

/** 1.28.0：涟漪的可变状态（只在 `ripple = true` 时创建，见 [pressScale]）。 */
private class RippleState {
    val center = mutableStateOf<androidx.compose.ui.geometry.Offset?>(null)
    val anim = androidx.compose.animation.core.Animatable(0f)
}
