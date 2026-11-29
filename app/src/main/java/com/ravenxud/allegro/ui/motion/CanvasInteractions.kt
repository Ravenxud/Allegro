package com.ravenxud.allegro.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import com.ravenxud.allegro.ui.theme.Shapes
import com.ravenxud.allegro.ui.theme.TypeScale
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.ui.draw.drawBehind

/**
 * 1.24.0：**Canvas 交互反馈体系**。
 *
 * 设计原则：
 *   1. **反馈要"从手指长出来"** —— 涟漪从点击点扩散，不是从中心
 *   2. **不增加图层** —— 全部单 Canvas，避免 graphicsLayer 堆叠
 *   3. **可中断** —— 动画用 Animatable，新点击立刻接管旧动画
 *   4. **尊重 reduceMotion** —— 关闭动效时降级为静态
 */

/**
 * 1.24.0：**点击涟漪**（Canvas）。
 *
 * 与 Material 的 ripple 区别：
 *   - 支持**多点同时**（每次点击一个独立涟漪，不是打断）
 *   - 半径按"到最远角的距离"算，保证铺满
 *   - 结束时**收缩**而不是淡出（更贴合"按压回弹"的手感）
 *   - 零布局：全部在 draw 阶段，不改尺寸
 *
 * 用法：`Modifier.canvasRipple(color)`，与 `pressScale` 叠加使用。
 */
fun Modifier.canvasRipple(
    color: Color,
): Modifier = this
    .pointerInput(Unit) {
        detectTapGestures(
            onPress = { offset ->
                RippleHolder.spawn(offset)
                tryAwaitRelease()
            },
        )
    }
    .drawWithContent {
        drawContent()
        RippleHolder.draw(this, color)
    }

/**
 * 涟漪状态持有器（进程级最小状态，不参与重组）。
 *
 * 为什么不用 remember 的 state：涟漪是**高频瞬时**的绘制事件，
 * 用 state 会每帧触发重组。这里用普通可变列表 + Canvas 每帧读取，
 * 只在有活跃涟漪时才需要重绘。
 */
internal object RippleHolder {
    private data class Ripple(
        val center: Offset,
        val startTime: Long,
    )

    private val ripples = mutableListOf<Ripple>()
    private const val DURATION_MS = 420L

    fun spawn(center: Offset) {
        val now = android.os.SystemClock.uptimeMillis()
        ripples.removeAll { now - it.startTime > DURATION_MS }
        if (ripples.size > 6) ripples.removeAt(0)
        ripples.add(Ripple(center, now))
    }

    fun hasActive(): Boolean {
        val now = android.os.SystemClock.uptimeMillis()
        return ripples.any { now - it.startTime <= DURATION_MS }
    }

    fun draw(scope: androidx.compose.ui.graphics.drawscope.DrawScope, color: Color) {
        if (ripples.isEmpty()) return
        val now = android.os.SystemClock.uptimeMillis()
        val maxR = kotlin.math.hypot(scope.size.width.toDouble(), scope.size.height.toDouble()).toFloat()
        val it = ripples.iterator()
        while (it.hasNext()) {
            val r = it.next()
            val elapsed = now - r.startTime
            if (elapsed > DURATION_MS) {
                it.remove()
                continue
            }
            val p = elapsed / DURATION_MS.toFloat()
            // 半径：快速扩张到最大，然后停住（视觉上靠 alpha 消失）
            val radius = maxR * FastOutSlowInEasing.transform(p.coerceIn(0f, 1f))
            // alpha：前 15% 快速上升到峰值，之后缓慢衰减
            val alpha = if (p < 0.15f) {
                0.18f * (p / 0.15f)
            } else {
                0.18f * (1f - (p - 0.15f) / 0.85f)
            }
            if (alpha > 0.004f) {
                scope.drawCircle(
                    color = color.copy(alpha = alpha),
                    radius = radius,
                    center = r.center,
                )
            }
        }
    }
}

/**
 * 1.24.0：**进度环**（Canvas，替代 ProgressBar）。
 *
 * 相比系统 ProgressBar：
 *   - 头尾双色（头部亮、尾部渐隐），有明确的"方向感"
 *   - 停顿时有**呼吸回弹**（不是死板地停住）
 *   - 用 arc 的 sweep 角度做动画，不依赖任何 View 层级
 */
