package com.ravenxud.allegro.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.foundation.layout.fillMaxWidth

/**
 * 1.23.0：**AI 思考光球**（Canvas 绘制）。
 *
 * 为什么用 Canvas 而不是组合多个 Box：
 *   1. 这里是**连续形变**（半径脉动 + 双轨反向旋转 + 波纹扩散），
 *      用多个 Box + graphicsLayer 要开 5-8 个离屏图层，每帧重建 RenderNode。
 *   2. 单 Canvas 一次 drawScope 内画完，只有 1 个图层，且能用径向渐变做真正的高斯感。
 *   3. 粒子的位置是极坐标计算结果，不需要走布局测量。
 *
 * 视觉构成（由内向外）：
 *   - 核心实心球：径向渐变（中心亮 → 边缘透明）
 *   - 双轨粒子：内轨顺时针 3 粒、外轨逆时针 2 粒，转速不同
 *   - 波纹：2 圈错相位的扩散环，到边缘淡出
 *   - 外光晕：大半径径向渐变，呼吸
 */
@Composable
fun AiThinkingOrb(
    modifier: Modifier = Modifier,
    diameter: Dp = 56.dp,
    color: Color = MiuixTheme.colorScheme.primary,
) {
    val transition = rememberInfiniteTransition(label = "aiOrb")

    // 主旋转角：6 秒一圈（慢，不抢戏）
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "spin",
    )
    // 呼吸：1.8 秒一个来回
    val breathe by transition.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.10f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathe",
    )
    // 波纹：2.4 秒一轮
    val ripple by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ripple",
    )

    Canvas(modifier.size(diameter)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val maxR = size.minDimension / 2f
        val center = Offset(cx, cy)

        // ---- 1. 外光晕：径向渐变呼吸 ----
        val haloR = maxR * breathe
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    color.copy(alpha = 0.22f),
                    color.copy(alpha = 0.08f),
                    Color.Transparent,
                ),
                center = center,
                radius = haloR,
            ),
            radius = haloR,
            center = center,
        )

        // ---- 2. 波纹：两圈错相位扩散环 ----
        // phase ∈ [0,1) 控制"从内到外"，alpha 随之淡出
        listOf(0f, 0.5f).forEach { offset ->
            val p = ((ripple + offset) % 1f)
            val r = maxR * (0.45f + 0.55f * p)
            // 刚出生和快消失时都淡，中间最亮
            val a = (1f - p) * sin(p * PI).toFloat() * 0.55f
            if (a > 0.01f) {
                drawCircle(
                    color = color.copy(alpha = a),
                    radius = r,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx() * (1f - p * 0.5f)),
                )
            }
        }

        // ---- 3. 核心球：径向渐变 ----
        val coreR = maxR * 0.34f * breathe
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    color.copy(alpha = 0.95f),
                    color.copy(alpha = 0.70f),
                    color.copy(alpha = 0.28f),
                ),
                center = Offset(cx - coreR * 0.25f, cy - coreR * 0.25f),
                radius = coreR * 1.7f,
            ),
            radius = coreR,
            center = center,
        )

        // ---- 4. 双轨粒子 ----
        // 内轨：3 粒，顺时针，半径 0.52 倍
        run {
            val orbitR = maxR * 0.52f
            rotate(degrees = spin, pivot = center) {
                repeat(3) { i ->
                    val angle = (i * 120f) * PI.toFloat() / 180f
                    val x = cx + orbitR * cos(angle)
                    val y = cy + orbitR * sin(angle)
                    drawCircle(
                        color = color.copy(alpha = 0.85f),
                        radius = 1.8.dp.toPx(),
                        center = Offset(x, y),
                    )
                }
            }
        }
        // 外轨：2 粒，逆时针，半径 0.78 倍，更小更淡
        run {
            val orbitR = maxR * 0.78f
            rotate(degrees = -spin * 0.65f, pivot = center) {
                repeat(2) { i ->
                    val angle = (i * 180f + 45f) * PI.toFloat() / 180f
                    val x = cx + orbitR * cos(angle)
                    val y = cy + orbitR * sin(angle)
                    drawCircle(
                        color = color.copy(alpha = 0.45f),
                        radius = 1.2.dp.toPx(),
                        center = Offset(x, y),
                    )
                }
            }
        }
    }
}

