package com.ravenxud.allegro.ui.glass

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 玻璃材质描述（U2 重构版）。
 *
 * 全站**唯一**的材质参数类型。调用方只选语义预设（见 `AllegroGlass`），
 * 不直接写裸数值；要新增档位就在预设里加，不要在 call site 拼参数。
 *
 * 相比旧版（只有模糊半径 + 几个 alpha），这一版把 kyant backdrop 的能力全部暴露出来：
 *
 * | 字段组 | 对应的 kyant 能力 | 作用 |
 * |---|---|---|
 * | [blurRadius] | `blur()` | 背景模糊 |
 * | [refractionHeight] / [refractionAmount] | `lens()` | **边缘折射**，玻璃感的来源 |
 * | [tintColor] / [tintAlpha] | `drawBehind` 叠色 | 着色，决定亮/暗风格 |
 * | [saturation] / [brightness] / [vibrancy] | `colorControls()` / `vibrancy()` | 让背景色更"活" |
 * | [highlightAlpha] / [highlightWidth] / [highlightBlur] | `highlight()` + `HighlightStyle.Ambient` | **边缘高光** |
 * | [shadowRadius] / [innerShadowAlpha] | `shadow()` / `innerShadow()` | 悬浮层次 |
 *
 * 约束（血的教训，勿破）：
 * 1. **不要**把 WebView 或滚动长列表放进录制层——离屏合成会闪屏/掉帧；
 * 2. `backdrop == null` 时**必须**退化成实色（见 [fallbackAlpha]），不能假装有模糊；
 * 3. 折射只在小面积 chrome 上有意义；大面积正文请用实色。
 */
@Immutable
data class GlassSpec(
    /** 背景模糊半径。越大越"毛"，越小越"透"。 */
    val blurRadius: Dp = 16.dp,

    /** 边缘折射高度：从形状边缘向内多少距离发生扭曲。0 = 关闭折射。 */
    val refractionHeight: Dp = 14.dp,

    /** 折射强度（0 = 无，1 = 强）。过大在文字背后会有明显扭曲。 */
    val refractionAmount: Float = 0.5f,

    /** 着色。亮色主题用白，暗色用黑。 */
    val tintColor: Color = Color.White,

    /** 着色不透明度。这是"看得见玻璃"和"看得清文字"之间的旋钮。 */
    val tintAlpha: Float = 0.20f,

    /** 饱和度增益：>1 让透出的背景色更艳（玻璃通常比原图更艳）。 */
    val saturation: Float = 1.15f,

    /** 亮度增益。负值压暗（避免亮壁纸下文字看不清）。 */
    val brightness: Float = 0f,

    /** 是否叠加 vibrancy（kyant 内置的"活力"滤镜，提升色彩通透感）。 */
    val vibrancy: Boolean = true,

    /** 边缘高光不透明度。0 = 关闭。 */
    val highlightAlpha: Float = 0.40f,

    /** 边缘高光宽度。 */
    val highlightWidth: Dp = 1.dp,

    /** 边缘高光模糊半径：大一点会变成柔光，小一点是硬边发丝线。 */
    val highlightBlur: Dp = 4.dp,

    /** 外阴影半径。0 = 无阴影。 */
    val shadowRadius: Dp = 0.dp,

    /** 内阴影不透明度。0 = 关闭。用于让玻璃"凹"下去一点。 */
    val innerShadowAlpha: Float = 0f,

    /** 没有捕获层（backdrop == null）时的实色回退不透明度。 */
    val fallbackAlpha: Float = 0.88f,
) {
    /** 折射关闭版本（用于大面积卡片，避免文字背后的画面扭动）。 */
    fun withoutRefraction(): GlassSpec = copy(refractionHeight = 0.dp, refractionAmount = 0f)

    companion object {
        /**
         * 无捕获层时的最小可用材质：实色 + 发丝描边。
         * 只描述"画成什么样"，不涉及 backdrop。
         */
        val Fallback = GlassSpec(
            blurRadius = 0.dp,
            refractionHeight = 0.dp,
            refractionAmount = 0f,
            tintAlpha = 0f,
            highlightAlpha = 0f,
            vibrancy = false,
        )
    }
}
