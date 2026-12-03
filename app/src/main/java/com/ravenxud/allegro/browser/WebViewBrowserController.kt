package com.ravenxud.allegro.browser

import android.content.Context
import android.graphics.Bitmap
import android.app.DownloadManager
import android.os.Bundle
import android.os.Parcel
import android.util.Base64
import android.os.Environment
import android.webkit.URLUtil
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.Toast
import androidx.core.net.toUri
import com.ravenxud.allegro.R
import com.ravenxud.allegro.data.entity.ClosedTabEntity
import com.ravenxud.allegro.adblock.AdBlockRepository
import com.ravenxud.allegro.adblock.CosmeticInjector
import com.ravenxud.allegro.reader.MhtmlArchive
import com.ravenxud.allegro.reader.OfflinePageStore
import com.ravenxud.allegro.reader.ReaderExtractor
import com.ravenxud.allegro.adblock.FilterEngine
import com.ravenxud.allegro.data.entity.DownloadEntity
import com.ravenxud.allegro.data.entity.TabEntity
import com.ravenxud.allegro.download.DownloadCenter
import com.ravenxud.allegro.data.repo.HistoryRepository
import com.ravenxud.allegro.data.repo.TabsRepository
import com.ravenxud.allegro.data.site.SiteSettings
import com.ravenxud.allegro.data.site.SiteSettingsRepository
import com.ravenxud.allegro.js.InjectAt
import com.ravenxud.allegro.js.JsContext
import com.ravenxud.allegro.js.JsInjector
import com.ravenxud.allegro.js.JsRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/**
 * 基于系统 WebView 的实现。
 *
 * 标签与 WebView 的映射由 [WebViewPool] 管理：
 * - 最多 4 个 WebView 常驻，超出后把最久未用的通过 [WebView.saveState] 冻结；
 * - 再次切回时用 restoreState 还原，所以切换标签不再重新加载。
 */
