package com.ravenxud.allegro.ui

import com.ravenxud.allegro.ui.components.pressScale
import com.ravenxud.allegro.ui.theme.Shapes
import com.ravenxud.allegro.ui.theme.TypeScale
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ravenxud.allegro.R
import com.ravenxud.allegro.browser.BrowserController
import com.ravenxud.allegro.data.BingWallpaper
import com.ravenxud.allegro.data.entity.ClosedTabEntity
import com.ravenxud.allegro.data.model.WallpaperSource
import com.ravenxud.allegro.data.repo.BookmarkRepository
import com.ravenxud.allegro.data.repo.HistoryRepository
import com.ravenxud.allegro.ui.theme.AllegroIcons
import com.ravenxud.allegro.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import com.kyant.backdrop.Backdrop
import com.ravenxud.allegro.ui.glass.appGlass
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 壁纸是否偏亮：决定文字与磨砂底色，跟随「图」而不是跟随系统深浅色。 */
private val LocalBrightWallpaper = staticCompositionLocalOf { false }

/** 判定阈值：sRGB 相对亮度，0.55 以上算亮壁纸（浅底深字）。 */
private const val BRIGHT_THRESHOLD = 0.55f

/**
 * 新标签页（Luna 形态）：壁纸铺底 → 隐私报告 → 最常访问 → 书签 → AI 占位。
 *
 * 文字颜色由**壁纸平均亮度**决定（浅壁纸深字、深壁纸白字），卡片内部再压一层同向的磨砂底，
 * 这样换任何壁纸都不会出现「白字压浅景」。
 */
