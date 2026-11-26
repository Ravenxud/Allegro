package com.ravenxud.allegro.js.modules

import com.ravenxud.allegro.js.InjectAt
import com.ravenxud.allegro.js.JsAssets
import com.ravenxud.allegro.js.JsContext
import com.ravenxud.allegro.js.JsModule

/**
 * JS 桥接前置：把原生桥映射成页面里的 window.__sb* 函数。
 *
 * 注入脚本里习惯写 `window.__sbReader(...)` 这类业务语义函数，
 * 但真正暴露给页面的只有 `SimpleBrowserBridge`（@JavascriptInterface）。
 * 这里统一做一次映射，避免每个模块各写一份、也避免"调用了不存在的函数"这种静默失败。
 */
class BridgePreludeModule : JsModule {

    override val id = "bridge-prelude"
    override val injectAt = InjectAt.DOC_START
    override val priority = 1

    override fun js(context: JsContext): String = JsAssets.load("bridge-prelude")
}
