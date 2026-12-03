package com.ravenxud.allegro.ui.components

import com.ravenxud.allegro.R
import androidx.compose.ui.res.stringResource
import com.ravenxud.allegro.ui.theme.Dimens
import com.ravenxud.allegro.ui.theme.IconSize
import com.ravenxud.allegro.ui.theme.Spacing
import com.ravenxud.allegro.ui.theme.Shapes
import com.ravenxud.allegro.ui.theme.TypeScale
import com.ravenxud.allegro.ui.theme.AllegroIcons
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ravenxud.allegro.ui.glass.appGlass
import com.ravenxud.allegro.ui.theme.Motion
import top.yukonga.miuix.kmp.basic.Icon
import com.ravenxud.allegro.ui.components.pressScale
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 统一底部面板（Luna 观感）：
 * - 32dp 大圆角卡片，**整块**玻璃（网页快照模糊 + 淡色 tint），能透出背后网页
 * - 顶部：拖拽条 + 左侧关闭圆钮 + 右侧胶囊动作区
 * - 内容默认走 4 列圆形图标网格（SheetGrid）
 * - 进场用弹簧（可打断、带一点过冲），出场用加速曲线
 *
 * 快照几何：**不测量面板位置**（`positionInWindow()` 在本工程里不可信，
 * 实测返回 top=2936 / win=4694，而屏幕只有 2672 高）。
 * 改为「快照自身宽高比 + 底对齐」：图宽 = 面板宽 = 屏宽，
 * 图高由 bitmap 比例推出，底边贴面板底（= 屏底）→ 与真实位置严格重合。
 */
@Composable
fun MiuixSheet(
    state: MutableTransitionState<Boolean>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    /** 背景捕获层；为 null 时走"网页快照"或纯色。 */
    backdrop: com.kyant.backdrop.Backdrop? = null,
    /** 网页快照（PixelCopy 整窗抓取）：有它就做半透明玻璃。 */
    snapshot: android.graphics.Bitmap? = null,
    /** 是否显示左上角关闭圆钮（Luna 主页菜单有）。 */
    showClose: Boolean = false,
    /** 右上角胶囊里的动作按钮。 */
    actions: @Composable RowScope.() -> Unit = {},
    /** 内容是否可纵向滚动（网格分页面板传 false）。 */
    scrollable: Boolean = true,
    /** true = 完全不透明（用于盖住自身界面的场景，如标签面板的溢出菜单）。 */
    solid: Boolean = false,
    /**
     * 0.99.2：**瞬时退场**——点击菜单项跳二级页时，菜单不做任何下滑/淡出动画，
     * 直接消失，视觉由二级页转场接管。
     *
     * 0.98.2 曾把它做成 80ms 快速下滑，但用户仍能看到"菜单往下走"这一下；
     * 跳页场景下这段位移没有信息量，反而是顿挫来源，所以彻底取消。
     */
    instantDismiss: Boolean = false,
    /**
     * 网页滚动位移（px）：玻璃跟着平移，做到零延迟跟手。
     *
     * 1.6.0：改为 **lambda**。原先这个值由 BrowserScreen 用 `collectAsState` 在根上订阅，
     * 菜单开着滚动时**每一帧都会重组整个浏览器根**。改成函数后，只在绘制时读取，只触发重绘。
     */
    scrollOffsetPx: () -> Int = { 0 },
    content: @Composable ColumnScope.() -> Unit,
) {
    val reduceMotionNow = Motion.reduceMotion(androidx.compose.ui.platform.LocalContext.current)
    Box(modifier.fillMaxSize()) {
        // 只负责接收"面板外点击"，不绘制任何颜色 —— 页面颜色/亮度完全不变
        AnimatedVisibility(
            visibleState = state,
            enter = fadeIn(tween(Motion.Duration.Instant)),
            exit = fadeOut(tween(Motion.Duration.Quick)),
        ) {
            Box(Modifier.fillMaxSize().clickable(onClick = onDismiss))
        }

        AnimatedVisibility(
            visibleState = state,
            modifier = Modifier.align(Alignment.BottomCenter),
            // 弹簧进场；系统关闭动画时压到 0 时长（只保留淡入）
            enter = slideInVertically(
                animationSpec = if (reduceMotionNow) tween(0) else
                    spring(dampingRatio = 0.9f, stiffness = 320f),
                initialOffsetY = { it },
            ) + fadeIn(tween(Motion.Duration.Quick)),
            exit = if (instantDismiss) {
                // 0.99.2：跳页时**完全没有退场动画**（连淡出都不要），菜单瞬间消失
                fadeOut(tween(0))
            } else {
                slideOutVertically(
                    animationSpec = tween(Motion.Duration.Standard, easing = Motion.Easing.Accelerate),
                ) { it } + fadeOut(tween(Motion.Duration.Quick))
            },
        ) {
            SheetCard(
                onDismiss = onDismiss,
                title = title,
                backdrop = backdrop,
                snapshot = snapshot,
                showClose = showClose,
                actions = actions,
                glassAlpha = if (solid) 1f else 0.72f,
                scrollable = scrollable,
                scrollOffsetPx = scrollOffsetPx,
                solid = solid,
                content = content,
            )
        }
    }
}

