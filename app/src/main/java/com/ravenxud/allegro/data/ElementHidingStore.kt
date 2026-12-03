package com.ravenxud.allegro.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 3.0：**元素隐藏规则**（原「广告过滤」的本地规则部分，独立成功能）。
 *
 * 与广告过滤的区别：
 * - 广告过滤 = **网络层拦截请求** + 订阅 EasyList（已移除）
 * - 元素隐藏 = **纯 CSS 注入** `display:none`，由用户在页面上点选创建
 *
 * 保留原因：这是「选择元素隐藏」菜单项的后端，属于**用户主动操作**的个性化功能，
 * 不做任何网络拦截、不订阅规则、不产生"拦截统计"。
 *
 * 规则按 host 分组存储：同一条选择器在不同站点的含义可能完全不同。
 */
class ElementHidingStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _rules = MutableStateFlow<Map<String, Set<String>>>(read())
    /** host -> 选择器集合。空 host 表示「所有站点」。 */
    val rules: StateFlow<Map<String, Set<String>>> = _rules.asStateFlow()

    private fun read(): Map<String, Set<String>> = runCatching {
        val raw = prefs.getString(KEY_RULES, null) ?: return@runCatching emptyMap()
        val obj = org.json.JSONObject(raw)
        buildMap {
            obj.keys().forEach { host ->
                val arr = obj.optJSONArray(host) ?: return@forEach
                val set = (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
                if (set.isNotEmpty()) put(host, set.toSet())
            }
        }
    }.getOrDefault(emptyMap())

    private fun persist(map: Map<String, Set<String>>) {
        val obj = org.json.JSONObject()
        map.forEach { (host, set) -> obj.put(host, org.json.JSONArray(set.toList())) }
        prefs.edit().putString(KEY_RULES, obj.toString()).apply()
        _rules.value = map
    }

    /** 取该 URL 命中的全部选择器（含「所有站点」规则）。 */
    fun selectorsFor(url: String): List<String> {
        val host = hostOf(url)
        val all = _rules.value
        return buildList {
            addAll(all[ANY_HOST].orEmpty())
            if (host.isNotEmpty()) addAll(all[host].orEmpty())
        }.distinct()
    }

    /** 全部规则（供管理页展示）。 */
    fun allRules(): Map<String, Set<String>> = _rules.value

    fun totalCount(): Int = _rules.value.values.sumOf { it.size }

    fun add(url: String, selector: String) {
        val clean = selector.trim()
        if (clean.isEmpty()) return
        val host = hostOf(url).ifEmpty { ANY_HOST }
        val map = _rules.value.toMutableMap()
        map[host] = (map[host].orEmpty() + clean)
        persist(map)
    }

    fun remove(host: String, selector: String) {
        val map = _rules.value.toMutableMap()
        val set = (map[host].orEmpty() - selector)
        if (set.isEmpty()) map.remove(host) else map[host] = set
        persist(map)
    }

    fun clearHost(host: String) {
        val map = _rules.value.toMutableMap()
        map.remove(host)
        persist(map)
    }

    fun clearAll() = persist(emptyMap())

    companion object {
        private const val PREFS = "simple_browser_element_hiding"
        private const val KEY_RULES = "rules"
        /** 「所有站点」规则的 host 占位。 */
        const val ANY_HOST = "*"

        /** 取 URL 的 host；解析失败返回空串。 */
        fun hostOf(url: String): String = runCatching {
            java.net.URI(url).host.orEmpty().lowercase()
        }.getOrDefault("")
    }
}
