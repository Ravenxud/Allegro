package com.ravenxud.allegro.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.runtime.getValue

/**
 * 1.25.0：**入场动效库**。
 *
 * 统一处理"内容出现"这件事，避免每个页面各写一套 animateFloatAsState。
 *
 * 设计原则：
 *   1. **错峰**（stagger）—— 列表逐项入场，不是一起蹦出来
 *   2. **可跳过** —— 已经入场过的不再重播（避免滚动回来又闪一次）
 *   3. **方向感** —— 从下往上（内容"升起来"），符合直觉
 */

/**
 * 1.25.0：**列表错峰入场**。
 *
 * 用法：
 * ```kotlin
 * items(list, key = { it.id }) { item ->
 *     Box(Modifier.staggerEnter(index, list.size)) { Row(item) }
 * }
 * ```
 *
 * @param index 该项在列表中的位置（错峰依据）
 * @param total 总数（用于自动调整总时长，长列表不会越来越慢）
 * @param maxDelayMs 最大延迟（超过这个数就不再加）
 */
@Composable
fun Modifier.staggerEnter(
    index: Int,
    total: Int = Int.MAX_VALUE,
    maxDelayMs: Int = 260,
    slideDp: Float = 16f,
): Modifier {
    // 1.28.0 性能：**超出首屏的项不做入场动画**。
    //
    // 原因：LazyColumn/LazyGrid 是懒组合的——滚动到第 20 项时它会**重新组合**该 item，
    // 拿到新的 modifier 实例（remember 失效）→ 动画重播 → 视觉上"滚动时卡片不停闪"。
    // 首屏外的项用户本来就是"滚动着看到"的，不需要入场。
    //
    // 12 这个阈值：竖屏一屏大约能显示 10-14 张列表项，取 12 覆盖首屏。
    if (index >= STAGGER_MAX_INDEX) return this

    // 已经播过的 index 记在这里（跨重组保留）
    val played = remember { mutableSetOf<Int>() }
    val needPlay = index !in played
    val anim = remember(index) { Animatable(if (needPlay) 0f else 1f) }

    LaunchedEffect(index) {
        if (needPlay) {
            // 每项延迟 40ms，但总延迟不超过 maxDelayMs
            val perItem = if (total in 1..40) 40 else 20
            val delay = (index * perItem).coerceAtMost(maxDelayMs)
            if (delay > 0) kotlinx.coroutines.delay(delay.toLong())
            anim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
            played.add(index)
        }
    }

    // 1.28.0 性能（M2）：**在 graphicsLayer 的 lambda 里读 anim.value**。
    // 原来 `val v = anim.value` 在组合期读 → 该列表项每帧重组；
    // graphicsLayer lambda 属绘制阶段，读完只重绘、不重组。
    return this.graphicsLayer {
        val v = anim.value
        alpha = v
        translationY = (1f - v) * slideDp * density
    }
}

/** 1.28.0：错峰入场的最大索引（超出直接不播，见 [staggerEnter] 说明）。 */
private const val STAGGER_MAX_INDEX = 12

/**
 * 1.25.0：**空态入场**（图标从下方弹入 + 文案淡入）。
 *
 * 空态页面原来直接静态显示，用户没有任何"页面已就绪"的信号。
 * 加入场后，从"空白"到"提示"有一个明确的过渡。
 */
@Composable
fun Modifier.emptyStateEnter(): Modifier {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        anim.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow,
            ),
        )
    }
    return this.graphicsLayer {
        // 1.28.0：绘制阶段读，避免每帧重组
        val v = anim.value
        alpha = v.coerceIn(0f, 1f)
        scaleX = 0.88f + 0.12f * v
        scaleY = 0.88f + 0.12f * v
    }
}

/**
 * 1.25.0：**空态图标光环**（Canvas）。
 *
 * 圆心周围一圈缓慢旋转的虚线环 + 呼吸光晕，让空态页面"活着"而不是死板。
 *
 * 为什么用 Canvas：虚线环要沿圆周均匀分布小段，用 Canvas 的
 * `drawArc` 循环比画 20 个 Box 便宜得多，且能精确控制间距。
 */
