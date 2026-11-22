package com.ravenxud.allegro.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.GlassStyle
import top.yukonga.miuix.kmp.material.GlassMaterial

/**
 * Allegro 玻璃语义预设（UI 大改 P0）。
 *
 * 页面**只能选 Chrome / HomeCard / Off**，不得逐页改八轴。
 * 全部复用内嵌 miuix 栈（不重写引擎、不引新依赖、不新增离屏）。
 *
 * - Chrome：悬浮 chrome（顶栏/菜单/浮层），保持现有材质
 * - HomeCard：首页内容卡，ior 3.0→1.5 减少文字扭曲（其余七轴不变）
 * - Off：无玻璃回退（减少材质/无 Backdrop 时），实色 surface
 */
object AllegroGlass {

    /** 悬浮 chrome 玻璃样式（顶栏/菜单/浮层）。 */
    @Composable
    fun chromeStyle(): GlassStyle = GlassDefaults.style(isSystemInDarkTheme())

    /** 悬浮 chrome 玻璃材质。 */
    @Composable
    fun chromeMaterial(): GlassMaterial = GlassMaterials.puredThinGlass(isSystemInDarkTheme())

    /**
     * 首页内容卡玻璃样式：折射率 ior 3.0 → 1.5。
     * 降低文字背后的画面扭曲，其余七轴不变；性能与 Chrome 一致。
     */
    @Composable
    fun homeCardStyle(): GlassStyle = chromeStyle().let { s ->
        s.copy(refract = s.refract.copy(ior = 1.5f))
    }

    /** 首页内容卡玻璃材质。 */
    @Composable
    fun homeCardMaterial(): GlassMaterial = chromeMaterial()
}
