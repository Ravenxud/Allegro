package com.ravenxud.allegro.util

import android.os.Process
import android.os.SystemClock
import android.view.Choreographer
import java.util.Locale

/**
 * 阶段 0：性能打点（冷启动 / 首帧 / 首开页 / 掉帧计数）。
 *
 * 为什么要有它：1.0 的优化项都写着"更快""更省"，但没有基线时改完只能凭感觉，
 * 也无法判断回退是否真的有效。这里把四个数字写进 `DiagLog`，用户可以一键导出。
 *
 * 代价控制（重要）：
 * - 每项只记一次，写日志共 3–4 行，全部发生在启动阶段；
 * - 掉帧统计**只在启动后 [JANK_WINDOW_MS] 内**开逐帧回调，窗口结束立即摘掉，
 *   不做常驻监听（GOTCHAS §8 的教训就是"常驻采样把机器拖热"）。
 *
 * 时间基准统一用 `SystemClock.uptimeMillis()`（含休眠），进程起点用
 * `Process.getStartUptimeMillis()`，两者同一时基，差值即冷启动耗时。
 */
object PerfTrace {

    /** 启动后逐帧统计的窗口；超出后不再挂回调。 */
    private const val JANK_WINDOW_MS = 10_000L

    /** 60Hz 下一帧 16.7ms；超过记一次掉帧。 */
    private const val JANK_FRAME_MS = 16.7
    /** 1.28.0：jank 日志聚合窗口（毫秒）。 */
    private const val JANK_FLUSH_MS = 1500L

    /** 1.28.0：聚合条数上限（超过立刻落一条，避免长时间不刷）。 */
    private const val JANK_FLUSH_MAX = 20

    /** 超过 3 帧（≈50ms）算严重卡顿，单独计数。 */
    private const val SEVERE_FRAME_MS = 50.0

    /** 进程真实起点（uptime 时基）。 */
    private var processStartAt = 0L

    /** Application.onCreate 开始时刻。 */
    private var appCreateAt = 0L

    /** 第一帧绘制时刻。 */
    private var firstFrameAt = 0L

    private var appCreateMs = -1L
    private var activityCreateMs = -1L
    private var activityStartAt = 0L

    private var jankWindowEnd = 0L
    private var jankRunning = false
    private var frames = 0
    private var jankyFrames = 0
    private var severeFrames = 0
    private var worstFrameMs = 0.0
    private var lastFrameAt = 0L

    private var firstPageStartedAt = 0L
    private var firstPageMs = -1L
    private var firstPageDone = false

    /** 在 `Application.onCreate` 的第一行调用：此刻能取到进程启动时刻。 */
    fun markProcessStart() {
        runCatching {
            processStartAt = Process.getStartUptimeMillis()
            appCreateAt = SystemClock.uptimeMillis()
        }
    }

    /** `Application.onCreate` 结束：记录 Application 初始化耗时。 */
    fun onAppCreated() {
        if (appCreateAt == 0L) return
        appCreateMs = SystemClock.uptimeMillis() - appCreateAt
        DiagLog.log(
            "perf-app-create",
            "${appCreateMs}ms sinceProcess=${SystemClock.uptimeMillis() - processStartAt}ms",
        )
    }

    /** `MainActivity.onCreate` 开始：记下起点，由 [onActivityCreated] 收尾。 */
    fun markActivityStart() {
        activityStartAt = SystemClock.uptimeMillis()
    }

    fun onActivityCreated() {
        if (activityStartAt == 0L) return
        activityCreateMs = SystemClock.uptimeMillis() - activityStartAt
        DiagLog.log("perf-activity-create", "${activityCreateMs}ms")
        waitFirstFrame()
    }

    /**
     * 用一次 `Choreographer` 帧回调测量首帧。
     *
     * 为什么不用 `viewTreeObserver`：它只能说明"要画了"，帧回调更能反映
     * 用户真正看到第一帧的时刻；而且只需挂一次，测完即走。
     */
    private fun waitFirstFrame() {
        Choreographer.getInstance().postFrameCallback {
            val now = SystemClock.uptimeMillis()
            firstFrameAt = now
            DiagLog.log(
                "perf-first-frame",
                "cold=${now - processStartAt}ms sinceAppCreate=${if (appCreateAt == 0L) -1 else now - appCreateAt}ms",
            )
            startJankWindow(now)
        }
    }

