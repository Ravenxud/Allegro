package com.ravenxud.allegro.ui.glass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * GlassSpec 的行为测试（1.0.0 重构：单一引擎之后）。
 *
 * 旧版测的是 `GlassQuality.effective(...)`——那个"质量档 + 有/无 backdrop 退化"
 * 的枚举已随内嵌 miuix 引擎一起删除。现在退化逻辑收进 `appGlass`：
 * `backdrop == null` 时画实色 + 发丝描边（不假装模糊）。
 *
 * 这里守住两条**容易回归的契约**：
 * 1. 无折射版本必须真的把折射关到 0（首页卡片靠它避免文字发飘）；
 * 2. 默认预设必须自带非零模糊与高光（否则玻璃等于没画）。
 */
class GlassSpecTest {

    @Test
    fun `withoutRefraction zeroes both refraction axes`() {
        val spec = GlassSpec(refractionHeight = androidx.compose.ui.unit.Dp(20f), refractionAmount = 0.8f)
        val flat = spec.withoutRefraction()

        assertEquals(androidx.compose.ui.unit.Dp(0f), flat.refractionHeight)
        assertEquals(0f, flat.refractionAmount, 0.0001f)
        // 其它轴不受影响——模糊与着色必须原样保留
        assertEquals(spec.blurRadius, flat.blurRadius)
        assertEquals(spec.tintAlpha, flat.tintAlpha, 0.0001f)
    }

    @Test
    fun `default spec has visible blur and highlight`() {
        val spec = GlassSpec()
        assertTrue("默认模糊必须大于 0", spec.blurRadius.value > 0f)
        assertTrue("默认高光必须大于 0", spec.highlightAlpha > 0f)
        assertTrue("默认着色必须大于 0", spec.tintAlpha > 0f)
    }

    @Test
    fun `fallback spec draws nothing expensive`() {
        val spec = GlassSpec.Fallback
        assertEquals(0f, spec.blurRadius.value, 0.0001f)
        assertEquals(0f, spec.refractionAmount, 0.0001f)
        assertEquals(0f, spec.highlightAlpha, 0.0001f)
        assertTrue("回退仍要能盖住下层内容", spec.fallbackAlpha > 0.8f)
    }
}