class WebViewBrowserController(
    private val context: Context,
    private val tabsRepository: TabsRepository,
    private val historyRepository: HistoryRepository,
    private val downloadCenter: DownloadCenter,
    private val adBlock: AdBlockRepository,
    private val siteSettings: SiteSettingsRepository,
    private val settings: com.ravenxud.allegro.data.SettingsRepository,
    private val tabGroups: com.ravenxud.allegro.data.repo.TabGroupRepository,
) : BrowserController, TabWebView.Callbacks {

    companion object {
        const val HOME_URL = "https://www.baidu.com"
        private const val MAX_LIVE_WEBVIEWS = 4
        private const val TAG = "StubCapture"
        private const val TAG_OFFLINE = "OfflinePage"
        private const val ERROR_ABORTED = -3
        private const val ERROR_UNSUPPORTED_SCHEME = -10
        private const val ERROR_REDIRECT_LOOP = -21
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/123.0.0.0 Safari/537.36"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /**
     * 1.14.9：抓帧用的后台作用域。
     *
     * 原来每次抓帧都 `CoroutineScope(Dispatchers.Default).launch` ——
     * 那个 scope 无人取消，页面反复开关会累积协程（审查发现）。
     * 现在共用一个跟随控制器生命周期的 scope。
     */
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(BrowserState())
    override val state: StateFlow<BrowserState> = _state.asStateFlow()

    private val _menu = MutableStateFlow<MenuRequest?>(null)
    override val menuRequest: StateFlow<MenuRequest?> = _menu.asStateFlow()

    private var host: FrameLayout? = null

    /** 提前初始化 WebView 内核；主线程调用，让首个真实页面省去冷启动。 */
    fun prewarmWebView() = pool.prewarm()

    private val pool = WebViewPool(context, this)
    private val previewCache = PreviewCache(context).apply {
        // P1-1 修复：内存 LRU 淘汰时同步清掉 TabState 里的强引用，
        // 否则状态列表一直持有全部位图，8 张上限形同虚设
        onEvicted = { id -> updateTab(id) { it.copy(preview = null) } }
    }
    private val jsInjector = JsInjector(JsRegistry.default())
    private val desktopProxy = com.ravenxud.allegro.desktop.DesktopProxy()

    /** 当前设置下的桌面 UA。 */
    private fun desktopUa(): String = when (settings.desktopUa.value) {
        com.ravenxud.allegro.data.model.DesktopUa.WINDOWS -> com.ravenxud.allegro.desktop.DesktopHeaders.UA_WINDOWS
        else -> com.ravenxud.allegro.desktop.DesktopHeaders.UA_MAC
    }

    /** 该标签当前是否应使用桌面版：站点显式设置 > 标签开关 > 全局开关。 */
    private fun effectiveDesktop(tab: TabState): Boolean {
        val explicit = siteSettings.explicitForHost(FilterEngine.hostOf(tab.url))
        return com.ravenxud.allegro.desktop.DesktopMode.effective(
            siteConfigured = explicit != null,
            siteDesktopUa = explicit?.desktopUa == true,
            tabDesktop = tab.desktopMode,
            globalAlways = settings.alwaysDesktop.value,
        )
    }

    private fun isDesktop(tabId: String): Boolean {
        val tab = _state.value.tabs.firstOrNull { it.id == tabId } ?: return false
        return effectiveDesktop(tab)
    }
    private val menuActions = MenuActions(context)
    private val offlineStore = OfflinePageStore(context)
    private var readerCallback: ((String?) -> Unit)? = null
    private var lastClosed: ClosedTabEntity? = null

    /** 每个标签最近的主文档 URL 轨迹，用于识别"m./www 来回 302"这种死循环。 */
    private val navTrail = HashMap<String, MutableList<Pair<Long, String>>>()

    /**
     * 重定向死循环检测：6 秒内两个（最多三个）URL 之间来回跳 ≥5 次就判定为循环。
     *
     * 现实来源：桌面模式只改 UA，改不了 Client Hints，服务端两边判断不一致
     * （见 DesktopHintsModule 的注释）。检测到后直接停止加载，别让页面"疯狂刷新"到不可用。
     */
    private fun isRedirectLoop(tabId: String, url: String): Boolean {
        val now = System.currentTimeMillis()
        val trail = navTrail.getOrPut(tabId) { mutableListOf() }
        trail += now to url
        while (trail.isNotEmpty() && now - trail.first().first > 6000) trail.removeAt(0)
        if (trail.size < 6) return false
        val flips = trail.zipWithNext().count { (a, b) -> a.second != b.second }
        val distinct = trail.map { it.second }.distinct().size
        if (distinct in 2..3 && flips >= 5) {
            trail.clear()
            return true
        }
        return false
    }

    /** 从数据库读出、尚未挂到 WebView 上的 saveState 字节。 */
    private val pendingStates = mutableMapOf<String, ByteArray>()

    // ------------------------------------------------------------- 宿主

    override fun attachHost(container: FrameLayout) {
        host = container
        _state.value.activeTabId?.let { showTab(it) }
    }


    /**
     * 0.88.13：多个新标签页共用首页缩略图。
     * 新标签页（about:blank）内容都是首页，但只有显示过的才能被抓；
     * 抓一张首页整窗图，赋给所有 about:blank 标签（共用同一 Bitmap，省内存）。
     */
    override fun setBlankPreviews(bitmap: Bitmap) {
        // 1.14.9：**先缩小再共用**。
        // 原来直接把整窗 full（~10MB）塞进所有 about:blank 标签，
        // 内存常驻且绕过了"卡片只需要小图"的事实。
        // 现在缩到 480 宽（与预览缓存同规格），几百 KB 级。
        val maxW = 480
        val shared = if (bitmap.width > maxW) {
            val h = (bitmap.height * (maxW.toFloat() / bitmap.width)).toInt().coerceAtLeast(1)
            runCatching { Bitmap.createScaledBitmap(bitmap, maxW, h, true) }.getOrDefault(bitmap)
        } else {
            bitmap
        }
        // 1.28.1 修回归：**先转换一次再共享**。
        // 上一版把 565 转换放进 PreviewCache.put()，而这里是"N 个 tab 共用一张图"，
        // 每个 tab 调一次 put 就会新建一份 565 副本 → N 份内存（比原来更差）。
        // 现在：转一次，缓存和 TabState 都用同一个对象。
        val shared565 = previewCache.toMemoryBitmapPublic(shared)
        _state.value.tabs.filter { it.url == "about:blank" }.forEach { tab ->
            previewCache.put(tab.id, shared565, persist = false)
            updateTab(tab.id) { it.copy(preview = shared565) }
        }
    }

    /** 取 WebView；若是首次创建且有存档，则跨进程还原页面。 */    private fun ensureView(tabId: String): TabWebView {
        val view = pool.get(
            tabId,
            incognito = isIncognito(tabId),
            javaScriptEnabled = settings.javaScriptEnabled.value,
            acceptThirdPartyCookies = settings.acceptThirdPartyCookies.value,
            saveFormData = settings.saveFormData.value,
            savePassword = settings.savePassword.value,
            doNotTrack = settings.doNotTrack.value,
        )
        view.settings.textZoom = textZoomPercent
        pendingStates.remove(tabId)?.let { bytes ->
            unmarshall(bytes)?.let { bundle -> runCatching { view.restoreState(bundle) } }
        }
        return view
    }

    private fun showTab(tabId: String) {
        val container = host ?: return
        val view = ensureView(tabId)
        container.removeAllViews()
        (view.parent as? FrameLayout)?.removeView(view)
        container.addView(view)
    }

    private fun activeView(): TabWebView? {
        val id = _state.value.activeTabId ?: return null
        return pool.peek(id)
    }

    // ------------------------------------------------------------- 标签

    override fun openTab(url: String, background: Boolean, incognito: Boolean): String {
        // 1.22.0 修 M1：无痕标签不把 URL 写进持久化诊断日志
        if (incognito) {
            com.ravenxud.allegro.util.DiagLog.log("open-tab", "bg=$background incognito=true")
        } else {
            com.ravenxud.allegro.util.DiagLog.log("open-tab", "bg=$background incognito=false $url")
        }
        val id = UUID.randomUUID().toString()
        val tab = TabState(
            id = id,
            url = url,
            title = url,
            lastAccessedAt = System.currentTimeMillis(),
            incognito = incognito,
        )
        _state.update { it.copy(tabs = it.tabs + tab) }
        if (!background) {
            // 0.95.0 P0-1：旧页预览延后抓，避免新建标签时主线程 draw 阻塞
            val prevActive = _state.value.activeTabId
            _state.update { it.copy(activeTabId = id) }
            showTab(id)
            ensureView(id).loadUrl(url)
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                runCatching { capturePreview(prevActive) }
            }
        }
        return id
    }

    override fun selectTab(tabId: String) {
        com.ravenxud.allegro.util.PerfTrace.scene("switch-tab")
        if (sheetVisible) captureForSheet()  // 0.87.4：隐藏面板不抓整窗
        val current = _state.value
        if (current.activeTabId == tabId) return
        val tab = current.tabs.firstOrNull { it.id == tabId } ?: return

        // 0.95.0 P0-1：旧页预览**延后抓**——WebView.draw 是主线程同步开销，
        // 不能挤在切标签瞬间（切标签卡顿头号来源）。先切，空闲再补。
        val prevActive = current.activeTabId
        _state.update { it.copy(activeTabId = tabId) }
        showTab(tabId)
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            runCatching { capturePreview(prevActive) }
        }
        pool.peek(tabId)?.let { view ->
            if (view.url == null && tab.url != "about:blank") view.loadUrl(tab.url)
        }
    }

    override fun switchTab(offset: Int) {
        val current = _state.value
        if (current.tabs.size < 2) return
        val index = current.tabs.indexOfFirst { it.id == current.activeTabId }
        if (index < 0) return
        val target = ((index + offset) % current.tabs.size + current.tabs.size) % current.tabs.size
        selectTab(current.tabs[target].id)
    }

    override fun closeTab(tabId: String) {
        com.ravenxud.allegro.util.DiagLog.log("close-tab", tabId)
        previewCache.remove(tabId)  // 关标签时清掉缩略图，别让缓存为已关标签占位
        navTrail.remove(tabId)
        val current = _state.value
        val index = current.tabs.indexOfFirst { it.id == tabId }
        if (index < 0) return

        val closing = current.tabs[index]
        pool.peek(tabId)?.let { view -> (view.parent as? FrameLayout)?.removeView(view) }
        pool.remove(tabId)
        if (_menu.value?.tabId == tabId) _menu.value = null

        // 1.22.0-P0：**无痕标签不写 closed_tabs**（否则关掉后还能在"最近关闭"里恢复）
        if (!closing.incognito) {
            lastClosed = ClosedTabEntity(
                url = closing.url,
                title = closing.title,
                closedAt = System.currentTimeMillis(),
            )
            persistClosedTab(lastClosed!!)
        }

        // 1.22.0 修 M3：**关闭最后一个无痕标签时清理会话数据**。
        // WebView 的 CookieManager/WebStorage 是进程级共享的（架构限制），
        // 所以这里清理会**一并影响普通标签**——这是"关掉无痕就清干净"必然的代价。
        // 只在最后一个无痕标签关闭时触发（用户意图明确）。
        if (closing.incognito &&
            current.tabs.none { it.incognito && it.id != tabId }
        ) {
            clearIncognitoSessionData()
        }

        val remaining = current.tabs.toMutableList().apply { removeAt(index) }
        val nextActiveId = when {
            remaining.isEmpty() -> null
            current.activeTabId == tabId -> remaining[minOf(index, remaining.lastIndex)].id
            else -> current.activeTabId
        }
        _state.update { it.copy(tabs = remaining, activeTabId = nextActiveId) }

        if (remaining.isEmpty()) {
            host?.removeAllViews()
        } else if (nextActiveId != current.activeTabId) {
            showTab(nextActiveId!!)
            val next = remaining.first { it.id == nextActiveId }
            pool.peek(nextActiveId)?.let { if (it.url == null) it.loadUrl(next.url) }
        }
    }

    override fun isAdBlockPausedForCurrentSite(): Boolean {
        val host = FilterEngine.hostOf(_state.value.activeTab?.url.orEmpty()) ?: return false
        return adBlock.isSiteAllowed(host)
    }

    override fun toggleAdBlockForCurrentSite(): Boolean {
        val host = FilterEngine.hostOf(_state.value.activeTab?.url.orEmpty()) ?: return false
        val paused = !adBlock.isSiteAllowed(host)
        adBlock.setSiteAllowed(host, paused)
        // 立即重载，让规则生效
        activeView()?.reload()
        return paused
    }

    override fun moveTab(fromIndex: Int, toIndex: Int) {
        val current = _state.value
        if (fromIndex == toIndex) return
        if (fromIndex !in current.tabs.indices) return
        val target = toIndex.coerceIn(0, current.tabs.lastIndex)
        if (target == fromIndex) return
        val list = current.tabs.toMutableList()
        list.add(target, list.removeAt(fromIndex))
        _state.update { it.copy(tabs = list) }
    }

    override fun closeOtherTabs(keepTabId: String) {
        val current = _state.value
        val keep = current.tabs.firstOrNull { it.id == keepTabId } ?: return
        current.tabs.filter { it.id != keepTabId }.forEach { pool.remove(it.id) }
        _state.update { it.copy(tabs = listOf(keep), activeTabId = keepTabId) }
        showTab(keepTabId)
        pool.peek(keepTabId)?.let { if (it.url == null) it.loadUrl(keep.url) }
    }

    override fun restoreLastClosed(): Boolean {
        val closed = lastClosed ?: return false
        lastClosed = null
        val id = openTab(closed.url)
        _state.update { s ->
            s.copy(tabs = s.tabs.map { if (it.id == id) it.copy(title = closed.title) else it })
        }
        return true
    }

    // ------------------------------------------------------------- 导航

    override fun load(url: String) {
        val activeId = _state.value.activeTabId
        if (activeId == null) {
            openTab(url)
            return
        }
        _state.update { s ->
            s.copy(tabs = s.tabs.map {
                if (it.id == activeId) it.copy(url = url, isLoading = true, progress = 0) else it
            })
        }
        ensureView(activeId).loadUrl(url)
    }

    override fun reload() {
        activeView()?.reload()
    }

    override fun stopLoading() {
        activeView()?.stopLoading()
    }

    override fun goBack() {
        activeView()?.let { if (it.canGoBack()) it.goBack() }
    }

    override fun goForward() {
        activeView()?.let { if (it.canGoForward()) it.goForward() }
    }

    override fun setDesktopMode(enabled: Boolean) {
        val activeId = _state.value.activeTabId ?: return
        applyDesktopMode(activeId, enabled, reload = true)
    }

    private fun applyDesktopMode(tabId: String, enabled: Boolean, reload: Boolean) {
        _state.update { s ->
            s.copy(tabs = s.tabs.map { if (it.id == tabId) it.copy(desktopMode = enabled) else it })
        }
        val view = pool.peek(tabId) ?: return
        view.settings.userAgentString = if (enabled) DESKTOP_UA else view.mobileUserAgent
        if (reload) view.reload()
    }

    override fun togglePageDark() {
        val activeId = _state.value.activeTabId ?: return
        val enabled = !(_state.value.tabs.firstOrNull { it.id == activeId }?.pageDarkEnabled ?: false)
        updateTab(activeId) { it.copy(pageDarkEnabled = enabled) }
        activeView()?.evaluateJavascript("window.__sbDarkPage && window.__sbDarkPage($enabled)", null)
    }

    override suspend fun recentClosed(limit: Int): List<ClosedTabEntity> =
        tabsRepository.recentClosed(limit)

    override fun evaluate(script: String, onResult: ((String?) -> Unit)?) {
        activeView()?.evaluateJavascript(script) { value -> onResult?.invoke(value) }
    }

    override fun captureVisiblePage(onReady: (android.graphics.Bitmap?) -> Unit) {
        val view = activeView()
        if (view == null) {
            onReady(null)
            return
        }
        runCatching {
            val bmp = android.graphics.Bitmap.createBitmap(
                view.width.coerceAtLeast(1),
                view.height.coerceAtLeast(1),
                android.graphics.Bitmap.Config.ARGB_8888,
            )
            view.draw(android.graphics.Canvas(bmp))
            onReady(bmp)
        }.onFailure { onReady(null) }
    }


    override fun printCurrentPage() {
        val view = activeView() ?: return
        runCatching {
            val printManager = context.getSystemService(android.content.Context.PRINT_SERVICE)
                as android.print.PrintManager
            val adapter = view.createPrintDocumentAdapter("Allegro")
            printManager.print("Allegro", adapter, null)
        }
    }

    override fun saveCurrentPageToReadingList(onDone: (Boolean) -> Unit) {
        val tab = state.value.activeTab ?: return onDone(false)
        // 无痕页不保存；about:blank 也不存（不是真实网页）
        if (tab.incognito) return onDone(false)
        if (tab.url == "about:blank") return onDone(false)
        scope.launch {
            runCatching {
                com.ravenxud.allegro.di.ServiceLocator.readingListRepository.add(
                    url = tab.url,
                    title = tab.title,
                    siteName = com.ravenxud.allegro.adblock.FilterEngine.hostOf(tab.url).orEmpty(),
                )
            }.onSuccess { onDone(true) }.onFailure { onDone(false) }
        }
    }

    override fun addCurrentPageToHome(): Boolean {
        val tab = state.value.activeTab ?: return false
        // 1.22.0 修 M5：无痕页不落桌面（URL 会永久留在桌面）；非 http(s) 也不加
        if (tab.incognito) return false
        if (!tab.url.startsWith("http://") && !tab.url.startsWith("https://")) return false
        return com.ravenxud.allegro.util.ShortcutHelper.addToHome(
            context = context,
            url = tab.url,
            title = tab.title.ifBlank { tab.url },
            iconRes = com.ravenxud.allegro.R.mipmap.ic_launcher,
        )
    }

    /**
     * 1.22.0 修 M6：**确保当前 view 上已绑定 FindListener**。
     *
     * 为什么必须在这里兜底：`WebViewPool` 最多 4 个 live view，淘汰后 `get()` 会
     * destroy 并新建。此时 `activeTabId` 没变 → Compose 侧的 DisposableEffect 不会重跑
     * → 新 view 没有 listener → AOSP `AwContents.findAllAsync` 抛
     * `IllegalStateException("No FindListener set")`（这是唯一确定崩溃点）。
     */
    private fun ensureFindListener(view: TabWebView) {
        val l = findResultListener ?: return
        runCatching {
            view.setFindListener { activeIndex, total, _ -> l(activeIndex, total) }
        }
    }

    override fun findInPage(query: String) {
        val view = activeView() ?: return
        ensureFindListener(view)
        runCatching { view.findAllAsync(query) }
    }

    override fun findNext(forward: Boolean) {
        val view = activeView() ?: return
        ensureFindListener(view)
        runCatching { view.findNext(forward) }
    }

    override fun clearFind() {
        activeView()?.let { view ->
            runCatching { view.clearMatches() }
        }
    }

    override fun setFindResultListener(listener: ((Int, Int) -> Unit)?) {
        findResultListener = listener
        activeView()?.let { view ->
            runCatching {
                view.setFindListener(
                    if (listener == null) {
                        null
                    } else {
                        android.webkit.WebView.FindListener { activeIndex, total, _ ->
                            findResultListener?.invoke(activeIndex, total)
                        }
                    },
                )
            }
        }
    }

    private var findResultListener: ((Int, Int) -> Unit)? = null

    // --------------------------------------------------------- 长按菜单

    override fun dismissMenu() {
        _menu.value = null
    }

    override fun copyToClipboard(text: String) {
        menuActions.copy(text)
        _menu.value = null
    }

    override fun download(url: String) {
        scope.launch { downloadCenter.enqueue(url) }
        _menu.value = null
    }

    override fun share(url: String) {
        menuActions.share(url)
        _menu.value = null
    }

    // --------------------------------------------------------- 持久化

    // WebView.saveState() 必须在主线程；persistNow 由 onPause 调用，本身就在主线程。
    // lint 的 ThreadConstraint 被 marshal()（Parcel 序列化）误导成工作线程，这里显式抑制。
    @androidx.annotation.MainThread
    @android.annotation.SuppressLint("ThreadConstraint")
    override fun persistNow() {
        // 1.22.0-P0：**无痕标签不落盘**（否则重启后会作为普通标签恢复）
        val tabs = _state.value.tabs.filter { !it.incognito }
        val snapshot = tabs.mapIndexed { index, tab ->
            TabEntity(
                id = tab.id,
                url = tab.url,
                title = tab.title,
                favicon = tab.favicon?.toPngBytes(),
                position = index,
                pinned = false,
                groupId = tab.groupId,
                state = pool.peek(tab.id)?.let { view ->
                    val bundle = Bundle()
                    runCatching { view.saveState(bundle) }
                    marshall(bundle)
                },
                lastAccessedAt = tab.lastAccessedAt,
            )
        }
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { tabsRepository.saveTabs(snapshot) }
        }
    }

    override fun restoreTabs() {
        scope.launch {
            _state.update { it.copy(isRestoring = true) }
            val saved = runCatching { tabsRepository.loadTabs() }.getOrDefault(emptyList())
            val groups = runCatching { tabGroups.load() }.getOrDefault(emptyList())
            _state.update { it.copy(isRestoring = false, groups = groups) }

            if (saved.isEmpty()) return@launch

            saved.forEach { entity ->
                entity.state?.let { pendingStates[entity.id] = it }
            }

            // 0.85.2 修 P0：恢复 = 合并，不是放弃/截断。
            // - 恢复期间用户或深链新开的标签保留在前，存档里不在内存的按原顺序追加；
            //   已在内存的以内存为准（避免把新标签顶掉）
            // - 不再 take(MAX_RESTORED_TABS)：标签元数据全量恢复，内存由 WebView 池
            //   上限和 preview LRU 控制；截断会让 persistNow 整表覆盖时永久丢标签
            val restoredAll = saved.map {
                TabState(
                    id = it.id,
                    url = it.url,
                    title = it.title.ifBlank { it.url },
                    lastAccessedAt = it.lastAccessedAt,
                    groupId = it.groupId,
                )
            }
            _state.update { current ->
                val existingIds = current.tabs.map { it.id }.toSet()
                val toAdd = restoredAll.filter { it.id !in existingIds }
                // activeTabId 不动：深链/用户已开的保持激活，否则仍停在首页
                current.copy(tabs = current.tabs + toAdd)
            }
        }
    }


    override fun release() {
        persistNow()
        pool.clear()
        previewCache.clear()
        host = null
        scope.cancel()
    }

    // --------------------------------------------------- WebView 回调

    override fun onPageStarted(view: TabWebView, url: String) {
        // 1.22.0-P0：**无痕标签的 URL 不写诊断日志**（日志会持久化到 filesDir）
        if (!isIncognito(view.tabId)) {
            com.ravenxud.allegro.util.DiagLog.log("page-start", url)
        }
        // 阶段 0：只统计本次启动的第一个页面
        // 1.22.0 修 M1：无痕页性能追踪不记 URL
        com.ravenxud.allegro.util.PerfTrace.onFirstPageStarted(
            if (isIncognito(view.tabId)) "<incognito>" else url,
        )
        if (isRedirectLoop(view.tabId, url)) {
            val desktop = _state.value.tabs.firstOrNull { it.id == view.tabId }?.desktopMode == true
            // 1.22.0 修 M1：无痕页不记 URL
            com.ravenxud.allegro.util.DiagLog.log(
                "redirect-loop",
                if (isIncognito(view.tabId)) "desktop=$desktop incognito" else "desktop=$desktop $url",
            )
            view.stopLoading()
            if (desktop) {
                // 桌面模式只改得了 UA，改不了 Client Hints，站点两边判断不一致就会死循环。
                // 与其让用户看着页面疯狂刷新，不如自动退回移动版并说明原因。
                applyDesktopMode(view.tabId, false, reload = false)
                com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.redirect_loop_mobile_fallback)
                view.loadUrl(url)
            } else {
                com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.redirect_loop_stopped)
                updateTab(view.tabId) { it.copy(isLoading = false, progress = 100) }
            }
            return
        }
        updateTab(view.tabId) {
            it.copy(url = keepRealUrl(it, displayUrl(it, url)), isLoading = true, progress = 0)
        }
        val site = applySiteSettings(view, url)
        if (site?.javaScript == false) return
        jsInjector.inject(view, InjectAt.DOC_START, JsContext(url, isDesktop(view.tabId)))
    }

    /**
     * 把「站点设置」落到这台 WebView 上（WebView 的设置是全局单例，所以每次导航都要重设一遍）。
     *
     * 返回该站点生效的设置，调用方据此决定要不要注入 JS。
     */
    private fun applySiteSettings(view: TabWebView, url: String): SiteSettings? {
        val site = siteSettings.forHost(FilterEngine.hostOf(url))
        // 站点设置里的「桌面版」优先，但不清掉工具栏上临时切过来的桌面模式
        val desktop = site?.desktopUa == true || isDesktop(view.tabId)
        runCatching {
            view.settings.javaScriptEnabled = site?.javaScript ?: true
            view.settings.blockNetworkImage = site?.images == false
            view.settings.userAgentString = if (desktop) desktopUa() else view.mobileUserAgent
            // 桌面页按 1280 宽渲染，需要宽视口才能整体缩放而不是横向溢出
            view.settings.useWideViewPort = desktop
            view.settings.loadWithOverviewMode = desktop
            view.settings.loadsImagesAutomatically = site?.images ?: true
        }
        return site
    }

    /**
     * 重页面（飞书等）在渲染进程重启、或者 window.open 被拦时，会短暂上报 `about:blank`。
     * 一旦把它写进 tab.url，界面就会切回"新标签页"，用户看到的就是"打开后自己回到了首页"。
     * 所以：已经有过真实 URL 的标签，不接受 about:blank 覆盖。
     */
    private fun keepRealUrl(tab: TabState, actual: String): String {
        val suppressed = actual == "about:blank" && tab.url.isNotBlank() && tab.url != "about:blank"
        if (suppressed) {
            // 1.22.0 修 M1：无痕页不记 URL
            com.ravenxud.allegro.util.DiagLog.log(
                "blank-suppressed",
                if (tab.incognito) "keep=incognito" else "keep=${tab.url}",
            )
        }
        return if (suppressed) tab.url else actual
    }

    /**
     * 离线页实际加载的是 `file://…/offline/x.html`，但地址栏应继续显示原网址。
     */
    private fun displayUrl(tab: TabState, actual: String): String =
        if (actual.startsWith("file://") && actual.contains("/offline/") &&
            tab.url.isNotBlank() && !tab.url.startsWith("file://")
        ) {
            tab.url
        } else {
            actual
        }

    /**
     * 桌面模式：主文档由 App 自取（见 docs/DESKTOP_MODE.md）。
     *
     * 判定顺序：站点设置强制桌面 → 标签页桌面开关 → 全局「始终桌面版」。
     * 任何一步失败都返回 null，回落到 WebView 原生加载。
     */
    override fun desktopDocument(
        view: TabWebView,
        request: android.webkit.WebResourceRequest,
    ): android.webkit.WebResourceResponse? {
        val url = request.url?.toString().orEmpty()
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null
        val tab = _state.value.tabs.firstOrNull { it.id == view.tabId } ?: return null
        if (!effectiveDesktop(tab)) return null
        val outcome = desktopProxy.intercept(url, request.requestHeaders ?: emptyMap(), desktopUa())
        if (outcome.response == null && outcome.reason != null) notifyDesktopFallback(outcome.reason)
        return outcome.response
    }

    private var lastDesktopNoticeAt = 0L

    private fun notifyDesktopFallback(reason: String) {
        val now = System.currentTimeMillis()
        if (now - lastDesktopNoticeAt < 8000) return
        lastDesktopNoticeAt = now
        val text = context.getString(R.string.desktop_fallback, reason)
        scope.launch { com.ravenxud.allegro.ui.components.AllegroToast.show(text) }
    }

    /** window.open / target=_blank：后台开新标签，不打断当前页。 */
    override fun onNewWindowRequest(view: TabWebView, url: String) {
        // 1.22.0 修 M2：**从无痕页开的窗口必须也是无痕**
        // 否则 target=_blank 会开出普通标签 → 进历史、落盘、缩略图写盘，无痕直接失效。
        val fromIncognito = isIncognito(view.tabId)
        // 1.22.0 修 M1：无痕页不记 URL
        if (fromIncognito) {
            com.ravenxud.allegro.util.DiagLog.log("new-window", "incognito")
        } else {
            com.ravenxud.allegro.util.DiagLog.log("new-window", url)
        }
        if (url.isBlank()) return
        openTab(url, background = true, incognito = fromIncognito)
    }

    /**
     * 渲染进程被杀：WebView 实例已经不可用，必须销毁重建再重新加载。
     * 不处理的话页面会变成一片空白（用户感知就是"页面自己没了"）。
     */
    override fun onRendererGone(view: TabWebView) {
        com.ravenxud.allegro.util.DiagLog.log("renderer-gone", "tab=${view.tabId}")
        val tab = _state.value.tabs.firstOrNull { it.id == view.tabId }
        (view.parent as? FrameLayout)?.removeView(view)
        pool.remove(view.tabId)
        com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.page_crashed_reload)
        val url = tab?.url.orEmpty()
        if (url.isNotBlank() && url != "about:blank") {
            val fresh = ensureView(view.tabId)
            host?.addView(fresh)
            fresh.loadUrl(url)
        }
    }

    override fun onPageFinished(view: TabWebView, url: String) {
        if (!isIncognito(view.tabId)) {
            com.ravenxud.allegro.util.DiagLog.log("page-finish", url)
        }
        com.ravenxud.allegro.util.PerfTrace.onFirstPageFinished(
            if (isIncognito(view.tabId)) "<incognito>" else url,
        )
        // 页面加载完成时刷新面板底图（此刻 WebView 可见、面板未打开）→ 绝不抓到面板自身
        if (sheetVisible) captureForSheet()  // 0.87.4：隐藏面板不抓整窗
        updateTab(view.tabId) {
            it.copy(
                url = keepRealUrl(it, displayUrl(it, url)),
                title = it.title.ifBlank { url },
                isLoading = false,
                progress = 100,
                canGoBack = view.canGoBack(),
                canGoForward = view.canGoForward(),
                lastAccessedAt = System.currentTimeMillis(),
            )
        }
        val site = siteSettings.forHost(FilterEngine.hostOf(url))
        if (site?.javaScript != false) {
            jsInjector.inject(view, InjectAt.DOC_END, JsContext(url, isDesktop(view.tabId)))
            injectCosmetic(view, url)
        }
        scheduleScrollFallback(view)
        if (_state.value.tabs.firstOrNull { it.id == view.tabId }?.pageDarkEnabled == true) {
            view.evaluateJavascript("window.__sbDarkPage && window.__sbDarkPage(true)", null)
        }
        recordHistory(view.tabId, url)
    }

    private var lastProgressAt = 0L
    private var lastProgress = -1

    override fun onProgressChanged(view: TabWebView, progress: Int) {
        // 0.90.1：进度量化节流——变化≥5 或 ≥100ms 或到 100/0 才更新状态，
        // 避免加载期每次 tick 都全屏重组（搜索报告：一次加载重组上百次的根源）
        val now = android.os.SystemClock.uptimeMillis()
        val should = progress == 100 || progress == 0 ||
            kotlin.math.abs(progress - lastProgress) >= 5 || now - lastProgressAt >= 100L
        if (!should) return
        lastProgress = progress
        lastProgressAt = now
        updateTab(view.tabId) { it.copy(progress = progress, isLoading = progress < 100) }
    }

    override fun onTitleChanged(view: TabWebView, title: String) {
        updateTab(view.tabId) { it.copy(title = title) }
    }

    override fun onFaviconReceived(view: TabWebView, icon: Bitmap?) {
        updateTab(view.tabId) { it.copy(favicon = icon) }
    }

    override fun onUrlChanged(view: TabWebView, url: String) {
        updateTab(view.tabId) { it.copy(url = url) }
    }

    override fun onMainFrameError(
        view: TabWebView,
        errorCode: Int,
        description: String,
        failingUrl: String?,
    ) {
        // 1.22.0 修 M1：无痕页不记 URL
        com.ravenxud.allegro.util.DiagLog.log(
            "main-frame-error",
            if (isIncognito(view.tabId)) {
                "$errorCode $description (incognito)"
            } else {
                "$errorCode $description $failingUrl"
            },
        )
        // 这些不是"页面坏了"，而是 SPA 重定向/被拦时的正常中断；替换成错误页反而会把好页面冲掉
        if (errorCode == ERROR_ABORTED || errorCode == ERROR_UNSUPPORTED_SCHEME ||
            errorCode == ERROR_REDIRECT_LOOP
        ) {
            updateTab(view.tabId) { it.copy(isLoading = false, progress = 100) }
            return
        }
        val url = failingUrl ?: return
        updateTab(view.tabId) { it.copy(isLoading = false, progress = 100) }
        // base 用失败 URL：WebView 的 URL 才不会被改成 about:blank（否则界面会误判成"新标签页"）
        view.loadDataWithBaseURL(url, ErrorPage.build(context, url, description), "text/html", "utf-8", url)
    }

    override fun onDownloadRequested(view: TabWebView, request: TabWebView.DownloadRequest) {
        // 1.22.0 修 M9：无痕页下载是**用户主动行为**，允许，但明确告知会留下记录
        if (isIncognito(view.tabId)) {
            scope.launch {
                com.ravenxud.allegro.ui.components.AllegroToast.show(
                    context, com.ravenxud.allegro.R.string.download_incognito_warn,
                )
            }
        }
        scope.launch {
            downloadCenter.enqueue(
                url = request.url,
                userAgent = request.userAgent,
                mimeType = request.mimeType,
                contentDisposition = request.contentDisposition,
            )
        }
    }

    override fun onBlobDownload(view: TabWebView, fileName: String, mimeType: String, base64: String) {
        scope.launch(Dispatchers.IO) {
            val safeName = fileName.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "download" }
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return@launch
            dir.mkdirs()
            val file = File(dir, safeName)
            runCatching {
                val bytes = Base64.decode(base64, Base64.DEFAULT)
                file.writeBytes(bytes)
            }.onSuccess {
                scope.launch {
                    com.ravenxud.allegro.ui.components.AllegroToast.show(
                        context.getString(R.string.download_started, safeName),
                    )
                }
            }
        }
    }

    override fun onBlobTooLarge(view: TabWebView, fileName: String) {
        com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.download_too_large)
    }

    override fun shouldBlockRequest(tabId: String, url: String, isForMainFrame: Boolean): Boolean {
        if (isForMainFrame) return false
        if (!adBlock.enabled.value) return false

        // 同站请求只允许域名类规则命中：路径片段规则（如 /analytics.js）
        // 很容易误伤网站自己的静态资源，导致样式/js 缺失
        val pageHost = FilterEngine.hostOf(state.value.activeTab?.url.orEmpty())
        // 站点白名单：整站放行
        if (adBlock.isSiteAllowed(pageHost)) return false
        val requestHost = FilterEngine.hostOf(url)
        val sameSite = pageHost != null && requestHost != null && pageHost == requestHost

        val blocked = adBlock.engine.value.shouldBlock(
            url = url,
            includePathFragments = !sameSite,
        )
        // 1.22.0 修 S5：**用请求来源的 tabId 判无痕**。
        // 原来用 state.value.activeTab（当前激活标签）——后台无痕标签的拦截
        // 会被记进 SharedPreferences，反向则是激活无痕时把后台普通页统计一起丢掉。
        if (!isIncognito(tabId)) {
            adBlock.onRequestChecked(blocked, url)
        }
        return blocked
    }

    /** tabId -> 页面是否在顶部（默认 true，避免首帧误判）。 */
    private val atTopMap = mutableMapOf<String, Boolean>()

    /** tabId -> 该页面是否允许下拉刷新（虚拟滚动页面会禁止）。 */
    private val pullAllowedMap = mutableMapOf<String, Boolean>()

    override fun isActiveTabAtTop(): Boolean {
        val id = _state.value.activeTabId ?: return true
        val allowed = pullAllowedMap[id] ?: true
        return allowed && (atTopMap[id] ?: true)
    }

    override fun onScrollState(view: TabWebView, atTop: Boolean, allowPull: Boolean, scrollY: Int) {
        refreshSheetIfVisible()
        atTopMap[view.tabId] = atTop
        pullAllowedMap[view.tabId] = allowPull
        scrollReported.add(view.tabId)
    }

    /** 已成功收到滚动上报的标签；用于"上报超时 → 禁用下拉"的兜底。 */
    private val scrollReported = mutableSetOf<String>()

    override fun openReader(onReady: (String?) -> Unit) {
        val view = activeView()
        if (view == null) { onReady(null); return }
        readerCallback = onReady
        // 先注入 Readability 本体（90KB），再注入提取逻辑，避免单条脚本过大
        val library = ReaderExtractor.readabilityScript()
        if (library.isBlank()) { onReady(null); return }
        val extractor = ReaderExtractor.script()
        view.evaluateJavascript(library, null)
        view.postDelayed({ view.evaluateJavascript(extractor, null) }, 60)
        scope.launch {
            kotlinx.coroutines.delay(12000)
            // 超时兜底：避免一直等回调（Readability 90KB 注入在慢页面可能超过 4 秒）
            readerCallback?.let { cb -> readerCallback = null; cb(null) }
        }
    }

    override fun readPageText(onReady: (text: String) -> Unit) {
        val view = activeView() ?: return onReady("")
        val source = _state.value.activeTab ?: return onReady("")
        val script = """
            (function () {
              if (window.top !== window) return '';
              // 取**最长**的候选容器：很多站点只把导航包在 <main> 里
              var best = '';
              var nodes = document.querySelectorAll('article,main,[role=main]');
              for (var i = 0; i < nodes.length; i++) {
                var t = nodes[i].innerText || '';
                if (t.length > best.length) best = t;
              }
              // 太短就退回整页，避免把导航当正文
              if (best.length < 400 && document.body) best = document.body.innerText || best;
              var text = best;
              return (text || '').replace(/\n[ \t]*\n(?:[ \t]*\n)+/g, '\n\n').trim().slice(0, 20000);
            })();
        """.trimIndent()
        // 每次调用的结果由原 WebView 返回，避免共享的 JS 桥回调串页。
        var delivered = false
        fun deliver(text: String) {
            if (delivered) return
            delivered = true
            val current = _state.value.activeTab
            onReady(if (current?.id == source.id && current.url == source.url && activeView() === view) text else "")
        }
        val timeout = scope.launch {
            kotlinx.coroutines.delay(5000)
            deliver("")
        }
        runCatching {
            view.evaluateJavascript(script) { value ->
                timeout.cancel()
                val text = runCatching {
                    org.json.JSONTokener(value.orEmpty()).nextValue() as? String
                }.getOrNull().orEmpty()
                deliver(text)
            }
        }.onFailure {
            timeout.cancel()
            deliver("")
        }
    }

    override fun saveOfflinePage() {
        val view = activeView() ?: return
        val tab = _state.value.activeTab ?: return
        val id = UUID.randomUUID().toString()
        val temp = File(context.cacheDir, "offline-$id.mhtml")
        val archived = runCatching { view.saveWebArchive(temp.absolutePath) as Boolean? }.getOrNull() == true
        android.util.Log.i(
            TAG_OFFLINE,
            "saveWebArchive=$archived size=${if (temp.exists()) temp.length() else -1} url=${tab.url}",
        )
        if (!archived || !temp.exists() || temp.length() == 0L) {
            // WebView 自己放弃生成 MHTML（跨域 iframe / 超大页面都可能导致），走 DOM 快照兜底
            runCatching { temp.delete() }
            saveDomSnapshot(view, tab, id)
            return
        }

        com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.offline_saving)
        CoroutineScope(Dispatchers.IO).launch {
            val converted = runCatching { MhtmlArchive.toHtml(temp.readBytes()) }.getOrNull()
            runCatching { temp.delete() }
            if (converted == null) {
                android.util.Log.w(TAG_OFFLINE, "MHTML 解析失败，回退 DOM 快照")
                view.post { saveDomSnapshot(view, tab, id) }
                return@launch
            }
            writeOffline(id, tab, converted.html, simple = converted.inlinedParts == 0)
        }
    }

    /**
     * 兜底方案：抓当前 DOM 的 outerHTML。
     *
     * 没有 MHTML 的完整资源，但至少"保存离线页"不会直接失败——正文与布局能看，
     * 外链图片/样式在离线时会缺；界面提示是"简化版"。
     */
    private fun saveDomSnapshot(view: TabWebView, tab: TabState, id: String) {
        val script = "(function(){try{return document.documentElement.outerHTML}catch(e){return ''}})()"
        view.evaluateJavascript(script) { raw ->
            val html = runCatching { com.ravenxud.allegro.util.MiniJson.parse(raw) as? String }
                .getOrNull()
                .orEmpty()
            if (html.length < 64) {
                android.util.Log.w(TAG_OFFLINE, "DOM 快照为空（${html.length} 字符）")
                com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.offline_save_failed)
                return@evaluateJavascript
            }
            val doc = injectBaseHref(html, tab.url)
            CoroutineScope(Dispatchers.IO).launch {
                writeOffline(id, tab, doc, simple = true)
            }
        }
    }

    /** 给 DOM 快照插入 `<base href>`，让相对路径在离线/在线时都能解析到原站。 */
    private fun injectBaseHref(html: String, url: String): String {
        if (url.isBlank()) return html
        val tag = "<base href=\"$url\">"
        val head = Regex("<head\\b[^>]*>", RegexOption.IGNORE_CASE).find(html)
        return if (head != null) {
            html.substring(0, head.range.last + 1) + tag + html.substring(head.range.last + 1)
        } else {
            tag + html
        }
    }

    private fun writeOffline(id: String, tab: TabState, html: String, simple: Boolean) {
        val target = offlineStore.htmlFileFor(id)
        val written = runCatching { target.writeText(html) }.isSuccess
        if (!written) {
            scope.launch { com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.offline_save_failed) }
            return
        }
        offlineStore.save(tab.title, tab.url, target)
        android.util.Log.i(TAG_OFFLINE, "离线页已保存 ${target.name} ${target.length()}B simple=$simple")
        val message = if (simple) R.string.offline_saved_simple else R.string.offline_saved
        scope.launch { com.ravenxud.allegro.ui.components.AllegroToast.show(context, message) }
    }

    // ------------------------------------------------------------ 标签分组

    private fun refreshGroups(groups: List<com.ravenxud.allegro.data.model.TabGroup>) {
        _state.update { it.copy(groups = groups) }
    }

    override suspend fun createTabGroup(name: String): String {
        val group = tabGroups.create(name)
        refreshGroups(tabGroups.groups.value)
        return group.id
    }

    override suspend fun renameTabGroup(id: String, name: String) {
        tabGroups.rename(id, name)
        refreshGroups(tabGroups.groups.value)
    }

    override suspend fun deleteTabGroup(id: String) {
        tabGroups.delete(id)
        refreshGroups(tabGroups.groups.value)
        // 成员回到未分组
        _state.update { state -> state.copy(tabs = state.tabs.map { if (it.groupId == id) it.copy(groupId = null) else it }) }
    }

    override suspend fun setTabGroupCollapsed(id: String, collapsed: Boolean) {
        tabGroups.setCollapsed(id, collapsed)
        refreshGroups(tabGroups.groups.value)
    }

    override suspend fun moveTabToGroup(tabId: String, groupId: String?) {
        _state.update { state ->
            state.copy(tabs = state.tabs.map { if (it.id == tabId) it.copy(groupId = groupId) else it })
        }
        runCatching { tabsRepository.setGroup(tabId, groupId) }

    }

    // ------------------------------------------------------------ 站点设置

    override fun currentHost(): String? =
        FilterEngine.hostOf(_state.value.activeTab?.url.orEmpty())

    override fun siteSettingsOf(host: String): SiteSettings =
        siteSettings.forHost(host) ?: SiteSettings(host)

    override fun saveSiteSettings(settings: SiteSettings) {
        siteSettings.save(settings)
    }

    override fun resetSiteSettings(host: String) {
        siteSettings.reset(host)
    }

    override fun configuredSiteSettings(): List<SiteSettings> = siteSettings.configured()

    override fun isDesktopForCurrentSite(): Boolean {
        val tab = _state.value.activeTab ?: return false
        return effectiveDesktop(tab)
    }

    /** 菜单里一键切换"本站桌面版"（写入站点设置，立即重载）。 */
    override fun toggleDesktopForCurrentSite(): Boolean {
        val tab = _state.value.activeTab ?: return false
        val host = FilterEngine.hostOf(tab.url) ?: return false
        val current = effectiveDesktop(tab)
        val site = siteSettings.forHost(host) ?: SiteSettings(host)
        siteSettings.save(site.copy(desktopUa = !current))
        applySiteSettings(activeView() ?: return !current, tab.url)
        activeView()?.reload()
        return !current
    }

    override fun clearCurrentSiteData() {
        val host = currentHost() ?: return
        clearSiteData(host)
    }

    /** 清 Cookie 与（API 29+）该源的 WebStorage；其它数据受 WebView API 限制只能全局清。 */
    private fun clearSiteData(host: String) {
        runCatching {
            val cookieManager = android.webkit.CookieManager.getInstance()
            val origin = "https://$host"
            cookieManager.getCookie(origin)?.split(';')?.forEach { pair ->
                val name = pair.substringBefore('=').trim()
                if (name.isNotEmpty()) {
                    cookieManager.setCookie("$origin/", "$name=; Max-Age=0; Path=/")
                }
            }
            cookieManager.flush()
            android.webkit.WebStorage.getInstance().deleteOrigin(origin)
        }
        com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.site_data_cleared)
    }

    override fun offlineEntries() = offlineStore.load()

    override fun openOfflinePage(fileName: String) {
        val entry = offlineStore.load().firstOrNull { it.fileName == fileName }
        if (entry == null) {
            com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.offline_missing)
            return
        }
        val html = offlineStore.htmlFileFor(entry.id)
        if (html.exists() && html.length() > 0) {
            openOfflineHtml(entry, html)
            return
        }
        // 旧版本存的 .mhtml 在首次打开时惰性转换
        val source = offlineStore.fileFor(entry)
        if (!source.exists()) {
            com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.offline_missing)
            return
        }
        com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.offline_opening)
        CoroutineScope(Dispatchers.IO).launch {
            val converted = runCatching {
                MhtmlArchive.toHtml(source.readBytes(), maxInlineBytes = 16 * 1024 * 1024)
            }.getOrNull()
            if (converted == null) {
                scope.launch {
                    com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.offline_open_failed)
                }
                return@launch
            }
            runCatching { html.writeText(converted.html) }
            if (html.exists()) {
                offlineStore.replaceFile(entry, html.name, html.length())
                runCatching { source.delete() }
                scope.launch { openOfflineHtml(entry, html) }
            }
        }
    }

    private fun openOfflineHtml(entry: OfflinePageStore.Entry, file: File) {
        val tabId = openTab("file://${file.absolutePath}")
        updateTab(tabId) { it.copy(title = entry.title.ifBlank { entry.url }, url = entry.url) }
    }

    override fun deleteOfflineEntry(id: String) {
        offlineStore.load().firstOrNull { it.id == id }?.let { offlineStore.delete(it) }
    }

    override fun startElementPicker() {
        val view = activeView() ?: return
        val secret = com.ravenxud.allegro.js.BridgeAuth.current()
        view.evaluateJavascript(pickerScript(secret), null)
        com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.picker_pick_hint)
    }

    override fun onElementPicked(view: TabWebView, selector: String) {
        if (selector.isBlank()) return
        adBlock.addLocalCosmeticRule(selector)
        com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.picker_saved)
        view.reload()
    }

    private fun pickerScript(secret: String): String = """
        (function(){
          var SECRET = '$secret';
          if (window.__sbPicker) { window.__sbPicker.stop(); return; }
          if (!window.__sbHandlePicked && window.SimpleBrowserBridge) {
            window.__sbHandlePicked = function(sel){
              try { SimpleBrowserBridge.onElementPicked(SECRET, sel); } catch (e) {}
            };
          }
          var hover = null;
          var unsafe = /[\s\x00-\x1f]/;

          function esc(v){
            return String(v).replace(/[^a-zA-Z0-9_-]/g, function(c){ return '\\' + c; });
          }
          function classesOf(el){
            var raw = (el.className || '').toString().trim().split(/\s+/).filter(Boolean);
            var out = [];
            for (var i = 0; i < raw.length && out.length < 2; i++) {
              var c = raw[i];
              if (c.length > 36) continue;
              if (/\d{3,}/.test(c)) continue;                       // 带哈希/序号，不稳
              if (/^(active|hover|focus|show|shown|open|opened|selected|current|visible)$/i.test(c)) continue;
              if (unsafe.test(c)) continue;
              out.push(c);
            }
            return out;
          }
          function typeIndex(el){
            var n = 0;
            var p = el.parentElement;
            if (!p) return 1;
            for (var i = 0; i < p.children.length; i++) {
              if (p.children[i].tagName === el.tagName) n++;
              if (p.children[i] === el) return n;
            }
            return 1;
          }
          function build(el){
            if (!el || el.nodeType !== 1) return '';
            if (el.id && !/\d{4,}/.test(el.id) && !unsafe.test(el.id)) return '#' + esc(el.id);
            var parts = [];
            var cur = el;
            for (var depth = 0; cur && cur.nodeType === 1 && depth < 4; depth++) {
              var tag = cur.tagName.toLowerCase();
              if (tag === 'body' || tag === 'html') break;
              var cls = classesOf(cur);
              var piece = tag + cls.map(function(c){ return '.' + esc(c); }).join('');
              var parent = cur.parentElement;
              if (parent && !cur.id && parent.children.length > 1) {
                var same = 0;
                for (var i = 0; i < parent.children.length; i++) {
                  var sib = parent.children[i];
                  if (sib.tagName === cur.tagName && classesOf(sib).join('|') === cls.join('|')) same++;
                }
                if (same > 1) piece += ':nth-of-type(' + typeIndex(cur) + ')';
              }
              parts.unshift(piece);
              if (cls.length >= 1 && depth >= 1) break;             // 类名够特征就不再往上爬
              cur = parent;
            }
            return parts.join(' > ');
          }
          function clearHover(){
            if (hover && hover.style) hover.style.outline = '';
          }
          function onMove(e){
            var el = e.target;
            if (el === hover) return;
            clearHover();
            if (!el || el.nodeType !== 1) return;
            hover = el;
            el.style.outline = '2px solid #3D7EFF';
          }
          function onClick(e){
            e.preventDefault();
            e.stopPropagation();
            var selector = build(e.target);
            clearHover();
            stop();
            if (selector) window.__sbHandlePicked(selector);
          }
          function onKey(e){
            if (e.key === 'Escape') { clearHover(); stop(); }
          }
          function stop(){
            document.removeEventListener('mousemove', onMove, true);
            document.removeEventListener('click', onClick, true);
            document.removeEventListener('keydown', onKey, true);
            clearHover();
            hover = null;
            window.__sbPicker = null;
          }
          window.__sbPicker = { stop: stop };
          document.addEventListener('mousemove', onMove, true);
          document.addEventListener('click', onClick, true);
          document.addEventListener('keydown', onKey, true);
        })();
    """.trimIndent()

    override fun sharePage() {
        val tab = _state.value.activeTab ?: return
        share(tab.url)
    }

    private var pageTextCallback: ((String) -> Unit)? = null

    override fun onPageText(view: TabWebView, text: String) {
        val cb = pageTextCallback ?: return
        pageTextCallback = null
        cb(text)
    }

    override fun onReaderExtracted(view: TabWebView, json: String) {
        val cb = readerCallback ?: return
        readerCallback = null
        if (json.isBlank()) cb(null) else cb(ReaderExtractor.readerHtml(json))
    }

    override fun onLongPress(view: TabWebView, hit: WebView.HitTestResult) {
        val extra = hit.extra ?: return
        val kind = when (hit.type) {
            WebView.HitTestResult.IMAGE_TYPE,
            WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> MenuRequest.Kind.IMAGE
            else -> MenuRequest.Kind.LINK
        }
        val request = MenuRequest(
            tabId = view.tabId,
            url = extra,
            kind = kind,
            pageUrl = view.url.orEmpty(),
        )
        // 现场抓一张再弹；缓存会过期，长按菜单同样不能用旧图
        captureForSheet { _menu.value = request }
    }

    // ------------------------------------------------------------- 内部



    private val _sheetSnapshot = kotlinx.coroutines.flow.MutableStateFlow<Bitmap?>(null)
    override val sheetSnapshot: kotlinx.coroutines.flow.StateFlow<Bitmap?> = _sheetSnapshot

    override fun captureForSheet(onReady: ((Bitmap?) -> Unit)?) {
        // 注意：必须先于“把 WebView 置 GONE”调用，否则只能抓到空
        val activity = context as? android.app.Activity ?: return
        val decor = activity.window?.decorView ?: return
        // 不清空旧图：抓到后原子替换。清空会让滚动刷新时面板闪回纯色。
        if (decor.width <= 0 || decor.height <= 0) return
        val rect = android.graphics.Rect(0, 0, decor.width, decor.height)
        val seq = ++sheetCaptureSeq  // 0.94.0：latest 门控——只接受最新一次抓帧结果
        requestCopy(activity.window, rect) { bitmap ->
            // 0.94.0：模糊移出主线程——PixelCopy 回调在主线程，boxBlur 是大头
            val scrollY = activeView()?.scrollY ?: 0
            scope.launch(Dispatchers.Default) {
                val scaled = bitmap?.let { blurForSheet(it) }
                withContext(Dispatchers.Main) {
                    if (seq != sheetCaptureSeq) return@withContext  // 过期结果丢弃
                    _sheetSnapshot.value = scaled
                    capturedScrollY = scrollY
                    _sheetScrollDelta.value = 0
                    com.ravenxud.allegro.util.DiagLog.log(
                        "sheet-capture",
                        if (scaled == null) "null" else "${scaled.width}x${scaled.height}",
                    )
                    onReady?.invoke(scaled)
                }
            }
        }
    }

    override fun clearSheetSnapshot() {
        _sheetSnapshot.value = null
    }

    override fun captureForTabSwitcher(onReady: (Bitmap?, Bitmap?) -> Unit) {
        val activity = context as? android.app.Activity ?: return onReady(null, null)
        val window = activity.window ?: return onReady(null, null)
        val decor = window.decorView
        if (decor.width <= 0 || decor.height <= 0) return onReady(null, null)
        // 0.87.4：一次整窗 PixelCopy 同时产出清晰 full 与模糊 stub。
        // 替代原先"2–3 次整窗回读 + 主线程全屏 WebView.draw + 主线程模糊"，
        // 模糊与缩放在后台线程执行，主线程只发布最终图
        requestCopy(window, android.graphics.Rect(0, 0, decor.width, decor.height)) { bitmap ->
            if (bitmap == null) return@requestCopy onReady(null, null)
            ioScope.launch {
                // blurForSheet 会 recycle 入参原图 → full 必须先复制副本（后台线程，主线程零成本）
                // 1.14.6：**不再裁剪**——保持整窗截图（屏幕比例）。
                // 裁剪会让图片比例(0.72)与屏幕(0.45)不同，转场时 Crop 必须放大 1.6 倍填满
                // → 内容看起来变大、左右被裁（就是"拉伸感"的来源）。
                // 现在图片 = 屏幕比例，转场时等比缩放，内容永不变形；
                // 卡片窗口自己裁出中间部分（只裁剪、不拉伸）。
                val full = runCatching { bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
                val stub = runCatching { blurForSheet(bitmap) }.getOrNull()
                withContext(Dispatchers.Main) { onReady(stub, full) }
            }
        }
    }




    private fun requestCopy(
        window: android.view.Window,
        rect: android.graphics.Rect,
        onResult: (Bitmap?) -> Unit,
    ) {
        if (rect.width() <= 0 || rect.height() <= 0) return onResult(null)
        val bitmap = runCatching {
            Bitmap.createBitmap(rect.width(), rect.height(), Bitmap.Config.ARGB_8888)
        }.getOrNull() ?: return onResult(null)

        runCatching {
            android.view.PixelCopy.request(
                window,
                rect,
                bitmap,
                { result ->
                    if (result == android.view.PixelCopy.SUCCESS) {
                        onResult(bitmap)
                    } else {
                        android.util.Log.w(TAG, "PixelCopy failed: $result rect=$rect")
                        bitmap.recycle()
                        onResult(null)
                    }
                },
                android.os.Handler(android.os.Looper.getMainLooper()),
            )
        }.onFailure {
            android.util.Log.w(TAG, "PixelCopy threw", it)
            bitmap.recycle()
            onResult(null)
        }
    }

    /** 面板可见标志（UI 设置）：滚动时据此决定要不要刷新玻璃底图。 */
    private var sheetVisible = false
    private var lastSheetRefresh = 0L
    /** 最近一次抓图时网页的 scrollY：用于把"滚动位移"换算成玻璃平移量。 */
    private var capturedScrollY = 0
    /** 0.94.0：抓帧序号，主线程持有；旧结果丢弃 */
    private var sheetCaptureSeq = 0
    private val _sheetScrollDelta = kotlinx.coroutines.flow.MutableStateFlow(0)
    override val sheetScrollDelta: kotlinx.coroutines.flow.StateFlow<Int> = _sheetScrollDelta
    private val uiHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var idleCapture: Runnable? = null

    override fun setSheetVisible(visible: Boolean) {
        sheetVisible = visible
    }

    /** 当前页面缩放（百分比），新建 WebView 时套用。 */
    private var textZoomPercent = 100

    override fun applyTextZoom(percent: Int) {
        val pct = percent.coerceIn(80, 140)
        textZoomPercent = pct
        var applied = 0
        _state.value.tabs.forEach { tab ->
            val view = pool.peek(tab.id) ?: return@forEach
            view.settings.textZoom = pct
            applied++
        }
        // 当前可见视图单独再套一次：池里可能还没登记（首次打开时）
        val active = activeView()
        active?.settings?.textZoom = pct
        com.ravenxud.allegro.util.DiagLog.log(
            "text-zoom",
            "pct=$pct views=$applied active=${active != null}",
        )
    }

    private val _contentScrollY = MutableStateFlow(0)
    override val contentScrollY: StateFlow<Int> = _contentScrollY.asStateFlow()

    override fun onContentScrolled(view: TabWebView, scrollY: Int) {
        // 0.87.5：滚动始终记录（底栏磨砂滚动跟随用），不受面板可见性限制
        _contentScrollY.value = scrollY
        if (!sheetVisible) return
        // 1) 立刻用位移平移玻璃：零延迟跟手（不需要重新抓图）
        _sheetScrollDelta.value = (scrollY - capturedScrollY).coerceIn(-4000, 4000)

        // 2) 滚动停止 220ms 后校正一次（重抓 + 位移归零），避免边缘露出空白
        idleCapture?.let { uiHandler.removeCallbacks(it) }
        val task = Runnable { captureForSheet(null) }
        idleCapture = task
        uiHandler.postDelayed(task, 220)

        // 3) 长时间连续滚动时的兜底刷新
        refreshSheetIfVisible()
    }

    /** 节流刷新：面板打开且网页滚动时，最多每 200ms 重抓一次。 */
    private fun refreshSheetIfVisible() {
        if (!sheetVisible) return
        val now = System.currentTimeMillis()
        if (now - lastSheetRefresh < 200L) return
        lastSheetRefresh = now
        captureForSheet(null)
    }

    /**
     * 先降采样到宽 480，再做三次方框模糊。
     * 这样面板只需 drawBitmap，运行时零模糊成本，也不会把卡片撑高。
     */
    private fun blurForSheet(source: Bitmap): Bitmap? {
        val w = minOf(source.width, 480)
        if (w <= 0) return null
        val h = (source.height.toFloat() / source.width * w).toInt().coerceAtLeast(1)
        val small = runCatching { Bitmap.createScaledBitmap(source, w, h, true) }.getOrNull()
            ?: return null
        if (small !== source) source.recycle()
        val out = small.copy(Bitmap.Config.ARGB_8888, true) ?: return small
        if (out !== small) small.recycle()
        boxBlur(out, radius = 9, passes = 3)
        return out
    }

    private fun boxBlur(bitmap: Bitmap, radius: Int, passes: Int) {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 1 || h <= 1 || radius <= 0) return
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val temp = IntArray(w * h)
        repeat(passes) {
            blurPass(pixels, temp, w, h, radius, horizontal = true)
            blurPass(pixels, temp, w, h, radius, horizontal = false)
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun blurPass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val len = if (horizontal) w else h
        val lines = if (horizontal) h else w
        val window = r * 2 + 1
        for (line in 0 until lines) {
            var a = 0; var rr = 0; var gg = 0; var bb = 0
            for (i in -r..r) {
                val idx = i.coerceIn(0, len - 1)
                val c = if (horizontal) src[line * w + idx] else src[idx * w + line]
                a += (c ushr 24) and 0xFF; rr += (c ushr 16) and 0xFF
                gg += (c ushr 8) and 0xFF; bb += c and 0xFF
            }
            for (i in 0 until len) {
                val out = ((a / window) shl 24) or ((rr / window) shl 16) or
                    ((gg / window) shl 8) or (bb / window)
                if (horizontal) dst[line * w + i] = out else dst[i * w + line] = out
                val add = (i + r + 1).coerceAtMost(len - 1)
                val sub = (i - r).coerceAtLeast(0)
                val cAdd = if (horizontal) src[line * w + add] else src[add * w + line]
                val cSub = if (horizontal) src[line * w + sub] else src[sub * w + line]
                a += ((cAdd ushr 24) and 0xFF) - ((cSub ushr 24) and 0xFF)
                rr += ((cAdd ushr 16) and 0xFF) - ((cSub ushr 16) and 0xFF)
                gg += ((cAdd ushr 8) and 0xFF) - ((cSub ushr 8) and 0xFF)
                bb += (cAdd and 0xFF) - (cSub and 0xFF)
            }
        }
        System.arraycopy(dst, 0, src, 0, w * h)
    }

    private fun scaleDown(source: Bitmap): Bitmap? {
        val targetWidth = minOf(source.width, 720)
        if (targetWidth <= 0) return null
        val targetHeight = (source.height.toFloat() / source.width * targetWidth)
            .toInt().coerceAtLeast(1)
        val scaled = runCatching {
            Bitmap.createScaledBitmap(source, targetWidth, targetHeight, true)
        }.getOrNull()
        if (scaled !== source) source.recycle()
        return scaled
    }

    override fun notifyWhenDrawn(tabId: String, onDrawn: () -> Unit) {
        val view = pool.peek(tabId)
        if (view == null) { onDrawn(); return }
        var fired = false
        val fire = {
            if (!fired) {
                fired = true
                onDrawn()
            }
        }
        // 兜底：600ms 内没回调就放行（避免极端情况卡住）
        view.postDelayed({ fire() }, 600L)
        if (!view.isAttachedToWindow) {
            // 还没进视图树，等一帧再看
            view.post { view.postDelayed({ fire() }, 120L) }
            return
        }
        runCatching {
            view.postVisualStateCallback(
                android.os.SystemClock.uptimeMillis(),
                object : android.webkit.WebView.VisualStateCallback() {
                    override fun onComplete(requestId: Long) {
                        view.post { fire() }
                    }
                },
            )
        }.onFailure { fire() }
    }

    override fun refreshPreview() {
        capturePreview(_state.value.activeTabId)
    }

    /**
     * 1.20.5：同步从内存 LRU 补齐预览（面板显示前调用）。
     * `refreshPreviews()` 有 delay(250)，面板会先显示空卡片再补图 → 闪白。
     */
    /** 1.21.1：首页预渲染图（用于"新建标签页"扩散动画，跨页面复用）。 */
    private var homeShot: android.graphics.Bitmap? = null

    override fun rememberHomePreview(bmp: android.graphics.Bitmap) {
        // 1.28.0 性能（H2）：**降采样后再存**。
        //
        // 原来直接 copy 整屏 Bitmap：1080×2400 ARGB_8888 ≈ **9.9MB 常驻**，
        // 而它只用于"新建标签页"的扩散动画——目标区域最大也就卡片宽度，
        // 完全不需要整屏分辨率。
        //
        // 现在缩到 720 宽（≈ 720×1600 ≈ 2.7MB），并转 RGB_565（≈ 1.4MB），
        // 视觉上扩散动画本来就是放大+模糊，无肉眼差异。
        homeShot = runCatching {
            val maxW = 720
            val scaled = if (bmp.width > maxW) {
                val h = (bmp.height * (maxW.toFloat() / bmp.width)).toInt().coerceAtLeast(1)
                android.graphics.Bitmap.createScaledBitmap(bmp, maxW, h, true)
            } else {
                bmp
            }
            scaled.copy(android.graphics.Bitmap.Config.RGB_565, false)
        }.getOrNull()
    }

    override fun homePreview(): android.graphics.Bitmap? = homeShot

    override fun primePreviewsSync() {
        _state.value.tabs.filter { it.preview == null }.forEach { tab ->
            // 先查内存 LRU，再查磁盘（同步读，WebP 480px 很快）。
            // 2.0.3：之前只查内存，导致 LRU 淘汰后的旧标签在 open-switcher 时
            // 无法回填，随后被 fillMissingPreviews 用当前页白图覆盖。
            val bmp = previewCache.get(tab.id) ?: runCatching {
                val f = java.io.File(context.filesDir, "previews/${tab.id}.webp")
                if (f.exists()) android.graphics.BitmapFactory.decodeFile(f.absolutePath) else null
            }.getOrNull()?.let { decoded ->
                previewCache.put(tab.id, decoded, persist = false)
            }
            if (bmp != null) updateTab(tab.id) { it.copy(preview = bmp) }
        }
    }

    /**
     * 1.20.5 / 2.0.3：用当前页整窗图兜底**空白标签**（about:blank / 新建页）。
     *
     * 之前会兜底所有缺图标签——这导致“打开新网页后，之前标签页全部变白”：
     * 新页面（尤其 about:blank）的截图是白的，旧标签的内存预览被 LRU 淘汰后，
     * primePreviewsSync 只查内存没查磁盘，fillMissingPreviews 就把这张白图
     * 填给了所有旧标签。
     *
     * 修复：只给真正的空白页（无 url 或 about:blank）填兜底。
     * 有真实 URL 但缺预览的旧标签留给 refreshPreviews() 异步从磁盘/重抓恢复，
     * 显示占位符比显示错误的白截图好得多。
     */
    override fun fillMissingPreviews(fallback: android.graphics.Bitmap) {
        val missing = _state.value.tabs.filter { tab ->
            tab.preview == null && (tab.url.isBlank() || tab.url == "about:blank")
        }
        if (missing.isEmpty()) return
        val maxW = 480
        val shared = runCatching {
            if (fallback.width > maxW) {
                val h = (fallback.height * (maxW.toFloat() / fallback.width)).toInt().coerceAtLeast(1)
                android.graphics.Bitmap.createScaledBitmap(fallback, maxW, h, true)
            } else {
                fallback.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
            }
        }.getOrNull() ?: return
        val shared565 = previewCache.toMemoryBitmapPublic(shared)
        missing.forEach { tab ->
            previewCache.put(tab.id, shared565, persist = false)
            updateTab(tab.id) { it.copy(preview = shared565) }
        }
    }

    override fun refreshPreviews() {
        val tabs = _state.value.tabs
        val activeId = _state.value.activeTabId
        val queue = tabs.filter { it.id == activeId || it.preview == null }.map { it.id }
        if (queue.isEmpty()) return
        scope.launch {
            // 0.85.3：先磁盘回填（不抓屏、不占主线程），重启后面板不再全空。
            // 只补 preview==null 的；活动标签内容可能已变，跳过回填、走抓屏。
            queue.filter { it != activeId }.forEach { id ->
                if (_state.value.tabs.firstOrNull { it.id == id }?.preview != null) return@forEach
                val disk = previewCache.loadFromDisk(id)
                if (disk != null) updateTab(id) { it.copy(preview = disk) }
            }
            // 0.95.0 P0-1：抓屏延后到面板动画稳定后（250ms），不与转场抢主线程
            kotlinx.coroutines.delay(250)
            val need = _state.value.tabs.filter {
                (it.id == activeId || it.preview == null) && pool.peek(it.id) != null
            }.map { it.id }
            need.take(3).forEachIndexed { index, id ->
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                    { runCatching { capturePreview(id) } },
                    16L * index,
                )
            }
        }
    }

    private fun capturePreview(tabId: String?) {
        val id = tabId ?: return
        val view = pool.peek(id) ?: return
        val vw = if (view.width > 0) view.width else view.measuredWidth
        val vh = if (view.height > 0) view.height else view.measuredHeight
        if (vw <= 0 || vh <= 0) return
        val bitmap = runCatching {
            val targetWidth = 360
            val targetHeight = (vh.toFloat() / vw * targetWidth)
                .toInt().coerceIn(1, 720)
            val bmp = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            val scale = targetWidth.toFloat() / vw
            canvas.scale(scale, scale)
            view.draw(canvas)
            bmp
        }.getOrNull() ?: return
        // 写入统一走 LRU 缓存：上限 8 张，超出回收最久未用的，防止标签多的时候位图常驻内存
        // 写入统一走两级缓存：内存 LRU 8 张 + 磁盘 WebP（隐身标签不持久化）
        val incognito = _state.value.tabs.firstOrNull { it.id == id }?.incognito == true
        // 1.28.1：用 put 返回的 565 对象写回 state，避免原 ARGB 图继续被持有
        val stored = previewCache.put(id, bitmap, persist = !incognito)
        updateTab(id) { it.copy(preview = stored) }
    }

    private fun marshall(bundle: Bundle): ByteArray? = runCatching {
        val parcel = Parcel.obtain()
        try {
            bundle.writeToParcel(parcel, 0)
            parcel.marshall()
        } finally {
            parcel.recycle()
        }
    }.getOrNull()

    private fun unmarshall(bytes: ByteArray): Bundle? = runCatching {
        val parcel = Parcel.obtain()
        try {
            parcel.unmarshall(bytes, 0, bytes.size)
            parcel.setDataPosition(0)
            Bundle.CREATOR.createFromParcel(parcel)
        } finally {
            parcel.recycle()
        }
    }.getOrNull()

    private fun updateTab(tabId: String, block: (TabState) -> TabState) {
        _state.update { s ->
            s.copy(tabs = s.tabs.map { if (it.id == tabId) block(it) else it })
        }
    }

    /**
     * 兜底：页面加载完成后 2.5 秒内若没收到任何滚动上报，
     * 说明无法判定该页面的滚动位置（虚拟滚动 / 脚本手势），直接禁用下拉刷新。
     */
    private fun scheduleScrollFallback(view: TabWebView) {
        val tabId = view.tabId
        scrollReported.remove(tabId)
        scope.launch {
            kotlinx.coroutines.delay(2500)
            if (tabId !in scrollReported) {
                pullAllowedMap[tabId] = false
                atTopMap[tabId] = false
            }
        }
    }

    private fun injectCosmetic(view: TabWebView, url: String) {
        if (!adBlock.enabled.value) return
        if (siteSettings.forHost(FilterEngine.hostOf(url))?.javaScript == false) return
        val selectors = adBlock.engine.value.cosmeticSelectors(url)
        if (selectors.isEmpty()) return
        view.evaluateJavascript(CosmeticInjector.script(selectors), null)
    }

    /**
     * 1.22.0 修 M3：清理无痕会话数据（Cookie + WebStorage + HTTP cache）。
     *
     * 注意：Android WebView 没有可靠的逐标签隔离 API，这三个都是进程级共享，
     * 清理会同时影响普通标签。真正的物理隔离需要独立进程 + 独立 data directory。
     */
    private fun clearIncognitoSessionData() {
        runCatching {
            android.webkit.CookieManager.getInstance().apply {
                removeAllCookies(null)
                flush()
            }
            android.webkit.WebStorage.getInstance().deleteAllData()
            android.webkit.WebViewDatabase.getInstance(context).clearHttpAuthUsernamePassword()
        }
    }

    /** 1.22.0-P0：判断标签是否隐身（多个泄漏点共用）。 */
    private fun isIncognito(tabId: String): Boolean =
        _state.value.tabs.firstOrNull { it.id == tabId }?.incognito == true

    private fun recordHistory(tabId: String, url: String) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return
        // 隐身标签不留下痕迹
        if (_state.value.tabs.firstOrNull { it.id == tabId }?.incognito == true) return
        val title = _state.value.tabs.firstOrNull { it.id == tabId }?.title.orEmpty()
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { historyRepository.record(url, title) }
        }
    }

    private fun persistClosedTab(entity: ClosedTabEntity) {
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { tabsRepository.addClosedTab(entity) }
        }
    }

    private fun Bitmap.toPngBytes(): ByteArray = ByteArrayOutputStream().use { out ->
        compress(Bitmap.CompressFormat.PNG, 100, out)
        out.toByteArray()
    }
}