    private val jankCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            val now = SystemClock.uptimeMillis()
            if (lastFrameAt != 0L) {
                val delta = (now - lastFrameAt).toDouble()
                if (delta > 0.0) {
                    frames++
                    if (delta > JANK_FRAME_MS) jankyFrames++
                    if (delta > SEVERE_FRAME_MS) severeFrames++
                    if (delta > worstFrameMs) worstFrameMs = delta
                }
            }
            lastFrameAt = now
            if (now < jankWindowEnd) {
                Choreographer.getInstance().postFrameCallback(this)
            } else {
                jankRunning = false
                logSummary()
            }
        }
    }

    private fun startJankWindow(now: Long) {
        if (jankRunning) return
        jankRunning = true
        jankWindowEnd = now + JANK_WINDOW_MS
        frames = 0
        jankyFrames = 0
        severeFrames = 0
        worstFrameMs = 0.0
        lastFrameAt = 0L
        Choreographer.getInstance().postFrameCallback(jankCallback)
    }

    // ------------------------------------------------- 首开页

    /** 第一个页面开始加载（由控制器在 `onPageStarted` 调用）。 */
    fun onFirstPageStarted(url: String) {
        if (firstPageStartedAt != 0L || firstPageDone) return
        // 新标签的 about:blank 占位页不是"首开页"（0.84.0 真机日志里它 3ms 就 finish，
        // 把真正的首开页数据挡掉了）；跳过它，等第一个真实页面
        if (isPlaceholder(url)) return
        firstPageStartedAt = SystemClock.uptimeMillis()
        firstPageUrl = url
    }

    private var firstPageUrl = ""

    private fun isPlaceholder(url: String): Boolean =
        url.isBlank() || url == "about:blank"

    /**
     * 第一个页面加载完成（`onPageFinished`）。
     *
     * 说明：这是"加载完成"的代理指标，不是首屏可见（真正的内容可见需要
     * intersection observer 或 `onFirstContentfulPaint`，WebView 不对外开放），
     * 用作纵向对比足够。
     */
    fun onFirstPageFinished(url: String) {
        if (firstPageDone || firstPageStartedAt == 0L) return
        // 另一个标签的 about:blank 可能比真实页面先 finish，不能让它抢了收尾
        if (isPlaceholder(url)) return
        firstPageDone = true
        firstPageMs = SystemClock.uptimeMillis() - firstPageStartedAt
        DiagLog.log("perf-first-page", "${firstPageMs}ms ${url.ifBlank { firstPageUrl }}")
    }

    // ---------------------------------------------------------------- 场景标签（1.9.0）

    /** 当前场景标签。 */
    @Volatile
    private var sceneTag: String = "idle"

    /** 场景标签的失效时刻（0 = 已失效）。 */
    @Volatile
    private var sceneUntil: Long = 0L

    /**
     * 标记当前场景，[ttlMs] 后自动回到 idle。
     *
     * 为什么需要它：以前只统计"掉了多少帧"，日志里 `janky=23 severe=10 worst=246ms`
     * 这种数字**无法指导优化**——不知道卡在哪个场景。
     * 现在关键交互打一次标签，[onJankyFrame] 就会把"哪一帧、在干什么、多久"一起记下来。
     *
     * 用 TTL 而不是手动清除：调用点只需在动作开始时打一次，不必成对维护。
     */
    fun scene(tag: String, ttlMs: Long = 1500L) {
        sceneTag = tag
        sceneUntil = SystemClock.uptimeMillis() + ttlMs
    }

    /** 读取当前场景；过期返回 idle。 */
    fun currentScene(): String {
        if (sceneUntil != 0L && SystemClock.uptimeMillis() > sceneUntil) {
            sceneTag = "idle"
            sceneUntil = 0L
        }
        return sceneTag
    }

    // 1.28.0 性能（M11）：**jank 日志聚合**。
    //
    // 原来每个卡顿帧都写一条 DiagLog：持续卡顿时 1 秒可能写几十条，
    // 每条都要主线程格式化 + 加锁 + 唤醒守护线程 append/open/close → **写放大**，
    // 反过来加剧卡顿（观察者效应）。
    //
    // 现在：累积到 1.5 秒或满 20 条才落一条汇总，保留"最差一帧"和总次数，
    // 信息量不降反升（原来只能看到零散单帧，现在能看到这一段的最差值）。
    private var jankPending = 0
    private var jankWorstMs = 0L
    private var jankSceneOfWorst = "idle"
    private var jankFlushAt = 0L

    /** 记录一帧卡顿（由 JankStats 调用），带场景标签。 */
    fun onJankyFrame(durationMs: Long) {
        if (durationMs < JANK_FRAME_MS) return
        val now = SystemClock.uptimeMillis()
        val scene = currentScene()
        jankPending++
        if (durationMs > jankWorstMs) {
            jankWorstMs = durationMs
            jankSceneOfWorst = scene
        }
        // 首次触发时开窗
        if (jankFlushAt == 0L) jankFlushAt = now + JANK_FLUSH_MS
        // 到时间或积压过多 → 落一条
        if (now >= jankFlushAt || jankPending >= JANK_FLUSH_MAX) {
            flushJank()
        }
    }

    /** 1.28.0：把积压的 jank 统计落成一条日志。 */
    private fun flushJank() {
        if (jankPending == 0) {
            jankFlushAt = 0L
            return
        }
        DiagLog.log(
            "jank",
            "count=$jankPending worst=${jankWorstMs}ms @$jankSceneOfWorst",
        )
        jankPending = 0
        jankWorstMs = 0L
        jankSceneOfWorst = "idle"
        jankFlushAt = 0L
    }

    /** 窗口结束时打一条汇总，用户导出的日志里一眼能看到全部数字。 */
    private fun logSummary() {
        val cold = if (firstFrameAt != 0L) "${firstFrameAt - processStartAt}ms" else "n/a"
        val firstPage = if (firstPageMs >= 0) "${firstPageMs}ms" else "n/a"
        val worst = String.format(Locale.US, "%.1f", worstFrameMs)
        DiagLog.log(
            "perf-summary",
            "coldStart=$cold appCreate=${appCreateMs}ms activityCreate=${activityCreateMs}ms " +
                "firstPage=$firstPage frames=$frames janky=$jankyFrames severe=$severeFrames " +
                "worst=${worst}ms window=${JANK_WINDOW_MS / 1000}s",
        )
    }
}
