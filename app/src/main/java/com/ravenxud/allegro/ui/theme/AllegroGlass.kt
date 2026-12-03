package com.ravenxud.allegro.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ravenxud.allegro.ui.glass.GlassSpec

/**
 * Allegro 玻璃语义预设（U2 重构版：单一引擎 = kyant backdrop）。
 *
 * 页面**只能选语义档位**，不得逐页写裸参数。四个档位：
 *
 * | 档位 | 用在哪 | 特征 |
 * |---|---|---|
 * | [chrome] | 二级页顶栏 | 薄、清透、有折射和高光；面积小，折射不会干扰阅读 |
 * | [card] | 首页内容卡 | 更厚更实、**关掉折射**（卡片上有大量文字，折射会让字发飘）|
 * | [sheet] | 菜单/面板 | 最厚，压住背后内容保证可读 |
 * | [dock] | 底栏胶囊 | 介于 chrome 和 card 之间 |
 *
 * 设计原则（来自 0.99.x 的实测结论）：
 * - 玻璃只服务**小面积 chrome** 与**静态内容之上**（首页壁纸）；
 * - 大面积正文与滚动长列表一律实色（`screenScaffold` 已这么做）。
 */
object AllegroGlass {

    /** 亮色主题的着色（白）/ 暗色（黑）。 */
    private fun tintFor(dark: Boolean): Color =
        if (dark) Color.Black else Color.White

    /**
     * 悬浮 chrome（二级页顶栏）。
     *
     * 薄玻璃：模糊中等、折射轻、高光明显。折射高度刻意压到 12dp——
     * 顶栏下面常有正文滚过，折射太强会让文字边缘"游泳"。
     */
    @Composable
    fun chrome(): GlassSpec {
        // 1.21.8-P1-7：读应用实际主题（不是系统主题），修复强制深浅色下的错误 tint
        val dark = LocalAppDark.current
        return GlassSpec(
            blurRadius = 18.dp,
            refractionHeight = 12.dp,
            refractionAmount = 0.35f,
            tintColor = tintFor(dark),
            tintAlpha = if (dark) 0.22f else 0.18f,
            saturation = 1.12f,
            brightness = if (dark) -0.04f else 0f,
            vibrancy = true,
            highlightAlpha = 0.42f,
            highlightWidth = 1.dp,
            highlightBlur = 4.dp,
            shadowRadius = 0.dp,
            innerShadowAlpha = 0f,
            fallbackAlpha = if (dark) 0.90f else 0.88f,
        )
    }

    /**
     * 首页内容卡。
     *
     * 比顶栏厚、比顶栏实：卡片上有标题/列表文字，需要更高对比。
     * **关掉折射**——卡片面积大且有文字，折射会让文字看起来发飘。
     */
    @Composable
    fun card(): GlassSpec {
        // 1.21.8-P1-7：读应用实际主题（不是系统主题），修复强制深浅色下的错误 tint
        val dark = LocalAppDark.current
        return GlassSpec(
            blurRadius = 24.dp,
            refractionHeight = 0.dp,
            refractionAmount = 0f,
            tintColor = tintFor(dark),
            tintAlpha = if (dark) 0.34f else 0.30f,
            saturation = 1.18f,
            brightness = if (dark) -0.06f else 0.02f,
            vibrancy = true,
            highlightAlpha = 0.34f,
            highlightWidth = 1.dp,
            highlightBlur = 6.dp,
            shadowRadius = 0.dp,
            innerShadowAlpha = 0.05f,
            fallbackAlpha = if (dark) 0.92f else 0.90f,
        )
    }

    /**
     * 菜单 / 面板：最厚。
     *
     * 菜单底下是网页快照（已经过一次模糊），这里再叠一层厚玻璃保证菜单项可读。
     */
    @Composable
    fun sheet(): GlassSpec {
        // 1.21.8-P1-7：读应用实际主题（不是系统主题），修复强制深浅色下的错误 tint
        val dark = LocalAppDark.current
        return GlassSpec(
            blurRadius = 28.dp,
            refractionHeight = 16.dp,
            refractionAmount = 0.4f,
            tintColor = tintFor(dark),
            tintAlpha = if (dark) 0.42f else 0.38f,
            saturation = 1.10f,
            brightness = if (dark) -0.06f else 0.01f,
            vibrancy = true,
            highlightAlpha = 0.36f,
            highlightWidth = 1.dp,
            highlightBlur = 6.dp,
            shadowRadius = 0.dp,
            innerShadowAlpha = 0f,
            fallbackAlpha = if (dark) 0.94f else 0.92f,
        )
    }

    /**
     * 底栏胶囊。
     *
     * 底栏浮在网页之上，模糊要够厚才能压住网页花哨的背景，
     * 但面积小、且是常驻元素，所以不开阴影、不开内阴影。
     */
    @Composable
    fun dock(): GlassSpec {
        // 1.21.8-P1-7：读应用实际主题（不是系统主题），修复强制深浅色下的错误 tint
        val dark = LocalAppDark.current
        return GlassSpec(
            blurRadius = 22.dp,
            refractionHeight = 10.dp,
            refractionAmount = 0.3f,
            tintColor = tintFor(dark),
            tintAlpha = if (dark) 0.30f else 0.26f,
            saturation = 1.15f,
            brightness = if (dark) -0.04f else 0f,
            vibrancy = true,
            highlightAlpha = 0.38f,
            highlightWidth = 1.dp,
            highlightBlur = 5.dp,
            shadowRadius = 0.dp,
            innerShadowAlpha = 0f,
            fallbackAlpha = if (dark) 0.92f else 0.90f,
        )
    }
}