@Composable
fun HomeScreen(
    controller: BrowserController,
    bookmarks: BookmarkRepository,
    history: HistoryRepository? = null,
    hiddenRuleCount: Int = 0,
    wallpaperSource: WallpaperSource = WallpaperSource.DEFAULT,
    wallpaperUri: String? = null,
    showBookmarks: Boolean = true,
    onOpenPrivacy: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenBookmarks: () -> Unit = {},
) {
    // 1.20.2：**点首页链接时在当前标签导航**（不再每次开新标签）。
    //
    // 原来三处都是 `controller.openTab(url)` —— 从首页点"最常访问/最近/书签"
    // 每次都新建标签，原来那个 about:blank 还留着 → 标签数虚增、多出空白页。
    // 标准浏览器行为：当前是空白首页 → 当前页导航；已在真实网页 → 才新建。
    val openLink: (String) -> Unit = { url ->
        val active = controller.state.value.activeTabId
        val isBlank = active == null ||
            controller.state.value.tabs.firstOrNull { it.id == active }?.url.orEmpty()
                .let { it.isEmpty() || it == "about:blank" }
        if (isBlank) controller.load(url) else controller.openTab(url)
    }

    val context = LocalContext.current
    var recent by remember { mutableStateOf<List<ClosedTabEntity>>(emptyList()) }

    val bookmarkList by bookmarks.observeAll().collectAsState(initial = emptyList())
    val historyList = history?.let { repo ->
        repo.observeRecent(40).collectAsState(initial = emptyList())
    }?.value.orEmpty()

    // 壁纸位图：默认源为 null（画主题光斑）
    var bitmap by remember(wallpaperSource, wallpaperUri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(wallpaperSource, wallpaperUri) {
        bitmap = when (wallpaperSource) {
            WallpaperSource.DEFAULT -> null
            WallpaperSource.CUSTOM -> wallpaperUri
                ?.takeIf { it.isNotBlank() }
                ?.let { withContext(Dispatchers.IO) { decodeUri(context, it) } }
            WallpaperSource.BING -> withContext(Dispatchers.IO) { BingWallpaper.load(context) }
        }
    }

    val systemDark = isSystemInDarkTheme()
    val bright = remember(bitmap, systemDark) {
        bitmap?.let { averageLuminance(it) > BRIGHT_THRESHOLD } ?: !systemDark
    }

    LaunchedEffect(Unit) {
        recent = runCatching { controller.recentClosed(3) }.getOrDefault(emptyList())
    }

    // 最常访问：历史里按域名去重取 4 条
    val frequent = remember(historyList) {
        historyList.filter { it.url.startsWith("http") }
            .distinctBy { hostOf(it.url) }
            .take(4)
    }

    // 1.0.0 重构：壁纸是**静态位图**，用 kyant 的 canvas backdrop 直接画进背板，
    // 玻璃采样的就是壁纸本身——零 GraphicsLayer 录制（原来每次录制整屏 ~10MB 离屏，
    // 正是二级页/首页卡顿的根源）。
    val wallpaperImage = androidx.compose.runtime.remember(bitmap) {
        bitmap?.asImageBitmap()
    }
    // MiuixTheme 是 @Composable，不能进 draw lambda，先取值出来
    val fallbackColor = MiuixTheme.colorScheme.background
    // 1.3.4：滚动联动——壁纸轻微视差（上限 24dp，配 1.06 缩放避免露底）。
    // 声明必须放在 backdrop 之前：canvas 背板要按同一偏移绘制，
    // 否则玻璃卡片采样到的是"没动过的壁纸"，与屏幕上的壁纸错位。
    val homeScroll = androidx.compose.foundation.rememberScrollState()
    val reduceMotion = com.ravenxud.allegro.ui.theme.Motion.reduceMotion(
        androidx.compose.ui.platform.LocalContext.current,
    )
    val parallaxPx = with(androidx.compose.ui.platform.LocalDensity.current) { 24.dp.toPx() }
    // 1.28.0 性能：**关键修复**——原来这里在组合期直接读 `homeScroll.value`：
    //
    //     val wallpaperShift = -(homeScroll.value.toFloat() / 3f)...
    //
    // `ScrollState.value` 是 IntState，手指每滚动一下 → HomeScreen 整页重组
    // （所有卡片/标题/站点行全部重建），而重组结果只是算一个视差偏移。
    // 这是首页最大的性能问题。
    //
    // 现在改为**只在绘制期算**：把计算函数交给 draw lambda，
    // Compose 的 snapshot 机制会把 state 读取归属到 draw 阶段，
    // 状态变化只无效化绘制，不触发重组。
    val shiftOf: (androidx.compose.ui.unit.Density) -> Float = { d ->
        if (reduceMotion) {
            0f
        } else {
            -(homeScroll.value.toFloat() / 3f).coerceIn(0f, parallaxPx)
        }
    }

    // 用 rememberUpdatedState 保证 canvas 里始终读到最新壁纸（lambda 可能被缓存）
    val currentWallpaper = androidx.compose.runtime.rememberUpdatedState(wallpaperImage)
    val backdrop: Backdrop = com.kyant.backdrop.backdrops.rememberCanvasBackdrop {
        val img = currentWallpaper.value
        if (img != null) {
            // 复刻 ContentScale.Crop：取大比例铺满，居中裁切
            // 与屏幕壁纸保持同样的 1.06 放大 + 视差位移，保证玻璃采样一致
            val scale = maxOf(
                size.width / img.width.toFloat(),
                size.height / img.height.toFloat(),
            ) * 1.06f
            val drawWidth = (img.width * scale).toInt()
            val drawHeight = (img.height * scale).toInt()
            drawImage(
                image = img,
                dstOffset = androidx.compose.ui.unit.IntOffset(
                    ((size.width - drawWidth) / 2f).toInt(),
                    ((size.height - drawHeight) / 2f + shiftOf(this)).toInt(),
                ),
                dstSize = androidx.compose.ui.unit.IntSize(drawWidth, drawHeight),
            )
        } else {
            // 无壁纸：画默认底色，玻璃仍能采样到一层实色（不会变透明）
            drawRect(fallbackColor)
        }
    }

    CompositionLocalProvider(LocalBrightWallpaper provides bright) {
        Box(Modifier.fillMaxSize()) {
            // 壁纸与压暗照常绘制；玻璃不再录制它（见 backdrop 处说明）
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // 1.28.0：绘制期读取，不触发重组
                        translationY = shiftOf(this)
                        // 视差会让壁纸上移，底部可能露底；放大 6% 盖住（中心缩放，上下各多 3%）
                        scaleX = 1.06f
                        scaleY = 1.06f
                    },
            ) {
                Wallpaper(bitmap)
                Scrim(bright)
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(homeScroll)
                    .statusBarsPadding()
                    // 1.21.4：统一用 Spacing.page（值同为 16，但语义明确为页面边距）
                    .padding(horizontal = Spacing.page),
            ) {
                Spacer(Modifier.height(Spacing.m))

                SectionHeader(stringResource(R.string.home_element_hiding_title), onAction = onOpenPrivacy, appearIndex = 0)
                StaggeredAppear(index = 0) {
                    GlassCard(backdrop = backdrop) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.page, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = AllegroIcons.Hide,
                                contentDescription = null,
                                modifier = Modifier.height(28.dp).width(28.dp),
                                tint = ink(),
                            )
                            Spacer(Modifier.width(Spacing.m))
                            Text(
                                // 3.0：广告拦截已移除，这里改为「元素隐藏规则数」
                                text = stringResource(
                                    R.string.home_element_hiding_summary,
                                    com.ravenxud.allegro.ui.motion.animatedCount(hiddenRuleCount),
                                ),
                                modifier = Modifier.weight(1f),
                                fontSize = TypeScale.Secondary,
                                color = ink(),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = AllegroIcons.ChevronForward,
                                contentDescription = null,
                                tint = inkFaint(),
                            )
                        }

                    }
                }

                if (frequent.isNotEmpty()) {
                    SectionHeader(stringResource(R.string.home_section_frequent), onAction = onOpenHistory, appearIndex = 1)
                StaggeredAppear(index = 1) {
                    GlassCard(backdrop = backdrop) {
                        // 1.27.0：卡片内**行级错峰**——卡片先落位，行再依次浮现
                        frequent.forEachIndexed { index, entry ->
                            if (index > 0) CardDivider()
                            androidx.compose.foundation.layout.Box(
                                Modifier.rowStagger(index),
                            ) {
                                SiteRow(
                                    title = entry.title.ifBlank { entry.url },
                                    subtitle = hostOf(entry.url),
                                    onClick = { openLink(entry.url) },
                                )
                            }
                        }

                    }
                }
                } else if (recent.isNotEmpty()) {
                    SectionHeader(stringResource(R.string.home_section_recent), onAction = onOpenHistory, appearIndex = 2)
                StaggeredAppear(index = 2) {
                    GlassCard(backdrop = backdrop) {
                        recent.forEachIndexed { index, item ->
                            if (index > 0) CardDivider()
                            androidx.compose.foundation.layout.Box(
                                Modifier.rowStagger(index),
                            ) {
                                SiteRow(
                                    title = item.title.ifBlank { item.url },
                                    subtitle = hostOf(item.url),
                                    onClick = { openLink(item.url) },
                                )
                            }
                        }

                    }
                }
                }

                if (showBookmarks && bookmarkList.isNotEmpty()) {
                    SectionHeader(stringResource(R.string.home_section_bookmarks), onAction = onOpenBookmarks, appearIndex = 3)
                StaggeredAppear(index = 3) {
                    GlassCard(backdrop = backdrop) {
                        bookmarkList.take(4).forEachIndexed { index, item ->
                            if (index > 0) CardDivider()
                            androidx.compose.foundation.layout.Box(
                                Modifier.rowStagger(index),
                            ) {
                                SiteRow(
                                    title = item.title.ifBlank { item.url },
                                    subtitle = hostOf(item.url),
                                    onClick = { openLink(item.url) },
                                )
                            }
                        }

                    }
                }
                }


                Spacer(Modifier.height(140.dp))
            }

        }
    }
}


