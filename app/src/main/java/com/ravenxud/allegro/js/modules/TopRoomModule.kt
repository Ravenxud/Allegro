package com.ravenxud.allegro.js.modules

import com.ravenxud.allegro.js.InjectAt
import com.ravenxud.allegro.js.JsAssets
import com.ravenxud.allegro.js.JsContext
import com.ravenxud.allegro.js.JsModule

/**
 * 页面上下边缘有固定浮层时，为工具栏让出空间。
 *
 * 很多移动站点自带 `position: fixed` 顶栏/底栏，会与我们的地址栏、工具栏重叠。
 * 做法：找出贴边固定的元素，把它们整体「顶进去」一个安全间距，
 * 而不是靠 CSS hack 或强行隐藏。
 *
 * 仅在顶层文档执行；带幂等标记；对动画使用与原生一致的缓动曲线。
 */
class TopRoomModule : JsModule {

    override val id = "top-room"
    override val injectAt = InjectAt.DOC_END
    override val priority = 40

    override fun js(context: JsContext): String = JsAssets.load("top-room")
}
