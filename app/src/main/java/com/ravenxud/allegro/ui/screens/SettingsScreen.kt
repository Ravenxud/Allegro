package com.ravenxud.allegro.ui.screens
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.statusBarsPadding
import com.ravenxud.allegro.ui.design.AllegroCard
import com.ravenxud.allegro.ui.design.AllegroRow
import com.ravenxud.allegro.ui.design.AllegroTopBar
import com.ravenxud.allegro.ui.theme.Dimens
import top.yukonga.miuix.kmp.theme.MiuixTheme

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.ravenxud.allegro.R
import com.ravenxud.allegro.adblock.AdBlockRepository
import com.ravenxud.allegro.adblock.FilterSources
import com.ravenxud.allegro.data.SettingsRepository
import com.ravenxud.allegro.update.UpdateRepository
import com.ravenxud.allegro.update.UpdateState
import com.ravenxud.allegro.data.model.SearchEngines
import com.ravenxud.allegro.data.model.ThemeMode
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import com.ravenxud.allegro.ui.components.GroupedCard
import com.ravenxud.allegro.ui.components.SectionLabel
import com.ravenxud.allegro.ui.screens.settings.SettingGroup
import com.ravenxud.allegro.ui.screens.settings.SettingsEmptyHint
import com.ravenxud.allegro.ui.screens.settings.SettingsHeader
import com.ravenxud.allegro.ui.screens.settings.SettingsSectionHeader
import com.ravenxud.allegro.ui.screens.settings.buildSettingsSections

/**
 * 设置页：SmallTopAppBar + Card(BasicComponent) 组件组，
 * 主题/搜索引擎用 RadioButtonPreference，数据清理用 ArrowPreference。
 */
