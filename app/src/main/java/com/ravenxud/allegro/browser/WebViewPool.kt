package com.ravenxud.allegro.browser

import android.content.Context
import android.os.Bundle
import android.widget.FrameLayout

/**
 * 标签 ⇄ WebView 的映射。
 *
 * 最多 [maxLive] 个 WebView 常驻；超出时把最久未访问的通过 saveState 冻结，
 * 下次 `get()` 时用 restoreState 还原页面与历史。
 */
internal class WebViewPool(
    private val context: Context,
    private val callbacks: TabWebView.Callbacks,
    private val maxLive: Int = 4,
) {

    private val views = object : LinkedHashMap<String, TabWebView>(8, 0.75f, true) {}
    private val savedStates = mutableMapOf<String, Bundle>()

    /**
     * 预热槽：启动时先创建一个 TabWebView 但不绑任何 tab，
     * 让 WebView 内核/渲染进程提前初始化（基线里首开页的 ~412ms 大部分在这里）。
     * 首个真实标签到来时直接复用，省掉那段冷启动。
     */
    private var prewarmed: TabWebView? = null

    /** 预热一旦失败（某些机型/时机 WebView 构造会抛），本进程内不再预热。 */
    private var prewarmDisabled = false

    /**
     * 提前初始化一个 WebView；必须在主线程调用（WebView 硬要求）。
     * 整个创建过程 try/catch：预热是优化、不是必需，失败就退回"用时再建"，
     * 绝不能让一个优化项把 App 弄崩。
     */
    fun prewarm() {
        if (prewarmed != null || prewarmDisabled) return
        // 1.9.1：打场景标签 + 计时。诊断日志显示"唯一的 269ms 卡顿"紧跟在预热之后，
        // 这里量一下预热自身多贵，才能判断该不该改时机。
        com.ravenxud.allegro.util.PerfTrace.scene("prewarm", ttlMs = 1200L)
        val startedAt = android.os.SystemClock.uptimeMillis()
        try {
            prewarmed = newView()
            val cost = android.os.SystemClock.uptimeMillis() - startedAt
            com.ravenxud.allegro.util.DiagLog.log("prewarm", "ok ${cost}ms")
        } catch (t: Throwable) {
            prewarmDisabled = true
            prewarmed = null
            com.ravenxud.allegro.util.DiagLog.log("prewarm", "failed: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    private fun newView(): TabWebView = TabWebView(context).apply {
        this.callbacks = this@WebViewPool.callbacks
        layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
        )
        init()
    }

    fun peek(tabId: String): TabWebView? = views[tabId]

    fun get(
        tabId: String,
        incognito: Boolean = false,
        javaScriptEnabled: Boolean = true,
        acceptThirdPartyCookies: Boolean = false,
        saveFormData: Boolean = true,
        savePassword: Boolean = true,
        doNotTrack: Boolean = false,
    ): TabWebView {
        views[tabId]?.let { return it }

        if (views.size >= maxLive) {
            val victim = views.entries.firstOrNull { it.key != tabId }
            if (victim != null) {
                val bundle = Bundle()
                victim.value.saveState(bundle)
                savedStates[victim.key] = bundle
                views.remove(victim.key)
                victim.value.destroy()
            }
        }

        // 优先复用预热好的实例：此刻它还没绑 tab，只是内核已经热了
        val view = prewarmed?.also { prewarmed = null } ?: newView()
        // 1.22.0-P0：无痕/普通配置对称设置（池会复用 view，必须显式还原）
        if (incognito) view.applyIncognito() else view.applyNormal()
        view.applyBehaviorSettings(
            javaScriptEnabled = javaScriptEnabled,
            acceptThirdPartyCookies = acceptThirdPartyCookies,
            saveFormData = saveFormData,
            savePassword = savePassword,
            doNotTrack = doNotTrack,
        )
        view.tabId = tabId
        savedStates.remove(tabId)?.let { view.restoreState(it) }
        views[tabId] = view
        return view
    }

    fun remove(tabId: String) {
        views.remove(tabId)?.destroy()
        savedStates.remove(tabId)
    }

    fun clear() {
        views.values.forEach { it.destroy() }
        views.clear()
        savedStates.clear()
        prewarmed?.destroy()
        prewarmed = null
    }
}
