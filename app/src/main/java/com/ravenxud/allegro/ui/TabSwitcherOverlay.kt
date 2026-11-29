package com.ravenxud.allegro.ui

import com.ravenxud.allegro.ui.theme.Spacing
import com.ravenxud.allegro.ui.theme.IconSize
import com.ravenxud.allegro.ui.theme.Dimens
import androidx.compose.animation.core.tween
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import com.ravenxud.allegro.ui.theme.Shapes
import com.ravenxud.allegro.ui.theme.TypeScale
import com.ravenxud.allegro.ui.theme.squircle
import com.ravenxud.allegro.ui.theme.AllegroIcons
import android.graphics.Bitmap
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.ravenxud.allegro.R
import com.ravenxud.allegro.browser.BrowserState
import com.ravenxud.allegro.browser.TabState
import com.ravenxud.allegro.ui.components.MiuixSheet
import com.ravenxud.allegro.ui.components.pressScale
import com.ravenxud.allegro.ui.components.SheetRow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Sort
import top.yukonga.miuix.kmp.icon.extended.Recent
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.ravenxud.allegro.ui.motion.breathingOverlay

/**
 * 标签切换器：Stub → Grid 缩放 + 背景模糊。
 *
 * 动画由 `updateTransition` 驱动：首帧拿到尺寸、被打断时自动反向，
 * 不依赖 Animatable 的手动 snap，避免"硬切"。
 */
/** 标签页展示排序：只影响展示顺序，不改底层 tabs 顺序与 WebView 池索引。 */
enum class TabSort(val label: String) {
    RECENT("按打开时间"),
    TITLE("按标题"),
    SITE("按网站"),
}

private fun List<TabState>.bySort(sort: TabSort): List<TabState> = when (sort) {
    TabSort.RECENT -> this
    TabSort.TITLE -> sortedBy { it.title.lowercase() }
    TabSort.SITE -> sortedBy {
        runCatching { java.net.URI(it.url).host }.getOrNull().orEmpty().lowercase()
    }
}

