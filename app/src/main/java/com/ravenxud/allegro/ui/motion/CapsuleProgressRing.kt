package com.ravenxud.allegro.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.ravenxud.allegro.ui.theme.Motion
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * 2.0.2-canary：**胶囊形进度环（去掉最外圆环 + 流动光 + 弹簧回弹）**。
 *
 * ## 与旧版的区别
 *
 * - 删除了最外层的完整圆环轨道，只留主进度弧。
 * - 进度是**弹簧追赶**（临界阻尼），不是线性 tween 跳格。
 * - 加入**流动光带**，沿已完成弧段向前推进，不再有一个孤立的小圆点。
 * - 完成时**补满 → 短暂停留 → 淡出**，不再硬切消失。
 * - `reduceMotion`：不跑光带，进度直接到值。
 * - 绘制阶段读取 + Path 缓存，加载期间不重组。
 *
 * @param progress 目标进度 0..1（draw 阶段读取）
 * @param shape 胶囊形状
 * @param progressColor 进度颜色（主题色）
 * @param reduceMotion 是否减少装饰动画
 */
@Composable
fun Modifier.capsuleProgressRing(
    progress: () -> Float,
    shape: Shape,
    progressColor: Color,
    trackColor: Color = androidx.compose.ui.graphics.Color.White,
    reduceMotion: Boolean,
    strokeWidthDp: Float = 2.5f,
): Modifier {
    // 用 rememberUpdatedState 包装，确保 snapshotFlow 每次都读到最新的 progress lambda
    val currentProgress by rememberUpdatedState(progress)

    // 弹簧追赶：只在目标变化时启动，绘制阶段读 value
    val animated = remember { Animatable(0f) }
    // 完成后的淡出（1 = 可见）
    val fade = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        var first = true
        androidx.compose.runtime.snapshotFlow { currentProgress().coerceIn(0f, 1f) }
            .distinctUntilChanged()
            .collectLatest { goal ->
                if (first) {
                    first = false
                    animated.snapTo(goal)
                    fade.snapTo(if (goal > 0.002f) 1f else 0f)
                }
                if (goal < animated.value - 0.001f) {
                    // 导航重启：进度归零时直接吸附，不做倒退动画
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
                    kotlinx.coroutines.delay(260)
                    fade.animateTo(0f, tween(Motion.Duration.Quick))
                    animated.snapTo(0f)
                }
            }
    }

    // 流动光带沿弧线前进（只在加载中跑，减少动画时停用）
    val shimmer = if (!reduceMotion) {
        rememberInfiniteTransition(label = "ringGlow").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1800, easing = LinearEasing),
            ),
            label = "glowPos",
        )
    } else {
        null
    }

    // 轮廓 Path/PathMeasure 缓存：尺寸或形状没变就不重建
    val cache = remember { RingPathCache() }

    return this.drawBehind {
        val stroke = strokeWidthDp.dp.toPx()
        val inset = 1.dp.toPx() + stroke / 2f
        val measure = cache.measureFor(this, shape, inset, stroke)
        val total = measure.length
        if (total <= 0f) return@drawBehind

        // 静态轨道：**始终可见**。
        // 之前只在有进度时画环，导致"地址栏看起来没有边框"。
        val trackPath = Path()
        measure.getSegment(0f, total, trackPath, true)
        drawPath(trackPath, trackColor.copy(alpha = 0.22f), style = Stroke(width = stroke))

        val p = animated.value
        val a = fade.value
        if (p <= 0.002f || a <= 0.002f) return@drawBehind

        // 从胶囊左上角起笔，顺时针绕一圈；0.62 的位置视觉上最像"从顶部开始"
        val startAngleOffset = -total * 0.38f
        val span = total * p

        // 渐变刷：尾部淡、头部亮
        val headBrush = Brush.linearGradient(
            colors = listOf(
                progressColor.copy(alpha = 0.28f * a),
                progressColor.copy(alpha = 0.75f * a),
                progressColor.copy(alpha = a),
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

        // 主弧（无外圈轨道）
        drawPath(segment(startAngleOffset, span), headBrush, style = Stroke(width = stroke, cap = StrokeCap.Round))

        // 流动光带：一段亮条沿已完成弧段前进
        if (p < 0.995f && p > 0.002f && shimmer != null) {
            val hl = (span * 0.30f).coerceAtMost(span).coerceAtLeast(1f)
            val travel = (span - hl).coerceAtLeast(0f)
            val head = startAngleOffset + travel * shimmer.value
            val headPoint = pointOnPath(measure, (head + hl).mod(total))
            drawPath(
                segment(head, hl),
                Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.85f * a),
                        progressColor.copy(alpha = 0.55f * a),
                        Color.Transparent,
                    ),
                    center = headPoint ?: Offset(size.width / 2f, size.height / 2f),
                    radius = stroke * 2.4f,
                ),
                style = Stroke(width = stroke * 0.7f, cap = StrokeCap.Round),
            )
        }
    }
}

/** 轮廓 Path/PathMeasure 缓存：尺寸或形状没变就不重建。 */
private class RingPathCache {
    private var key: Triple<Int, Int, Float>? = null
    private var measure: PathMeasure? = null

    fun measureFor(
        scope: androidx.compose.ui.graphics.drawscope.DrawScope,
        shape: Shape,
        inset: Float,
        stroke: Float,
    ): PathMeasure {
        val k = Triple(
            scope.size.width.toInt(),
            scope.size.height.toInt(),
            inset + stroke,
        )
        if (key == k && measure != null) return measure!!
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

/** 取路径上某一点（用于光带位置）。 */
private fun pointOnPath(measure: PathMeasure, distance: Float): Offset? {
    if (measure.length <= 0f) return null
    val d = distance.mod(measure.length)
    val seg = Path()
    return runCatching {
        measure.getSegment(
            d.coerceAtMost(measure.length - 0.01f),
            (d + 0.01f).coerceAtMost(measure.length),
            seg,
            true,
        )
        seg.getBounds().center
    }.getOrNull()?.takeIf { it != Offset.Unspecified && it != Offset.Zero }
}