@Composable
fun CanvasProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    strokeWidth: Float = 2.5f,
    color: Color = MiuixTheme.colorScheme.primary,
    trackColor: Color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.10f),
    animate: Boolean = true,
) {
    // 进度平滑：0→1 用 spring，避免数字跳变
    val p by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = if (animate) {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
        } else {
            tween(0)
        },
        label = "ringProgress",
    )

    // 光点旋转：只在未满时转（满了就停下，避免"还在加载"的错觉）
    val spinning = p < 0.999f &&
        !com.ravenxud.allegro.ui.theme.Motion.reduceMotion(
            androidx.compose.ui.platform.LocalContext.current,
        )
    val transition = rememberInfiniteTransition(label = "ringSpin")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "spin",
    )

    Canvas(modifier) {
        val stroke = strokeWidth.dp.toPx()
        val inset = stroke / 2f
        val arcSize = Size(size.width - stroke, size.height - stroke)
        val topLeft = Offset(inset, inset)

        // 轨道
        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke),
        )

        if (p > 0f) {
            // 主弧：从 -90° 开始，顺时针
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * p,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke),
            )

            // 头部光点：沿弧线走，带旋转
            if (spinning) {
                val headAngle = (-90f + 360f * p) * PI.toFloat() / 180f
                val cx = topLeft.x + arcSize.width / 2f
                val cy = topLeft.y + arcSize.height / 2f
                val r = arcSize.width / 2f
                val hx = cx + r * cos(headAngle)
                val hy = cy + r * sin(headAngle)
                // 光晕：径向渐变画一个很小的亮球
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.85f),
                            color.copy(alpha = 0.5f),
                            Color.Transparent,
                        ),
                        center = Offset(hx, hy),
                        radius = stroke * 2.2f,
                    ),
                    radius = stroke * 2.2f,
                    center = Offset(hx, hy),
                )
            }

            // 尾部渐隐：在起点附近画一小段更淡的弧，制造"拖尾"感
            if (p in 0.05f..0.95f) {
                drawArc(
                    color = color.copy(alpha = 0.30f),
                    startAngle = -90f,
                    sweepAngle = 360f * p * 0.22f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke),
                )
            }
        }
    }
}

/**
 * 1.24.0：**弹性切换指示器**（Canvas）。
 *
 * 用于底部导航 / 分段控件：当前项下面一条短横，切换时横条
 * **带缓动地滑过去 + 在途中拉长再回弹**（"橡皮筋"效果）。
 *
 * 为什么用 Canvas：横条要"一边移动一边改变宽度"，
 * 用 Box + animateFloatAsState 改 width 会触发**布局重排**（每帧 measure），
 * Canvas 里只是 drawRoundRect 的参数变化，零布局。
 */
@Composable
fun CanvasSlidingIndicator(
    count: Int,
    selected: Int,
    modifier: Modifier = Modifier,
    color: Color = MiuixTheme.colorScheme.primary,
    indicatorWidthRatio: Float = 0.42f,
    height: Float = 3f,
) {
    if (count <= 1) return
    // 位置：弹簧（有回弹）
    val pos by animateFloatAsState(
        targetValue = selected.toFloat(),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "indicatorPos",
    )
    // 拉伸：越快越宽（速度感），停下恢复
    val stretch = remember { Animatable(0f) }
    LaunchedEffect(selected) {
        stretch.snapTo(1f)
        stretch.animateTo(0f, tween(420, easing = FastOutSlowInEasing))
    }

    Canvas(modifier) {
        val cell = size.width / count
        val baseW = cell * indicatorWidthRatio
        // 速度越快越宽：pos 与 selected 的差 = 还有多远
        val remaining = kotlin.math.abs(pos - selected)
        val w = baseW * (1f + remaining * 0.55f)
        // 中心点跟随 pos
        val cx = cell * pos + cell / 2f
        val h = height.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(cx - w / 2f, size.height / 2f - h / 2f),
            size = Size(w, h),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2f),
        )
    }
}

/**
 * 1.24.0：**按下光晕**（Canvas）。
 *
 * 卡片/按钮按下时，从触点扩散一圈柔光，松开时收缩。
 * 与 `pressScale`（缩放）互补：缩放是"体积感"，光晕是"能量感"。
 *
 * 只在按下时绘制，不常驻 —— 不增加空闲时的绘制成本。
 */