@Composable
fun TabSwitcherOverlay(
    visible: Boolean,
    stub: Bitmap?,
    /** 清晰缩略图（720 宽、无模糊）：卡片用它，背景仍用预模糊的 [stub]。 */
    thumb: Bitmap? = null,
    /** 0.86.6：全分辨率整屏快照，飞行转场用它（缩小/放大都清晰）。 */
    fullShot: Bitmap? = null,
    /** 1.21.1：预渲染的"新标签页"图（首页可见时抓的，跨页面复用）。 */
    homeShot: Bitmap? = null,
    progressProvider: () -> Float,
    state: BrowserState,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
    /** 1.19.5：只创建标签（新页面在面板下方开始渲染），不卸载面板。 */
    onNewPrepare: () -> Unit,
    /** 1.19.5：面板淡出完成后卸载。 */
    onNewCommit: () -> Unit,
    onNewPrepareIncognito: () -> Unit,
    onNewCommitIncognito: () -> Unit,
    onReopen: () -> Unit,
    recentClosed: List<com.ravenxud.allegro.data.entity.ClosedTabEntity> = emptyList(),
    onRestoreClosed: (com.ravenxud.allegro.data.entity.ClosedTabEntity) -> Unit = {},
    onDismiss: () -> Unit,
    onDismissed: () -> Unit,
    onCloseOthers: (String) -> Unit,
    onMoveToGroup: (String) -> Unit,
    onCopyLink: (String) -> Unit,
    onMove: (Int, Int) -> Unit,
    simplify: Boolean = false,
    /**
     * 1.29.0-canary：**用 Canvas 绘制飞行转场**（实验）。
     *
     * 原来用两层 `Modifier.layout`，每帧进度变化要 measure/layout 两次；
     * Canvas 版布局恒定，只在 draw 阶段按进度画图 → 零 measure/layout。
     * 关掉即回退到旧实现（视觉参数完全一致）。
     */
    canvasFlight: Boolean = false,
) {
    var showRecent by remember { mutableStateOf(false) }
    var sort by remember { mutableStateOf(TabSort.RECENT) }
    var lockedIndex by remember { mutableStateOf(0) }
    var menuTab by remember { mutableStateOf<TabState?>(null) }
    // 关闭动画：先标记 closing，卡片自己缩掉/淡出后再真正移除（否则是"啪"一下消失）
    val closingIds = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    var dismissed by remember { mutableStateOf(true) }
    var openedAt by remember { mutableLongStateOf(0L) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(visible) {
        if (visible) {
            openedAt = android.os.SystemClock.uptimeMillis()
            runCatching { gridState.scrollToItem(0) }
            dismissed = false
            lockedIndex = state.tabs.indexOfFirst { it.id == state.activeTabId }.coerceAtLeast(0)
        }
    }
    LaunchedEffect(visible) {
        if (!visible) {
            // 只在"进度归零"这一件事上等待；读值发生在 snapshotFlow 里，不触发重组
            androidx.compose.runtime.snapshotFlow { progressProvider() }
                .firstOrNull { it <= 0.001f }
            if (!dismissed) {
                dismissed = true
                onDismissed()
            }
        }
    }

    // 关键：关闭且收尾完成后必须不渲染。
    // 否则全屏遮罩（可点击）会常驻视图树，把整个 App 的触摸都吞掉。
    if (!visible && dismissed) return

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenWidth = constraints.maxWidth.toFloat()
        val screenHeight = constraints.maxHeight.toFloat()
        val density = LocalDensity.current
        val statusTop = WindowInsets.statusBars.getTop(density).toFloat()
        // 0.86.0：层级模型重做——管理页是网页的下一层，网页+底栏整体缩成卡片（真实 WebView），
        // 不再需要 start/target 飞行矩形与截图飞行元素。gridCardRect 仍共享给 BrowserScreen 用。
        val pp = progressProvider
        val padPx = 12f * density.density
        val gapPx = 8f * density.density
        val cardWidthPx = (screenWidth - padPx * 2 - gapPx) / 2f
        // 1.14.5：**卡片尺寸回到 0.72**。
        // 1.14.4 把卡片比例改成屏幕比例（0.46）导致卡片过高、一行占大半屏——方向错了。
        // 正确做法：卡片保持 0.72（大小合适），让**截图按 0.72 裁剪**去匹配卡片。
        val cardRatio = 0.72f
        // 1.17.2：去掉 +26dp（卡片本体只有图片，标签名浮在间距里）
        val cardHeightPx = cardWidthPx / cardRatio

        // 1) 背景：主题底色 + 淡模糊截图（0.88.1 恢复可靠结构，不挖洞）
        // 1.20.6：底色改用 surfaceVariant + 不透明模糊图覆盖。
        // 原来纯 surface（浅色主题≈白），而网格 scale 从 0.94 放大到 1，
        // 缩小状态四周会露出这层白 → "屏幕一圈闪白"。
        Box(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surfaceVariant)) {
            if (stub != null && screenWidth > 0f) {
                Image(
                    bitmap = stub.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        // 方向感知：打开从 0.5 起、关闭降到 0
                        alpha = 0.5f * (if (visible) 0.75f + 0.25f * pp() else pp())
                        val bs = 0.99f + 0.01f * pp()
                        scaleX = bs
                        scaleY = bs
                    },
                )
            }
        }

        // 2) 遮罩（0.87.3）：统一黑罩改为主题 surface 纵向渐隐——顶部透一点网页氛围、
        //    底部更安静（承托新建胶囊与标题），浅色不再发灰、深色不发白。
        //    Brush 在外层记忆，drawBehind 内只读进度（GOTCHAS §15 不在 draw 里读 composable）
        val scrimSurface = MiuixTheme.colorScheme.surface
        val scrimBrush = remember(scrimSurface) {
            androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(
                    scrimSurface.copy(alpha = 0.10f),
                    scrimSurface.copy(alpha = 0.48f),
                ),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val p = pp().coerceIn(0f, 1f)
                    val dragFade = 1f - (dragOffset / screenHeight.coerceAtLeast(1f))
                        .coerceIn(0f, 0.7f)
                    drawRect(scrimBrush, alpha = p * dragFade)
                }
                .clickable(enabled = visible, onClick = onDismiss),
        )

        // 3) 网格：从 0.82 放大到 1
        Box(

            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onVerticalDrag = { change, amount ->
                            val atTop = gridState.firstVisibleItemIndex == 0 &&
                                gridState.firstVisibleItemScrollOffset == 0
                            if (atTop && amount > 0) {
                                change.consume()
                                dragOffset = (dragOffset + amount).coerceAtLeast(0f)
                            }
                        },
                        onDragEnd = {
                            if (dragOffset > with(density) { 96.dp.toPx() }) onDismiss()
                            else scope.launch { animate(dragOffset, 0f, animationSpec = com.ravenxud.allegro.ui.theme.Motion.Tabs.Snap) { v, _ -> dragOffset = v } }
                        },
                        onDragCancel = {
                            scope.launch { animate(dragOffset, 0f, animationSpec = com.ravenxud.allegro.ui.theme.Motion.Tabs.Snap) { v, _ -> dragOffset = v } }
                        },
                    )
                }
                .graphicsLayer {
                    // 1.12.0：网格缩放统一为**与飞行进度同源**的 0.94→1。
                    // 原来按"有没有截图"切换 0.86 / 0.92 两套基准——
                    // 切换瞬间两套不同步，就是"缩放割裂"的来源之一。
                    val p = pp()
                    // 1.20.6：**方向感知 alpha**。
                    //   打开（visible=true） ：0.62 → 1（不从 0 起，避免首帧露白）
                    //   关闭（visible=false）：1 → 0（必须归零，否则面板"啪"一下消失）
                    val base = if (visible) 0.62f else 0f
                    alpha = base + (1f - base) * p
                    // 1.20.6：**缩放从 0.98 起**（原来 0.94）。
                    // 0.94 时四周会露出背景层；0.98 露出极少且配合背景加深后不可见。
                    val scale = if (simplify) 1f else (0.98f + 0.02f * p)
                    scaleX = scale
                    scaleY = scale
                    translationY = dragOffset
                },
        ) {
            TabGrid(
                activeShot = fullShot,
                // 1.19.2：预渲染——面板打开时就已经把"新标签页"的样子准备好了。
                // 优先用已有空白标签（about:blank）的预览，那才是首页的真实样子；
                // 没有空白标签时退回整窗图/缩略图（此时新页面与当前页近似）。
                // 1.21.1：**优先用预渲染的首页图**。
                // 原来回退到 fullShot（当前网页）→ 扩散时显示的是当前页的模糊图，
                // 用户看到"模糊的当前网页"而不是"新标签页的样子"。
                newTabPreview = homeShot
                    ?: state.tabs.firstOrNull { it.url == "about:blank" }?.preview
                    ?: fullShot ?: thumb ?: stub,
                progressProvider = pp,
                onNewPrepare = onNewPrepare,
                onNewCommit = onNewCommit,
                onNewPrepareIncognito = onNewPrepareIncognito,
                onNewCommitIncognito = onNewCommitIncognito,
                sort = sort,
                onOpenRecent = { showRecent = true },
                onCycleSort = {
                    sort = when (sort) {
                        TabSort.RECENT -> TabSort.TITLE
                        TabSort.TITLE -> TabSort.SITE
                        TabSort.SITE -> TabSort.RECENT
                    }
                },
                state = state,
                gridState = gridState,
                cardWidthPx = cardWidthPx,
                cardHeightPx = cardHeightPx,
                onMove = onMove,
                onSelect = onSelect,
                onClose = { id ->
                    if (!closingIds.contains(id)) {
                        closingIds.add(id)
                        scope.launch {
                            kotlinx.coroutines.delay(120)
                            onClose(id)
                            closingIds.remove(id)
                        }
                    }
                },
                closingIds = closingIds,
                menuTabId = menuTab?.id,
                onMenuDismiss = { menuTab = null },
                onMenuCloseOthers = { menuTab?.let { onCloseOthers(it.id) }; menuTab = null },
                onMenuMoveToGroup = { menuTab?.let { onMoveToGroup(it.id) }; menuTab = null },
                onMenuCopyLink = { keepOpen -> menuTab?.let { onCopyLink(it.url) }; if (!keepOpen) menuTab = null },
                onMenuClose = { menuTab?.let { onClose(it.id) }; menuTab = null },
                onReopen = onReopen,
                onDismiss = onDismiss,
                onLongPress = { tab ->
                    // 打开面板的那一下按键如果被识别成长按，会"凭空"弹出卡片菜单
                    if (android.os.SystemClock.uptimeMillis() - openedAt > 300L) menuTab = tab
                },
            )
        }

        // 4) 飞行快照（0.88.1 恢复可靠结构）：整屏 → 当前卡片，全分辨率清晰。
        //    统一 spring 进度（e=p，与全局同曲线）；窗口层仅卡片大小裁剪 + 内容等比补偿；
        //    进出末端交叉淡出到真实页面。
        // 1.17.3：**飞行图优先用 preview**（与卡片显示的是同一张）。
        //
        // 原来优先用 fullShot（整窗大图），而卡片用的是 tab.preview（缩略图）——
        // 转场期间两张**内容不同**的图重叠，看起来像"两个标签页图片同时出现"。
        // 现在同源：飞行图 = 卡片图，重叠也看不出接缝。
        // 1.20.7：**飞行图改用整窗图并复制一份**。
        // 之前优先用 `activePreview`（tab.preview）—— 那张 bitmap 可能已被 LRU 淘汰/回收，
        // 渲染出来是纯白（用户截图里的白色方块）。
        // 现在：fullShot（面板打开时抓的整窗图，一定有效）优先，且 remember 复制一次，
        // 既不会每帧创建、也不会被别处的 recycle 影响。
        val flightBmp = androidx.compose.runtime.remember(fullShot) {
            val src = fullShot ?: thumb ?: stub
            src?.let { bmp -> runCatching { bmp.copy(android.graphics.Bitmap.Config.ARGB_8888, false) }.getOrNull() }
        }
        // 1.14.9：**条件里不读 progress**（审查发现的两个问题）：
        //   1) 组合期读 progressProvider() → 每帧重组整个覆盖层
        //   2) 关闭时 progress 从 1 起跳（1.0 < 0.999 = false）→ 飞行节点前几帧消失 → **闪一下**
        //
        // 现在：只由"面板是否仍在渲染"决定（本函数开头 `if (!visible && dismissed) return`
        // 保证了收尾完成后整棵树消失），所以：
        //   - 打开全程有快照
        //   - 关闭全程有快照（直到 dismissed）
        //   - 不读 progress，不触发重组
        // 1.16.4：**转场结束后立即移除飞行快照**。
        //
        // 用户观察："缩略图缩小后钉在那个地方，就算动下面对控件也不会被覆盖"——
        // 这就是飞行快照：它钉在 active 卡片的位置，不随网格滚动，
        // 把真实卡片的标题和按钮盖住了。
        //
        // 原来只在 `!visible && dismissed` 时移除，但转场结束时 visible=true、dismissed=false
        // → 快照永远留着。现在：进度到 1 时立即移除。
        // 1.18.0：**方向感知的显示条件**。
        //
        // 原来 `progressProvider() < 0.999f` 在**关闭时**失效：
        // 关闭起点 progress = 1.0 → `1.0 < 0.999` 为 false → 飞行图前几帧不渲染
        // → 直接看到网页，**放大方向没有圆角过渡**（你反馈的问题）。
        //
        // 现在：
        //   - 打开中（visible=true, p<1）   → 显示（缩小 + 圆角 0→20dp）
        //   - 打开完成（visible=true, p=1） → 移除（让卡片接管，避免快照钉在原位）
        //   - 关闭中（visible=false）       → 显示（放大 + 圆角 20dp→0，动画完整）
        //   - 关闭完成（dismissed）         → 整个组件已 return，自然移除
        // 1.28.0 性能（H1）：**把组合期读 progress 改成 derivedStateOf**。
        //
        // 原来条件里直接调 `progressProvider()`：
        // `progressProvider` 内部读 Animatable.value → 动画每帧变化 →
        // **整个 TabSwitcherOverlay 根每帧重组**，连带重算 bySort 排序、卡片参数、
        // 两个动态 layout 的 measure。这是打开面板最明确的掉帧热点。
        //
        // derivedStateOf 只在**计算结果变化时**才失效：
        // 打开时 p 从 0→1 只在跨过 0.999 那一刻翻转一次 → 只重组一次。
        val showFlight by androidx.compose.runtime.remember(flightBmp, visible) {
            androidx.compose.runtime.derivedStateOf {
                !(visible && progressProvider() >= 0.999f)
            }
        }
        if (flightBmp != null && screenWidth > 0f && showFlight) {
            // 1.29.0-canary：两条渲染路径，参数完全一致，只是"布局"vs"绘制"的区别
            if (canvasFlight) {
                // ---- Canvas 路径：零 measure/layout，只重绘 ----
                val activeIdxC = state.tabs.bySort(sort)
                    .indexOfFirst { it.id == state.activeTabId }.coerceAtLeast(0)
                val targetRectC = remember(screenWidth, screenHeight, activeIdxC, density.density, statusTop) {
                    gridCardRect(
                        screenWidth.toInt(), screenHeight.toInt(), activeIdxC,
                        density.density, statusTop,
                    )
                }
                // 1.29.0：`asImageBitmap()` 每次调用都新建包装对象，用 remember 固定
                val flightImg = remember(flightBmp) { flightBmp.asImageBitmap() }
                com.ravenxud.allegro.ui.motion.CanvasFlightImage(
                    image = flightImg,
                    progress = { pp() },
                    screenWidth = screenWidth,
                    screenHeight = screenHeight,
                    targetRect = { targetRectC },
                )
            } else {
            val flightDir = remember { floatArrayOf(0f, 1f) }
            // 1.14.9：下标必须来自**排序后**的列表（网格按 bySort 显示），
            // 否则 TITLE/SITE 排序时会飞到错卡上。
            val activeIdx2 = state.tabs.bySort(sort)
                .indexOfFirst { it.id == state.activeTabId }.coerceAtLeast(0)
            // 1.14.3：**布局缩放**——用 `layout` 改变窗口大小，内容用 Crop 保持比例。
            //
            // 原来用 `graphicsLayer` 缩放（scaleX/scaleY）——窗口在变形，图片被拉伸。
            // 现在：窗口大小随进度变化（lerpRect），内容用 Crop 裁切填充，
            // "缩小"是窗口变小、内容被裁剪，**不是内容被拉伸**。
            // 1.14.6：**等比缩放 + 裁剪窗口**，绝不放大内容。
            //
            // 之前的问题：
            //   - 图片裁成 0.72 比例(1080×1500)，转场起点框是全屏 0.45(1080×2400)
            //   - `ContentScale.Crop` 要填满高度 → 放大 1.6 倍 + 裁左右
            //   - 所以看到"字变大、左边被裁"（像拉伸）
            //
            // 现在：图片按**原始全屏尺寸**绘制，只用 graphicsLayer **等比缩放**（scaleX=scaleY），
            // 外面的 Box 做裁剪窗口。内容尺寸恒定，只有窗口在变 → 真正的"只裁剪不拉伸"。
            Box(
                Modifier.layout { measurable, _ ->
                    val e = pp().coerceIn(0f, 1f)
                    val lastP = flightDir[0]
                    if (e != lastP) { flightDir[1] = if (e > lastP) 1f else -1f; flightDir[0] = e }
                    val start = Rect(0f, 0f, screenWidth, screenHeight)
                    val target = gridCardRect(
                        screenWidth.toInt(), screenHeight.toInt(), activeIdx2,
                        density.density, statusTop,
                    )
                    val rect = lerpRect(start, target, e)
                    val w = rect.width.toInt().coerceAtLeast(1)
                    val h = rect.height.toInt().coerceAtLeast(1)
                    layout(w, h) {
                        measurable.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
                            .place(rect.left.toInt(), rect.top.toInt())
                    }
                }
                    .clipToBounds()
                    .graphicsLayer {
                        val e = pp().coerceIn(0f, 1f)
                        alpha = 1f
                        clip = true
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp * smoothstep(e))
                    },
            ) {
                // 内层：始终是**全屏尺寸的原图**，只用等比缩放适配当前窗口宽度
                Box(
                    Modifier
                        .layout { measurable, constraints ->
                            val e = pp().coerceIn(0f, 1f)
                            val start = Rect(0f, 0f, screenWidth, screenHeight)
                            val target = gridCardRect(
                                screenWidth.toInt(), screenHeight.toInt(), activeIdx2,
                                density.density, statusTop,
                            )
                            val rect = lerpRect(start, target, e)
                            // 等比缩放：图片现在就是屏幕比例（整窗），按宽度等比缩 → 永不变形
                            val scale = rect.width / screenWidth.coerceAtLeast(1f)
                            val scaledW = (screenWidth * scale).toInt()
                            val scaledH = (screenHeight * scale).toInt()
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                measurable.measure(
                                    androidx.compose.ui.unit.Constraints.fixed(scaledW, scaledH),
                                ).place(0, 0)
                            }
                        },
                ) {
                    Image(
                        bitmap = flightBmp.asImageBitmap(),
                        contentDescription = null,
                        // 原始全屏图按缩放后的尺寸绘制 → 内容比例恒定，不变形
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
                    }
        }

        MiuixSheet(
            visible = showRecent,
            onDismiss = { showRecent = false },
            title = "最近关闭的标签页",
            solid = true,
        ) {
            if (recentClosed.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(Spacing.page), contentAlignment = Alignment.Center) {
                    Text("没有最近关闭的标签", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
            } else {
                recentClosed.forEach { entity ->
                    SheetRow(
                        icon = AllegroIcons.Recent,
                        title = entity.title.ifBlank { entity.url },
                        value = runCatching { java.net.URI(entity.url).host }.getOrNull(),
                        onClick = {
                            onRestoreClosed(entity)
                            showRecent = false
                        },
                    )
                }
            }
        }
    }
}

