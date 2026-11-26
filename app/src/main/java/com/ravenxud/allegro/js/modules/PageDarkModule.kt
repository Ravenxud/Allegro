package com.ravenxud.allegro.js.modules

import com.ravenxud.allegro.js.InjectAt
import com.ravenxud.allegro.js.JsAssets
import com.ravenxud.allegro.js.JsContext
import com.ravenxud.allegro.js.JsModule

/**
 * 网页深色（只改画布，不动内容颜色）。
 *
 * 规则：
 * 1. 网页自己适配了深色（prefers-color-scheme: dark 命中）→ 什么都不做，按网页的来；
 * 2. 网页没有深色适配 → 只把 html/body 背景置黑，并声明 color-scheme: dark，
 *    让浏览器默认文字/表单控件走深色；**不对任何元素做反色或改色**。
 *
 * 暴露 window.__sbDarkPage(enabled) 供原生开关。
 */
class PageDarkModule : JsModule {

    override val id = "page-dark"
    override val injectAt = InjectAt.DOC_END
    override val priority = 10

    override fun js(context: JsContext): String = JsAssets.load("page-dark")
}
