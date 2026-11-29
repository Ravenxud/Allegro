package com.ravenxud.allegro.ui.motion

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * 1.30.0：**通用矩形形变图片绘制器**（Canvas）。
 *
 * ## 它解决什么问题
 *
 * 「一张图从一个矩形平滑变形成另一个矩形」在 App 里有多处：
 *   - 标签页飞行转场（全屏 → 卡片）
 *   - 新建标签揭示动画（按钮 → 全屏）
 *   - 未来：卡片放大、缩略图展开…
 *
 * 用 Compose 的常规写法是 `Modifier.layout` 每帧改窗口尺寸 —— 但那样
 * **每帧都要 measure + layout**。Canvas 版布局恒定（永远铺满），
 * 只在 draw 阶段按进度算矩形、clipPath、drawImage。
 *
 * ## 为什么所有参数都是 lambda
 *
 * 进度、起止矩形、模糊半径全部用 `() -> T` 传入，在 **draw 阶段**才求值。
 * 这样动画推进**不触发任何重组**，只重绘。调用方的 Rect 也应该 `remember` 住。
 *
 * ## 缩放模式
 *
 * @property Crop 等比放大填满窗口，超出部分裁掉（等价 `ContentScale.Crop`）。
 *   飞行转场用它：图片按"窗口宽 / 图宽"缩放，高度溢出给裁掉 → **只裁剪不拉伸**。
 * @property Fit 等比缩小到完整可见（等价 `ContentScale.Fit`）。
 * @property FillBounds 直接拉伸到窗口尺寸（等价 `ContentScale.FillBounds`）。
 */
enum class MorphScaleMode { Crop, Fit, FillBounds }

/**
 * @param image 要绘制的图（调用方应 `remember` 住 `asImageBitmap()` 的结果）
 * @param progress 进度 0..1，**draw 阶段读取**
 * @param from 起始矩形（绘制坐标，相对本组件左上角）
 * @param to 结束矩形
 * @param fromCorner 起始圆角
 * @param toCorner 结束圆角
 * @param cornerCurve 圆角插值曲线（默认 smoothstep：起止平缓、中段快）
 * @param mode 缩放模式
 * @param blurDp 模糊半径（draw 阶段读取）；返回 0 时不建 RenderEffect
 * @param darkenAlpha 压暗层透明度（draw 阶段读取）；0 时不画
 */
@Composable
fun CanvasMorphImage(
    image: ImageBitmap?,
    progress: () -> Float,
    from: () -> Rect,
    to: () -> Rect,
    modifier: Modifier = Modifier,
    fromCorner: Dp = 0.dp,
    toCorner: Dp = 0.dp,
    cornerCurve: (Float) -> Float = ::smoothStepCurve,
    mode: MorphScaleMode = MorphScaleMode.Crop,
    blurDp: () -> Float = { 0f },
    darkenAlpha: () -> Float = { 0f },
    filterQuality: FilterQuality = FilterQuality.Low,
    /** image 为 null 时的兜底填充色（用于"没有截图也要有形变动画"的场景）。 */
    fallbackColor: androidx.compose.ui.graphics.Color =
        androidx.compose.ui.graphics.Color.Transparent,
) {
    Canvas(
        modifier
            .fillMaxSize()
            .graphicsLayer {
                // 模糊用 RenderEffect（Android 12+）。半径 0 时**不建效果**，
                // 避免无意义的整层离屏。
                val r = blurDp()
                if (r > 0.35f) {
                    val px = r * density
                    renderEffect = BlurEffect(px, px, TileMode.Clamp)
                }
            },
    ) {
        val p = progress().coerceIn(0f, 1f)
        val a = from()
        val b = to()
        // 矩形线性插值
        val rect = Rect(
            left = a.left + (b.left - a.left) * p,
            top = a.top + (b.top - a.top) * p,
            right = a.right + (b.right - a.right) * p,
            bottom = a.bottom + (b.bottom - a.bottom) * p,
        )
        val w = rect.width
        val h = rect.height
        if (w <= 1f || h <= 1f) return@Canvas

        // 圆角插值（用曲线而不是线性，起止更平缓）
        val curve = cornerCurve(p)
        val cornerPx = (fromCorner.value + (toCorner.value - fromCorner.value) * curve).dp.toPx()
            .coerceIn(0f, minOf(w, h) / 2f)

        val path = Path().apply {
            addRoundRect(RoundRect(rect = rect, cornerRadius = CornerRadius(cornerPx, cornerPx)))
        }

        if (image == null) {
            // 无图兜底：直接把这个形变中的圆角矩形填色
            drawPath(path, fallbackColor)
            val da0 = darkenAlpha()
            if (da0 > 0.001f) {
                drawPath(
                    path,
                    androidx.compose.ui.graphics.Color.Black.copy(alpha = da0.coerceIn(0f, 1f)),
                )
            }
            return@Canvas
        }

        val (drawW, drawH) = when (mode) {
            MorphScaleMode.Crop -> {
                // 等比放大填满窗口：取宽/高比例里大的那个
                val s = maxOf(w / image.width, h / image.height)
                image.width * s to image.height * s
            }
            MorphScaleMode.Fit -> {
                val s = minOf(w / image.width, h / image.height)
                image.width * s to image.height * s
            }
            MorphScaleMode.FillBounds -> w to h
        }
        // 居中绘制（Crop/Fit 都是居中；FillBounds 尺寸刚好等于窗口，偏移为 0）
        val dx = rect.left + (w - drawW) / 2f
        val dy = rect.top + (h - drawH) / 2f

        clipPath(path) {
            drawImage(
                image = image,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(image.width, image.height),
                dstOffset = IntOffset(dx.roundToInt(), dy.roundToInt()),
                dstSize = IntSize(drawW.roundToInt(), drawH.roundToInt()),
                filterQuality = filterQuality,
            )
        }

        // 压暗层：画在 clip 内还是外？
        // 画在 **clip 外**更接近"整块变暗"的观感（和原来 .background(Black) 一致），
        // 但会覆盖圆角外的区域 —— 所以这里仍然用 clipPath 限定在形变区域内。
        val da = darkenAlpha()
        if (da > 0.001f) {
            clipPath(path) {
                drawRect(
                    color = androidx.compose.ui.graphics.Color.Black.copy(
                        alpha = da.coerceIn(0f, 1f),
                    ),
                    topLeft = rect.topLeft,
                    size = rect.size,
                )
            }
        }
    }
}

/** smoothstep：`x*x*(3-2x)`，起止平缓、中段快。 */
fun smoothStepCurve(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}
