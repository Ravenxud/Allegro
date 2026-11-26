package com.ravenxud.allegro.js.modules

import com.ravenxud.allegro.js.InjectAt
import com.ravenxud.allegro.js.JsAssets
import com.ravenxud.allegro.js.JsContext
import com.ravenxud.allegro.js.JsModule

/**
 * blob: 下载拦截。
 *
 * WebView 无法像 Chrome 那样把 blob 交给 DownloadManager，
 * 这里把 <a download> 的 blob 读成 base64，经 JS 桥交给原生落盘。
 * 超过 8MB 的文件放弃（避免 base64 把主线程拖死）。
 */
class BlobDownloadModule : JsModule {

    override val id = "blob-download"
    override val injectAt = InjectAt.DOC_END
    override val priority = 20

    override fun js(context: JsContext): String = JsAssets.load("blob-download")
}
