package com.ravenxud.allegro.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.ravenxud.allegro.ui.theme.Motion

/**
 * 2.0.0-canary：**胶囊形环绕进度环**（地址栏用）。
 *
 * ## 为什么要重写
 *
 * 旧实现（`BrowserScreen` 内联 `drawWithContent`）有三个生硬点：
 *  1. 进度用 `tween(Motion.Duration.Compact)` 追——线性收尾，WebView 报 30%→40% 时
 *     弧线是"跳一格再停住"，像刻度盘；
 *  2. 高光是**另一段弧**来回扫（同样 tween + `shimmer` 无限循环），和主弧不同源，
 *     两段速度不一致时看起来"打架"；
 *  3. 完成时直接切到 0，没有收尾，环"啪"地消失。
 *
 * ## 新实现
 *
 *  - **单一进度源**：`Animatable` + 临界阻尼弹簧追赶，起步快、收尾柔，不跳格；
 *  - **渐变弧**：尾部淡、头部亮，方向感来自渐变本身而不是第二段弧；
 *  - **头部光点**：跟随弧尖，径向渐变柔光，尺寸固定不吃性能；
 *  - **完成收尾**：补满 → 短暂停留 → 整体淡出，环不会突然消失；
 *  - **绘制阶段读取**：进度、发光全部在 `drawWithContent` 内读，滚动/加载期间**不重组**；
 *  - **Path 缓存**：轮廓 Path/PathMeasure 按尺寸缓存，尺寸没变就不重建；
 *  - `reduceMotion`：不跑光点动画，进度直接到值（保留信息，去掉装饰）。
 *
 * @param progress 目标进度 0..1（**draw 阶段读取**，传入应为 State 值的 lambda）
 * @param shape 胶囊形状（与 `clip` 用的必须是同一个，否则环不贴合）
 */
@Composable
fun Modifier.capsuleProgressRing(
    progress: () -> Float,
    shape: Shape,
    color: Color,
    trackColor: Color,
    reduceMotion: Boolean,
    strokeWidthDp: Float = 2.5f,
): Modifier {
    // 弹簧追赶：目标只在 snapshotFlow 里读，**不进组合**，滚动/加载期间不重组
    val animated = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    // 关键：用 rememberUpdatedState 包装，让 snapshotFlow 每次都读到最新的 progress lambda
    val currentProgress by rememberUpdatedState(progress)

    LaunchedEffect(Unit) {
        var first = true
        androidx.compose.runtime.snapshotFlow { currentProgress().coerceIn(0f, 1f) }
            .distinctUntilChanged()
            .collectLatest { goal ->
                if (first) {
                    // 首次对齐，避免开场从 0 冲到当前值
                    first = false
                    animated.snapTo(goal)
                    fade.snapTo(if (goal > 0.002f) 1f else 0f)
                }
                if (goal < animated.value - 0.001f) {
                    // 导航重启：进度归零时直接吸附，不做"倒退动画"
                    animated.snapTo(goal)
                    fade.snapTo(if (goal > 0.002f) 1f else 0f)
                    return@collectLatest
                }
                if (goal > 0.002f) fade.animateTo(1f, tween(90))
                // 临界阻尼：不越界、不抖，收尾自然
                animated.animateTo(
                    targetValue = goal,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = 120f,
                    ),
                )
                if (goal >= 1f) {
                    // 补满 → 停一下让用户看到"完成" → 淡出
                    kotlinx.coroutines.delay(260)
                    fade.animateTo(0f, tween(Motion.Duration.Quick))
                    animated.snapTo(0f)
                }
            }
    }

    // 头部柔光的缓慢呼吸（只在加载中旋转，减少动画时停用）
    val glowSpin = if (!reduceMotion) {
        rememberInfiniteTransition(label = "ringGlow").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(2200, easing = LinearEasing),
            ),
            label = "glowPos",
        )
    } else {
        null
    }

    // 轮廓缓存
    val cache = remember { RingPathCache() }

    return this.drawWithContent {
        drawContent()
        val p = animated.value
        val a = fade.value
        if (p <= 0.002f || a <= 0.002f) return@drawWithContent

        val stroke = strokeWidthDp.dp.toPx()
        val inset = 1.dp.toPx() + stroke / 2f
        val measure = cache.measureFor(this, shape, inset, stroke)
        val total = measure.length
        if (total <= 0f) return@drawWithContent

        // 从胶囊左上角起笔，顺时针绕一圈；0.62 的位置视觉上最像"从顶部开始"
        val start = total * 0.62f
        val startAngleOffset = -total * 0.38f
        val span = total * p

        val arcStyle = Stroke(width = stroke, cap = StrokeCap.Round)
        val headBrush = Brush.linearGradient(
            colors = listOf(
                color.copy(alpha = 0.28f * a),
                color.copy(alpha = 0.75f * a),
                color.copy(alpha = a),
            ),
            start = Offset(size.width * 0.0f, size.height),
            end = Offset(size.width, 0f),
        )

        fun segment(from: Float, len: Float): Path {
            val slice = Path()
            val f = (from + startAngleOffset).mod(total)
            val t = f + len
            if (t <= total) {
                measure.getSegment(f, t, slice, true)
            } else {
                measure.getSegment(f, total, slice, true)
                measure.getSegment(0f, t - total, slice, true)
            }
            return slice
        }

        // 轨道：一直存在，给"还没加载"一个轮廓
        drawPath(segment(0f, total), trackBrush(trackColor, a), style = arcStyle)

        // 主弧
        drawPath(segment(start, span), headBrush, style = arcStyle)

        // 头部柔光：跟随弧尖
        if (!reduceMotion) {
            val headLen = span
            val headPoint = pointOnPath(measure, (start + startAngleOffset + headLen).mod(total))
            if (headPoint != null) {
                val pulse = 0.85f + 0.15f * (glowSpin?.value ?: 0f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.9f * a),
                            color.copy(alpha = 0.55f * a),
                            Color.Transparent,
                        ),
                        center = headPoint,
                        radius = stroke * 2.6f * pulse,
                    ),
                    radius = stroke * 2.6f * pulse,
                    center = headPoint,
                )
            }
        }
    }
}