internal fun gridCardRect(
    width: Int,
    height: Int,
    index: Int,
    density: Float,
    topInset: Float = 0f,
    screenRatio: Float = width.toFloat() / height.coerceAtLeast(1),
): Rect {
    if (width <= 0) return Rect.Zero
    val pad = 12f * density
    // 1.17.2：**横纵间距分开**——纵向 26dp 给悬浮标签名留空间，横向仍 8dp。
    // 这两处必须与网格的 Arrangement.spacedBy 完全一致，否则转场目标位置错误
    // → 一镜到底会错位、表现为硬切。这是之前多版失败的底层限制之一。
    val hSpacing = 8f * density
    val vSpacing = 34f * density
    val header = (56f + 12f) * density
    val cardWidth = (width - pad * 2 - hSpacing) / 2f
    // 1.20.9：item 高度 = 标签区(20dp) + 图片高度；返回的矩形**只取图片区**
    // （飞行快照不该盖住标签名）。
    val labelH = 20f * density
    val cardHeight = cardWidth / 0.72f
    val itemHeight = labelH + cardHeight
    val row = index / 2
    val col = index % 2
    val left = pad + col * (cardWidth + hSpacing)
    val top = topInset + header + row * (itemHeight + vSpacing) + labelH
    return Rect(left, top, left + cardWidth, top + cardHeight)
}