@Composable
fun CanvasPressGlow(
    pressed: Boolean,
    modifier: Modifier = Modifier,
    color: Color = MiuixTheme.colorScheme.primary,
) {
    val glow = remember { Animatable(0f) }
    LaunchedEffect(pressed) {
        glow.animateTo(
            targetValue = if (pressed) 1f else 0f,
            animationSpec = if (pressed) {
                tween(180, easing = FastOutSlowInEasing)
            } else {
                tween(320, easing = FastOutSlowInEasing)
            },
        )
    }
    if (glow.value <= 0.001f) return

    val g = glow.value
    Canvas(modifier) {
        val r = size.maxDimension * (0.35f + 0.65f * g)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    color.copy(alpha = 0.16f * g),
                    color.copy(alpha = 0.05f * g),
                    Color.Transparent,
                ),
                center = center,
                radius = r,
            ),
            radius = r,
            center = center,
        )
    }
}

/**
 * 1.24.0：**滚动边缘光**（Canvas）。
 *
 * 列表滚到顶部/底部时，边缘出现一道渐隐的光带提示"到头了"。
 * 比"反弹回弹"更安静，符合这个 App 的整体调性。
 *
 * @param atTop 是否在顶部（true 时顶部画光带）
 * @param atBottom 是否在底部
 */
@Composable
fun CanvasEdgeGlow(
    atTop: Boolean,
    atBottom: Boolean,
    modifier: Modifier = Modifier,
    color: Color = MiuixTheme.colorScheme.primary,
    bandHeight: Float = 40f,
) {
    val topA by animateFloatAsState(
        targetValue = if (atTop) 1f else 0f,
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "edgeTop",
    )
    val bottomA by animateFloatAsState(
        targetValue = if (atBottom) 1f else 0f,
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "edgeBottom",
    )
    if (topA <= 0.001f && bottomA <= 0.001f) return

    Canvas(modifier) {
        val h = bandHeight.dp.toPx()
        if (topA > 0f) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(color.copy(alpha = 0.10f * topA), Color.Transparent),
                    startY = 0f,
                    endY = h,
                ),
                size = Size(size.width, h),
            )
        }
        if (bottomA > 0f) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, color.copy(alpha = 0.10f * bottomA)),
                    startY = size.height - h,
                    endY = size.height,
                ),
                topLeft = Offset(0f, size.height - h),
                size = Size(size.width, h),
            )
        }
    }
}

/**
 * 1.25.0：**进度条**（Canvas）。
 *
 * 替代 `LinearProgressIndicator`：
 *   - 填充用**横向渐变**（左深右浅），比纯色更有纵深
 *   - 头部有一个**光点**跟着走，明确"进度在哪"
 *   - 填充部分有**流动光带**缓慢移动，表示还在进行
 *
 * 零布局：宽度只由 modifier 决定，内部全部在 draw 阶段。
 */
@Composable
fun CanvasProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Float = 4f,
    color: Color = MiuixTheme.colorScheme.primary,
    trackColor: Color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.10f),
    flowing: Boolean = true,
) {
    val p = progress.coerceIn(0f, 1f)

    // 流动光带相位
    // 1.28.0 性能：reduceMotion 时**不启动无限动画**（下载期间这是常驻开销）
    val reduceFlow = com.ravenxud.allegro.ui.theme.Motion.reduceMotion(
        androidx.compose.ui.platform.LocalContext.current,
    )
    val flow = if (reduceFlow) {
        0.5f
    } else {
        val v by rememberInfiniteTransition(label = "flow").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "flowPhase",
        )
        v
    }

    Canvas(modifier) {
        // 1.25.0：dp→px 必须在 DrawScope 内（Density 上下文）
        val barH = height.dp.toPx().coerceAtMost(size.height)
        val cy = size.height / 2f
        val radius = androidx.compose.ui.geometry.CornerRadius(barH / 2f)

        // 轨道
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(0f, cy - barH / 2f),
            size = Size(size.width, barH),
            cornerRadius = radius,
        )

        if (p > 0.001f) {
            val fillW = size.width * p

            // 主填充：横向渐变
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        color.copy(alpha = 0.65f),
                        color,
                    ),
                    startX = 0f,
                    endX = fillW,
                ),
                topLeft = Offset(0f, cy - barH / 2f),
                size = Size(fillW, barH),
                cornerRadius = radius,
            )

            // 流动光带：只在填充区域内移动
            if (flowing && p > 0.08f) {
                val bandW = fillW * 0.35f
                val x = -bandW + (fillW + bandW) * flow
                val l = x.coerceAtLeast(0f)
                val r = (x + bandW).coerceAtMost(fillW)
                if (r > l) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.35f),
                                Color.Transparent,
                            ),
                            startX = x,
                            endX = x + bandW,
                        ),
                        topLeft = Offset(l, cy - barH / 2f),
                        size = Size(r - l, barH),
                        cornerRadius = radius,
                    )
                }
            }

            // 头部光点
            if (p < 0.995f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.9f),
                            color.copy(alpha = 0.5f),
                            Color.Transparent,
                        ),
                        center = Offset(fillW, cy),
                        radius = barH * 2f,
                    ),
                    radius = barH * 2f,
                    center = Offset(fillW, cy),
                )
            }
        }
    }
}