/* ---------------------------------------------------------------- 文字颜色 */

@Composable
private fun ink(): Color = if (LocalBrightWallpaper.current) Color(0xFF141414) else Color.White

@Composable
private fun inkDim(): Color = ink().copy(alpha = 0.62f)

@Composable
private fun inkFaint(): Color = ink().copy(alpha = 0.42f)

/* ---------------------------------------------------------------- 组件 */

@Composable
private fun SectionHeader(
    title: String,
    onAction: (() -> Unit)? = null,
    // 1.27.0：所属分组索引（用于错峰入场，与 StaggeredAppear 节奏一致）
    appearIndex: Int = 0,
) {
    val bright = LocalBrightWallpaper.current
    // 1.27.0：**标题入场**——从左侧 10dp 滑入 + 淡入，比卡片早 20ms 出现
    val enter = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (HomeAppearState.alreadyShown) {
            enter.snapTo(1f)
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay((appearIndex * 45L + 20L).coerceAtLeast(0L))
        enter.animateTo(1f, androidx.compose.animation.core.tween(280, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = enter.value
                translationX = (1f - enter.value) * -10f * density
            }
            .padding(top = Spacing.xl, bottom = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            fontSize = TypeScale.Title,
            fontWeight = FontWeight.SemiBold,
            color = ink(),
            style = TextStyle(
                shadow = Shadow(
                    color = if (bright) Color.White.copy(alpha = 0.65f) else Color.Black.copy(alpha = 0.35f),
                    offset = Offset(0f, 1f),
                    blurRadius = 3f,
                ),
            ),
        )
        if (onAction != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.home_see_all),
                    fontSize = TypeScale.Secondary,
                    color = inkDim(),
                )
                // 1.27.0：箭头**轻微跳动**——出现后向右轻推 2dp 再回到原位，
                // 暗示"可以往这边走"（比静止箭头更有指向感）
                // 1.28.0 修 BUG（我自己引入的）：原来 `LaunchedEffect(enter.value)`
                // 把**每帧变化的动画值**当 key → enter 动画期间 effect 被反复取消重启，
                // nudge 协程永远跑不完。改用一次性 key + 在 enter 完成后触发。
                val nudge = androidx.compose.runtime.remember {
                    androidx.compose.animation.core.Animatable(0f)
                }
                val enterDone by androidx.compose.runtime.remember {
                    androidx.compose.runtime.derivedStateOf { enter.value >= 0.999f }
                }
                androidx.compose.runtime.LaunchedEffect(enterDone) {
                    if (!enterDone) return@LaunchedEffect
                    nudge.animateTo(1f, androidx.compose.animation.core.tween(180))
                    nudge.animateTo(0f, androidx.compose.animation.core.tween(240))
                }
                Icon(
                    imageVector = AllegroIcons.ChevronForward,
                    contentDescription = null,
                    modifier = Modifier
                        .height(14.dp)
                        .width(14.dp)
                        .graphicsLayer {
                            translationX = nudge.value * 2.5f * density
                        },
                    tint = inkDim(),
                )
            }
        }
    }
}