private fun trackBrush(color: Color, a: Float) = Brush.linearGradient(
    listOf(color.copy(alpha = 0.10f * a), color.copy(alpha = 0.16f * a)),
)

/** 轮廓 Path/PathMeasure 缓存：尺寸或形状没变就不重建。 */
private class RingPathCache {
    private var key: Triple<Int, Int, Float>? = null
    private var measure: PathMeasure? = null

    fun measureFor(
        scope: DrawScope,
        shape: Shape,
        inset: Float,
        stroke: Float,
    ): PathMeasure {
        val k = Triple(
            scope.size.width.toInt(),
            scope.size.height.toInt(),
            inset + stroke,
        )
        val cached = measure
        if (cached != null && key == k) return cached
        val outline = shape.createOutline(
            Size(
                (scope.size.width - inset * 2f).coerceAtLeast(1f),
                (scope.size.height - inset * 2f).coerceAtLeast(1f),
            ),
            scope.layoutDirection,
            scope,
        )
        val path = Path().apply {
            addOutline(outline)
            translate(Offset(inset, inset))
        }
        val pm = PathMeasure().also { it.setPath(path, false) }
        measure = pm
        key = k
        return pm
    }
}

/** 取路径上某一点（用于弧尖柔光）。 */
private fun pointOnPath(measure: PathMeasure, distance: Float): Offset? {
    if (measure.length <= 0f) return null
    val d = distance.mod(measure.length)
    val pos = measure.getPosition(d)
    return if (pos == Offset.Unspecified || pos == Offset.Zero) null else pos
}

// 兼容：PathMeasure.getPosition 在部分版本返回 Offset.Unspecified
private fun PathMeasure.getPosition(distance: Float): Offset {
    // 用一小段 segment 取端点坐标（API 稳定）
    val seg = Path()
    return runCatching {
        getSegment(distance.coerceAtMost(length - 0.01f), (distance + 0.01f).coerceAtMost(length), seg, true)
        val bounds = seg.getBounds()
        bounds.center
    }.getOrNull() ?: Offset.Unspecified
}