/**
 * 1.23.0：**Canvas 流光骨架**（替代原来的整块 alpha 呼吸）。
 *
 * 原实现：每条骨架整体 alpha 在 0.35↔0.65 之间呼吸 → 看不出"正在加载"的方向感。
 * 现在：一条斜向高光从左扫到右，扫过处提亮，这是加载态最通用的视觉语言。
 *
 * 用 Canvas 而不是给每条加 gradient：一次 drawScope 把所有骨架画完，
 * 只需要一个 transition 值驱动，条目再多也不增加重组成本。
 */
@Composable
fun AiShimmerBars(
    widths: List<Float>,
    modifier: Modifier = Modifier,
    barHeight: Dp = 12.dp,
    gap: Dp = 8.dp,
) {
    val transition = rememberInfiniteTransition(label = "aiShimmer")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "sweep",
    )

    val base = MiuixTheme.colorScheme.onSurface
    val highlight = MiuixTheme.colorScheme.primary

    Canvas(modifier) {
        val h = barHeight.toPx()
        val g = gap.toPx()
        val radius = h / 2f
        // 高光扫过的 x 坐标：从 -30% 到 130%（留出进出场缓冲）
        val sweepX = size.width * (-0.3f + sweep * 1.6f)
        val bandHalf = size.width * 0.22f

        widths.forEachIndexed { index, wRatio ->
            val top = index * (h + g)
            val barW = size.width * wRatio

            // 底色条
            drawRoundRect(
                color = base.copy(alpha = 0.10f),
                topLeft = Offset(0f, top),
                size = Size(barW, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius),
            )

            // 流光：只在这条与扫过带相交时绘制
            val left = sweepX - bandHalf
            val right = sweepX + bandHalf
            if (right > 0f && left < barW) {
                // 把渐变裁剪到这条骨架的范围
                val clipLeft = left.coerceAtLeast(0f)
                val clipRight = right.coerceAtMost(barW)
                if (clipRight > clipLeft) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                highlight.copy(alpha = 0.28f),
                                Color.Transparent,
                            ),
                            startX = sweepX - bandHalf,
                            endX = sweepX + bandHalf,
                        ),
                        topLeft = Offset(clipLeft, top),
                        size = Size(clipRight - clipLeft, h),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius),
                    )
                }
            }
        }
    }
}

/**
 * 1.23.0：**流式文字逐字显现**（打字机效果）。
 *
 * 为什么要做：AI 结果一次性整段蹦出来，用户无法感知"在生成"；
 * 逐字显现给出明确的进度感，且长文阅读时眼睛有落点。
 *
 * 实现选择：不用 `delay` 循环（会每字触发一次重组 + 副作用），
 * 而是用一个 `animateFloat` 0→1 描述"已显现比例"，在 Text 的
 * `onTextLayout` 后按字符数裁切。整段动画只产生 60fps 的动画帧，
 * 不产生额外协程。
 */
@Composable
fun StreamingText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: androidx.compose.ui.unit.TextUnit,
    lineHeight: androidx.compose.ui.unit.TextUnit,
    color: Color = MiuixTheme.colorScheme.onSurface,
    animate: Boolean = true,
) {
    if (!animate || text.isEmpty()) {
        top.yukonga.miuix.kmp.basic.Text(
            text = text,
            modifier = modifier,
            fontSize = fontSize,
            lineHeight = lineHeight,
            color = color,
        )
        return
    }
    // 1.28.0 性能（M8）：**长文本不做逐字动画**。
    //
    // 逐字实现是每帧 `text.take(visible)` + 整段 Text 重新测量/布局：
    // 1.6 秒 × 60fps ≈ 96 次全文布局，长摘要会明显掉帧，而且读长文时逐字反而累。
    // 超过 800 字直接整段显示。
    if (text.length > STREAM_MAX_CHARS) {
        top.yukonga.miuix.kmp.basic.Text(
            text = text,
            modifier = modifier,
            fontSize = fontSize,
            lineHeight = lineHeight,
            color = color,
        )
        return
    }
    // 逐字显现：时长按字数缩放（每字 ~12ms，夹在 320–1600ms）
    val durationMs = (text.length * 12).coerceIn(320, 1600)
    val progress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.tween(
            durationMillis = durationMs,
            easing = LinearEasing,
        ),
        label = "stream",
    )
    // 1.28.0：**量化到 ~30 档**，把全文布局次数从 96 次降到 30 次。
    // 人眼对"每档多出 3 个字"与"每帧多 1 个字"几乎无差别，但布局开销差 3 倍。
    val steps = STREAM_STEPS
    val rawVisible = (text.length * progress).toInt()
    val stepSize = (text.length / steps).coerceAtLeast(1)
    val visible = if (rawVisible >= text.length) {
        text.length
    } else {
        (rawVisible / stepSize) * stepSize
    }
    top.yukonga.miuix.kmp.basic.Text(
        text = text.take(visible),
        modifier = modifier,
        fontSize = fontSize,
        lineHeight = lineHeight,
        color = color,
    )
}

