package com.ravenxud.allegro.ui
import com.ravenxud.allegro.ui.theme.Dimens
import com.ravenxud.allegro.ui.theme.IconSize
import com.ravenxud.allegro.ui.theme.Spacing
import com.ravenxud.allegro.ui.theme.Shapes
import com.ravenxud.allegro.ui.theme.TypeScale
import com.ravenxud.allegro.ui.motion.capsuleProgressRing
import com.ravenxud.allegro.ui.nav.BrowserNavHost
import com.ravenxud.allegro.ui.nav.SecondaryRoute
import com.ravenxud.allegro.ui.nav.currentSecondary
import com.ravenxud.allegro.ui.nav.popSecondary
import com.ravenxud.allegro.ui.nav.pushSecondary
import com.ravenxud.allegro.ui.nav.rememberBrowserStack

import com.ravenxud.allegro.ui.theme.AllegroIcons
import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.State
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.core.spring
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.ravenxud.allegro.R
import com.ravenxud.allegro.ai.AI_HISTORY_LIMIT
import com.ravenxud.allegro.ai.historySiteSummary
import com.ravenxud.allegro.di.ServiceLocator
import com.ravenxud.allegro.ui.components.AiSummaryRequest
import com.ravenxud.allegro.ui.components.AiSummarySheet
import kotlinx.coroutines.suspendCancellableCoroutine
import com.ravenxud.allegro.browser.BrowserController
import com.ravenxud.allegro.browser.MenuRequest
import com.ravenxud.allegro.browser.UrlParser
import com.ravenxud.allegro.update.UpdateRepository
import com.ravenxud.allegro.data.SettingsRepository
import com.ravenxud.allegro.data.model.SearchEngines
import com.ravenxud.allegro.data.model.ThemeMode
import com.ravenxud.allegro.data.repo.BookmarkRepository
import com.ravenxud.allegro.data.repo.DownloadRepository
import com.ravenxud.allegro.download.DownloadCenter
import com.ravenxud.allegro.data.repo.HistoryRepository
import com.ravenxud.allegro.ui.screens.BookmarksScreen
import com.ravenxud.allegro.ui.screens.DownloadsScreen
import com.ravenxud.allegro.ui.screens.HistoryScreen
import com.ravenxud.allegro.ui.screens.OfflinePagesScreen
import com.ravenxud.allegro.ui.screens.SiteRulesIo
import com.ravenxud.allegro.ui.screens.AboutScreen
import com.ravenxud.allegro.ui.screens.ShaderSmokeScreen
import com.ravenxud.allegro.ui.screens.TabGroupsScreen
import com.ravenxud.allegro.ui.screens.SiteRulesScreen
import com.ravenxud.allegro.ui.screens.SiteSettingsScreen
import com.ravenxud.allegro.ui.screens.WebDavScreen
import com.ravenxud.allegro.ui.screens.ReaderScreen
import com.ravenxud.allegro.ui.screens.SettingsScreen
import com.ravenxud.allegro.ui.screens.UserScriptsScreen
import com.kyant.backdrop.backdrops.layerBackdrop
import com.ravenxud.allegro.ui.theme.Motion
import com.ravenxud.allegro.ui.theme.resolveDark
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.Forward
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.icon.extended.Paste
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 主界面。要点：
 * 1. 任何 Compose 覆盖层打开时都把 WebView 宿主设为 GONE —— AndroidView 是真实 View，
 *    绘制层级高于 Compose 画布，不隐藏的话菜单会被网页盖住（表现为"点了没反应"）。
 * 2. 覆盖层用 MutableTransitionState 跟踪进出动画，避免退场时 WebView 突然出现。
 */
