package com.ravenxud.allegro.js.modules

import com.ravenxud.allegro.js.InjectAt
import com.ravenxud.allegro.js.JsAssets
import com.ravenxud.allegro.js.JsContext
import com.ravenxud.allegro.js.JsModule

/**
 * 统一 viewport：普通模式强制 device-width，桌面模式给 1280px。
 * 幂等：已注入过或页面自己声明了 viewport 就不动。
 */
class ViewportModule : JsModule {

    override val id = "viewport"
    override val injectAt = InjectAt.DOC_START
    override val priority = 0

    override fun js(context: JsContext): String {
        // 桌面模式给固定宽度，普通模式按设备自适应。
        // 变量通过占位符 {{viewport}} 传入，模板本体在 assets/js/viewport.js。
        val viewportContent = if (context.desktopMode) {
            "width=1280"
        } else {
            "width=device-width, initial-scale=1, maximum-scale=5, user-scalable=yes"
        }
        return JsAssets.load("viewport", mapOf("viewport" to viewportContent))
    }
}
