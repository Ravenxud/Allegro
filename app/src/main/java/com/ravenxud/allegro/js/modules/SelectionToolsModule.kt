package com.ravenxud.allegro.js.modules

import com.ravenxud.allegro.js.InjectAt
import com.ravenxud.allegro.js.JsAssets
import com.ravenxud.allegro.js.JsContext
import com.ravenxud.allegro.js.JsModule

/**
 * 划词工具（selection tools）。
 *
 * 监听页面文本选区，把选中文本与位置发给原生弹出工具条。
 *
 * 隐私边界：**只上报用户选中的那一小段文本**及其选区矩形，
 * 不上报 URL、不上报整页正文、不做任何网络请求。
 */
class SelectionToolsModule : JsModule {

    override val id = "selection-tools"
    override val injectAt = InjectAt.DOC_END
    override val priority = 20

    override fun js(context: JsContext): String = JsAssets.load("selection-tools")
}