@Composable
private fun SheetCard(
    onDismiss: () -> Unit,
    title: String?,
    backdrop: com.kyant.backdrop.Backdrop?,
    snapshot: android.graphics.Bitmap?,
    showClose: Boolean,
    actions: @Composable RowScope.() -> Unit,
    glassAlpha: Float,
    scrollable: Boolean,
    scrollOffsetPx: () -> Int,
    solid: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cardShape = com.ravenxud.allegro.ui.theme.Shapes.Panel
    val surfaceColor = MiuixTheme.colorScheme.surface
    // 面板总高上限（Luna 约 0.66 屏），内容再多也自己滚
    val maxContentHeight = (LocalConfiguration.current.screenHeightDp * 0.58f).dp
    val hasWebGlass = backdrop == null && snapshot != null

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (backdrop != null) {
                    // 首页/列表：模糊背后的 Compose 内容
                    Modifier.appGlass(
                        backdrop = backdrop,
                        shape = cardShape,
                        // 1.0.0 重构：菜单用 sheet 语义预设（最厚一档）
                        spec = com.ravenxud.allegro.ui.theme.AllegroGlass.sheet(),
                    )
                } else {
                    Modifier
                },
            ),
        shape = cardShape,
        color = if (solid) surfaceColor
        else if (backdrop != null || hasWebGlass) Color.Transparent
        else surfaceColor.copy(alpha = glassAlpha),
    ) {
        val glassImage = if (backdrop == null && snapshot != null && !solid) snapshot.asImageBitmap() else null
        Box(
            Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .then(
                    if (glassImage != null) {
                        Modifier.drawBehind {
                            if (size.width > 1f && size.height > 1f) {
                                // 底对齐 + 按宽度等比：与屏幕坐标严格重合，且不改变卡片尺寸
                                val scale = size.width / glassImage.width
                                val dstH = (glassImage.height * scale).toInt()
                                drawImage(
                                    image = glassImage,
                                    srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
                                    srcSize = androidx.compose.ui.unit.IntSize(
                                        glassImage.width,
                                        glassImage.height,
                                    ),
                                    dstOffset = androidx.compose.ui.unit.IntOffset(
                                        0,
                                        size.height.toInt() - dstH - scrollOffsetPx(),
                                    ),
                                    dstSize = androidx.compose.ui.unit.IntSize(
                                        size.width.toInt(),
                                        dstH,
                                    ),
                                    filterQuality = androidx.compose.ui.graphics.FilterQuality.Low,
                                )
                                drawRect(surfaceColor.copy(alpha = 0.55f))
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            // 玻璃用 drawBehind 画：不参与布局，卡片高度 = 内容高度
            // （之前用 Image 时它高=屏高，把卡片撑到 86% 屏，底部留一大片空白）
            Column(Modifier.fillMaxWidth()) {
                // ---------------- 顶部 ----------------
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        // 1.3.0：原来写死 Color.White 55%，暗色主题下会成为一条刺眼亮线。
                        // 改用主题 onSurface 低透明，亮/暗都成立。
                        .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Spacing.s, bottom = Spacing.xs),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(width = IconSize.handle, height = 4.dp)
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.24f)),
                    )
                }
                if (showClose || title != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = Spacing.page, end = Spacing.page, top = Spacing.xs, bottom = Spacing.s),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
                    ) {
                        if (showClose) {
                            SheetCircleButton(icon = AllegroIcons.Close, onClick = onDismiss, contentDescription = stringResource(R.string.cd_close))
                        }
                        title?.let {
                            Text(
                                text = it,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                // 2.0.0：标题是这一层的**主信息**，用正文色 + 中等字重。
                                // 原来用 onSurfaceVariantSummary，读起来像附注，面板没有主次。
                                fontSize = TypeScale.Body,
                                fontWeight = TypeScale.RowWeight,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                        } ?: Spacer(Modifier.weight(1f))
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(surfaceColor.copy(alpha = 0.75f))
                                .padding(horizontal = Spacing.xs, vertical = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                            content = actions,
                        )
                    }
                }

                // ---------------- 内容 ----------------
                Column(
                    Modifier
                        .navigationBarsPadding()
                        .padding(bottom = Spacing.xs)
                        .then(
                            if (scrollable) {
                                Modifier
                                    .heightIn(max = maxContentHeight)
                                    .verticalScroll(rememberScrollState())
                            } else {
                                Modifier
                            },
                        )
                        .padding(bottom = 10.dp),
                    content = content,
                )
            }
        }
    }
}

