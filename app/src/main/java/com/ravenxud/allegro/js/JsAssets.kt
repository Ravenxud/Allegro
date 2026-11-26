package com.ravenxud.allegro.js

import android.content.Context

/**
 * JS 模块资源加载器（1.7.0）。
 *
 * 为什么改：原来每个模块把 100~200 行 JS 写成 Kotlin 字符串字面量，
 * 带来三个实际问题：
 * 1. **没有语法高亮**——编辑器里全是字符串，改 JS 像改文本；
 * 2. **转义恶心**——`$` 要写成 `${'$'}`，正则里的反斜杠要双重转义；
 * 3. **diff 难看**——一行 JS 改动在 diff 里是整段字符串的变动。
 *
 * 现在 JS 放 `assets/js/<id>.js`，Kotlin 只留 `id / injectAt / priority` 与一行加载调用。
 *
 * 设计要点：
 * - **模板缓存**：`assets` 读取是 IO，每个页面注入都会调用 `js()`，
 *   所以原始文本只读一次并常驻内存（几 KB × 9，可忽略）。
 * - **占位符替换**：需要运行时变量的模块用 `{{name}}`，避免把整个模板搬回 Kotlin。
 * - **失败兜底**：资源缺失返回空串（不崩溃），并在诊断日志留一条记录。
 */
object JsAssets {

    /** 模板缓存：id → 原始 JS 文本。 */
    private val cache = HashMap<String, String>(16)

    /** Application context，启动时注入（模块侧只拿得到 JsContext，没有 Android Context）。 */
    private var app: Context? = null

    /** 在 Application.onCreate 里调用一次。 */
    fun init(context: Context) {
        app = context.applicationContext
    }

    /**
     * 读取模块 JS。
     *
     * @param id   模块 id（对应 `assets/js/<id>.js`）
     * @param vars 占位符变量，替换模板里的 `{{key}}`
     */
    fun load(id: String, vars: Map<String, String> = emptyMap()): String {
        val ctx = app ?: return ""
        val template = cache.getOrPut(id) { readAsset(ctx, id) }
        if (template.isEmpty() || vars.isEmpty()) return template
        var out = template
        for ((key, value) in vars) {
            out = out.replace("{{$key}}", value)
        }
        return out
    }

    private fun readAsset(context: Context, id: String): String = runCatching {
        context.assets.open("js/$id.js").bufferedReader(Charsets.UTF_8).use { it.readText() }
    }.getOrElse { error ->
        com.ravenxud.allegro.util.DiagLog.log("js-asset", "missing $id: ${error.javaClass.simpleName}")
        ""
    }

    /** 清空缓存（调试用；正常情况下资源不会变）。 */
    fun invalidate() = cache.clear()
}
