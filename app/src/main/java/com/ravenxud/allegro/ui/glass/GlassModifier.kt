package com.ravenxud.allegro.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.colorFilter
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow

/**
 * 全站唯一材质入口（U2 重构：单一引擎 = kyant backdrop）。
 *
 * 契约：
 * 1. 内部自带 clip / 描边 / 高光，调用方**不要**再叠 `background` / `clip`；
 * 2. **禁止**用在 WebView 及其祖先链上（离屏合成会坏视频与输入法）；
 * 3. `backdrop == null` 时自动退化成实色 + 发丝描边，视觉不崩（[GlassSpec.fallbackAlpha]）；
 * 4. 本文件是**唯一**允许 `import com.kyant.backdrop.*` 的地方。
 *
 * 与旧实现的区别：旧版只用了 `blur()` + `vibrancy()`，
 * 把 kyant 的折射（`lens`）、边缘高光（`highlight`）、内阴影（`innerShadow`）
 * 全都浪费了。这一版按 [GlassSpec] 逐项接上。
 */
fun Modifier.appGlass(
    backdrop: Backdrop?,
    shape: Shape,
    spec: GlassSpec = GlassSpec(),
): Modifier {
    if (backdrop == null) return solidFallback(shape, spec)

    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            if (spec.vibrancy) vibrancy()
            if (spec.saturation != 1f || spec.brightness != 0f) {
                colorControls(
                    brightness = spec.brightness,
                    contrast = 1f,
                    saturation = spec.saturation,
                )
            }
            if (spec.blurRadius > 0.dp) {
                blur(spec.blurRadius.toPx())
            }
            // 折射：玻璃感的真正来源。0 高度时完全跳过（大面积卡片用得上）
            if (spec.refractionHeight > 0.dp && spec.refractionAmount > 0f) {
                lens(spec.refractionHeight.toPx(), spec.refractionAmount)
            }
            // 着色：给采样到的背景本身着色（而不是在上面盖一层），
            // 这样文字底下的颜色过渡是连续的，不会出现"我认为的白纱"。
            if (spec.tintAlpha > 0f) {
                colorFilter(
                    ColorFilter.tint(
                        color = spec.tintColor.copy(alpha = spec.tintAlpha),
                        blendMode = BlendMode.SrcOver,
                    ),
                )
            }
        },
        highlight = if (spec.highlightAlpha > 0f) {
            {
                Highlight(
                    width = spec.highlightWidth,
                    blurRadius = spec.highlightBlur,
                    alpha = spec.highlightAlpha,
                    style = HighlightStyle.Ambient,
                )
            }
        } else {
            null
        },
        innerShadow = if (spec.innerShadowAlpha > 0f) {
            {
                InnerShadow(
                    radius = 8.dp,
                    offset = DpOffset.Zero,
                    color = Color.Black,
                    alpha = spec.innerShadowAlpha,
                )
            }
        } else {
            null
        },
        shadow = if (spec.shadowRadius > 0.dp) {
            {
                Shadow(
                    radius = spec.shadowRadius,
                    offset = DpOffset(0.dp, 4.dp),
                    color = Color.Black,
                    alpha = 0.18f,
                )
            }
        } else {
            null
        },
    )
}

/**
 * 无捕获层时的实色回退：surface 色 + 发丝描边。
 *
 * 刻意**不**假装模糊——没有 backdrop 就没有背景可采样，
 * 画半透明白会露出下层内容，反而更乱。
 */
fun Modifier.solidFallback(shape: Shape, spec: GlassSpec = GlassSpec()): Modifier =
    this
        .clip(shape)
        .background(spec.tintColor.copy(alpha = spec.fallbackAlpha))
        .border(
            width = spec.highlightWidth,
            color = Color.White.copy(alpha = spec.highlightAlpha.coerceAtMost(0.18f)),
            shape = shape,
        )

/**
 * 玻璃表面叠色：在已画好的玻璃之上再压一层薄色。
 *
 * 独立成函数是为了避免 call site 自己算 alpha；
 * 典型用途：首页卡片在亮壁纸上需要额外压白以保证文字对比。
 */
fun Modifier.glassSurface(
    shape: Shape,
    color: Color = Color.White,
    alpha: Float = 0.16f,
): Modifier =
    this
        .clip(shape)
        .background(color.copy(alpha = alpha))

/** 便捷重载：圆角矩形玻璃（大多数场景够用）。 */
fun Modifier.appGlass(
    backdrop: Backdrop?,
    cornerRadius: androidx.compose.ui.unit.Dp,
    spec: GlassSpec = GlassSpec(),
): Modifier = appGlass(backdrop, RoundedCornerShape(cornerRadius), spec)