/**
 * 卡片依次入场（1.3.4）：淡入 + 上浮 14dp，相邻间隔 45ms。
 *
 * 只给首页的**首屏固定卡片**用；列表里的动态项不要用——
 * 那样滚动时会反复触发入场，观感像卡顿。
 */
/**
 * 1.20.5：**首页入场动画的进程级状态**。
 *
 * 真问题：HomeScreen 被 AnimatedVisibility 卸载后重建，
 * `StaggeredAppear` 的 `shown`（remember）重置为 false →
 * 卡片从 alpha=0 重新播 45ms*index + 320ms 的入场 → 这段时间首页几乎是白的。
 * 面板卸载正好落在这一窗口内 → "新建标签后闪白"。
 *
 * 用进程级标记：**首页完整出现过一次后，重建时直接显示**，不再重播动画。
 * 不改任何布局结构，只影响动画，风险最低。
 */
private object HomeAppearState {
    var alreadyShown = false
}

/**
 * 1.27.0：**卡片内行级错峰**。
 *
 * 与顶层 [StaggeredAppear] 的区别：这里延迟更短（每行 35ms）、位移更小（8dp），
 * 因为卡片本身已经有过场，行只是"跟着浮现"，不需要再做大位移。
 *
 * 已在同一进程显示过就不重播（与 [HomeAppearState] 一致），
 * 避免从二级页返回首页时所有行又闪一遍。
 */
@Composable
private fun Modifier.rowStagger(index: Int): Modifier {
    if (HomeAppearState.alreadyShown) return this
    val anim = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay((index * 35L + 90L).coerceAtLeast(0L))
        anim.animateTo(1f, androidx.compose.animation.core.tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    return this.graphicsLayer {
        alpha = anim.value
        translationY = (1f - anim.value) * 8f * density
    }
}

@Composable
private fun StaggeredAppear(index: Int, content: @Composable () -> Unit) {
    val reduce = com.ravenxud.allegro.ui.theme.Motion.reduceMotion(
        androidx.compose.ui.platform.LocalContext.current,
    )
    // 1.20.5：已显示过就直接为 true（重建时不重播）
    var shown by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(HomeAppearState.alreadyShown)
    }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (HomeAppearState.alreadyShown) {
            shown = true
            return@LaunchedEffect
        }
        if (reduce) {
            shown = true
        } else {
            kotlinx.coroutines.delay(index * 45L)
            shown = true
        }
        HomeAppearState.alreadyShown = true
    }
    val appear by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = if (reduce) {
            androidx.compose.animation.core.tween(0)
        } else {
            androidx.compose.animation.core.tween(
                // 1.0.0-P0：改用令牌（320ms = Motion.Duration.Long）
                durationMillis = com.ravenxud.allegro.ui.theme.Motion.Duration.Long,
                easing = androidx.compose.animation.core.FastOutSlowInEasing,
            )
        },
        label = "homeCardAppear",
    )
    androidx.compose.foundation.layout.Box(
        Modifier.graphicsLayer {
            alpha = appear
            translationY = (1f - appear) * 14.dp.toPx()
        },
    ) { content() }
}

