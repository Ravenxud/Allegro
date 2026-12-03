package com.ravenxud.allegro

import android.Manifest
import android.app.SearchManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.ravenxud.allegro.browser.BrowserController
import com.ravenxud.allegro.browser.UrlParser
import com.ravenxud.allegro.browser.WebViewBrowserController
import com.ravenxud.allegro.data.model.SearchEngines
import com.ravenxud.allegro.di.ServiceLocator
import com.ravenxud.allegro.ui.BrowserScreen
import com.ravenxud.allegro.ui.theme.BrowserTheme
import com.ravenxud.allegro.util.PerfTrace

/**
 * 唯一 Activity：主题由 [BrowserTheme] 驱动，UI 交给 [BrowserScreen]。
 * 返回键：网页历史 → 双击退出。
 */
class MainActivity : ComponentActivity() {

    private lateinit var controller: BrowserController
    private val searchEngine get() = ServiceLocator.settingsRepository.searchEngine()
    private var lastBackAt = 0L

    /** 预测性返回手势进度：0 = 未开始，1 = 即将完成。 */
    private val backProgress = mutableFloatStateOf(0f)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PerfTrace.markActivityStart()
        enableEdgeToEdge()
        // 网页输入框获得焦点时要能看到键盘、且页面不被遮住
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        ServiceLocator.init(applicationContext)
        com.ravenxud.allegro.util.DiagLog.init(this)
        com.ravenxud.allegro.util.DiagLog.log("activity-create", intent?.dataString.orEmpty())

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            ServiceLocator.adBlockRepository.ensureLoaded()
        }

        controller = WebViewBrowserController(
            context = this,
            tabsRepository = ServiceLocator.tabsRepository,
            historyRepository = ServiceLocator.historyRepository,
            downloadCenter = ServiceLocator.downloadCenter,
            adBlock = ServiceLocator.adBlockRepository,
            siteSettings = ServiceLocator.siteSettingsRepository,
            settings = ServiceLocator.settingsRepository,
            tabGroups = ServiceLocator.tabGroupRepository,
        )

        setContent {
            val mode by ServiceLocator.settingsRepository.themeMode.collectAsState()
            BrowserTheme(mode = mode) {
                // 1.21.6-P2-7：全局提示宿主（替代系统 Toast）
                com.ravenxud.allegro.ui.components.AllegroToastHost()
                // 全局启用超椭圆（squircle）圆角：Miuix 组件（Card/Surface/Sheet）自动生效
                androidx.compose.runtime.CompositionLocalProvider(
                    top.yukonga.miuix.kmp.squircle.LocalSquircleEnabled provides true,
                ) {
                BrowserScreen(
                    controller = controller,
                    settings = ServiceLocator.settingsRepository,
                    bookmarks = ServiceLocator.bookmarkRepository,
                    history = ServiceLocator.historyRepository,
                    downloads = ServiceLocator.downloadRepository,
                    downloadCenter = ServiceLocator.downloadCenter,
                    adBlock = ServiceLocator.adBlockRepository,
                    update = ServiceLocator.updateRepository,
                    themeMode = mode,
                    onCycleTheme = { ServiceLocator.settingsRepository.cycleTheme() },
                    backProgress = backProgress.floatValue,
                )
                }
            }
        }

        requestNotificationPermissionIfNeeded()
        registerBackHandler()

        // 阶段 0 打点：此刻起等第一帧，再开掉帧统计窗口
        PerfTrace.onActivityCreated()

        // 1.9.0：接 JankStats——每一帧的卡顿都会带上"当时在做什么"，写进诊断日志。
        // 原来的 Choreographer 计数只知道掉了多少帧，不知道掉在哪个场景，无法指导优化。
        runCatching {
            val stats = androidx.metrics.performance.JankStats.createAndTrack(window) { frame ->
                if (frame.isJank) {
                    PerfTrace.onJankyFrame(frame.frameDurationUiNanos / 1_000_000L)
                }
            }
            stats.isTrackingEnabled = true
        }.onFailure {
            com.ravenxud.allegro.util.DiagLog.log("jankstats", "unavailable: ${it.javaClass.simpleName}")
        }

        // 0.85.2 修 P0：深链启动也必须恢复存档——restoreTabs 内部是合并逻辑，
        // 不会顶掉深链新开的标签；否则退出时整表覆盖会永久清掉未恢复的旧标签
        controller.restoreTabs()
        extractUrl(intent)?.let { controller.openTab(it) }

        // 阶段 1：WebView 预热（1.9.1 调整时机）。
        //
        // 诊断日志证据：唯一的 269ms 主线程卡顿出现在 `prewarm ok` 之后，
        // 即 WebView 首次初始化（引擎加载必须主线程，压不下去）。
        // 但"什么时候付这 269ms"可以选：
        // - 原来：首帧后固定 300ms —— 用户可能正要点第一下，冻在那儿最难受
        // - 现在：等用户第一次触摸再预热（他本来就要操作，卡顿被交互掩盖），
        //   若 2.5s 内没触摸则兜底预热
        val decor = window.decorView
        val prewarmOnce = Runnable {
            runCatching { (controller as? WebViewBrowserController)?.prewarmWebView() }
                .onFailure {
                    com.ravenxud.allegro.util.DiagLog.log("prewarm-dispatch", "failed: ${it.message}")
                }
        }
        val fired = java.util.concurrent.atomic.AtomicBoolean(false)
        val trigger = Runnable {
            if (fired.compareAndSet(false, true)) {
                decor.removeCallbacks(prewarmOnce)
                prewarmOnce.run()
            }
        }
        decor.setOnTouchListener { _, _ ->
            decor.post(trigger)
            false   // 不消费事件，正常交互不受影响
        }
        decor.postDelayed(trigger, 2500)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        com.ravenxud.allegro.util.DiagLog.log("new-intent", intent?.dataString.orEmpty())
        extractUrl(intent)?.let { controller.openTab(it) }
    }

    override fun onPause() {
        super.onPause()
        controller.persistNow()
        // 隐私报告的域名计数是内存累加的，退到后台时落盘，避免被系统杀掉后丢统计
        ServiceLocator.adBlockRepository.flushHosts()
    }

    override fun onDestroy() {
        controller.release()
        super.onDestroy()
    }

    /** 网页可后退就先退；到根页面时连按两次退出。 */
    private fun registerBackHandler() {
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {

                override fun handleOnBackStarted(backEvent: BackEventCompat) {
                    backProgress.floatValue = 0.01f
                }

                override fun handleOnBackProgressed(backEvent: BackEventCompat) {
                    backProgress.floatValue = backEvent.progress.coerceIn(0f, 1f)
                }

                override fun handleOnBackCancelled() {
                    backProgress.floatValue = 0f
                }

                override fun handleOnBackPressed() {
                    backProgress.floatValue = 0f
                    handleBack()
                }
            },
        )
    }

    private fun handleBack() {
        val tab = controller.state.value.activeTab
        if (tab?.canGoBack == true) {
            controller.goBack()
            return
        }
        val now = SystemClock.uptimeMillis()
        if (now - lastBackAt < EXIT_WINDOW_MS) {
            finish()
        } else {
            lastBackAt = now
            com.ravenxud.allegro.ui.components.AllegroToast.show(this, R.string.exit_hint)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        // minSdk 33 = TIRAMISU，通知权限一定存在，无需版本判断
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
    }

    private fun extractUrl(intent: Intent?): String? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_WEB_SEARCH -> UrlParser.toUrl(
                intent.getStringExtra(SearchManager.QUERY).orEmpty(),
                searchEngine.queryUrl,
            )
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
                ?.let { UrlParser.toUrl(it, searchEngine.queryUrl) }
            Intent.ACTION_PROCESS_TEXT -> intent
                .getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
                ?.takeIf { it.isNotBlank() }
                ?.let { UrlParser.toUrl(it, searchEngine.queryUrl) }
            else -> null
        }
    }

    private companion object {
        const val EXIT_WINDOW_MS = 2000L
    }
}