/**
 * 1.26.0：**选中态弹簧缩放**。
 *
 * 用于 Chip / 标签 / 分段控件：选中时轻微放大并变色，切换时**弹簧过渡**
 * （不是颜色硬切）。这是最轻的"选中反馈"——不改尺寸、不推布局。
 *
 * 返回值：1.0 = 未选中，`selectedScale` = 选中。调用方用于 graphicsLayer。
 */
@Composable
fun rememberSelectScale(
    selected: Boolean,
    selectedScale: Float = 1.06f,
): Float {
    val s by animateFloatAsState(
        targetValue = if (selected) selectedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "selectScale",
    )
    return s
}

/**
 * 1.26.0：**页面头部入场**（标题 + 可选副标题）。
 *
 * 二级页打开时，顶栏标题从"下方 8dp + 透明"淡入到位。
 * 比整页 fadeIn 更精准——只有标题在动，内容交给 [staggerEnter]。
 */
@Composable
fun Modifier.headerEnter(delayMs: Int = 0): Modifier {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (delayMs > 0) kotlinx.coroutines.delay(delayMs.toLong())
        anim.animateTo(
            targetValue = 1f,
            animationSpec = tween(320, easing = FastOutSlowInEasing),
        )
    }
    return this.graphicsLayer {
        // 1.28.0 性能：绘制阶段读动画值，避免每帧重组
        val v = anim.value
        alpha = v
        translationY = (1f - v) * 8f * density
    }
}

/**
 * 1.26.0：**删除消失动画**（收缩 + 淡出 + 左移）。
 *
 * 列表项被删除时，该项先"吸一口气"再收起：
 *   - 横向缩到 0.92（离场感）
 *   - 透明度降为 0
 *   - 高度收拢由 LazyColumn 的 animateItem 负责
 *
 * @param removing 是否正在离场（由调用方在 delete 前先置 true，延迟一帧再真删）
 */
@Composable
fun Modifier.removalEffect(removing: Boolean): Modifier {
    // 1.28.0 性能：改用 Animatable + 绘制阶段读（animateFloatAsState 的 by 委托
    // 会把值读到组合期，导致离场期间该项每帧重组）
    val anim = remember { Animatable(0f) }
    LaunchedEffect(removing) {
        anim.animateTo(
            targetValue = if (removing) 1f else 0f,
            animationSpec = tween(260, easing = FastOutSlowInEasing),
        )
    }
    return this.graphicsLayer {
        val v = anim.value
        alpha = 1f - v
        scaleX = 1f - 0.08f * v
        scaleY = 1f - 0.08f * v
        translationX = -16f * density * v
    }
}

/**
 * 1.26.0：**呼吸强调**（可选中的边框/背景轻微脉动）。
 *
 * 用于"当前激活"的卡片：边框透明度在 0.20↔0.42 之间缓慢起伏，
 * 让用户一眼知道"就是这个"。幅度很小，不抢内容。
 *
 * 返回 alpha 值（0..1），调用方用于边框/背景。
 */
/**
 * 1.28.0 性能：**呼吸淡罩（绘制阶段）**。
 *
 * 替代原来的 `rememberBreathingAlpha()`（返回 Float，在组合期读 →
 * 每帧重组整个卡片）。现在用 `drawBehind`，呼吸只在绘制阶段生效，
 * **不触发任何重组**。
 *
 * 用法：`Box(Modifier.matchParentSize().breathingOverlay(color))`
 */