/**
 * 1.23.0：**错误抖动**（横向弹性抖动 3 次）。
 *
 * 为什么不用 alpha/缩放：错误提示需要"被注意到"，抖动是最经济的手段，
 * 且不改变布局、不影响读屏（读屏读文案，不读位移）。
 */
@Composable
fun shakeOnAppear(key: Any?, amplitudeDp: Float = 6f): Float {
    val anim = androidx.compose.runtime.remember { Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(key) {
        anim.snapTo(0f)
        // 衰减抖动：3 个来回，幅度递减
        anim.animateTo(
            targetValue = 0f,
            animationSpec = androidx.compose.animation.core.keyframes {
                durationMillis = 360
                0f at 0 using androidx.compose.animation.core.LinearEasing
                1f at 60 using androidx.compose.animation.core.LinearEasing
                -0.8f at 120 using androidx.compose.animation.core.LinearEasing
                0.6f at 180 using androidx.compose.animation.core.LinearEasing
                -0.4f at 240 using androidx.compose.animation.core.LinearEasing
                0f at 360 using androidx.compose.animation.core.LinearEasing
            },
        )
    }
    return anim.value * amplitudeDp
}

/**
 * 1.23.0：**完成辉光扫过**。
 *
 * 在 AI 结果从 Loading 切到 Content 的那一刻，一道斜向高光从上扫到下。
 * 这是"生成完成"的视觉句号——比单纯 fadeIn 更有仪式感。
 *
 * 为什么用 Canvas：高光带是旋转 12° 的渐变矩形，用 Box + graphicsLayer
 * 做不出来（需要 rotation + gradient + 裁剪），Canvas 一次 drawPath 就够。
 *
 * 只在 `trigger` 变化时播一次，播完自动停（`played` 标记），不常驻。
 */
@Composable
fun CompletionSweep(
    trigger: Any?,
    modifier: Modifier = Modifier,
    color: Color = MiuixTheme.colorScheme.primary,
    durationMs: Int = 900,
) {
    // null 表示不画
    val progress = androidx.compose.runtime.remember { Animatable(-1f) }
    androidx.compose.runtime.LaunchedEffect(trigger) {
        if (trigger == null) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMs, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        )
        progress.snapTo(-1f)   // 播完隐藏
    }
    val p = progress.value
    if (p < 0f) return

    Canvas(modifier.fillMaxWidth()) {
        val h = size.height
        val w = size.width
        // 高光带：斜向（12°），从上到下扫过
        val bandH = h * 0.35f
        val topY = -bandH + (h + bandH) * p
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    color.copy(alpha = 0.16f),
                    color.copy(alpha = 0.06f),
                    Color.Transparent,
                ),
                startY = topY,
                endY = topY + bandH,
            ),
            topLeft = Offset(0f, topY),
            size = Size(w, bandH),
        )
    }
}

/** 1.28.0：超过这个字数不做逐字动画（避免每帧全文布局）。 */
private const val STREAM_MAX_CHARS = 800

/** 1.28.0：逐字动画的量化档数（越少越省，30 档视觉上已足够连贯）。 */
private const val STREAM_STEPS = 30