@Composable
fun CanvasHaloIcon(
    modifier: Modifier = Modifier,
    color: Color = MiuixTheme.colorScheme.primary,
    diameter: androidx.compose.ui.unit.Dp = 72.dp,
) {
    // 1.28.0 性能：空态光环是**常驻**动画（空态页面一直显示），
    // reduceMotion 时完全不跑，用固定角度画一次即可。
    val reduceHalo = com.ravenxud.allegro.ui.theme.Motion.reduceMotion(
        androidx.compose.ui.platform.LocalContext.current,
    )
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "halo")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = tween(12000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart,
        ),
        label = "haloSpin",
    )
    val breathe by transition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = tween(2400, easing = FastOutSlowInEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "haloBreathe",
    )

    Canvas(modifier.size(diameter)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val maxR = size.minDimension / 2f
        val center = Offset(cx, cy)
        // 1.28.0：reduceMotion 时用固定值（不闪不动）
        val spinNow = if (reduceHalo) 0f else spin
        val breatheNow = if (reduceHalo) 0.75f else breathe

        // 外光晕
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    color.copy(alpha = 0.14f * breatheNow),
                    color.copy(alpha = 0.04f * breatheNow),
                    Color.Transparent,
                ),
                center = center,
                radius = maxR,
            ),
            radius = maxR,
            center = center,
        )

        // 虚线环：12 段小弧，旋转
        val ringR = maxR * 0.82f
        val segments = 12
        val segSweep = 360f / segments
        val arcLen = segSweep * 0.45f
        val stroke = 1.4.dp.toPx()
        val rect = androidx.compose.ui.geometry.Size(ringR * 2, ringR * 2)
        val tl = Offset(cx - ringR, cy - ringR)
        rotate(spinNow) {
            repeat(segments) { i ->
                drawArc(
                    color = color.copy(alpha = 0.30f * breatheNow),
                    startAngle = i * segSweep,
                    sweepAngle = arcLen,
                    useCenter = false,
                    topLeft = tl,
                    size = rect,
                    style = Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
                )
            }
        }
    }
}

/**
 * 1.25.0：**下拉刷新指示器**（Canvas）。
 *
 * 替代原来嵌在 [PullRefreshLayout] 里的系统 [android.widget.ProgressBar]：
 *   - 系统 ProgressBar 是 Material 灰色转圈，与这个 App 的调性不符
 *   - Canvas 版能按**下拉距离**给出反馈（拉得越多，弧越长）
 *   - 松手后转成旋转态
 *
 * @param pullProgress 0..1，下拉进度
 * @param refreshing 是否正在刷新
 */
@Composable
fun CanvasPullIndicator(
    pullProgress: Float,
    refreshing: Boolean,
    modifier: Modifier = Modifier,
    color: Color = MiuixTheme.colorScheme.primary,
) {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "pull")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = tween(900, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart,
        ),
        label = "pullSpin",
    )
    val p = pullProgress.coerceIn(0f, 1f)

    Canvas(modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val maxR = size.minDimension / 2f * 0.7f
        val stroke = 2.2.dp.toPx()
        val center = Offset(cx, cy)
        val rect = androidx.compose.ui.geometry.Size(maxR * 2, maxR * 2)
        val tl = Offset(cx - maxR, cy - maxR)

        // 底轨
        drawCircle(
            color = color.copy(alpha = 0.12f),
            radius = maxR,
            center = center,
            style = Stroke(stroke),
        )

        if (refreshing) {
            // 刷新中：两段对向旋转
            rotate(spin) {
                drawArc(
                    color = color,
                    startAngle = 0f, sweepAngle = 110f, useCenter = false,
                    topLeft = tl, size = rect,
                    style = Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
                )
            }
            rotate(-spin * 0.7f + 180f) {
                drawArc(
                    color = color.copy(alpha = 0.35f),
                    startAngle = 0f, sweepAngle = 70f, useCenter = false,
                    topLeft = tl, size = rect,
                    style = Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
                )
            }
        } else if (p > 0.01f) {
            // 下拉中：弧长跟手（拉到 1 就满圈）
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * p,
                useCenter = false,
                topLeft = tl,
                size = rect,
                style = Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            )
            // 满圈时中间出现一个箭头/圆点，提示"松手即刷新"
            if (p > 0.92f) {
                drawCircle(
                    color = color.copy(alpha = (p - 0.92f) / 0.08f),
                    radius = stroke * 1.6f,
                    center = center,
                )
            }
        }
    }
}