/** 便捷重载：直接传 visible。 */
@Composable
fun MiuixSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    backdrop: com.kyant.backdrop.Backdrop? = null,
    snapshot: android.graphics.Bitmap? = null,
    showClose: Boolean = false,
    scrollable: Boolean = true,
    solid: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = androidx.compose.runtime.remember {
        MutableTransitionState(false)
    }
    state.targetState = visible
    MiuixSheet(
        state = state,
        onDismiss = onDismiss,
        modifier = modifier,
        title = title,
        backdrop = backdrop,
        snapshot = snapshot,
        showClose = showClose,
        scrollable = scrollable,
        solid = solid,
        actions = actions,
        content = content,
    )
}

/** 顶部圆形按钮（关闭、单个动作）。 */
@Composable
/** 1.21.13-P2-8：功能性图标按钮必须传描述（读屏）。 */
fun SheetCircleButton(
    icon: ImageVector,
    onClick: () -> Unit,
    contentDescription: String,
) {
    Box(
        Modifier
            .size(Dimens.PillHeight)
            .clip(CircleShape)
            .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.92f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(IconSize.small))
    }
}

/** 网格里的一项。 */
data class SheetItem(
    val icon: ImageVector,
    val label: String,
    val active: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * 4 列圆形图标网格（Luna 主页菜单的形态）。
 * 每格：56dp 白色圆 + 24dp 图标 + 12sp 标签。
 */
@Composable
fun SheetGrid(
    items: List<SheetItem>,
    columns: Int = 4,
    ghosts: Int = 0,
) {
    Column(Modifier.fillMaxWidth()) {
    val rows = (items.size + ghosts + columns - 1) / columns
    repeat(rows) { rowIndex ->
        val base = rowIndex * columns
        val row = items.drop(base).take(columns)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.s, vertical = Spacing.xs),
            horizontalArrangement = Arrangement.Start,
        ) {
            row.forEachIndexed { i, item ->
                SheetGridCell(item, base + i, Modifier.weight(1f))
            }
            // 占位格与真实格同高：保证翻页时面板高度不变（不会"硬切面积"）
            repeat(columns - row.size) {
                Spacer(
                    Modifier
                        .weight(1f)
                        .height(SHEET_CELL_HEIGHT),
                )
            }
        }
    }
    }
}

/** 单元格固定高度（圆 + 8dp 间距 + 标签 + 上下内边距）。 */
private val SHEET_CELL_HEIGHT = 104.dp