private fun easeOutBack(t: Float): Float {
    val c1 = 1.28f
    val c3 = c1 + 1f
    val x = t - 1f
    return 1f + c3 * x * x * x + c1 * x * x
}

private fun smoothstep(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * 飞行转场的强调减速曲线（0.05, 0.7, 0.1, 1）。
 * 纯函数（Easing.transform 不是 @Composable），可在 graphicsLayer 里每帧调用。
 * 与 Motion.Easing 分开：这是手势进度插值，不是补间 spec，放调用处更直观。
 */


internal fun lerpRect(start: Rect, end: Rect, t: Float): Rect = Rect(
    left = start.left + (end.left - start.left) * t,
    top = start.top + (end.top - start.top) * t,
    right = start.right + (end.right - start.right) * t,
    bottom = start.bottom + (end.bottom - start.bottom) * t,
)

@Composable
private fun TabGrid(
    activeShot: Bitmap? = null,
    /** 1.19.2：新建标签页扩散时用作背景的预览图（面板打开时就已准备好，即"预渲染"）。 */
    newTabPreview: Bitmap? = null,
    progressProvider: () -> Float,
    sort: TabSort,
    onCycleSort: () -> Unit,
    state: BrowserState,
    gridState: LazyGridState,
    cardWidthPx: Float,
    cardHeightPx: Float,
    closingIds: List<String> = emptyList(),
    menuTabId: String?,
    onMenuDismiss: () -> Unit,
    onMenuCloseOthers: () -> Unit,
    onMenuMoveToGroup: () -> Unit,
    onMenuCopyLink: (Boolean) -> Unit,
    onMenuClose: () -> Unit,
    onMove: (Int, Int) -> Unit,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
    /** 1.19.5：只创建标签，不卸载面板（新页面在下方开始渲染）。 */
    onNewPrepare: () -> Unit,
    /** 1.19.5：面板淡出完成后卸载。 */
    onNewCommit: () -> Unit,
    onNewPrepareIncognito: () -> Unit,
    onNewCommitIncognito: () -> Unit,
    onReopen: () -> Unit,
    onOpenRecent: () -> Unit = {},
    onDismiss: () -> Unit,
    onLongPress: (TabState) -> Unit,
) {
    var showHeaderMenu by remember { mutableStateOf(false) }
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    val spacingPx = with(LocalDensity.current) { 8.dp.toPx() }
    // 1.20.9：卡片 item 的真实尺寸（标签区 20dp + 纵向间距 34dp），用于拖拽行判定
    val labelPx = with(LocalDensity.current) { 20.dp.toPx() }
    val vSpacingPx = with(LocalDensity.current) { 34.dp.toPx() }
    // 1.19.0：**新建标签页的圆形扩散**——从"新标签"按钮位置铺开整个面板。
    // revealP = -1 未激活；0..1 扩散进度。
    var revealP by remember { androidx.compose.runtime.mutableFloatStateOf(-1f) }
    // 1.19.1：记录按钮**矩形**（一镜到底要从按钮大小扩展到全屏，不只是中心点）
    var revealRect by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val revealScope = androidx.compose.runtime.rememberCoroutineScope()

    // 必须透明：否则这张不透明面会把下面的"模糊页面背景"整块盖住（观感像白闪/遮罩）
    Surface(Modifier.fillMaxSize(), color = Color.Transparent) {
      Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = Spacing.m)) {
            // 0.87.2：顶栏轻玻璃化——半透明浮层（下面是已有预模糊 stub，不接新 Backdrop），
            // 28dp 圆角 + 1dp 细描边；按钮改透明底；总高仍 68dp（垂直 12 + 内容 44 不变）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Spacing.m)
                    .clip(Shapes.FloatingPanel)
                    .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.78f))
                    .border(
                        1.dp,
                        MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                        Shapes.FloatingPanel,
                    )
                    .padding(horizontal = Spacing.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.tabs_title, state.tabs.size),
                    fontSize = TypeScale.Title,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                // 透明底 44dp 圆钮：更多
                Box(
                    Modifier
                        .size(Dimens.CircleButton)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .pressScale()
                        .clickable { showHeaderMenu = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AllegroIcons.More,
                        contentDescription = "更多",
                        modifier = Modifier.size(IconSize.small),
                        tint = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.84f),
                    )
                }
                Spacer(Modifier.width(Spacing.s))
                // 透明底 44dp 圆钮：关闭
                Box(
                    Modifier
                        .size(Dimens.CircleButton)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .pressScale()
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AllegroIcons.Close,
                        contentDescription = stringResource(R.string.cd_close),
                        modifier = Modifier.size(IconSize.small),
                        tint = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.84f),
                    )
                }
            }

            if (state.tabs.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.tabs_empty),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            } else {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    // 1.17.2：纵向 8 → 26dp，给卡片上方的悬浮标签名留空间（不压缩图片）
                    // 1.17.5：26 → 34dp，标签名浮在卡片上方（offset -18dp + 文字高度）
                    verticalArrangement = Arrangement.spacedBy(34.dp),
                ) {
                    val shown = state.tabs.bySort(sort)
                    itemsIndexed(shown, key = { _, it -> it.id }) { index, item ->
                        TabCard(
                            // 增删/重排交给 LazyGrid 自己做位移动画
                            modifier = Modifier.animateItem(),
                            // 20ms/张的错峰：在绘制层折算，组合期不读进度
                            cardIndex = index,
                            progressProvider = progressProvider,
                            menuOpen = menuTabId == item.id,
                            onMenuDismiss = onMenuDismiss,
                            onMenuCloseOthers = onMenuCloseOthers,
                            onMenuMoveToGroup = onMenuMoveToGroup,
                            onMenuCopyLink = onMenuCopyLink,
                            onMenuClose = onMenuClose,
                            tab = item,
                            closing = closingIds.contains(item.id),
                            active = item.id == state.activeTabId,
                            activeShot = if (item.id == state.activeTabId) activeShot else null,
                            dragging = dragId == item.id,
                            dragOffset = if (dragId == item.id) dragOffset else Offset.Zero,
                            onSelect = { onSelect(item.id) },
                            onClose = { onClose(item.id) },
                            draggable = sort == TabSort.RECENT,
                            onLongPress = { onLongPress(item) },
                            onDragStart = {
                                dragId = item.id
                                dragOffset = Offset.Zero
                            },
                            onDrag = { delta ->
                                dragOffset += delta
                                val colShift = (dragOffset.x / (cardWidthPx + spacingPx)).roundToInt()
                                // 1.20.9：行高 = 图片高 + 标签区20dp + 纵向间距34dp
                                // （原来只算 cardHeightPx + spacingPx，与真实 item 高度不符 → 拖拽错位）
                                val rowStepPx = cardHeightPx + labelPx + vSpacingPx
                                val rowShift = (dragOffset.y / rowStepPx).roundToInt()
                                val target = (index + colShift + rowShift * 2)
                                    .coerceIn(0, state.tabs.lastIndex)
                                if (target != index) {
                                    onMove(index, target)
                                    dragOffset = Offset.Zero
                                }
                            },
                            onDragEnd = {
                                dragId = null
                                dragOffset = Offset.Zero
                            },
                        )
                    }
                }
            }

            // 0.87.1：底部操作区重做——主动作"新建标签页"主胶囊（primary），完成降中性；
            // 移除与顶栏重复的"N 个标签页"胶囊；左右与网格 12dp 边线对齐（去水平额外 padding）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(vertical = Spacing.m),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 主胶囊：新建标签页（占剩余宽度）；heightIn(min) 不裁字（GOTCHAS §2）
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = Dimens.PillHeight + 12.dp)
                        .clip(com.ravenxud.allegro.ui.theme.Shapes.Capsule)
                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.92f))
                        .pressScale()
                        // 1.19.0：记录按钮中心（扩散起点）
                        .onGloballyPositioned { c ->
                            val pos = c.positionInRoot()
                            revealRect = androidx.compose.ui.geometry.Rect(
                                pos.x, pos.y,
                                pos.x + c.size.width, pos.y + c.size.height,
                            )
                        }
                        // 1.19.0：**先播圆形扩散，结束后再真正新建**
                        .clickable {
                            if (revealP >= 0f) return@clickable
                            revealP = 0f
                            revealScope.launch {
                                // ① 矩形从按钮扩散铺满（预渲染图 + 模糊/暗化恢复）
                                animate(
                                    revealP, 1f,
                                    animationSpec = tween(
                                        420,
                                        easing = androidx.compose.animation.core.FastOutSlowInEasing,
                                    ),
                                ) { v, _ -> revealP = v }
                                // ② 创建标签：新页面在面板**下方**开始渲染
                                onNewPrepare()
                                // ③ **保持遮罩铺满**（显示的是"新标签页"预渲染图），
                                //    等 ~160ms 让新 WebView 完成首帧，然后直接切走。
                                //    不做淡出——淡出会让面板和新页面叠成重影（你截图里的糊状）。
                                // 1.20.1：**120 → 320ms**。
                                // WebView 是新建的（openTab），创建 + about:blank 首帧
                                // 通常要 150~300ms；120ms 就卸载 → 页面还没画出来 → 纯白闪屏。
                                kotlinx.coroutines.delay(320)
                                // ④ 直接卸载：遮罩内容 ≈ 新页面，切换在视觉上是连续的
                                onNewCommit()
                            }
                        }
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            AllegroIcons.Add,
                            stringResource(R.string.tabs_new),
                            tint = MiuixTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(IconSize.small),
                        )
                        Spacer(Modifier.width(Spacing.s))
                        Text(
                            stringResource(R.string.tabs_new),
                            color = MiuixTheme.colorScheme.onPrimary,
                            fontSize = TypeScale.Body,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
                // 次胶囊：隐身浏览
                Box(
                    Modifier
                        .heightIn(min = Dimens.PillHeight + 12.dp)
                        .clip(com.ravenxud.allegro.ui.theme.Shapes.Capsule)
                        .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.86f))
                        .pressScale()
                        // 1.19.5：与"新标签"同样的两阶段——扩散 → 创建 → 面板淡出 → 卸载
                        .clickable {
                            if (revealP >= 0f) return@clickable
                            revealP = 0f
                            revealScope.launch {
                                animate(
                                    revealP, 1f,
                                    animationSpec = tween(
                                        420,
                                        easing = androidx.compose.animation.core.FastOutSlowInEasing,
                                    ),
                                ) { v, _ -> revealP = v }
                                onNewPrepareIncognito()
                                // 1.19.6：同样保持遮罩铺满 + 等待，不做淡出（避免重影）
                                kotlinx.coroutines.delay(120)
                                onNewCommitIncognito()
                            }
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.tabs_incognito),
                        color = MiuixTheme.colorScheme.onSurface,
                        fontSize = TypeScale.Secondary,
                        maxLines = 1,
                    )
                }
                // 完成：中性 52dp 圆钮（退居次要层级）
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.86f))
                        .pressScale()
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AllegroIcons.Ok,
                        contentDescription = stringResource(R.string.action_done),
                        tint = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.size(IconSize.row),
                    )
                }
            }

        }

        // 头部溢出菜单：与 Column 同级（不参与 Column 的高度分配）
        MiuixSheet(
            visible = showHeaderMenu,
            onDismiss = { showHeaderMenu = false },
            title = "标签页",
            solid = true,
        ) {
            SheetRow(
                icon = AllegroIcons.Recent,
                title = "最近关闭的标签页",
                onClick = {
                    showHeaderMenu = false
                    onOpenRecent()
                },
            )
            SheetRow(
                icon = AllegroIcons.Sort,
                title = "排列方式",
                value = sort.label,
                onClick = onCycleSort,
            )
        }
        // 1.19.2：**新建标签页的一镜到底揭示层**。
        //
        // 不是纯色矩形，而是：
        //   1) 用面板打开时预渲染好的 newTabPreview 作为背景（"新标签页"的样子）
        //   2) 从按钮矩形 → 全屏的形变（layout 插值，不是缩放）
        //   3) 起点带**模糊 + 暗化 + 轻微下沉**，随进度恢复到清晰、明亮、满屏
        // 1.20.0：**预览图为 null 时也要有动画**（回退纯色）。
        // 原来 `&& newTabPreview != null` 会让低内存/无快照场景完全没有扩散效果。
        if (revealP >= 0f) {
            val p = revealP
            Box(
                Modifier
                    .layout { measurable, constraints ->
                        val W = constraints.maxWidth.toFloat()
                        val H = constraints.maxHeight.toFloat()
                        val end = androidx.compose.ui.geometry.Rect(0f, 0f, W, H)
                        val start = revealRect.takeIf { it.width > 0f } ?: end
                        fun mix(a: Float, b: Float): Float = a + (b - a) * p
                        val l = mix(start.left, end.left)
                        val t = mix(start.top, end.top)
                        val r = mix(start.right, end.right)
                        val b = mix(start.bottom, end.bottom)
                        val iw = (r - l).toInt().coerceAtLeast(1)
                        val ih = (b - t).toInt().coerceAtLeast(1)
                        layout(iw, ih) {
                            measurable.measure(
                                androidx.compose.ui.unit.Constraints.fixed(iw, ih),
                            ).place(l.toInt(), t.toInt())
                        }
                    }
                    .graphicsLayer {
                        // 圆角：按钮的 26dp → 全屏 0
                        val corner = (26f + (0f - 26f) * p) * density
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(corner)
                        clip = true
                    },
            ) {
                // 背景：新标签页预览（起点模糊，逐渐清晰）；无图时用面板底色兜底
                if (newTabPreview != null) {
                    Image(
                        bitmap = newTabPreview.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur((22.dp * (1f - p)).coerceAtLeast(0.dp)),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(Modifier.matchParentSize().background(MiuixTheme.colorScheme.surface))
                }
                // 暗化下沉：起点压暗，逐渐提亮
                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            androidx.compose.ui.graphics.Color.Black.copy(
                                alpha = 0.45f * (1f - p),
                            ),
                        ),
                )
            }
        }
      }
    }
}

