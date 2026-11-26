package com.ravenxud.allegro.js.modules

import com.ravenxud.allegro.js.InjectAt
import com.ravenxud.allegro.js.JsAssets
import com.ravenxud.allegro.js.JsContext
import com.ravenxud.allegro.js.JsModule

/**
 * 滚动状态上报（v3）。
 *
 * 与 v2 的关键区别：**先确定"页面到底能不能滚、滚的是谁"，再决定是否允许下拉刷新**。
 *
 * - 找到唯一的滚动根：优先 `document.scrollingElement`，否则扫描 `overflow:auto/scroll`
 *   且 `scrollHeight > clientHeight` 的元素，取面积最大的那个；
 * - 找不到滚动根（典型的虚拟滚动 / transform 位移页面，如米哈游官网）
 *   → `allowPull = 0`，该页面**直接禁用下拉刷新**；
 * - 找到滚动根 → `atTop` 取该根的 `scrollTop <= 2`。
 *
 * 这样不再依赖"是否收到过 scroll 事件"，避免"从没滚过但其实是虚拟滚动"的漏判。
 */
class ScrollStateModule : JsModule {

    override val id = "scroll-state"
    override val injectAt = InjectAt.DOC_END
    override val priority = 5

    override fun js(context: JsContext): String = JsAssets.load("scroll-state")
}