@Composable
private fun GlassCard(
    backdrop: Backdrop,
    corner: Dp = 24.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .appGlass(
                backdrop = backdrop,
                shape = RoundedCornerShape(corner),
                spec = com.ravenxud.allegro.ui.theme.AllegroGlass.card(),
            ),
        content = content,
    )
}

@Composable
private fun SiteRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(Shapes.RowHighlight)
            .pressScale(ripple = true)
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.page, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs / 2)) {
            Text(
                text = title,
                fontSize = TypeScale.Body,
                color = ink(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontSize = TypeScale.Caption,
                color = inkFaint(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = AllegroIcons.ChevronForward,
            contentDescription = null,
            modifier = Modifier.height(16.dp).width(16.dp),
            tint = inkFaint(),
        )
    }
}

@Composable
private fun PlaceholderRow(text: String, icon: ImageVector) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.page, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.height(20.dp).width(20.dp),
            tint = inkFaint(),
        )
        Spacer(Modifier.width(Spacing.m))
        Text(text = text, fontSize = TypeScale.Secondary, color = inkDim())
    }
}

@Composable
private fun CardDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = Spacing.page)
            .height(1.dp)
            .background(ink().copy(alpha = 0.10f)),
    )
}

/**
 * miuix 玻璃 + 一层同向磨砂底：
 * 亮壁纸用「白底 + 深字」，暗壁纸用「黑底 + 白字」，两种都能保住折射又读得清。
 */
/* ---------------------------------------------------------------- 壁纸 */

@Composable
private fun Wallpaper(bitmap: Bitmap?) {
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        DefaultBackdrop()
    }
}

@Composable
private fun DefaultBackdrop() {
    val primary = MiuixTheme.colorScheme.primary
    Box(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.background)) {
        // 用径向渐变代替「实心圆 + 全屏 blur(72dp)」：
        // 观感接近，但省掉一整层全屏 RenderEffect（那是首帧最贵的一笔）。
        Canvas(Modifier.fillMaxSize()) {
            fun blob(color: Color, cx: Float, cy: Float, radius: Float) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(color, color.copy(alpha = 0f)),
                        center = Offset(cx, cy),
                        radius = radius,
                    ),
                    radius = radius,
                    center = Offset(cx, cy),
                )
            }
            // 0.91.7 P3C：三团光斑减为两团（移除橙色），默认壁纸更克制
            blob(primary.copy(alpha = 0.45f), size.width * 0.18f, size.height * 0.12f, size.minDimension * 0.95f)
            blob(Color(0xFF6EE7F9).copy(alpha = 0.28f), size.width * 0.88f, size.height * 0.78f, size.minDimension * 0.85f)
        }
    }
}

/** 亮壁纸少压暗、暗壁纸多压暗，保证文字有底但仍保留照片观感。 */
@Composable
private fun Scrim(bright: Boolean) {
    // 0.91.6 P3B：四段黑罩 → 两段语义渐变（顶部透氛围、底部承托文字）
    val stops = if (bright) {
        listOf(
            0.00f to Color.Black.copy(alpha = 0.12f),
            1.00f to Color.Black.copy(alpha = 0.20f),
        )
    } else {
        listOf(
            0.00f to Color.Black.copy(alpha = 0.36f),
            1.00f to Color.Black.copy(alpha = 0.44f),
        )
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(*stops.toTypedArray())))
}

/* ---------------------------------------------------------------- 工具 */

/** 平均亮度：网格采样，避免整图逐像素。 */
private fun averageLuminance(bitmap: Bitmap): Float {
    val stepX = (bitmap.width / 12).coerceAtLeast(1)
    val stepY = (bitmap.height / 20).coerceAtLeast(1)
    var sum = 0f
    var count = 0
    var y = 0
    while (y < bitmap.height) {
        var x = 0
        while (x < bitmap.width) {
            val c = bitmap.getPixel(x, y)
            val r = (c shr 16 and 0xFF) / 255f
            val g = (c shr 8 and 0xFF) / 255f
            val b = (c and 0xFF) / 255f
            sum += 0.2126f * r + 0.7152f * g + 0.0722f * b
            count++
            x += stepX
        }
        y += stepY
    }
    return if (count == 0) 0f else sum / count
}

private fun decodeUri(context: Context, uri: String): Bitmap? = runCatching {
    val parsed = Uri.parse(uri)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(parsed)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / sample > 1600) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    context.contentResolver.openInputStream(parsed)?.use { BitmapFactory.decodeStream(it, null, opts) }
}.getOrNull()

private fun hostOf(url: String): String =
    runCatching { Uri.parse(url).host.orEmpty() }.getOrDefault("").removePrefix("www.")