@Composable
fun BrowserScreen(
    controller: BrowserController,
    settings: SettingsRepository,
    elementHiding: com.ravenxud.allegro.data.ElementHidingStore,
    update: UpdateRepository,
    bookmarks: BookmarkRepository,
    history: HistoryRepository,
    downloads: DownloadRepository,
    downloadCenter: DownloadCenter,
    themeMode: ThemeMode,
    onCycleTheme: () -> Unit,
    backProgress: Float = 0f,
) {
    val state by controller.state.collectAsState()
    val menu by controller.menuRequest.collectAsState()
    val tab = state.activeTab
    val dark = themeMode.resolveDark()
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    // 配置变化时 context 里的 resources 可能是旧的，用 Compose 的 LocalResources 才符合 lint 要求
    val resources = androidx.compose.ui.platform.LocalResources.current
    val lowRam = remember {
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice
    }
    val scope = rememberCoroutineScope()
    val layout = rememberLayoutWidth()
    val railWidth = if (layout.isLarge) layout.panelWidthDp else 0

    var field by remember { mutableStateOf(TextFieldValue("")) }
    var focused by remember { mutableStateOf(false) }
    var showTabs by remember { mutableStateOf(false) }

    // 1.19.7：新建标签时**新页面淡入**——掩盖"直接切换"可能带来的首帧卡顿。
    var contentAlpha by remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    var contentFadeKey by remember { androidx.compose.runtime.mutableIntStateOf(0) }

    // 1.21.1：预渲染的"新标签页"图（State，变化时会重组到 TabSwitcherOverlay）
    var homeShotBmp by remember {
        androidx.compose.runtime.mutableStateOf<android.graphics.Bitmap?>(null)
    }

    // 1.20.3：**新建标签时跳过 HomeScreen 的入场动效**。
    //
    // 闪屏真根因：新标签是 about:blank → isHome false→true →
    // AnimatedVisibility 播 fadeIn(约300ms)，而面板在 WebView 白底绘制完成
    // （很快）后就卸载了，此时首页还在淡入开头（alpha≈0）→ **纯白一屏**。
    // 置 true 后 enter 用 EnterTransition.None，首页直接完整出现。
    var skipHomeEnter by remember { androidx.compose.runtime.mutableStateOf(false) }

    LaunchedEffect(contentFadeKey) {
        if (contentFadeKey > 0) {
            androidx.compose.animation.core.animate(
                initialValue = contentAlpha,
                targetValue = 1f,
                animationSpec = androidx.compose.animation.core.tween(
                    240,
                    easing = androidx.compose.animation.core.LinearOutSlowInEasing,
                ),
            ) { v, _ -> contentAlpha = v }
        }
    }
    var tabsMounted by remember { mutableStateOf(false) }
    // 最近关闭：打开标签面板时读取一次
    // C6：页内提示（替代系统 Toast）
    var pageToast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(pageToast) {
        if (pageToast != null) {
            kotlinx.coroutines.delay(2000)
            pageToast = null
        }
    }

    var recentClosed by remember {
        mutableStateOf<List<com.ravenxud.allegro.data.entity.ClosedTabEntity>>(emptyList())
    }
    var tabsStub by remember { mutableStateOf<Bitmap?>(null) }
    var tabsThumb by remember { mutableStateOf<Bitmap?>(null) }
    // 0.86.3：面板转场用全分辨率快照（替代活 WebView，修按钮被拦截）
    var tabsFullShot by remember { mutableStateOf<Bitmap?>(null) }
    var tabsFullShotTabId by remember { mutableStateOf<String?>(null) }
    // 0.86.8：抓取序号——PixelCopy 异步回调只接受最新一次的结果，旧回调自动作废
    val shotSeq = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var showWebShot by remember { mutableStateOf(false) }
    var showAppMenu by remember { mutableStateOf(false) }
    var aiSummaryRequest by remember { mutableStateOf<AiSummaryRequest?>(null) }

    // 3.1：划词工具
    val textSelection by controller.textSelection.collectAsState()
    var selectionActionRequest by remember { mutableStateOf<com.ravenxud.allegro.ui.components.SelectionAction?>(null) }
    var selectionText by remember { mutableStateOf("") }
    var showAiChat by remember { mutableStateOf(false) }
    val aiConversation = com.ravenxud.allegro.di.ServiceLocator.aiConversation
    // 新页面/切标签时清除旧选区
    LaunchedEffect(state.activeTabId, state.activeTab?.url) {
        selectionActionRequest = null
        selectionText = ""
    }
    // 1.28.0 性能（H3）：**面板显示后再补非活动标签的预览**。
    // 延后到转场动画基本收束之后，避免 WebView.draw 与动画抢主线程。
    androidx.compose.runtime.LaunchedEffect(showTabs) {
        if (!showTabs) return@LaunchedEffect
        kotlinx.coroutines.delay(420)
        controller.refreshPreviews()
    }

    // 1.22.0-P1：页内查找状态
    var findOpen by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var findActive by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var findTotal by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var findPending by remember { mutableStateOf(false) }

    // 1.22.0-P1：截图预览
    var captureShot by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    // 1.22.0-P1：**listener 的 key 必须含 activeTabId**。
    // setFindResultListener 只对当前 activeView 生效；切标签后新 WebView 没 listener，
    // 计数会永久卡在旧值。
    androidx.compose.runtime.DisposableEffect(controller, state.activeTabId) {
        controller.setFindResultListener { active, total ->
            findActive = active
            findTotal = total
            findPending = false
        }
        onDispose { controller.setFindResultListener(null) }
    }

    // 1.22.0 修 S12：**切标签时查找栏重置**（否则计数是旧标签的，且高亮已失效）
    androidx.compose.runtime.LaunchedEffect(state.activeTabId) {
        if (findOpen) {
            findQuery = ""
            findTotal = 0
            findActive = 0
            findPending = false
            controller.clearFind()
        }
    }

    // 输入去抖（180ms）：直接 findAllAsync 每个字符都打一次太频繁
    androidx.compose.runtime.LaunchedEffect(findQuery, findOpen) {
        if (!findOpen) return@LaunchedEffect
        if (findQuery.isBlank()) {
            controller.clearFind()
            findTotal = 0
            findActive = 0
            findPending = false
            return@LaunchedEffect
        }
        findPending = true
        kotlinx.coroutines.delay(180)
        controller.findInPage(findQuery)
    }

    // 2b2：**栈是唯一事实源**。screen 由栈顶派生，不再单独持有可写状态。
    // 这条规则来自两次回归（0.68.0 闪退、0.68.2 顶栏透明占位）：
    // 只要存在两个可独立写入的状态，就一定会有一条路径漏同步。
    val navStack = rememberBrowserStack()
    val screen: SecondaryScreen = navStack.currentSecondary() ?: SecondaryScreen.BROWSER

    /** 进二级页：push（返回回上一页）。 */
    fun pushSecondary(screen: SecondaryScreen) {
        com.ravenxud.allegro.util.PerfTrace.scene("open-secondary")
        if (screen != SecondaryScreen.BROWSER) {
            // 0.98.1：场景化打点——记录推入时刻，供二级页首帧对比算耗时
            com.ravenxud.allegro.util.DiagLog.log(
                "nav-push",
                "$screen at=${android.os.SystemClock.uptimeMillis()}",
            )
            navStack.pushSecondary(screen)
        }
    }

    /** 返回一层；栈里只剩 Root 时什么也不做（由 Activity 处理退出）。 */
    val backOnce: () -> Unit = { navStack.popSecondary() }

    /** 回到浏览器主界面：清掉所有二级页。 */
    fun backToBrowser() {
        while (navStack.popSecondary()) { }
    }
    var lastMenu by remember { mutableStateOf<MenuRequest?>(null) }
    var moveTabId by remember { mutableStateOf<String?>(null) }
    // 网页可见时，菜单的玻璃底来自一张 PixelCopy 快照（WebView 抓不到实时内容）
    // 注意：必须在面板打开前抓，否则 WebView 已 GONE，只能抓到空
    val sheetSnapshot by controller.sheetSnapshot.collectAsState()

    // 首页是纯 Compose，可以被真正捕获并模糊；网页是 WebView，抓不到 → 只在首页给菜单玻璃
    val homeSurface = MiuixTheme.colorScheme.surface
    val homeLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val homeBackdrop = com.kyant.backdrop.backdrops.rememberLayerBackdrop(homeLayer) {
        drawRect(homeSurface)
        drawContent()
    }
    var readerHtml by remember { mutableStateOf<String?>(null) }
    var readerTitle by remember { mutableStateOf("") }
    val readAloud = remember { com.ravenxud.allegro.reader.ReadAloudController(context) }
    var lastScreen by remember { mutableStateOf(SecondaryScreen.BROWSER) }
    LaunchedEffect(screen) { if (screen != SecondaryScreen.BROWSER) lastScreen = screen }
    LaunchedEffect(menu) { if (menu != null) lastMenu = menu }

    // 关闭时清掉快照，避免下次误用旧画面
    LaunchedEffect(showAppMenu, menu) {
        if (!showAppMenu && menu == null) controller.clearSheetSnapshot()
    }

    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/html"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                // 1.28.1 性能（M9）：**序列化 + 写文件本来在主线程**。
                // `BookmarksHtml.export` 要遍历全部书签拼字符串，`write` 是 SAF 文件 IO，
                // 书签多时能卡出明显掉帧。现在整段挪到 IO，只回主线程弹提示。
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val folders = bookmarks.folders()
                        val all = bookmarks.all()
                        val html = com.ravenxud.allegro.data.model.BookmarksHtml.export(folders, all)
                        context.contentResolver.openOutputStream(uri)?.use { it.write(html.toByteArray()) }
                        true
                    }.getOrDefault(false)
                }
                Toast.makeText(
                    context,
                    if (ok) resources.getString(R.string.bookmark_export_done, uri.lastPathSegment ?: "bookmarks.html")
                    else resources.getString(R.string.bookmark_export_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                // 1.28.1 性能（M9）：读文件 + 解析 HTML 都在主线程 → 挪到 IO
                val parsed = withContext(Dispatchers.IO) {
                    runCatching {
                        val text = context.contentResolver.openInputStream(uri)
                            ?.bufferedReader()?.use { it.readText() }
                        text?.let { com.ravenxud.allegro.data.model.BookmarksHtml.parse(it) }
                    }.getOrNull()
                }
                if (parsed == null) {
                    com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.bookmark_import_failed)
                } else {
                    bookmarks.importAll(parsed.folders, parsed.bookmarks)
                    Toast.makeText(
                        context,
                        resources.getString(R.string.bookmark_import_done, parsed.bookmarks.size),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    val rulesImportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                // 1.28.1 性能（M9）：读文件 + 解析 JSON + 写站点设置全在 IO
                val count = withContext(Dispatchers.IO) {
                    runCatching {
                        val text = context.contentResolver.openInputStream(uri)
                            ?.bufferedReader()?.use { it.readText() }
                        text?.let {
                            SiteRulesIo.importText(
                                it,
                                com.ravenxud.allegro.di.ServiceLocator.siteSettingsRepository,
                            )
                        }
                    }.getOrNull()
                }
                val message = if (count == null) {
                    resources.getString(R.string.rules_import_failed)
                } else {
                    resources.getString(R.string.rules_import_done, count)
                }
                com.ravenxud.allegro.ui.components.AllegroToast.show(message)
            }
        }
    }

    val engineId by settings.searchEngineId.collectAsState()
    val searchEngine = remember(engineId) {
        SearchEngines.builtIn.firstOrNull { it.id == engineId } ?: SearchEngines.default
    }

    val appMenuState = remember { MutableTransitionState(false) }
    appMenuState.targetState = showAppMenu
    // 0.99.2：菜单项跳页时**瞬时退场**（取消下滑动画，由二级页转场接管视觉）
    var appMenuInstantDismiss by remember { mutableStateOf(false) }
    LaunchedEffect(showAppMenu) {
        // 重新打开时复位
        if (showAppMenu) appMenuInstantDismiss = false
    }
    val contextMenuState = remember { MutableTransitionState(false) }
    contextMenuState.targetState = menu != null

    val isHome = tab == null || tab.url == "about:blank"
    val secondaryVisible = screen != SecondaryScreen.BROWSER
    val secondaryState = remember { MutableTransitionState(false) }
    secondaryState.targetState = secondaryVisible
    // A1/A2：二级页进度（0→1）。只在 graphicsLayer / drawBehind 里读，不参与组合期计算
    val secondaryTransition = updateTransition(secondaryVisible, label = "secondary")
    val secondaryProgress: State<Float> = secondaryTransition.animateFloat(
        transitionSpec = {
            spring(dampingRatio = 0.9f, stiffness = 320f, visibilityThreshold = 0.001f)
        },
        label = "secondaryProgress",
    ) { if (it) 1f else 0f }
    // 顶/底栏不再直接移除（会造成布局瞬间跳动），改为淡出 + 轻微位移。
    //
    // 1.6.0 性能修复：**不要用 `by` 委托**。`by` 会在这一行就读取状态，
    // 于是 chromeAlpha 每帧变化都会**重组整个 BrowserScreen 根**
    // （1200 行、含 WebView/底栏/全部覆盖层）——这是"动画生硬又卡"的主因。
    // 改成 State 后，只在 graphicsLayer / 协程里读 `.value`，状态变化只触发**重绘**，不重组。
    // 1.11.2：Dock 尺寸只记一次，用于诊断"搜索框上下间距不一致"
    var dockLogged = false
    var rowLogged = false
    var pillLogged = false
    val chromeAlpha = animateFloatAsState(
        targetValue = if (secondaryVisible) 0f else 1f,
        animationSpec = Motion.color(),
        label = "chromeAlpha",
    )

    val showHomeBookmarks by settings.homeBookmarksEnabled.collectAsState()
    // 3.0：元素隐藏规则数（首页卡片用）
    val hidingRules by elementHiding.rules.collectAsState()
    val hidingRuleCount = hidingRules.values.sumOf { it.size }
    val homeWallpaper by settings.wallpaperUri.collectAsState()
    val homeWallpaperSource by settings.wallpaperSource.collectAsState()

    // 1.13.1：**用自研弹簧引擎驱动标签页转场**（照抄 Luna 的 xm8.java）。
    //
    // 原来用 `updateTransition` + `animateFloat`——Compose 的 spring 是黑盒，
    // 收束时间由它决定，且收束时进度不是精确的 1.0（靠"视觉阈值"截断）。
    //
    // 现在：
    //   - 转场开始时启动协程，用 PhysicalSpring.valueAt() 逐帧更新
    //   - 收束时**精确为 1.0**（归一化保证）
    //   - 速率完全可控（知道第 100ms 时缩放多少）
    val reduceMotion = com.ravenxud.allegro.ui.theme.Motion.reduceMotion(context)
    val tabsSpring = androidx.compose.runtime.remember {
        com.ravenxud.allegro.ui.motion.PhysicalSpring(
            // 1.19.0：**更跟手**——刚度 320 → 520（收束 530ms → 约 430ms），
            // 仍是临界阻尼（不弹跳），但起手更快、跟手感更强。
            com.ravenxud.allegro.ui.motion.SpringSpec(dampingRatio = 1f, stiffness = 520f),
        )
    }
    val tabsProgress = androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    // 1.13.3：**转场锁** —— 动画播放期间禁止再次操作标签页。
    //
    // 症状：快速连点两张卡片 → 连续切两个标签，抓帧与状态更新交错 → 卡片重复/错配。
    // 原因：onSelect 直接调 selectTab + 关面板，没有任何防重入。
    // 修法：转场期间（progress 不在 0/1 端点）锁住所有标签页操作。
    val tabsBusy = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    fun tabsTransitioning(): Boolean = tabsBusy.value

    // 转场驱动：showTabs 变化时重启弹簧动画。
    //
    // 1.14.9（审查修复）：
    //   1) 不再用 `tabsScope.launch` + 普通 `var tabsJob` —— 那个 var 每次重组都会重置成 null，
    //      `cancel()` 实际无效；而且绕过 LaunchedEffect 的自动取消。
    //      现在直接用 LaunchedEffect 自己的协程作用域（key 变化/离开组合时自动取消）。
    //   2) `tabsBusy` 用 try/finally 归零 —— 原来只在"正常收束"分支解锁，
    //      协程被取消时锁永远是 true → **卡片点击永久失效**。
    androidx.compose.runtime.LaunchedEffect(showTabs) {
        if (reduceMotion) {
            tabsProgress.floatValue = if (showTabs) 1f else 0f
            tabsBusy.value = false
            return@LaunchedEffect
        }
        val startValue = tabsProgress.floatValue
        val targetValue = if (showTabs) 1f else 0f
        tabsBusy.value = true
        try {
            val startTime = android.os.SystemClock.uptimeMillis()
            while (true) {
                val elapsed = (android.os.SystemClock.uptimeMillis() - startTime).toFloat()
                val progress = tabsSpring.valueAt(elapsed)
                tabsProgress.floatValue = startValue + (targetValue - startValue) * progress
                if (tabsSpring.isSettled(elapsed)) {
                    tabsProgress.floatValue = targetValue   // 精确到位
                    break
                }
                androidx.compose.runtime.withFrameNanos { }
            }
        } finally {
            // 无论正常结束还是被取消，都要解锁，否则点击永久失效
            tabsBusy.value = false
        }
    }

    // 单变量实验（0.37.2）：菜单打开时**不再隐藏 WebView**。
    // 之前的 GONE 会让"透出网页 / 模糊网页"在物理上不可能成立。
    // 标签面板 / 菜单都不再隐藏 WebView：面板有自己的背景与飞行缩略，隐藏只会白闪
    // 二级页也不隐藏 WebView：二级页自身不透明，隐藏只会让背景动画"硬切"
    // 1.12.3：**覆盖层范围回到 isHome**。
    // 1.12.2 把范围扩大到标签页/菜单/二级页，导致 `view.isEnabled = false` 立即生效，
    // 而 `LAYER_TYPE_HARDWARE` 在某些机型上不保留内容 → 转场时网页直接消失。
    // 现在只保留"暂停定时器/音频"（无害），不改层类型、不禁用输入。
    // 1.13.5：恢复为 isHome——1.13.2 把范围扩大到标签页/菜单/二级页，
    // 导致抓帧逻辑里 `if (overlayActive) return` 把转场抓帧也跳过了 → 面板打不开。
    val overlayActive = isHome

    // 1.20.3：首页稳定显示 600ms 后恢复常规入场动画
    LaunchedEffect(isHome, skipHomeEnter) {
        if (isHome && skipHomeEnter) {
            kotlinx.coroutines.delay(600)
            skipHomeEnter = false
        }
    }

    // 面板可见时，网页滚动会节流重抓玻璃底图（否则模糊不跟随滚动）
    LaunchedEffect(showTabs) {
        if (showTabs) {
            recentClosed = runCatching { controller.recentClosed(10) }
                .getOrDefault(emptyList())
                .filter { it.url != "about:blank" }
                .take(5)
        }
    }

    // 启动时把已保存的缩放套到所有 WebView
    LaunchedEffect(Unit) {
        controller.applyTextZoom(settings.textZoom.value)
    }

    LaunchedEffect(showAppMenu, menu != null) {
        controller.setSheetVisible(showAppMenu || menu != null)
    }

    BackHandler(enabled = screen != SecondaryScreen.BROWSER) { backOnce() }
    BackHandler(enabled = menu != null) { controller.dismissMenu() }
    BackHandler(enabled = showTabs) { showTabs = false }
    BackHandler(enabled = showAppMenu) { showAppMenu = false }

    LaunchedEffect(tab?.url, focused) {
        if (!focused) {
            // 新标签页是真正的空白页，不要把 about:blank 显示给用户
            val url = tab?.url.orEmpty().takeIf { it.isNotBlank() && it != BLANK_PAGE }.orEmpty()
            if (field.text != url) field = TextFieldValue(url, TextRange(url.length))
        }
    }

    fun submit() {
        controller.load(UrlParser.toUrl(field.text, searchEngine.queryUrl))
        focused = false
        focusManager.clearFocus()
    }

    Box(Modifier.fillMaxSize()) {
    // 大屏：常驻标签侧栏，取代手机上的标签面板
    if (layout.isLarge) {
        TabsRail(
            state = state,
            widthDp = railWidth,
            onSelect = { controller.selectTab(it) },
            onClose = { controller.closeTab(it) },
            onNew = { controller.openTab("about:blank") },
            onNavigate = { pushSecondary(it) },
            onToggleGroup = { id, collapsed ->
                scope.launch { controller.setTabGroupCollapsed(id, collapsed) }
            },
        )
    }


    val html = readerHtml
    if (html != null) {
        ReaderScreen(
            html = html,
            title = readerTitle,
            onBack = { readerHtml = null },
            onSpeak = {
                controller.readPageText { text -> readAloud.speak(text) }
            },
            onStopSpeak = { readAloud.stop() },
        )
        return
    }



            // C6 宿主：整页浮层，必须在根 Box 内、且不在任何 Column 里

            // 2b1：二级页渲染提取为局部函数（捕获所需状态，逻辑未改），供 NavDisplay 调用
            @Composable
            fun RenderSecondary(routeScreen: SecondaryScreen) {
                val back: () -> Unit = { backOnce() }
                val openAndBack: (String) -> Unit = {
                    while (navStack.popSecondary()) { }
                    controller.openTab(it)
                }
                when (routeScreen) {
                    SecondaryScreen.BOOKMARKS -> BookmarksScreen(
                        repository = bookmarks,
                        onOpen = openAndBack,
                        onBack = back,
                        onExport = { exportLauncher.launch("bookmarks.html") },
                        onImport = { importLauncher.launch(arrayOf("text/html", "text/plain", "*/*")) },
                    )
                    SecondaryScreen.HISTORY -> HistoryScreen(
                        repository = history,
                        onOpen = openAndBack,
                        onBack = back,
                        onAiSummary = {
                            // 1.32.0：历史总结先显示发送范围，用户确认后才请求
                            val ai = com.ravenxud.allegro.di.ServiceLocator.aiService
                            if (!ai.isConfigured) {
                                pushSecondary(SecondaryScreen.AI_SETTINGS)
                            } else {
                                val cfg = com.ravenxud.allegro.di.ServiceLocator
                                    .settingsRepository.aiConfig()
                                val endpointHost = runCatching {
                                    java.net.URI(com.ravenxud.allegro.ai.AiEndpoint.chatUrl(cfg)).host
                                }.getOrNull().orEmpty().ifBlank { cfg.endpoint }
                                aiSummaryRequest = AiSummaryRequest(
                                    source = "最近 $AI_HISTORY_LIMIT 条历史记录（仅站点名）",
                                    historyEndpoint = endpointHost,
                                ) {
                                    val entries = history.observeRecent(AI_HISTORY_LIMIT).first()
                                    val sites = historySiteSummary(entries)
                                    if (sites.isBlank()) Result.success("")
                                    else ai.summarizeHistory(sites, cfg)
                                }
                            }
                        },
                    )
                    SecondaryScreen.DOWNLOADS -> DownloadsScreen(downloads, downloadCenter, back)
                    SecondaryScreen.SYNC -> WebDavScreen(
                        sync = com.ravenxud.allegro.di.ServiceLocator.syncRepository,
                        onBack = back,
                    )
                    SecondaryScreen.SHADER_SMOKE -> ShaderSmokeScreen(onBack = back)
                    SecondaryScreen.AI_RESULT -> com.ravenxud.allegro.ui.screens.AiResultScreen(
                        session = com.ravenxud.allegro.di.ServiceLocator.aiSession,
                        onBack = back,
                        onOpenSettings = {
                            back()
                            pushSecondary(SecondaryScreen.AI_SETTINGS)
                        },
                        onRetry = {
                            // 重试：重新走一遍摘要
                            val ai = com.ravenxud.allegro.di.ServiceLocator.aiService
                            val sess = com.ravenxud.allegro.di.ServiceLocator.aiSession
                            val cfg = com.ravenxud.allegro.di.ServiceLocator.settingsRepository.aiConfig()
                            controller.readPageText { text ->
                                sess.launch(
                                    scope = scope,
                                    kind = com.ravenxud.allegro.ai.AiKind.SUMMARY,
                                    pageTitle = controller.state.value.activeTab?.title.orEmpty(),
                                    model = cfg.model,
                                    maxChars = cfg.maxChars,
                                ) {
                                    if (text.length > cfg.maxChars) sess.markTruncated(true)
                                    ai.summarize(text)
                                }
                            }
                        },
                    )
                    SecondaryScreen.AI_SETTINGS -> com.ravenxud.allegro.ui.screens.AiSettingsScreen(
                        settings = com.ravenxud.allegro.di.ServiceLocator.settingsRepository,
                        onBack = back,
                    )
                    SecondaryScreen.READING_LIST -> com.ravenxud.allegro.ui.screens.ReadingListScreen(
                        repository = com.ravenxud.allegro.di.ServiceLocator.readingListRepository,
                        onOpen = { url -> controller.load(url); back() },
                        onBack = back,
                    )
                    SecondaryScreen.LICENSES -> com.ravenxud.allegro.ui.screens.LicensesScreen(onBack = back)
                    SecondaryScreen.NAV_PILOT -> com.ravenxud.allegro.ui.screens.NavPilotScreen(onBack = back)
                    SecondaryScreen.GROUPS -> TabGroupsScreen(
                        controller = controller,
                        onBack = back,
                    )
                    SecondaryScreen.SITE_RULES -> SiteRulesScreen(
                        controller = controller,
                        siteSettings = com.ravenxud.allegro.di.ServiceLocator.siteSettingsRepository,
                        onEdit = { pushSecondary(SecondaryScreen.SITE) },
                        onBack = back,
                        onExport = {
                            // 1.28.1 性能（M9）：序列化 + writeText 放 IO，
                            // 只在主线程做"起分享面板"这一步。
                            scope.launch {
                                val uri = withContext(Dispatchers.IO) {
                                    runCatching {
                                        val text = SiteRulesIo.exportText(
                                            com.ravenxud.allegro.di.ServiceLocator.siteSettingsRepository,
                                        )
                                        val file = java.io.File(context.cacheDir, "site-rules.json")
                                        file.writeText(text)
                                        androidx.core.content.FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            file,
                                        )
                                    }.getOrNull()
                                }
                                if (uri == null) {
                                    com.ravenxud.allegro.ui.components.AllegroToast.show(
                                        context, R.string.bookmark_export_failed,
                                    )
                                } else {
                                    runCatching {
                                        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                            type = "application/json"
                                            putExtra(android.content.Intent.EXTRA_STREAM, uri)
                                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(
                                            android.content.Intent.createChooser(
                                                intent,
                                                resources.getString(R.string.rules_export),
                                            ),
                                        )
                                    }.onFailure {
                                        com.ravenxud.allegro.ui.components.AllegroToast.show(
                                            context, R.string.bookmark_export_failed,
                                        )
                                    }
                                }
                            }
                        },
                        onImport = { rulesImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    )
                    SecondaryScreen.SITE -> SiteSettingsScreen(
                        host = controller.currentHost(),
                        controller = controller,
                        siteSettings = com.ravenxud.allegro.di.ServiceLocator.siteSettingsRepository,
                        onBack = back,
                    )
                    SecondaryScreen.PRIVACY -> com.ravenxud.allegro.ui.screens.ElementHidingScreen(
                        store = elementHiding,
                        onBack = back,
                    )
                    SecondaryScreen.USERSCRIPTS -> UserScriptsScreen(
                        store = com.ravenxud.allegro.di.ServiceLocator.userScriptStore,
                        onBack = back,
                    )
                    SecondaryScreen.OFFLINE -> OfflinePagesScreen(
                        load = { controller.offlineEntries() },
                        onOpen = { name ->
                            controller.openOfflinePage(name)
                            back()
                        },
                        onDelete = { controller.deleteOfflineEntry(it) },
                        onBack = back,
                    )
                    SecondaryScreen.ABOUT -> AboutScreen(
                        update = update,
                        onBack = back,
                        onOpenLicenses = { pushSecondary(SecondaryScreen.LICENSES) },
                        onOpenShaderSmoke = { pushSecondary(SecondaryScreen.SHADER_SMOKE) },
                        onOpenNavPilot = { pushSecondary(SecondaryScreen.NAV_PILOT) },
                    )
                    SecondaryScreen.SETTINGS -> SettingsScreen(
                        onBack = back,
                        onOpenCategory = { key ->
                            when (key) {
                                "appearance" -> pushSecondary(SecondaryScreen.SETTINGS_APPEARANCE)
                                "display" -> pushSecondary(SecondaryScreen.SETTINGS_DISPLAY)
                                "search" -> pushSecondary(SecondaryScreen.SETTINGS_SEARCH)
                                "browsing" -> pushSecondary(SecondaryScreen.SETTINGS_BROWSING)
                                "privacy" -> pushSecondary(SecondaryScreen.SETTINGS_PRIVACY)
                                "site" -> pushSecondary(SecondaryScreen.SETTINGS_SITE)
                                "data" -> pushSecondary(SecondaryScreen.SETTINGS_DATA)
                                "advanced" -> pushSecondary(SecondaryScreen.SETTINGS_ADVANCED)
                            }
                        },
                    )
                    SecondaryScreen.SETTINGS_APPEARANCE -> {
                        val sTheme by settings.themeMode.collectAsState()
                        val sWallpaperSource by settings.wallpaperSource.collectAsState()
                        val sWallpaper by settings.wallpaperUri.collectAsState()
                        val pickWall = androidx.activity.compose.rememberLauncherForActivityResult(
                            androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
                        ) { uri ->
                            if (uri != null) {
                                runCatching {
                                    context.contentResolver.takePersistableUriPermission(
                                        uri,
                                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                                    )
                                }
                                settings.setWallpaperUri(uri.toString())
                            }
                        }
                        com.ravenxud.allegro.ui.screens.settings.SettingsCategoryScreen(
                            title = "外观与主题",
                            sections = com.ravenxud.allegro.ui.screens.settings.buildAppearanceSections(
                                settings = settings,
                                theme = sTheme,
                                wallpaperSource = sWallpaperSource,
                                wallpaper = sWallpaper,
                                pickWallpaper = { pickWall.launch(arrayOf("image/*")) },
                            ),
                            onBack = back,
                        )
                    }
                    SecondaryScreen.SETTINGS_DISPLAY -> {
                        val sTextZoom by settings.textZoom.collectAsState()
                        val sReduceMotion by settings.reduceMotion.collectAsState()
                        var showZoom by remember { mutableStateOf(false) }
                        com.ravenxud.allegro.ui.screens.settings.SettingsCategoryScreen(
                            title = "显示与动效",
                            sections = com.ravenxud.allegro.ui.screens.settings.buildDisplaySections(
                                settings = settings,
                                textZoom = sTextZoom,
                                reduceMotion = sReduceMotion,
                                onShowZoomDialog = { showZoom = true },
                            ),
                            onBack = back,
                        )
                        com.ravenxud.allegro.ui.components.ZoomDialog(
                            show = showZoom,
                            current = sTextZoom,
                            onDismiss = { showZoom = false },
                            onConfirm = { pct ->
                                settings.setTextZoom(pct)
                                controller.applyTextZoom(pct)
                            },
                        )
                    }
                    SecondaryScreen.SETTINGS_SEARCH -> {
                        val sEngineId by settings.searchEngineId.collectAsState()
                        com.ravenxud.allegro.ui.screens.settings.SettingsCategoryScreen(
                            title = "搜索引擎",
                            sections = com.ravenxud.allegro.ui.screens.settings.buildSearchSections(
                                settings = settings,
                                engineId = sEngineId,
                            ),
                            onBack = back,
                        )
                    }
                    SecondaryScreen.SETTINGS_BROWSING -> {
                        val sAlwaysDesktop by settings.alwaysDesktop.collectAsState()
                        val sDesktopUa by settings.desktopUa.collectAsState()
                        val sHomeBookmarks by settings.homeBookmarksEnabled.collectAsState()
                        com.ravenxud.allegro.ui.screens.settings.SettingsCategoryScreen(
                            title = "浏览体验",
                            sections = com.ravenxud.allegro.ui.screens.settings.buildBrowsingSections(
                                settings = settings,
                                alwaysDesktop = sAlwaysDesktop,
                                desktopUa = sDesktopUa,
                                showHomeBookmarks = sHomeBookmarks,
                            ),
                            onBack = back,
                        )
                    }
                    SecondaryScreen.SETTINGS_PRIVACY -> {
                        val sJs by settings.javaScriptEnabled.collectAsState()
                        val s3p by settings.acceptThirdPartyCookies.collectAsState()
                        val sForm by settings.saveFormData.collectAsState()
                        val sPwd by settings.savePassword.collectAsState()
                        val sDnt by settings.doNotTrack.collectAsState()
                        com.ravenxud.allegro.ui.screens.settings.SettingsCategoryScreen(
                            title = "隐私与拦截",
                            sections = com.ravenxud.allegro.ui.screens.settings.buildPrivacySections(
                                settings = settings,
                                javaScriptEnabled = sJs,
                                acceptThirdPartyCookies = s3p,
                                saveFormData = sForm,
                                savePassword = sPwd,
                                doNotTrack = sDnt,
                            ),
                            onBack = back,
                        )
                    }
                    SecondaryScreen.SETTINGS_SITE -> {
                        com.ravenxud.allegro.ui.screens.settings.SettingsCategoryScreen(
                            title = "站点与权限",
                            sections = com.ravenxud.allegro.ui.screens.settings.buildSiteSections(
                                onOpenSiteRules = { pushSecondary(SecondaryScreen.SITE_RULES) },
                            ),
                            onBack = back,
                        )
                    }
                    SecondaryScreen.SETTINGS_DATA -> {
                        com.ravenxud.allegro.ui.screens.settings.SettingsCategoryScreen(
                            title = "数据与同步",
                            sections = com.ravenxud.allegro.ui.screens.settings.buildDataSections(
                                onOpenSync = { pushSecondary(SecondaryScreen.SYNC) },
                                onClearData = {
                                    scope.launch {
                                        history.clear()
                                        bookmarks.clear()
                                        downloads.clear()
                                        com.ravenxud.allegro.ui.components.AllegroToast.show(
                                            context,
                                            R.string.settings_cleared,
                                        )
                                    }
                                },
                            ),
                            onBack = back,
                        )
                    }
                    SecondaryScreen.SETTINGS_ADVANCED -> {
                        com.ravenxud.allegro.ui.screens.settings.SettingsCategoryScreen(
                            title = "工具与关于",
                            sections = com.ravenxud.allegro.ui.screens.settings.buildAdvancedSections(
                                onOpenAbout = { pushSecondary(SecondaryScreen.ABOUT) },
                                onOpenUserScripts = { pushSecondary(SecondaryScreen.USERSCRIPTS) },
                                onOpenOffline = { pushSecondary(SecondaryScreen.OFFLINE) },
                                onOpenAiSettings = { pushSecondary(SecondaryScreen.AI_SETTINGS) },
                                onOpenTabGroups = { pushSecondary(SecondaryScreen.GROUPS) },
                                onOpenReadingList = { pushSecondary(SecondaryScreen.READING_LIST) },
                            ),
                            onBack = back,
                        )
                    }
                    else -> Unit
                                }
            }


    /** 2b3：浏览器 UI 现在是 NavDisplay 的 Root entry。 */
    @Composable
    fun BrowserRootView() {
            // 0.86.0：层级模型所需的量在组合期读好（GOTCHAS §15：graphicsLayer 里不能读 CompositionLocal）
            val panelDensity = androidx.compose.ui.platform.LocalDensity.current
            val panelCfg = androidx.compose.ui.platform.LocalConfiguration.current
            val panelFullW = with(panelDensity) { panelCfg.screenWidthDp.dp.toPx() }
            val panelFullH = with(panelDensity) { panelCfg.screenHeightDp.dp.toPx() }
            val panelStatusTop = androidx.compose.foundation.layout.WindowInsets.statusBars.getTop(panelDensity).toFloat()
            val panelActiveIdx = state.tabs.indexOfFirst { it.id == state.activeTabId }.coerceAtLeast(0)

            Scaffold(
                modifier = Modifier
                    .padding(start = railWidth.dp)
                    .graphicsLayer {
                    // 0.86.6：撤掉全屏窗口/内容双层缩放（离屏 clip 太贵）。
                    // 网页+底栏的一体缩进改由"全分辨率飞行快照"承担（见 TabSwitcherOverlay）
                    run {
                        val p = backProgress.coerceIn(0f, 1f)
                        scaleX = 1f - 0.06f * p
                        scaleY = 1f - 0.06f * p
                        alpha = 1f - 0.25f * p
                    }
                },
                bottomBar = {
                    // 1.21.4-P1-6：进度环颜色跟随主题（原来是裸白色，深色主题下不跟随）
                    val ringColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                    val barColor by animateColorAsState(
                        targetValue = MiuixTheme.colorScheme.surface,
                        animationSpec = Motion.color(),
                        label = "bottomBar",
                    )
                    // 进度条：数据 → 单点动画（Luna 也是状态驱动，范围外不做动画）
                    val progressColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.95f)

                    // 键盘真的在的时候才算「展开」：系统返回键收键盘后，焦点可能还留在输入框上
                    // 1.32.1：**不要在组合期直接读 insets**。
                    // 键盘动画期间 IME 高度每帧变化，直接读会让整个底栏
                    //（约 30 个节点，含输入框与进度环绘制）每帧重组。
                    // derivedStateOf 只在"有/无"翻转时才通知。
                    // WindowInsets.ime 是 @Composable 属性，只能在组合期取"对象"；
                    // 之后再在 derivedStateOf 里读它的高度（非 composable）。
                    val imeInsets = androidx.compose.foundation.layout.WindowInsets.ime
                    val imeDensity = androidx.compose.ui.platform.LocalDensity.current
                    val imeVisible by remember(imeInsets, imeDensity) {
                        androidx.compose.runtime.derivedStateOf {
                            imeInsets.getBottom(imeDensity) > 0
                        }
                    }
                    LaunchedEffect(imeVisible) {
                        if (!imeVisible && focused) focusManager.clearFocus()
                    }
                    val expand by animateFloatAsState(
                        targetValue = if (focused && imeVisible) 1f else 0f,
                        animationSpec = spring(stiffness = 520f, dampingRatio = 0.9f),
                        label = "barExpand",
                    )
                    val btnWidth = (40.dp * (1f - expand)).coerceAtLeast(0.dp)
                    val btnAlpha = (1f - expand).coerceAtLeast(0f)
                    // 2.0.0-canary：进度环抽成 CapsuleProgressRing（弹簧追赶 + 渐变 + 弧尖柔光）。
                    // 原来这里有 Animatable + InfiniteTransition 流光 + Path 缓存 + 3 个状态量，
                    // 全部由该组件内部处理；这里只留"目标进度"和"是否减少动画"。
                    // 注意：闭包里必须读 `state`（Snapshot State，由 collectAsState 得来），
                    // 不能读普通局部变量 `tab`——snapshotFlow 追踪不到普通变量的变化，
                    // 会导致进度条永远不更新（2.0.1 修）。
                    val progressTargetOf = {
                        val s = state
                        val activeId = s.activeTabId
                        ((activeId?.let { id -> s.tabs.firstOrNull { it.id == id } }?.progress) ?: 0) / 100f
                    }
                    val ringReduceMotion = com.ravenxud.allegro.ui.theme.Motion.reduceMotion(context)

                    // 1.32.0：底栏磨砂已移除（实色底见下方 .background(barColor)）。
                    // 原先这里有 3 个 LaunchedEffect 做 PixelCopy 抓帧 + RenderEffect 模糊，
                    // 连同 220ms 滚动节流一起删掉了。captureBarFrost 接口也已下线。

                    // 1.22.0-P1：**查找栏 + Dock 的同级容器**。
                    // insets 再外提一层（原来挂在 Dock 上）——否则查找栏会被键盘压住。
                    // 这是 1.11.1「insets 必须在 Dock 外层」的同一教训，只是再多一层。
                    androidx.compose.foundation.layout.Column(
                        Modifier
                            .padding(start = Spacing.m, end = Spacing.m)
                            .imePadding()
                            .navigationBarsPadding()
                            .padding(bottom = 20.dp)
                            .graphicsLayer {
                                alpha = chromeAlpha.value * (1f - tabsProgress.floatValue)
                            },
                    ) {
                    // 查找栏：Dock 上方，与地址栏同属 chrome
                    if (findOpen) {
                        com.ravenxud.allegro.ui.components.FindBar(
                            query = findQuery,
                            onQueryChange = {
                                findQuery = it
                            },
                            active = findActive,
                            total = findTotal,
                            pending = findPending,
                            onPrev = { controller.findNext(false) },
                            onNext = { controller.findNext(true) },
                            onClose = {
                                findOpen = false
                                findQuery = ""
                                findTotal = 0
                                findActive = 0
                                controller.clearFind()
                            },
                        )
                        androidx.compose.foundation.layout.Spacer(
                            Modifier.height(Spacing.s),
                        )
                    }

                    // 0.91.8 P4：底栏悬浮 Dock
                    Surface(
                        color = Color.Transparent,
                        modifier = Modifier
                            .graphicsLayer {
                                translationY = 32.dp.toPx() * (tabsProgress.floatValue + (1f - chromeAlpha.value))
                            }
                            .clip(Shapes.FloatingPanel),
                    ) {
                        androidx.compose.foundation.layout.Box {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .onGloballyPositioned {
                                        // 1.11.2 诊断：Dock 内容层高度（只记一次）
                                        if (!dockLogged) {
                                            dockLogged = true
                                            com.ravenxud.allegro.util.DiagLog.log(
                                                "dock-size",
                                                "column=${it.size.height}px",
                                            )
                                        }
                                    }
                                    // 磨砂：半透明渐变压在网页快照上，底部几乎不透明保证可读
                                    // 1.32.0：**取消底栏磨砂**（用户要求）。
                                    // 没有模糊垫底，底色必须足够实才保证正文可读；
                                    // 顺带省掉每 220ms 一次的 PixelCopy（GPU 回读）。
                                    .background(barColor),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pointerInput(Unit) {
                                            var accumulated = 0f
                                            detectHorizontalDragGestures(
                                                onDragStart = { accumulated = 0f },
                                                onHorizontalDrag = { change, amount ->
                                                    change.consume()
                                                    accumulated += amount
                                                    val threshold = 72.dp.toPx()
                                                    if (kotlin.math.abs(accumulated) > threshold) {
                                                        controller.switchTab(if (accumulated > 0) -1 else 1)
                                                        accumulated = 0f
                                                    }
                                                },
                                            )
                                        }
                                        .padding(start = Spacing.m, end = Spacing.s, top = Spacing.xs, bottom = Spacing.xs)  // 0.92.0：紧凑+上下一致
                                        .onGloballyPositioned {
                                            if (!rowLogged) {
                                                rowLogged = true
                                                com.ravenxud.allegro.util.DiagLog.log(
                                                    "dock-size",
                                                    "row=${it.size.height}px",
                                                )
                                            }
                                        },
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    // 1.11.7：胶囊形状只定义一次——clip 与进度环共用同一个 Shape，
                                    // 从机制上保证环与底完全一致（手算半径永远差一点）
                                    val pillShape =
                                        androidx.compose.foundation.shape.RoundedCornerShape(percent = 50)
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .onGloballyPositioned {
                                                if (!pillLogged) {
                                                    pillLogged = true
                                                    com.ravenxud.allegro.util.DiagLog.log(
                                                        "dock-size",
                                                        "pill=${it.size.height}px",
                                                    )
                                                }
                                            }
                                            // 1.11.6：**胶囊由我们自己画**。
                                            // 原来 Box 无背景，白底完全靠 TextField 的 chrome 绘制，
                                            // 而 chrome 有内缩(insideMargin)且圆角与 Box 不一致，
                                            // 所以白底和进度环都不可能贴合。现在分离：
                                            //   Box  = 胶囊底 + 进度环（完全我们控制）
                                            //   TextField = 只负责文字/光标（背景透明）
                                            .clip(pillShape)
                                            .background(barColor.copy(alpha = 0.96f))
                                            // 2.0.0-canary：Canvas 环绕进度环
                                            .capsuleProgressRing(
                                                progress = progressTargetOf,
                                                shape = pillShape,
                                                progressColor = progressColor,
                                                trackColor = ringColor,
                                                reduceMotion = ringReduceMotion,
                                            ),
                                    ) {
                                        TextField(
                                            value = field,
                                            onValueChange = { field = it },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                // 1.11.7：文字不再贴着胶囊边缘（截图反馈"靠近边缘"）
                                                .padding(start = 20.dp, end = 6.dp)
                                                .onFocusChanged { focused = it.isFocused },
                                            singleLine = true,
                                            label = stringResource(R.string.address_hint),
                                            useLabelAsPlaceholder = true,
                                            // 1.11.5：圆角统一 24dp —— 原来 TextField=22、胶囊 clip=24、
                                            // 进度环=22，三种值导致进度环看起来"方角、不贴合"。
                                            // 1.11.6：背景与边框交给外层 Box，TextField 只画文字
                                            colors = top.yukonga.miuix.kmp.basic.TextFieldDefaults.textFieldColors(
                                                backgroundColor = androidx.compose.ui.graphics.Color.Transparent,
                                                borderColor = androidx.compose.ui.graphics.Color.Transparent,
                                            ),
                                            insideMargin = androidx.compose.ui.unit.DpSize(0.dp, 0.dp),
                                            // 1.11.5：地址栏字号 17sp 偏大（几乎顶满胶囊），收到 15sp
                                            textStyle = androidx.compose.ui.text.TextStyle(
                                                // 1.11.7：15sp 仍偏大（截图反馈），降到 14sp
                                                fontSize = TypeScale.Field,
                                                // 2.1.1：显式指定文字色，避免 contentColor 继承成白色导致
                                                // "白底白字、地址栏看起来是空的"
                                                color = MiuixTheme.colorScheme.onSurface,
                                            ),
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                            keyboardActions = KeyboardActions(onGo = { submit() }),
                                            trailingIcon = {
                                                IconButton(onClick = {
                                                    val clip = (context.getSystemService(Context.CLIPBOARD_SERVICE)
                                                        as android.content.ClipboardManager).primaryClip
                                                    val text = clip?.takeIf { it.itemCount > 0 }
                                                        ?.getItemAt(0)?.text?.toString().orEmpty()
                                                    if (text.isBlank()) {
                                                        com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.paste_empty)
                                                    } else {
                                                        field = TextFieldValue(text, TextRange(text.length))
                                                        submit()
                                                    }
                                                }) {
                                                    Icon(AllegroIcons.Paste, stringResource(R.string.cd_paste_search))
                                                }
                                            },
                                        )
                                    }
                                    if (isHome) {
                                        // 首页没有「后退」语义，这个位置给书签
                                        IconButton(
                                            onClick = { pushSecondary(SecondaryScreen.BOOKMARKS) },
                                            modifier = Modifier.height(Dimens.PillHeight).width(btnWidth).graphicsLayer { alpha = btnAlpha },
                                        ) {
                                            Icon(AllegroIcons.Favorites, stringResource(R.string.home_section_bookmarks))
                                        }
                                    } else {
                                        IconButton(
                                            onClick = {
                                                if (tab?.canGoBack == true) {
                                                    controller.goBack()
                                                } else {
                                                    pageToast = "已经是第一页"
                                                }
                                            },
                                            modifier = Modifier.height(Dimens.PillHeight).width(btnWidth).graphicsLayer { alpha = btnAlpha },
                                        ) {
                                            Icon(AllegroIcons.Back, stringResource(R.string.cd_back))
                                        }
                                    }
                                    if (!layout.isLarge) {
                                        TabCountButton(
                                            count = state.tabs.size,
                                            modifier = Modifier.height(Dimens.PillHeight).width(btnWidth).graphicsLayer { alpha = btnAlpha },
                                        ) {
                                            // 0.87.4：转场前不再抓 preview（不抢主线程）；
                                            // 一次整窗抓帧同时产出模糊 stub 与清晰 fullShot（首页/网页统一）
                                            if (lowRam) {
                                                tabsStub = null
                                                tabsMounted = true
                                                showTabs = true
                                            } else {
                                                val seq = shotSeq.intValue + 1
                                                shotSeq.intValue = seq
                                                // 点击瞬间就锁定归属标签（异步回调里再读 activeTabId 会被切标签污染）
                                                val ownerTab = state.activeTabId
                                                controller.captureForTabSwitcher { stub, full ->
                                                    if (seq != shotSeq.intValue) return@captureForTabSwitcher  // 过期回调丢弃
                                                    // 1.13.6：**无标签时也要打开面板**（显示空态 + 新建按钮）。
                                                    // 原来这里 `if (isEmpty) return` 导致首次打开面板直接不响应。
                                                    // 快照是否显示由渲染侧判断（state.tabs.isEmpty() → null）。
                                                    tabsStub = stub
                                                    tabsFullShot = full
                                                    tabsFullShotTabId = ownerTab
                                                    // 0.88.13：首页时，所有新标签页共用这张首页图作缩略图
                                                    if (isHome && full != null) {
                                                        controller.setBlankPreviews(full)
                                                        // 1.21.1：首页可见时顺手缓存一张"新标签页"图，
                                                        // 之后从任何网页打开管理页都能用它预渲染。
                                                        controller.rememberHomePreview(full)
                                                        homeShotBmp = full
                                                    }
                                                    // 1.20.5：**面板显示前先补齐预览**（防卡片闪白）。
                                                    // 顺序关键：必须在 showTabs = true 之前。
                                                    controller.primePreviewsSync()
                                                    if (full != null) controller.fillMissingPreviews(full)
                                                    tabsMounted = true
                                                    showTabs = true
                                                    // 1.28.0 性能（H3）：**refreshPreviews 不在这里调用**。
                                                    // 它内部会依次 WebView.draw() 最多 3 个标签（每张隔 16ms），
                                                    // 而 view.draw 必须在主线程 → 与 ~430ms 的转场动画抢同一帧。
                                                    // 现在改到"面板显示后、动画结束后"再补（见下方 LaunchedEffect）。
                                                }
                                            }
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            if (tab == null || tab.url == "about:blank") {
                                                showAppMenu = true
                                            } else {
                                                controller.captureForSheet { showAppMenu = true }
                                            }
                                        },
                                        modifier = Modifier.height(Dimens.PillHeight).width(btnWidth).graphicsLayer { alpha = btnAlpha },
                                    ) {
                                        Icon(AllegroIcons.More, stringResource(R.string.app_menu))
                                    }
                                }
                            }
                        }
                    }
                    }   // Column（查找栏 + Dock）闭合
                },
            ) { innerPadding ->
                Box(Modifier.fillMaxSize()) {
                    val swipe = remember { mutableStateOf<PullRefreshLayout?>(null) }
                    AndroidView(
                        factory = { ctx ->
                            val container = FrameLayout(ctx)
                            PullRefreshLayout(ctx).apply {
                                addView(
                                    container,
                                    android.view.ViewGroup.LayoutParams(
                                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                    ),
                                )
                                onRefresh = { controller.reload() }
                                atTopProvider = { controller.isActiveTabAtTop() }
                                swipe.value = this
                                controller.attachHost(container)
                            }
                        },
                        update = { view ->
                            // 1.12.2：覆盖层打开时**暂停**而不是隐藏。
                            //
                            // 原来：overlayActive = isHome，只有首页才 GONE；
                            // 标签页/菜单不隐藏 WebView —— 网页继续渲染（内容可能变、
                            // 视频继续播、滚动还在），而转场用的是旧截图 → 两层不同步。
                            //
                            // 现在：覆盖层打开时
                            //   - 暂停定时器（JS 定时器停走，视频音频暂停）
                            //   - 切到 HARDWARE 层（冻结当前内容，不再重绘）
                            //   - 禁用触摸（输入不进入网页）
                            //   - 保留在视图树（真实内容仍在，只是冻结）
                            //
                            // 关闭时全部恢复。
                            // 1.12.3：覆盖层打开时**只暂停定时器/音频**，不隐藏、不改层类型。
                            //
                            // 1.12.2 的失败原因：
                            //   - `LAYER_TYPE_HARDWARE` 在某些机型上冻结的是**空层** → 转场时网页消失
                            //   - `view.isEnabled = false` 让 WebView 立即不可交互 → 转场期间无法操作
                            //
                            // 现在：网页**继续显示**（真实内容在视图树里），只是定时器/音频暂停。
                            // 这样转场期间网页**真实存在**，不会消失；同时 JS 定时器/视频不会继续走。
                            // 1.13.2：GONE → INVISIBLE。
                            // GONE 会把 View 从布局移除（尺寸变 0），恢复时要重新布局；
                            // INVISIBLE 保留在视图树（尺寸不变），只是不可见——转场更平滑。
                            // 1.14.0：**暂停网页方案**。
                            //
                            // 标签页打开时把活动 WebView 缩小成卡片大小（真实内容），
                            // 而不是用截图——截图是"整窗"比例，与卡片 0.72 宽高比不匹配 → 压扁。
                            //
                            // 实现：
                            //   - 标签页打开时，WebView 缩小到卡片大小（真实网页，比例正确）
                            //   - 其他标签仍用截图（它们不在视图树里）
                            //   - 关闭时恢复全屏
                            // 1.14.9：去掉 if/else 两支都是 VISIBLE 的死代码（审查发现）。
                            // 标签面板期间网页保持可见（下面没有"缩成卡片"的 graphicsLayer，
                            // 那个方案 1.14.0 已回退），靠 0.26 淡图 + scrim 覆盖。
                            view.visibility = View.VISIBLE
                            // 宿主是 PullRefreshLayout（FrameLayout 子类），WebView 在它内部。
                            fun eachWebView(v: android.view.View, action: (android.webkit.WebView) -> Unit) {
                                if (v is android.webkit.WebView) action(v)
                                if (v is android.view.ViewGroup) {
                                    for (i in 0 until v.childCount) eachWebView(v.getChildAt(i), action)
                                }
                            }
                            if (overlayActive) {
                                eachWebView(view) { it.pauseTimers(); it.onPause() }
                            } else {
                                eachWebView(view) { it.onResume(); it.resumeTimers() }
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .graphicsLayer {
                                // A1/A2：二级页打开时背景轻微后缩（1 → 0.94），返回时回弹
                                val p = secondaryProgress.value
                                val s2 = 1f - 0.06f * p
                                scaleX = s2
                                scaleY = s2
                                // 1.19.7：新建标签时淡入，掩盖首帧卡顿
                                alpha = contentAlpha
                            },
                    )


                    // A1/A2：随二级页进度压暗背景（8%）。
                    // 0.90.3 修黑屏：graphicsLayer 必须在 background **之前**——
                    // 否则黑色背景不在图层内、不受 alpha 控制，一直全屏黑（0.90.2 的 bug）
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = com.ravenxud.allegro.ui.nav.NavDisplayEffects.Default.dimAmount * secondaryProgress.value }
                            .background(Color.Black),
                    )
        
                    LaunchedEffect(tab?.isLoading) {
                        if (tab?.isLoading == false) swipe.value?.isRefreshing = false

                    }
        
                    // 注意：二级页期间**不能**把首页移出组合 —— 首页的 backdrop 图层是靠绘制录制的，
                    // 不组合就等于图层失效，返回时玻璃会采到空/旧内容（0.80.6 的 bug）。
                    // 正确做法：保持组合，只跳过绘制。
                    AnimatedVisibility(
                        visible = isHome,
                        // 1.20.3：新建标签时直接显示（不淡入），避免面板卸载后看到空白首页
                        enter = if (skipHomeEnter) {
                            androidx.compose.animation.EnterTransition.None
                        } else {
                            fadeIn(Motion.enter()) + slideInVertically(Motion.slide()) { it / 24 }
                        },
                        exit = fadeOut(Motion.exit()),
                    ) {
                        // 注意：这里**不能**在二级页出现时跳过绘制。
                        // 转场期间首页必须一直在下面，否则就是"点下去首页瞬间消失、只剩动画"。
                        // （这条跳过绘制是 0.80.7 为省重绘加的，实际是那次卡顿感的真凶。）
                        androidx.compose.foundation.layout.Box(
                            Modifier
                                .fillMaxSize()
                                .layerBackdrop(homeBackdrop),
                        ) {
                            HomeScreen(
                                controller = controller,
                                bookmarks = bookmarks,
                                history = history,
                                hiddenRuleCount = hidingRuleCount,
                                wallpaperSource = homeWallpaperSource,
                                wallpaperUri = homeWallpaper,
                                showBookmarks = showHomeBookmarks,
                                onOpenPrivacy = { pushSecondary(SecondaryScreen.PRIVACY) },
                                onOpenHistory = { pushSecondary(SecondaryScreen.HISTORY) },
                                onOpenBookmarks = { pushSecondary(SecondaryScreen.BOOKMARKS) },
                            )
                        }
                    }
        
                    AnimatedVisibility(
                        visibleState = contextMenuState,
                        enter = fadeIn(Motion.enter(Motion.Duration.Quick)) + slideInVertically(Motion.slide()) { it / 4 },
                        exit = fadeOut(Motion.exit()) + slideOutVertically(Motion.exit()) { it / 4 },
                    ) {
                        lastMenu?.let { request ->
                            ContextMenu(
                                visibleState = contextMenuState,
                                request = request,
                                controller = controller,
                                backdrop = if (isHome) homeBackdrop else null,
                                snapshot = if (isHome) null else sheetSnapshot,
                                onDismiss = { controller.dismissMenu() },
                            )
                        }
                    }
        
                    com.ravenxud.allegro.ui.components.MiuixSheet(
                        visible = moveTabId != null,
                        onDismiss = { moveTabId = null },
                        title = resources.getString(R.string.move_to_group),
                    ) {
                        val target = moveTabId
                        if (target != null) {
                            state.groups.forEach { group ->
                                com.ravenxud.allegro.ui.components.SheetRow(
                                    icon = AllegroIcons.Folder,
                                    title = group.name,
                                ) {
                                    scope.launch { controller.moveTabToGroup(target, group.id) }
                                    moveTabId = null
                                }
                            }
                            com.ravenxud.allegro.ui.components.SheetRow(
                                icon = AllegroIcons.Close,
                                title = resources.getString(R.string.move_to_group_none),
                            ) {
                                scope.launch { controller.moveTabToGroup(target, null) }
                                moveTabId = null
                            }
                        }
                    }
        
                    // 0.94.0：去掉外层动画——MiuixSheet 内部已有完整进出场，
                    // 双层同时位移+淡入会让速率和总时长不可预测（菜单方案核心诊断 #1）
                    if (appMenuState.currentState || appMenuState.targetState) {
                        AppMenu(
                            visibleState = appMenuState,
                            instantDismiss = appMenuInstantDismiss,
                            themeMode = themeMode,
                            pageDark = tab?.pageDarkEnabled == true,
                            onDismiss = { showAppMenu = false },
                            onHome = {
                                controller.openTab("about:blank")
                                showAppMenu = false
                            },
                            onNavigate = { target ->
                                appMenuInstantDismiss = true   // 页面接管，菜单瞬间消失（无下滑）
                                showAppMenu = false
                                pushSecondary(target)
                            },
                            onBookmark = {
                                val current = controller.state.value.activeTab
                                if (current != null) {
                                    scope.launch { bookmarks.add(current.title, current.url) }
                                    com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.app_menu_bookmark_added)
                                }
                                showAppMenu = false
                            },
                            onCycleTheme = onCycleTheme,
                            onTogglePageDark = { controller.togglePageDark() },
                            onReader = {
                                showAppMenu = false
                                controller.openReader { html ->
                                    if (html == null) {
                                        com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.reader_not_article)
                                    } else {
                                        readerTitle = controller.state.value.activeTab?.title.orEmpty()
                                        readerHtml = html
                                    }
                                }
                            },
                            onReadAloud = {
                                showAppMenu = false
                                controller.readPageText { text ->
                                    if (text.isBlank()) {
                                        com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.reader_not_article)
                                    } else {
                                        readAloud.init()
                                        readAloud.speak(text)
                                    }
                                }
                            },
                            onSaveOffline = {
                                showAppMenu = false
                                controller.saveOfflinePage()
                            },
                            onSharePage = {
                                showAppMenu = false
                                controller.sharePage()
                            },
                            // 1.22.0：新增功能
                            onPrint = {
                                showAppMenu = false
                                controller.printCurrentPage()
                            },
                            onCapture = {
                                showAppMenu = false
                                // 等菜单退场动画完再抓，否则抓到半透明面板
                                scope.launch {
                                    kotlinx.coroutines.delay(
                                        com.ravenxud.allegro.ui.theme.Motion.Duration.Standard.toLong(),
                                    )
                                    controller.captureVisiblePage { bmp ->
                                        if (bmp == null ||
                                            com.ravenxud.allegro.util.ScreenshotSaver.isBlank(bmp)
                                        ) {
                                            com.ravenxud.allegro.ui.components.AllegroToast.show(
                                                context, R.string.capture_blank,
                                            )
                                        } else {
                                            captureShot = bmp
                                        }
                                    }
                                }
                            },
                            onFindInPage = {
                                showAppMenu = false
                                findOpen = true
                                findQuery = ""
                                findTotal = 0
                                findActive = 0
                            },
                            onSaveToReadingList = {
                                showAppMenu = false
                                controller.saveCurrentPageToReadingList { ok ->
                                    com.ravenxud.allegro.ui.components.AllegroToast.show(
                                        context,
                                        if (ok) R.string.reading_list_saved else R.string.reading_list_save_failed,
                                    )
                                }
                            },
                            onAddToHome = {
                                showAppMenu = false
                                val ok = controller.addCurrentPageToHome()
                                com.ravenxud.allegro.ui.components.AllegroToast.show(
                                    context,
                                    if (ok) R.string.add_home_done else R.string.add_home_failed,
                                )
                            },
                            // 1.22.0-P2：AI 翻译
                            onAiTranslate = {
                                showAppMenu = false
                                // 1.22.0 修 M4：**无痕页不发正文到第三方 AI**
                                if (controller.state.value.activeTab?.incognito == true) {
                                    com.ravenxud.allegro.ui.components.AllegroToast.show(
                                        context, R.string.ai_incognito_blocked,
                                    )
                                    return@AppMenu
                                }
                                val ai = com.ravenxud.allegro.di.ServiceLocator.aiService
                                val sess = com.ravenxud.allegro.di.ServiceLocator.aiSession
                                if (!ai.isConfigured) {
                                    pushSecondary(SecondaryScreen.AI_SETTINGS)
                                } else {
                                    val cfg = com.ravenxud.allegro.di.ServiceLocator
                                        .settingsRepository.aiConfig()
                                    val pageTitle = controller.state.value.activeTab?.title.orEmpty()
                                    sess.launch(
                                        scope = scope,
                                        kind = com.ravenxud.allegro.ai.AiKind.TRANSLATE,
                                        pageTitle = pageTitle,
                                        model = cfg.model,
                                        maxChars = cfg.maxChars,
                                    ) {
                                        val text = kotlinx.coroutines.suspendCancellableCoroutine<String> { cont ->
                                            controller.readPageText { t ->
                                                if (cont.isActive) cont.resume(t) { _, _, _ -> }
                                            }
                                        }
                                        if (text.length > cfg.maxChars) sess.markTruncated(true)
                                        ai.translate(text, cfg.targetLang)
                                    }
                                    pushSecondary(SecondaryScreen.AI_RESULT)
                                }
                            },
                            // 3.1：AI 侧栏对话
                            onAiChat = {
                                showAppMenu = false
                                if (controller.state.value.activeTab?.incognito == true) {
                                    com.ravenxud.allegro.ui.components.AllegroToast.show(
                                        context, R.string.ai_incognito_blocked,
                                    )
                                    return@AppMenu
                                }
                                val ai = com.ravenxud.allegro.di.ServiceLocator.aiService
                                if (!ai.isConfigured) {
                                    pushSecondary(SecondaryScreen.AI_SETTINGS)
                                } else {
                                    val pageTitle = controller.state.value.activeTab?.title.orEmpty()
                                    val pageUrl = controller.state.value.activeTab?.url.orEmpty()
                                    aiConversation.start(pageUrl, pageTitle)
                                    showAiChat = true
                                }
                            },
                            // 1.32.0：**AI 摘要改为底部弹窗**，自动抓当前网页正文。
                            onAiSummary = {
                                showAppMenu = false
                                // 无痕页不把正文发给第三方 AI
                                if (controller.state.value.activeTab?.incognito == true) {
                                    com.ravenxud.allegro.ui.components.AllegroToast.show(
                                        context, R.string.ai_incognito_blocked,
                                    )
                                    return@AppMenu
                                }
                                val ai = com.ravenxud.allegro.di.ServiceLocator.aiService
                                if (!ai.isConfigured) {
                                    pushSecondary(SecondaryScreen.AI_SETTINGS)
                                } else {
                                    val cfg = com.ravenxud.allegro.di.ServiceLocator
                                        .settingsRepository.aiConfig()
                                    val pageTitle = controller.state.value.activeTab?.title.orEmpty()
                                    aiSummaryRequest = AiSummaryRequest(
                                        source = pageTitle.ifBlank { "当前网页" },
                                    ) {
                                        val text = suspendCancellableCoroutine<String> { cont ->
                                            controller.readPageText { t ->
                                                if (cont.isActive) cont.resume(t) { _, _, _ -> }
                                            }
                                        }
                                        // 1.32.1 修 M1：**抽不到正文就不要发请求**。
                                        // readPageText 失败时返回空串（无 JS 桥/超时/首页 about:blank），
                                        // 直接发出去会被 Anthropic/Gemini 判 400，还会白烧一次配额。
                                        if (text.isBlank()) Result.success("") else ai.summarize(text, cfg)
                                    }
                                }
                            },
                            onOfflinePages = {
                                showAppMenu = false
                                pushSecondary(SecondaryScreen.OFFLINE)
                            },
                            onUserScripts = {
                                showAppMenu = false
                                pushSecondary(SecondaryScreen.USERSCRIPTS)
                            },
                            onPrivacyReport = {
                                showAppMenu = false
                                pushSecondary(SecondaryScreen.PRIVACY)
                            },
                            onPickElement = {
                                showAppMenu = false
                                controller.startElementPicker()
                            },
                            onSiteSettings = {
                                showAppMenu = false
                                pushSecondary(SecondaryScreen.SITE)
                            },
                            onTabGroups = {
                                showAppMenu = false
                                pushSecondary(SecondaryScreen.GROUPS)
                            },
                            backdrop = if (isHome) homeBackdrop else null,
                            snapshot = if (isHome) null else sheetSnapshot,
                            useDialogWindow = false,
                            // 延迟读取：不在根级订阅，菜单滚动不再重组根
                            scrollOffsetPx = { controller.sheetScrollDelta.value },
                            desktopSite = controller.isDesktopForCurrentSite(),
                            onToggleDesktopSite = { controller.toggleDesktopForCurrentSite() },
                        )
                        }
        
                }
            }
    }


            com.ravenxud.allegro.ui.nav.BrowserNavHost(
                stack = navStack,
                // 栈即事实源：pop 后 screen 自动派生
                onBack = { navStack.popSecondary() },
                rootContent = { BrowserRootView() },
                secondaryContent = { RenderSecondary(it) },
            )

    // 0.86.4：管理页移回**上层**（触摸被上层全屏容器拦截是按钮失效的根因），
    // 网页在下层缩放；管理页背景"挖洞"让缩小的网页卡片透出。
    // 1.19.1：**立即卸载面板**（不播任何转场）。
    //
    // 新建标签页的"一镜到底"动画由 TabGrid 自己播完（从按钮矩形铺满全屏），
    // 播完后必须**直接切走**；如果还走 `showTabs = false` 的常规关闭，
    // 会再触发一次旧的飞行快照动画（从卡片位置放大），
    // 就会出现"扩散播完后又被从旧位置弹出一次"。
    fun dismissTabsInstant() {
        tabsBusy.value = false
        tabsProgress.floatValue = 0f      // 立即归零，弹簧动画从 0 到 0（无形变）
        showTabs = false
        tabsMounted = false               // 直接卸载覆盖层
        tabsStub = null
        tabsThumb = null
        tabsFullShot = null
        tabsFullShotTabId = null
        shotSeq.intValue++
        // 1.20.1：**起始 alpha 0.75 → 0.92**。
        //
        // 0.75 仍会透出 25% 的窗口白色 → 深色页面切换时肉眼可见泛白。
        // 0.92 只透 8%，淡入的柔和感保留，但不会有"闪白"。
        contentAlpha = 0.92f
        contentFadeKey++
    }

    TabSwitcherOverlay(
        visible = showTabs,
        // 1.13.4：没有标签时不传快照——避免"标签(0)"残留旧网页
        stub = if (state.tabs.isEmpty()) null else tabsStub,
        thumb = if (state.tabs.isEmpty()) null else tabsThumb,
        fullShot = if (state.tabs.isEmpty()) null else if (tabsFullShotTabId == state.activeTabId) tabsFullShot else null,
        // 1.21.1：预渲染的首页图（新建标签页扩散动画用）
        homeShot = homeShotBmp ?: controller.homePreview(),
        progressProvider = { tabsProgress.floatValue },
        state = state,
        onSelect = { id ->
            // 1.13.3：转场期间忽略点击（防止连点导致状态交错、卡片重复）
            if (!tabsTransitioning()) {
            controller.selectTab(id)
            // 1.14.7：**不要替换 tabsFullShot**。
            //
            // 原来这里把它换成被点页的 `tab.preview`（PreviewCache 里的窄图，
            // 比例与整窗截图不同）→ 转场结束的一瞬间，卡片从"整窗图"切成"窄图"，
            // 画面就跳了（你截图里"完整 → 被裁顶部"的那一下）。
            //
            // 现在：全程用打开面板时抓的那张整窗图，直到 onDismissed 才清。
            // 代价：点选别的标签时，飞行图仍是"打开面板时那页"的样子——
            // 但这比"画面跳变"好得多，且本来就是同一屏内容的近似。
            tabsFullShotTabId = id
            shotSeq.intValue++
            showTabs = false
            }
        },
        onClose = { if (!tabsTransitioning()) controller.closeTab(it) },
        // 1.19.5：新建拆成两阶段（由 TabGrid 编排）。
        //
        // 阶段 ①：只创建标签——新页面在面板**下方**开始渲染
        // 阶段 ②：面板已淡出 → 卸载
        //
        // 这样即使 WebView 首帧慢（100ms+），也是在面板淡出的 220ms 内完成，
        // 全程渐变、无空白帧、无闪屏。
        onNewPrepare = {
            if (!tabsTransitioning()) {
                skipHomeEnter = true      // 先置位，让首页直接出现（不淡入）
                controller.openTab("about:blank")
            }
        },
        // 1.20.2：**等 WebView 真正绘制完成再卸载面板**（不再靠 delay 猜时间）。
        // 慢设备上 320ms 仍可能不够 → 白屏；postVisualStateCallback 精确等首帧。
        onNewCommit = {
            val id = state.activeTabId
            if (id != null) controller.notifyWhenDrawn(id) { dismissTabsInstant() }
            else dismissTabsInstant()
        },
        onNewPrepareIncognito = {
            if (!tabsTransitioning()) {
                skipHomeEnter = true
                controller.openTab("about:blank", incognito = true)
            }
        },
        onNewCommitIncognito = {
            val id = state.activeTabId
            if (id != null) controller.notifyWhenDrawn(id) { dismissTabsInstant() }
            else dismissTabsInstant()
        },
        onReopen = { if (!tabsTransitioning()) { controller.restoreLastClosed(); showTabs = false } },
        recentClosed = recentClosed,
        onRestoreClosed = { entity ->
            com.ravenxud.allegro.util.DiagLog.log("restore-closed", entity.url)
            controller.openTab(entity.url)
            showTabs = false
        },
        onDismiss = { showTabs = false },
        onDismissed = {
            tabsMounted = false
            tabsStub = null
            showWebShot = false
            tabsFullShot = null
            tabsFullShotTabId = null
            shotSeq.intValue++
        },
        onCloseOthers = { controller.closeOtherTabs(it) },
        onMoveToGroup = { moveTabId = it },
        onMove = { from, to -> controller.moveTab(from, to) },
        onCopyLink = { controller.copyToClipboard(it) },
        simplify = lowRam,
    )



            // 1.22.0-P1：截图预览 Sheet
            com.ravenxud.allegro.ui.components.CapturePreviewSheet(
                bitmap = captureShot,
                onDismiss = { captureShot = null },
                onSave = {
                    val bmp = captureShot ?: return@CapturePreviewSheet
                    scope.launch {
                        val ok = com.ravenxud.allegro.util.ScreenshotSaver.saveToGallery(context, bmp)
                        com.ravenxud.allegro.ui.components.AllegroToast.show(
                            context,
                            if (ok) R.string.capture_saved else R.string.capture_failed,
                        )
                        if (ok) captureShot = null
                    }
                },
                onShare = {
                    val bmp = captureShot ?: return@CapturePreviewSheet
                    scope.launch {
                        com.ravenxud.allegro.util.ScreenshotSaver.share(context, bmp)
                    }
                },
                onCopy = {
                    val bmp = captureShot ?: return@CapturePreviewSheet
                    scope.launch {
                        val ok = com.ravenxud.allegro.util.ScreenshotSaver.copy(context, bmp)
                        com.ravenxud.allegro.ui.components.AllegroToast.show(
                            context,
                            if (ok) R.string.capture_saved else R.string.capture_failed,
                        )
                    }
                },
            )

            // 1.32.0：AI 摘要底部弹窗（当前网页 / 历史总结共用）
            AiSummarySheet(
                request = aiSummaryRequest,
                onDismiss = { aiSummaryRequest = null },
                onCopy = {
                    controller.copyToClipboard(it)
                    com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.ai_copied)
                },
            )

            // 3.1：划词工具条 + 结果面板
            com.ravenxud.allegro.ui.components.SelectionToolbar(
                selection = textSelection,
                onAction = { action ->
                    val text = textSelection?.text.orEmpty()
                    if (text.isBlank()) return@SelectionToolbar
                    when (action) {
                        com.ravenxud.allegro.ui.components.SelectionAction.Copy -> {
                            controller.copyToClipboard(text)
                            com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.ai_copied)
                        }
                        com.ravenxud.allegro.ui.components.SelectionAction.Share -> {
                            val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_TEXT, text)
                            }
                            context.startActivity(android.content.Intent.createChooser(intent, null))
                        }
                        com.ravenxud.allegro.ui.components.SelectionAction.Search -> {
                            val engine = com.ravenxud.allegro.di.ServiceLocator.settingsRepository.searchEngine()
                            controller.openTab(engine.queryUrl + java.net.URLEncoder.encode(text, "UTF-8"))
                        }
                        com.ravenxud.allegro.ui.components.SelectionAction.More -> {
                            selectionText = text
                            selectionActionRequest = com.ravenxud.allegro.ui.components.SelectionAction.More
                        }
                        else -> {
                            // 翻译/解释/总结/改写 → 打开结果面板
                            selectionText = text
                            selectionActionRequest = action
                        }
                    }
                },
                onDismiss = { /* 选区由 JS 侧 selectionchange 清空 */ },
            )

            com.ravenxud.allegro.ui.components.SelectionActionsSheet(
                visible = selectionActionRequest != null,
                selectedText = selectionText,
                onDismiss = { selectionActionRequest = null },
                onGenerate = { action ->
                    val ai = com.ravenxud.allegro.di.ServiceLocator.aiService
                    val cfg = com.ravenxud.allegro.di.ServiceLocator.settingsRepository.aiConfig()
                    if (!ai.isConfigured) {
                        Result.failure(IllegalStateException("AI 未配置"))
                    } else when (action) {
                        com.ravenxud.allegro.ui.components.SelectionAction.Translate ->
                            ai.translate(selectionText, cfg.targetLang, cfg)
                        com.ravenxud.allegro.ui.components.SelectionAction.Explain ->
                            ai.explain(selectionText, cfg)
                        com.ravenxud.allegro.ui.components.SelectionAction.Rewrite ->
                            ai.rewrite(selectionText, cfg)
                        else -> ai.summarize(selectionText, cfg)
                    }
                },
                onOpenAiSettings = {
                    selectionActionRequest = null
                    pushSecondary(SecondaryScreen.AI_SETTINGS)
                },
            )

            // 3.1：AI 侧栏对话
            com.ravenxud.allegro.ui.components.AiSidebarSheet(
                visible = showAiChat,
                conversation = aiConversation,
                onDismiss = { showAiChat = false },
                onSend = { userText ->
                    val cfg = com.ravenxud.allegro.di.ServiceLocator.settingsRepository.aiConfig()
                    // 首次发送时抓当前页正文作为上下文
                    if (aiConversation.messages.isEmpty()) {
                        kotlinx.coroutines.MainScope().launch {
                            val pageText = kotlinx.coroutines.suspendCancellableCoroutine<String> { cont ->
                                controller.readPageText { t -> if (cont.isActive) cont.resume(t) { _, _, _ -> } }
                            }
                            if (pageText.isNotBlank()) aiConversation.setPageContext(pageText)
                            aiConversation.send(scope, userText, com.ravenxud.allegro.di.ServiceLocator.aiService, cfg)
                        }
                    } else {
                        aiConversation.send(scope, userText, com.ravenxud.allegro.di.ServiceLocator.aiService, cfg)
                    }
                },
                onOpenAiSettings = {
                    showAiChat = false
                    pushSecondary(SecondaryScreen.AI_SETTINGS)
                },
            )

            com.ravenxud.allegro.ui.components.PageToastHost(message = pageToast)


    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.ToolbarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.weight(1f)) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (enabled) MiuixTheme.colorScheme.onSurface
            else MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

/** 标签入口：圆角方框 + 数字，比一个列表图标更直观。 */
@Composable
private fun TabCountButton(
    count: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        IconButton(onClick = onClick, modifier = Modifier.size(IconSize.handle)) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .border(
                        width = 1.5.dp,
                        color = MiuixTheme.colorScheme.onSurface,
                        shape = com.ravenxud.allegro.ui.theme.Shapes.Indicator,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (count > 99) "99+" else count.toString(),
                    fontSize = TypeScale.Caption,
                    color = MiuixTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

private const val BLANK_PAGE = "about:blank"