@Composable
fun SettingsScreen(
    settings: SettingsRepository,
    adBlock: AdBlockRepository,
    update: UpdateRepository,
    onBack: () -> Unit,
    onClearData: () -> Unit,
    onOpenSync: () -> Unit = {},
    onOpenSiteRules: () -> Unit = {},
    onOpenShaderSmoke: () -> Unit = {},
    onOpenLicenses: () -> Unit = {},
    onOpenNavPilot: () -> Unit = {},
    onTextZoomChange: (Int) -> Unit = {},
) {
    val theme by settings.themeMode.collectAsState()
    val engineId by settings.searchEngineId.collectAsState()
    val context = LocalContext.current
    // 配置变化时 context 里的 resources 可能是旧的，用 Compose 的 LocalResources 才符合 lint 要求
    val resources = androidx.compose.ui.platform.LocalResources.current
    val scope = rememberCoroutineScope()
    val blockEnabled by adBlock.enabled.collectAsState()
    val blockedCount by adBlock.blocked.collectAsState()
    val showHomeBookmarks by settings.homeBookmarksEnabled.collectAsState()
    val textZoom by settings.textZoom.collectAsState()
    val reduceMotion by settings.reduceMotion.collectAsState()
    var showZoomDialog by remember { androidx.compose.runtime.mutableStateOf(false) }
    val alwaysDesktop by settings.alwaysDesktop.collectAsState()
    val desktopUa by settings.desktopUa.collectAsState()
    val updateState by update.state.collectAsState()
    val repoInput = remember { androidx.compose.runtime.mutableStateOf(settings.updateRepo()) }

    // 内核信息（系统 WebView 版本/提供方）
    // 0.98.3：`WebView.getCurrentWebViewPackage()` 是跨进程 Binder 调用，可能耗时数十 ms。
    // 原先放在 remember 里 → 首帧同步阻塞（设置页"明显顿一下"、其他页不明显的原因）。
    // 改为先给占位值，首帧后再异步取。
    var kernel by remember { androidx.compose.runtime.mutableStateOf("…" to "…") }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kernel = runCatching {
            val info = android.webkit.WebView.getCurrentWebViewPackage()
            (info?.versionName ?: "未知") to (info?.packageName ?: "未知")
        }.getOrDefault("未知" to "未知")
    }
    val updating by adBlock.updating.collectAsState()
    var updateMessage = remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    // 0.98.3：getPackageInfo 也是 Binder 调用，同样移出首帧
    var version by remember { androidx.compose.runtime.mutableStateOf("") }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        version = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
    }

    // 方案 B：内容铺满整屏并从顶栏下穿过，顶栏浮在上面（AllegroTopBar 自带发丝线）
    // 顶栏玻璃需要一份被记录的页面内容层，故背景色 + 滚动内容一起进 layerBackdrop。
    var query by remember { mutableStateOf("") }
    // 只按「分组标题 + 关键词」过滤：设置项太多，逐控件过滤反而更难找
    fun match(vararg keywords: String): Boolean {
        val q = query.trim()
        return q.isEmpty() || keywords.any { it.contains(q, ignoreCase = true) }
    }

    val wallpaper by settings.wallpaperUri.collectAsState()
    val wallpaperSource by settings.wallpaperSource.collectAsState()
    val pickWallpaper = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            settings.setWallpaperUri(uri.toString())
        }
    }

    // 0.99.0：**设置页彻底去掉玻璃录制**。
    //
    // 前三次尝试（0.98.1 延后录制 / 0.98.3 移 Binder / 0.98.4 自建外壳补齐）都没解决卡顿，
    // 根因是"延后录制"只是把整页离屏录制（~10MB）从首帧**挪到第 3 帧**——
    // 用户感知仍是"进去后顿一下"。录制本身只要发生就会顿。
    //
    // 而 ANIMATION_RULES 早就写明："玻璃只服务悬浮 chrome 与首页内容卡；
    // 设置行、长列表和大面积正文仍用实色 surface"。设置页是长列表 + 大量正文，
    // 用玻璃顶栏本身违反设计规则。所以正确做法是**不录制**，顶栏走实色。
    androidx.compose.runtime.LaunchedEffect(Unit) {
        com.ravenxud.allegro.util.DiagLog.log(
            "nav-frame",
            "设置 at=${android.os.SystemClock.uptimeMillis()}",
        )
    }
    // 1.1.0 重写：数据驱动分组 + 吸顶搜索 + 自动分隔线。
    // 旧版是 635 行「26 个 if (match(...)) + 21 处手写 ComponentDivider」，
    // 分组标题纯文字、搜索框滚走就没了——见 docs/reviews/SETTINGS_REWRITE.md。
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val sections = buildSettingsSections(
        settings = settings,
        adBlock = adBlock,
        update = update,
        context = context,
        resources = resources,
        scope = scope,
        theme = theme,
        engineId = engineId,
        wallpaperSource = wallpaperSource,
        wallpaper = wallpaper,
        pickWallpaper = { pickWallpaper.launch(arrayOf("image/*")) },
        blockEnabled = blockEnabled,
        blockedCount = blockedCount,
        updating = updating,
        updateMessage = updateMessage.value,
        onUpdateMessage = { updateMessage.value = it },
        showHomeBookmarks = showHomeBookmarks,
        textZoom = textZoom,
        reduceMotion = reduceMotion,
        onShowZoomDialog = { showZoomDialog = true },
        alwaysDesktop = alwaysDesktop,
        desktopUa = desktopUa,
        repoInput = repoInput,
        updateState = updateState,
        kernel = kernel,
        version = version,
        onOpenSync = onOpenSync,
        onOpenSiteRules = onOpenSiteRules,
        onOpenShaderSmoke = onOpenShaderSmoke,
        onOpenLicenses = onOpenLicenses,
        onOpenNavPilot = onOpenNavPilot,
        onClearData = onClearData,
    )
    val visibleSections = sections.filter { it.matches(query) }
    // 1.2.0：折叠头部。滚动 88dp 走完 0→1；越界即保持折叠。
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val collapsePx = with(density) { 88.dp.toPx() }
    val collapseProgress = androidx.compose.runtime.remember(listState, collapsePx) {
        androidx.compose.runtime.derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) {
                1f
            } else {
                (listState.firstVisibleItemScrollOffset / collapsePx).coerceIn(0f, 1f)
            }
        }
    }

    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        androidx.compose.foundation.layout.Box(
            Modifier
                .fillMaxSize()
                .background(MiuixTheme.colorScheme.background),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
                // 顶部留出「顶栏 + 搜索框」的完整高度，内容从折叠头部下方开始
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    top = com.ravenxud.allegro.ui.screens.settings.SettingsHeaderReservedHeight,
                    bottom = 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(Dimens.GroupGap),
            ) {
                if (visibleSections.isEmpty()) {
                    item(key = "settings-empty") {
                        androidx.compose.foundation.layout.Box(Modifier.animateItem()) {
                            SettingsEmptyHint(query)
                        }
                    }
                }

                visibleSections.forEach { section ->
                    // 1.3.2：加 animateItem——搜索过滤时分组淡入淡出并平滑位移，
                    // 不再"一整片瞬间消失/出现"
                    item(key = "h-${section.title}") {
                        androidx.compose.foundation.layout.Box(
                            Modifier
                                .animateItem()
                                .padding(horizontal = Dimens.PagePadding),
                        ) { SettingsSectionHeader(section) }
                    }
                    item(key = "g-${section.title}") {
                        androidx.compose.foundation.layout.Box(
                            Modifier
                                .animateItem()
                                .padding(horizontal = Dimens.PagePadding),
                        ) { SettingGroup(rows = section.rows) }
                    }
                }
            }
        }

        // 1.2.0：折叠头部（搜索框上浮收缩 + 标题左移 + 渐隐代替发丝线）
        SettingsHeader(
            progress = collapseProgress.value,
            title = stringResource(R.string.screen_settings),
            query = query,
            onQueryChange = { query = it },
            onBack = onBack,
        )

        com.ravenxud.allegro.ui.components.ZoomDialog(
            show = showZoomDialog,
            current = textZoom,
            onDismiss = { showZoomDialog = false },
            onConfirm = { onTextZoomChange(it) },
        )
    }
}
