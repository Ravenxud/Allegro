package com.ravenxud.allegro.browser

/**
 * 把「元素隐藏」选择器编译成一段注入脚本（纯 CSS，不做任何网络拦截）。
 *
 * 幂等：页面里已存在 `#__sb_hide` 样式节点时直接返回，避免重复注入。
 */
internal object CosmeticInjector {

    fun script(selectors: List<String>): String {
        if (selectors.isEmpty()) return ""
        val css = selectors.joinToString(separator = ",") + "{display:none !important;}"
        val escaped = css
            .replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\n", " ")
        return buildString {
            append("(function(){")
            append("if(document.getElementById('__sb_hide'))return;")
            append("var s=document.createElement('style');")
            append("s.id='__sb_hide';")
            append("s.textContent='")
            append(escaped)
            append("';")
            append("(document.head||document.documentElement).appendChild(s);")
            append("})();")
        }
    }
}