@Composable
private fun TabCard(
    modifier: Modifier = Modifier,
    cardIndex: Int,
    progressProvider: () -> Float,
    menuOpen: Boolean,
    onMenuDismiss: () -> Unit,
    onMenuCloseOthers: () -> Unit,
    onMenuMoveToGroup: () -> Unit,
    onMenuCopyLink: (Boolean) -> Unit,
    onMenuClose: () -> Unit,
    tab: TabState,
    active: Boolean,
    activeShot: Bitmap? = null,
    closing: Boolean = false,
    dragging: Boolean,
    dragOffset: Offset,
    onSelect: () -> Unit,
    onClose: () -> Unit,
    draggable: Boolean,
    onLongPress: () -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
) {
    val shape = com.ravenxud.allegro.ui.theme.Shapes.Tile
    var offsetX by remember { mutableFloatStateOf(0f) }
    val closingProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (closing) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(180),
        label = "closing",
    )
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissWidth = with(density) { 120.dp.toPx() }

    Box(
        modifier
            .fillMaxWidth()
            .zIndex(if (dragging) 1f else 0f)
            .graphicsLayer {
                // 1.12.0：**错峰只给透明度，不给缩放**。
                // 原来卡片的缩放还带 easeOutBack（回弹），与网格整体缩放不同步，
                // 视觉上"两层缩放打架"。现在卡片只淡出+轻微上移，缩放交给网格整体。
                val stagger = (cardIndex.coerceAtMost(6)) * 0.05f
                val raw = ((progressProvider() - stagger) / 0.62f).coerceIn(0f, 1f)
                val fade = smoothstep(raw)
                val closeFade = 1f - closingProgress
                alpha = fade * closeFade
                translationX = dragOffset.x
                translationY = dragOffset.y + (1f - fade) * 12f
                val s0 = if (dragging) 1.04f else 1f
                val s = s0 * (1f - 0.12f * closingProgress)
                scaleX = s
                scaleY = s
            }
            .pointerInput(tab.id, draggable) {
                if (!draggable) return@pointerInput
                detectDragGesturesAfterLongPress(
                    onDragStart = { onDragStart() },
                    onDrag = { change, amount ->
                        change.consume()
                        onDrag(amount)
                    },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() },
                )
            },
    ) {
        // 不用 Surface/Card：它们的默认 elevation 会在卡片外画一圈阴影（截图里的"诡异描边"），
        // 且 Miuix Surface 不吃 shape 参数，圆角会与缩略图不一致。
        Box(
            Modifier
                .fillMaxWidth()
                // 1.24.0：加上 Canvas 涟漪（卡片大，涟漪反馈明显）
                .pressScale(ripple = true)
                // 1.16.2：**squircle → 标准 clip**（排除 miuix squircleClip 的嫌疑）。
                //
                // 日志证明两张卡片布局完全一致（tabcard h=871 / tabtitle h=105×548），
                // 但 active 的标题行画不出来 —— 只剩裁剪源没排除，
                // 这就是根 Box 上最后一个 clip。
                // 注意它在 pressScale（graphicsLayer 缩放）之后，clip 坐标系可能被污染。
                // 1.17.5：根 Box 不 clip（标签名要浮到卡片上方，被 clip 会裁掉）
                // 1.17.1：**去掉根 Box 背景**——它就是标签名所在的那条"白条"。
                // 现在卡片本体只有图片，标签名浮在面板底色上（卡片外）。
                // 1.15.6：恢复成普通点击（关闭按钮已移到标题行，
                // 不再需要"右上角区域判断"那套 workaround）。
                .combinedClickable(
                    onClick = onSelect,
                    onLongClick = onLongPress,
                )
                // 1.18.1：**closing 时偏移平滑归零**。
                //
                // 1.20.8：**左滑改用"轻微位移 + 缩小淡出"，不再大幅平移**。
                //
                // 原来用 `.offset { translationX = offsetX }` 把卡片整体移出去，
                // 但 LazyGrid 的 item 有边界裁剪 → 左半被切掉（你截图里的"半张卡片"）。
                // 现在：最多平移 18dp（仍在 item 内），主要靠**缩小 + 淡出**表达"被拖走"。
                // 1.20.9：**给标签名留出 item 内的空间**。
                // 标签名用 offset(y=-18dp) 浮在卡片上方，但 item 高度只有图片高度
                // → 标签名画到 item 边界外 → 被 LazyGrid 裁掉（"顶部标题被挡住"）。
                // 加 20dp 顶部内边距后，标签名落在 item 内，不再被裁。
                .padding(top = 20.dp)
                // 1.21.0：**位移改用 `offset`，不用 `graphicsLayer`**。
                //
                // 真正原因：`graphicsLayer` 会把内容渲染到**离屏图层**，
                // 图层大小 = 组件大小 → 平移超出图层边界的内容**被裁**
                // （这就是"卡片左边缘平直、圆角消失"的边界线，与 item 边界无关）。
                //
                // 而 `offset` 是布局修饰符，内容在父容器内平移、不建图层、不裁剪。
                // 位移上限取网格左右 padding（12dp）——正好到达 viewport 边缘，不会越界。
                .offset {
                    val p = (-offsetX / dismissWidth).coerceIn(0f, 1f)
                    val fade = (1f - closingProgress)
                    IntOffset((-12.dp.toPx() * p * fade).roundToInt(), 0)
                }
                .graphicsLayer {
                    // 缩放仍在 graphicsLayer（缩小不会超出图层边界，不会被裁）
                    val p = (-offsetX / dismissWidth).coerceIn(0f, 1f)
                    val sw = 1f - 0.14f * p * (1f - closingProgress)
                    scaleX = sw
                    scaleY = sw
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            // 1.20.8：**累积不封顶**（滑多远都算，判定更灵敏），
                            // 但显示时用上面的阻尼（最多移 18dp），不会移出 item 边界。
                            offsetX = (offsetX + amount).coerceAtMost(0f)
                        },
                        onDragEnd = {
                            if (offsetX < -dismissWidth * 0.6f) onClose()
                            else scope.launch { animate(offsetX, 0f, animationSpec = com.ravenxud.allegro.ui.theme.Motion.Tabs.Snap) { v, _ -> offsetX = v } }
                        },
                        onDragCancel = {
                            scope.launch { animate(offsetX, 0f, animationSpec = com.ravenxud.allegro.ui.theme.Motion.Tabs.Snap) { v, _ -> offsetX = v } }
                        },
                    )
                },
        ) {
            // Luna 形态：卡面只有预览，标题与关闭放到卡外/卡角，避免一屏只放得下两张
            // 1.17.5：**Column → Box**。原来 Column = 标签名 + 图片两行，
            // 卡片总高度 = 标签名 + 图片 ≠ gridCardRect 的 0.72 比例
            // → LazyGrid 分配的 item 高度不够 → 卡片底部被裁（截图第三张卡片底部是直的）。
            // 现在卡片本体只有图片（0.72 固定高度），标签名用负 offset 浮到上方，不占高度。
            Box {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 1.15.8：`aspectRatio` → **显式固定高度**。
                        //
                        // aspectRatio 的高度是"算出来"的，一旦子项固有尺寸更大就可能被撑破
                        // （旧版 active 卡片预览区被撑到 860，正常应是 764）。
                        // 改用 BoxWithConstraints 里的实际宽度算死高度，再也不会变。
                        .height(
                            with(LocalDensity.current) {
                                // 屏幕宽 → 两列卡片宽 → 0.72 比例高度（自包含，不依赖外部参数）
                                val screenW = androidx.compose.ui.platform.LocalConfiguration
                                    .current.screenWidthDp.dp.toPx()
                                val pad = 12.dp.toPx()
                                val gap = 8.dp.toPx()
                                // 1.17.0：**恢复纯粹的 0.72 比例高度**（去掉标题区 +34dp）。
                                // 标题已移到卡片外（Column 第一行），图片不再需要留空间。
                                ((screenW - pad * 2 - gap) / 2f / 0.72f).toDp()
                            },
                        )
                        // 1.16.1: **去掉预览 Box 的 clip** —— 它会连标题行一起裁掉。
                        // 日志证明布局正确（card h=871 / title h=105），只有裁剪能解释内容缺失。
                        // 圆角改由内部 Canvas 自己做（见下方），标题行就不会被波及。
                        // 1.15.7：**强制裁剪** —— 真正的 bug 在这里。
                        //
                        // active 卡片用的是 `activeShot`（整窗大图，density/尺寸与其他不同），
                        // Image 的固有尺寸把 Box 撑大 → 图片溢出到下方的标题行，
                        // 把标题和 X 全盖住了（所以"只有蓝框那张缺 X"）。
                        // 前 7 版我都在挪 X 的位置，没意识到是图片溢出了容器。
                        .clipToBounds()
                        // 1.17.5：根 Box 不再 clip，圆角由卡片本体自己做
                        .clip(com.ravenxud.allegro.ui.theme.Shapes.Tile)
                        // 1.20.5：surfaceVariant 在浅色主题下≈纯白；preview 为 null 的那一瞬
                        // 就露白。改用明显的淡蓝底。
                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)),
                ) {
                    // 1.17.3：删除背景**只在滑动时显示**（offsetX < 0）。
                    // 原来无条件画 16% 红色 → 卡片内侧一圈粉红底（你看到的边框）。
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            // 1.20.0：**加 2px 阈值**——回位后 offsetX 的浮点残余会让 alpha 略大于 0，
                            // 红色底/垃圾桶会"依然在"。现在小于 2px 直接判为 0。
                            .graphicsLayer {
                                alpha = if (offsetX < -2f) {
                                    (-offsetX / dismissWidth).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                            }
                            .background(MiuixTheme.colorScheme.error.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        Icon(
                            AllegroIcons.Delete,
                            contentDescription = stringResource(R.string.cd_close),
                            modifier = Modifier.padding(end = 20.dp),
                            tint = MiuixTheme.colorScheme.error,
                        )
                    }


                    // 1.15.5：**选中态淡罩移到最底层**（在 Image 之前）。
                    //
                    // 你反馈"只有蓝框那张（active）完全没 X" → 锁定是 active 分支造成的。
                    // 原来那个 Box 同时画 background(6%) + border(2dp)，作为子项绘在 Image 之后；
                    // 虽然很淡，但它确实是 active 独有的额外一层。
                    // 现在拆开：淡罩放在最底层（绝不遮挡），描边仍留在最上层。
                    if (active) {
                        // 1.26.0：**呼吸强调**——当前标签的淡罩缓慢起伏
                        // 1.28.0 性能：改用 drawBehind（绘制阶段），不再每帧重组卡片
                        Box(
                            Modifier
                                .matchParentSize()
                                .breathingOverlay(
                                    color = MiuixTheme.colorScheme.primary,
                                    min = 0.05f,
                                    max = 0.11f,
                                ),
                        )
                    }

                    // 0.88.1：恢复可靠结构——当前卡片显示全屏快照/缩略图
                    // 1.16.3：**active 卡片也用缩略图**（不用整窗 activeShot）。
                    //
                    // 日志证明两张卡片布局一致（h=871），但 active 图片仍撑高预览区。
                    // 唯一剩下的差异：active 用的是整窗大图（1080×2400），其他是小缩略图（480）。
                    // 现在统一用 tab.preview（480 宽缩略图），彻底消除 intrinsic 尺寸差异。
                    //
                    // 代价：active 预览清晰度略低（480px），但缩略图本来就够用。
                    // 转场飞行图仍用整窗大图（那是另一层，不受影响）。
                    // 1.20.1：**active 卡片优先用 activeShot**。
                    //
                    // 之前统一用 `tab.preview`，但它只在"切换标签/刷新面板"时才生成；
                    // 刚打开网站就点管理页 → preview 还是 null → **卡片全空白**（你截图二）。
                    // activeShot 是面板打开时抓的整窗图，一定有。
                    val preview = if (active) (activeShot ?: tab.preview) else tab.preview
                    if (preview != null) {
                        // 1.14.8：**回到 Crop**（填满卡片，不留白边）。
                        // 1.14.7 误改成 Fit，导致左右出现白边。
                        // 1.17.3：**Canvas.drawImage → Image + ContentScale.Crop**。
                        //
                        // Canvas.drawImage(dstSize = 画布尺寸) 会**强制拉伸填满**、不保持比例
                        // → 就是你看到的"画面被压缩"。
                        // Image + Crop 会自动等比缩放并裁切多余部分，比例正确。
                        // 1.17.4：**Crop 改为顶部对齐**（原来默认居中，把网页开头顶部裁掉了）。
                        // 卡片是 0.72 比例，页面缩略图约 0.45，Crop 必须裁掉上下；
                        // 居中裁 → 顶部内容（标题栏等）丢失；顶部对齐 → 保留网页开头，裁底部。
                        Image(
                            bitmap = preview.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier.matchParentSize(),
                            alignment = Alignment.TopCenter,
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        // 0.85.4：无预览占位更美观——主题色淡渐变底 + 图片图标（原来是 Copy 图标，语义不符）
                        Box(
                            Modifier
                                .matchParentSize()
                                .background(
                                    androidx.compose.ui.graphics.Brush.verticalGradient(
                                        listOf(
                                            MiuixTheme.colorScheme.primary.copy(alpha = 0.07f),
                                            MiuixTheme.colorScheme.surfaceVariant,
                                        ),
                                    ),
                                ),
                        )
                        Icon(
                            imageVector = AllegroIcons.Background,
                            contentDescription = null,
                            modifier = Modifier.align(Alignment.Center).size(30.dp),
                            tint = MiuixTheme.colorScheme.primary.copy(alpha = 0.35f),
                        )
                    }

                }

                // 1.17.5：标签名浮在卡片**上方外侧**（负 offset，不占卡片高度）
                // 1.22.0 修 S3：**无痕标签加标识**（原来和普通标签完全一样，用户分不清）
                Text(
                    text = buildString {
                        if (tab.incognito) append("🕶 ")
                        if (tab.url == "about:blank") {
                            append(stringResource(R.string.tab_new_page))
                        } else {
                            append(tab.title.ifBlank { tab.url })
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(y = (-20).dp)
                        .fillMaxWidth()
                        .padding(start = 6.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = TypeScale.Micro,
                    fontWeight = if (active) androidx.compose.ui.text.font.FontWeight.Medium else null,
                    color = if (active) MiuixTheme.colorScheme.primary
                    else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )

            }

        }

        // 长按菜单：锚定在本卡片旁边（不再是贴底 sheet）
        com.ravenxud.allegro.ui.components.AnchoredMenu(
            expanded = menuOpen,
            onDismiss = onMenuDismiss,
        ) {
            com.ravenxud.allegro.ui.components.MenuActionRow(
                icon = AllegroIcons.Close,
                label = stringResource(R.string.tabs_close_others),
                onClick = onMenuCloseOthers,
            )
            com.ravenxud.allegro.ui.components.MenuActionRow(
                icon = AllegroIcons.Folder,
                label = stringResource(R.string.move_to_group),
                onClick = onMenuMoveToGroup,
            )
            // C3：复制后图标短暂变 ✓（菜单不关闭）
            var copied by remember(menuOpen) { mutableStateOf(false) }
            LaunchedEffect(copied) {
                if (copied) {
                    kotlinx.coroutines.delay(600)
                    copied = false
                }
            }
            com.ravenxud.allegro.ui.components.MenuActionRow(
                icon = if (copied) AllegroIcons.Ok else AllegroIcons.Copy,
                label = if (copied) "已复制" else stringResource(R.string.tabs_copy_link),
                onClick = {
                    if (!copied) {
                        onMenuCopyLink(true)
                        copied = true
                    }
                },
            )
            com.ravenxud.allegro.ui.components.MenuActionRow(
                icon = AllegroIcons.Delete,
                label = stringResource(R.string.tabs_close_tab),
                onClick = onMenuClose,
            )
        }
    }
}