/** 分页网格：一页最多 12 项（3 行 × 4 列），页面指示点居中。 */
@Composable
fun SheetPagedGrid(
    items: List<SheetItem>,
    columns: Int = 4,
    rowsPerPage: Int = 3,
) {
    val perPage = columns * rowsPerPage
    val pages = items.chunked(perPage).ifEmpty { listOf(emptyList()) }
    val ghosts = pages.map { perPage - it.size }
    val pagerState = androidx.compose.foundation.pager.rememberPagerState { pages.size }
    Column(Modifier.fillMaxWidth()) {
        androidx.compose.foundation.pager.HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            SheetGrid(pages[page], columns, ghosts[page])
        }
        if (pages.size > 1) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.s),
                horizontalArrangement = Arrangement.Center,
            ) {
                repeat(pages.size) { i ->
                    val active = pagerState.currentPage == i
                    Box(
                        Modifier
                            .padding(horizontal = 3.dp)
                            .size(if (active) 7.dp else 6.dp)
                            .clip(CircleShape)
                            .background(
                                MiuixTheme.colorScheme.onSurface.copy(
                                    alpha = if (active) 0.55f else 0.18f,
                                ),
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetGridCell(item: SheetItem, index: Int, modifier: Modifier) {
    // 逐格错峰 18ms：Luna 的错峰步长（20dp/张）换算到时间维度
    var shown by androidx.compose.runtime.remember(item) {
        androidx.compose.runtime.mutableStateOf(false)
    }
    androidx.compose.runtime.LaunchedEffect(item) {
        kotlinx.coroutines.delay((index.coerceAtMost(12)) * 18L)
        shown = true
    }
    val enter by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = com.ravenxud.allegro.ui.theme.Motion.Tabs.Cards,
        label = "cellEnter",
    )
    val interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(
        modifier = modifier
            .graphicsLayer {
                alpha = enter
                val sc = 0.9f + 0.1f * enter
                scaleX = sc
                scaleY = sc
                translationY = (1f - enter) * 12f
            }
            .height(SHEET_CELL_HEIGHT)
            .clip(Shapes.Tile)
            .pressScale(ripple = true)
            .clickable(interactionSource = interactionSource, indication = null, onClick = item.onClick),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 0.94.6：图标与文字共用固定宽度，水平居中对齐（不再因文字长短偏移）
        // 0.94.3：纯白 92% → 主题色淡底 10%（不再"白块"），按压时加深
        val cellPressedPressed = interactionSource.collectIsPressedAsState().value
        Box(
            Modifier
                .size(56.dp)
                .clip(CircleShape)
                // 0.94.6：去掉模糊，只留偏白底（可读性优先）
                .background(
                    if (cellPressedPressed) {
                        MiuixTheme.colorScheme.surface.copy(alpha = 1f)
                    } else {
                        MiuixTheme.colorScheme.surface.copy(alpha = 0.88f)
                    },
                )
                .then(
                    if (item.active) {
                        Modifier.border(
                            1.5.dp,
                            MiuixTheme.colorScheme.primary,
                            CircleShape,
                        )
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                item.icon,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = MiuixTheme.colorScheme.onSurface,  // 0.94.4：明确图标色保证对比
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.label,
            fontSize = TypeScale.Caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MiuixTheme.colorScheme.onSurface,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,  // 文字也居中
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun SheetSection(title: String) {
    Text(
        text = title,
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, top = 12.dp, bottom = 4.dp),
        fontSize = TypeScale.Secondary,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    )
}

@Composable
fun SheetRow(
    icon: ImageVector,
    title: String,
    value: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 0.94.2：height → heightIn(min)——大字体不裁字（GOTCHAS §2）
            .heightIn(min = com.ravenxud.allegro.ui.theme.Dimens.RowHeight)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
        // 0.94.2：15sp → Body 16sp（设计系统四档字号）
        Text(title, modifier = Modifier.weight(1f), fontSize = TypeScale.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
        value?.let {
            Spacer(Modifier.width(8.dp))
            Text(it, fontSize = TypeScale.Secondary, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
    }
}


/** 系统是否支持跨窗口模糊（API 31+ 且未被系统/设备禁用）。 */
@Composable
fun crossWindowBlurEnabled(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    return androidx.compose.runtime.remember(context) {
        if (android.os.Build.VERSION.SDK_INT < 31) {
            false
        } else {
            runCatching {
                context.getSystemService(android.view.WindowManager::class.java)
                    ?.isCrossWindowBlurEnabled == true
            }.getOrDefault(false)
        }
    }
}

/**
 * 用**独立 Dialog 窗口**承载面板，并开启系统级 `FLAG_BLUR_BEHIND`。
 *
 * 为什么必须这样：模糊"自己窗口里的 WebView"是抓不到的（前六版失败的原因），
 * 但让**系统合成器**去模糊"下层窗口"，系统是能拿到真实像素的 —— 这是唯一能
 * 在网页上出现真正模糊的路径。系统不支持时自动退回半透明（不崩、不白屏）。
 */
@Composable
fun MiuixSheetDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    title: String? = null,
    showClose: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    scrollable: Boolean = true,
    blurRadiusDp: Int = 28,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!visible) return
    val blurOn = crossWindowBlurEnabled()
    val density = androidx.compose.ui.platform.LocalDensity.current

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val window = (
            androidx.compose.ui.platform.LocalView.current.parent
                as? androidx.compose.ui.window.DialogWindowProvider
            )?.window
        androidx.compose.runtime.LaunchedEffect(window, blurOn) {
            window ?: return@LaunchedEffect
            runCatching {
                window.setDimAmount(0f)
                window.setBackgroundDrawable(
                    android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT),
                )
                window.setLayout(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                )
                if (blurOn && android.os.Build.VERSION.SDK_INT >= 31) {
                    window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    val px = with(density) { blurRadiusDp.dp.roundToPx() }
                    window.attributes = window.attributes.apply { blurBehindRadius = px }
                }
            }
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            // 有系统模糊时面板要更透，模糊才看得见；没有就保持较实的浅色保证可读
            SheetCard(
                onDismiss = onDismiss,
                title = title,
                backdrop = null,
                snapshot = null,
                showClose = showClose,
                actions = actions,
                glassAlpha = if (blurOn) 0.52f else 0.9f,
                scrollable = scrollable,
                scrollOffsetPx = { 0 },
                solid = false,
                content = content,
            )
        }
    }
}
