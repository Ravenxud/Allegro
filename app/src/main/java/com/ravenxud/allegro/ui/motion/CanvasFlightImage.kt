package com.ravenxud.allegro.ui.motion

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * 1.29.0-canary：**Canvas 绘制的标签页飞行转场**。
 *
 * ## 为什么要替换原来的实现
 *
 * 原来用**两层 `Modifier.layout`**：
 * ```
 * Box(Modifier.layout { 按进度算窗口尺寸 → layout(w, h) }) {   // 第 1 次 measure/layout
 *     Box(Modifier.layout { 按进度算图片缩放 → layout(...) }) {  // 第 2 次 measure/layout
 *         Image(...)
 *     }
 * }
 * ```
 * 每帧进度变化 → **两次 measure + 两次 layout**，是整个标签面板最贵的单步。
 *
 * ## Canvas 版
 *
 * 只有一个 `Canvas(Modifier.fillMaxSize())`：
 *   - 布局**永不变化**（始终铺满屏幕）
 *   - 进度变化只触发 **draw**，不 measure、不 layout、不重组（进度在 draw 阶段读）
 *   - 圆角裁剪用 `clipPath` + `RoundRect`，一次性完成
 *   - 图片绘制用 `drawImage(srcOffset/srcSize/dstOffset/dstSize)`，
 *     支持**只裁剪不拉伸**（和原实现视觉一致）
 *
 * ## 视觉等价性
 *
 * 原实现：
 *   - 窗口 = lerp(全屏, 卡片矩形)
 *   - 图片按 `窗口宽度 / 屏宽` 等比缩放后绘制（高度会超出窗口 → 被裁掉）
 *   - 圆角 = `20dp * smoothstep(进度)`
 *
 * Canvas 版逐项照做，**参数完全一致**，只是把"布局"换成"绘制"。
 *
 * @param image 全屏截图（ARGB，已由调用方做过 recycle 保护）
 * @param progress 转场进度 0..1（**只在 draw 阶段读**，不会触发重组）
 * @param screenWidth 屏幕宽（px）
 * @param screenHeight 屏幕高（px）
 * @param targetRect 目标卡片矩形（由一个 lambda 提供，避免在组合期算）
 * @param cornerRadiusDp 最大圆角
 */
@Composable
fun CanvasFlightImage(
    image: ImageBitmap,
    progress: () -> Float,
    screenWidth: Float,
    screenHeight: Float,
    targetRect: () -> Rect,
    modifier: Modifier = Modifier,
    cornerRadiusDp: Float = 20f,
) {
    Canvas(modifier.fillMaxSize()) {
        val e = progress().coerceIn(0f, 1f)
        if (screenWidth <= 0f || screenHeight <= 0f) return@Canvas

        val target = targetRect()
        // 与 lerpRect 完全一致的插值
        val rect = Rect(
            left = 0f + (target.left - 0f) * e,
            top = 0f + (target.top - 0f) * e,
            right = screenWidth + (target.right - screenWidth) * e,
            bottom = screenHeight + (target.bottom - screenHeight) * e,
        )
        val w = rect.width
        val h = rect.height
        if (w <= 1f || h <= 1f) return@Canvas

        // 圆角：与原实现同一个 smoothstep 曲线
        val radius = cornerRadiusDp.dp.toPx() * smoothstep(e)

        // 等比缩放：图片按"窗口宽 / 屏宽"缩放，高度可能超出窗口 → 由 clip 裁掉
        val scale = w / screenWidth
        val drawW = (screenWidth * scale)
        val drawH = (screenHeight * scale)

        val path = Path().apply {
            addRoundRect(
                RoundRect(
                    rect = rect,
                    cornerRadius = CornerRadius(radius, radius),
                ),
            )
        }
        clipPath(path) {
            drawImage(
                image = image,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(image.width, image.height),
                dstOffset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt()),
                dstSize = IntSize(drawW.roundToInt(), drawH.roundToInt()),
                filterQuality = FilterQuality.Low,
            )
        }
    }
}

/** 与 TabSwitcherOverlay 里同名的 easing 函数保持一致（smoothstep）。 */
private fun smoothstep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}
