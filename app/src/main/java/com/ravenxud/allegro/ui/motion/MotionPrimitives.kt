package com.ravenxud.allegro.ui.motion

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ravenxud.allegro.ui.theme.Motion

/**
 * 动效原语库（1.5.0）。
 *
 * 背景：项目里早就有 `Motion.Springs`（Snappy/Gentle/Bouncy）与 `Easing.Overshoot`，
 * 但界面几乎全用 `tween` 匀速 —— 所以"看起来简略"。这里把弹簧真正用起来，
 * 做成可复用原语，避免每个调用点自己拼参数。
 *
 * 设计纪律：
 * 1. 位移/缩放类一律用**弹簧**，只有透明度用 tween；
 * 2. 任何原语都尊重 [Motion.reduceMotion]（无障碍/低端机/应用内开关）；
 * 3. 入场类只在**首次组合**播放一次，不要绑在滚动上（滚动反复触发反而像卡顿）。
 */

/**
 * 入场：从下方 12dp 处淡入 + 上浮，**带弹簧过冲**。
 *
 * 与 `tween` 的区别：弹簧在落位时会轻微"落地回弹"，不是冷冰冰刹停。
 *
 * @param index 用于错峰；相邻间隔 40ms，超过 8 项不再继续延迟（避免长列表末尾等待）
 * @param distance 起始位移（dp）
 */
@Composable
fun EnterFromBottom(
    index: Int = 0,
    distance: Int = 12,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reduce = Motion.reduceMotion(LocalContext.current)
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (reduce) {
            shown = true
        } else {
            kotlinx.coroutines.delay(index.coerceAtMost(8) * 40L)
            shown = true
        }
    }
    // 1.6.0：不用 `by` 委托（会在组合期读取 → 每帧重组这个子树）。
    // 改成 State，只在 graphicsLayer 里读 .value，动画期间只重绘。
    val progress = animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = if (reduce) {
            spring(stiffness = Spring.StiffnessVeryLow)
        } else {
            Motion.Springs.Snappy
        },
        label = "enterFromBottom",
    )
    Box(
        modifier = modifier.graphicsLayer {
            val p = progress.value
            alpha = p.coerceIn(0f, 1f)
            translationY = (1f - p) * distance.dp.toPx()
        },
    ) { content() }
}

/**
 * 数字滚动：值变化时数字平滑滚到新值（而不是瞬间跳）。
 *
 * 用于下载百分比、拦截计数、标签数量这类"会变的数字"。
 * 用弹簧让变化有重量感。
 */
@Composable
fun animatedCount(value: Int, reduceMotion: Boolean = false): Int {
    val reduce = reduceMotion || Motion.reduceMotion(LocalContext.current)
    val animated by animateFloatAsState(
        targetValue = value.toFloat(),
        animationSpec = if (reduce) {
            spring(stiffness = Spring.StiffnessVeryLow)
        } else {
            Motion.Springs.Gentle
        },
        label = "animatedCount",
    )
    return animated.toInt()
}

/**
 * 弹性缩放：用于「选中/激活」元素落位时的轻微过冲。
 *
 * 与 [pressScale] 的分工：pressScale 是手指按下的即时反馈（快、无过冲），
 * 这个是状态落位（慢一点、带过冲）。
 */
@Composable
fun bouncyScale(active: Boolean): Float {
    val reduce = Motion.reduceMotion(LocalContext.current)
    val scale by animateFloatAsState(
        targetValue = if (active) 1f else 0.96f,
        animationSpec = if (reduce) {
            spring(stiffness = Spring.StiffnessVeryLow)
        } else {
            Motion.Springs.Bouncy
        },
        label = "bouncyScale",
    )
    return scale
}