@Composable
fun Modifier.breathingOverlay(
    color: Color,
    active: Boolean = true,
    min: Float = 0.05f,
    max: Float = 0.11f,
    periodMs: Int = 2200,
): Modifier {
    if (!active) return this
    val reduce = com.ravenxud.allegro.ui.theme.Motion.reduceMotion(
        androidx.compose.ui.platform.LocalContext.current,
    )
    // reduceMotion：直接画固定中间值，**不启动任何动画**
    if (reduce) {
        val mid = (min + max) / 2f
        return this.drawBehind { drawRect(color.copy(alpha = mid)) }
    }
    val transition = rememberInfiniteTransition(label = "breathingOverlay")
    val raw = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(periodMs, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathingRaw",
    )
    return this.drawBehind {
        // 绘制阶段读 → 只重绘，不重组
        val a = min + (max - min) * raw.value
        drawRect(color.copy(alpha = a))
    }
}

/** 兼容旧 API：返回当前值（组合期读，**新代码请用 [breathingOverlay]**）。 */
@Composable
fun rememberBreathingAlpha(
    active: Boolean,
    min: Float = 0.20f,
    max: Float = 0.42f,
    periodMs: Int = 2200,
): Float {
    // 1.28.0 性能：reduceMotion（含低端机）时**完全不跑无限动画**，
    // 返回固定中间值——静止的淡罩同样能标识"当前卡片"，但没有每帧开销。
    val reduce = com.ravenxud.allegro.ui.theme.Motion.reduceMotion(
        androidx.compose.ui.platform.LocalContext.current,
    )
    if (!active) return 0f
    if (reduce) return (min + max) / 2f
    val transition = rememberInfiniteTransition(label = "breathing")
    val raw by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(periodMs, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathingRaw",
    )
    return if (active) min + (max - min) * raw else 0f
}

/**
 * 1.26.0：**分段控件**（Canvas 弹性滑块）。
 *
 * 用于少量互斥选项（语言、模式、排序…）：一个**实体滑块**在选项之间弹性移动，
 * 选中项文字颜色同步过渡（不是两套样式硬切）。
 *
 * 为什么用 Canvas 画滑块：
 *   - 滑块要"移动中变宽、停下回弹"（橡皮筋），用 Box + width 动画会每帧 measure
 *   - Canvas 里只是 drawRoundRect 的参数变化，零布局
 *
 * @param selected 当前选中索引
 * @param labels 选项文案
 */
@Composable
fun CanvasSegmentedControl(
    selected: Int,
    labels: List<String>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Float = 36f,
) {
    if (labels.isEmpty()) return
    val n = labels.size
    // 弹性位置
    val pos by animateFloatAsState(
        targetValue = selected.toFloat(),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "segPos",
    )
    val sliderColor = MiuixTheme.colorScheme.primary
    val trackColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    val activeTextColor = MiuixTheme.colorScheme.onPrimary
    val inactiveTextColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val h = height.dp
    val density = androidx.compose.ui.platform.LocalDensity.current
    val hPx = with(density) { h.toPx() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(h)
            .clip(Shapes.Capsule)
            .background(trackColor),
    ) {
        // 滑块（Canvas 画在底层）
        Canvas(Modifier.matchParentSize()) {
            val cell = size.width / n
            // 移动中变宽：离目标越远越宽（速度感）
            val remaining = kotlin.math.abs(pos - selected)
            val baseW = cell - 4.dp.toPx()
            val w = baseW * (1f - remaining * 0.18f)
            val cx = cell * pos + cell / 2f
            val top = (size.height - hPx + 8.dp.toPx()) / 2f
            drawRoundRect(
                color = sliderColor,
                topLeft = Offset(cx - w / 2f, top),
                size = Size(w, hPx - 8.dp.toPx()),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(hPx / 2f),
            )
        }
        // 文字层（等宽铺满）
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().height(h)) {
            labels.forEachIndexed { i, label ->
                val active = i == selected
                // 文字颜色弹簧过渡
                val textAlpha by animateFloatAsState(
                    targetValue = if (active) 1f else 0f,
                    animationSpec = tween(180),
                    label = "segText$i",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable(
                            indication = null,
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        ) { onSelect(i) },
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) {
                    // 两层文字叠着，用 alpha 交叉淡入（避免颜色硬切）
                    Text(
                        text = label,
                        fontSize = TypeScale.Caption,
                        fontWeight = TypeScale.RowWeight,
                        color = inactiveTextColor,
                    )
                    if (textAlpha > 0.01f) {
                        Text(
                            text = label,
                            fontSize = TypeScale.Caption,
                            fontWeight = TypeScale.RowWeight,
                            color = activeTextColor.copy(alpha = textAlpha),
                        )
                    }
                }
            }
        }
    }
}
