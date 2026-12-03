package com.ravenxud.allegro.js.modules

import com.ravenxud.allegro.js.InjectAt
import com.ravenxud.allegro.js.JsAssets
import com.ravenxud.allegro.js.JsContext
import com.ravenxud.allegro.js.JsModule

/**
 * 媒体地址嗅探：捕获页面里的 mp4/m3u8 等直链。
 *
 * 关键差异：不只看 `<video src>`，而是扫页面里的**播放器状态对象**
 * （B 站 `__playinfo__`、Next.js `__NEXT_DATA__`、通用 `playerConfig` 等），
 * 从 JSON 里捞 m3u8/mp4 地址 —— 命中率远高于纯 DOM 抓取。
 *
 * 结果通过窗桥回传：`__sbMediaFound(secret, json)`。
 */
class MediaSnifferModule : JsModule {

    override val id = "media-sniffer"
    override val injectAt = InjectAt.DOC_END
    override val priority = 30

    override fun js(context: JsContext): String = JsAssets.load("media-sniffer")
}
