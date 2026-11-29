package com.ravenxud.allegro.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.ravenxud.allegro.ui.components.pressScale
import com.ravenxud.allegro.ui.glass.appGlass
import com.ravenxud.allegro.ui.theme.AllegroIcons
import com.ravenxud.allegro.ui.theme.Dimens
import com.ravenxud.allegro.ui.theme.Spacing
import com.ravenxud.allegro.ui.theme.IconSize
import com.ravenxud.allegro.ui.theme.Shapes
import com.ravenxud.allegro.ui.theme.TypeScale
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.ravenxud.allegro.ui.motion.headerEnter
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer

/** 卡片变体：Solid 实色 / Glass 玻璃（UI 大改 P1）。 */
enum class AllegroCardVariant { Solid, Glass }

/**
 * 内容穿透式顶栏（方案 B）。
 *
 * 页面结构：
 * ```
 * Box {
 *     content(Modifier.fillMaxSize())                       // 内容铺到屏幕顶部
 *     AllegroTopBar(title = …, onBack = …)                  // 浮在上面
 * }
 * // 内容自己的 padding 用 AllegroScaffold 提供
 * ```
 *
 * 透明背景 + 底部发丝线：页面内容可以滚到栏下，栏本身不画底色。
 */
/** 栏下渐变的扩散高度与起始不透明度（想更明显就调大这两个值）。 */
private val TopBarFadeHeight = 28.dp
private const val TopBarFadeAlpha = 0.55f

@Composable

fun AllegroTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    /** 是否显示底部发丝线（内容滚到栏下时打开，避免文字与栏重叠）。 */
    hairline: Boolean = true,
    /** 非空时绘制 Miuix 玻璃（折射 + 受光），需指向被记录的页面内容层。 */
    backdrop: Backdrop? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    // 1.0.0 重构：单一引擎 = kyant backdrop（appGlass）。
    // backdrop 为 null 时 appGlass 内部自动退化成实色 + 发丝描边，不再需要这里分支。
    val chromeSpec = com.ravenxud.allegro.ui.theme.AllegroGlass.chrome()
    val glassMod = Modifier.appGlass(
        backdrop = backdrop,
        shape = RoundedCornerShape(0.dp),
        spec = chromeSpec,
    )
    // 栏下淡出：内容穿过玻璃后被拦腰切断会看到一条生硬的接缝，用 surface 渐变把它化开
    val density = LocalDensity.current
    val fadePx = with(density) { TopBarFadeHeight.toPx() }
    val bandColor = MiuixTheme.colorScheme.surface
    // 0.99.0：实色模式也要栏下渐隐——否则内容滚到栏下会出现生硬接缝
    val fadeMod = Modifier.drawWithContent {
            drawContent()
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(bandColor.copy(alpha = TopBarFadeAlpha), Color.Transparent),
                    startY = size.height,
                    endY = size.height + fadePx,
                ),
                topLeft = Offset(0f, size.height),
                size = Size(size.width, fadePx),
            )
    }
    Column(
        modifier.fillMaxWidth()
            .then(glassMod)
            .then(fadeMod)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        // 标题按整屏宽度居中：先铺满再居中，避免被左侧返回钮挤偏半个按钮宽
        Box(Modifier.fillMaxWidth().height(Dimens.TopBar)) {
            Text(
                text = title,
                modifier = Modifier
                    // 1.26.0：标题入场（从下方 8dp 淡入）
                    .headerEnter()
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.CircleButton + Dimens.PagePadding),
                textAlign = TextAlign.Center,
                fontSize = TypeScale.Title,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Dimens.TopBar)
                    .padding(horizontal = Dimens.PagePadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    AllegroIconButton(AllegroIcons.Back, onClick = onBack)
                } else {
                    Spacer(Modifier.width(Dimens.CircleButton))
                }
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically, content = actions)
            }
        }
        // 玻璃自带边缘受光，再画发丝线会出现两道线
        if (hairline && backdrop == null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            )
        }
    }
}

/** 圆形图标按钮：44dp，图标 20dp，自带按压反馈与无障碍标签。 */
@Composable
fun AllegroIconButton(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    Box(
        modifier
            .size(48.dp)  // 0.91.3：48dp 命中区（视觉图标仍 20dp，只增大可点范围）
            .clip(CircleShape)
            .pressScale()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(20.dp))
    }
}

/**
 * 分组卡片：24dp squircle + 可选的组标题。
 * 行必须用 [AllegroRow]，之间用 [AllegroDivider]。
 */
@Composable
fun AllegroCard(
    modifier: Modifier = Modifier,
    header: String? = null,
    variant: AllegroCardVariant = AllegroCardVariant.Solid,
    backdrop: Backdrop? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        header?.let {
            Text(
                text = it,
                modifier = Modifier.padding(start = 6.dp, top = Dimens.GroupGap, bottom = 6.dp),
                fontSize = TypeScale.Secondary,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        when (variant) {
            AllegroCardVariant.Solid -> Surface(
                shape = Shapes.Card,
                color = MiuixTheme.colorScheme.surface,
                // 1.10.0：纯色卡片"像贴纸"——加一道 1dp 极淡描边，
                // 让卡片从背景上"浮"起来一点，而不是只有色差。
                modifier = Modifier.border(
                    width = 1.dp,
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.07f),
                    shape = Shapes.Card,
                ),
            ) {
                Column(Modifier.fillMaxWidth().padding(vertical = 2.dp), content = content)
            }
            AllegroCardVariant.Glass -> {
                // 1.0.0：卡片走 appGlass(card) 预设。
                // backdrop=null 时 appGlass 内部退化成实色 + 发丝描边，不再需要 here 判分支。
                Box(
                    Modifier
                        .fillMaxWidth()
                        .appGlass(
                            backdrop = backdrop,
                            shape = Shapes.Card,
                            spec = com.ravenxud.allegro.ui.theme.AllegroGlass.card(),
                        ),
                ) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp), content = content)
                }
            }
        }
    }
}

/** 行间分隔线：左右留出与行文案对齐的缩进。 */
@Composable
fun AllegroDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = Dimens.RowStart, end = Dimens.RowEnd)
            .height(1.dp)
            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
    )
}

/**
 * 设置/列表行：60dp、16sp 主文案、13sp 副文案、默认右侧 chevron。
 *
 * 约定：**点击与长按都由本组件提供**，页面不要再加 `clickable`
 * （0.71.1 的"长按失效"就是因为换组件时丢了事件）。
 */
@Composable
fun AllegroRow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    value: String? = null,
    leadingIcon: ImageVector? = null,
    showChevron: Boolean = true,
    trailing: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val base = modifier
        .fillMaxWidth()
        .heightIn(min = Dimens.RowHeight)
        // 1.10.1：按下时给一层极淡底色（6%）。
        // 原来只有缩放、没有颜色反馈，用户感觉"按下没反应"。
        .pressScale(highlight = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f))
        .then(
            when {
                onClick != null && onLongClick != null -> Modifier.combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
                onClick != null -> Modifier.clickable(onClick = onClick)
                else -> Modifier
            },
        )
        .padding(start = Dimens.RowStart, end = Dimens.RowEnd, top = 10.dp, bottom = 10.dp)

    Row(
        modifier = base,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        leadingIcon?.let {
            Icon(
                imageVector = it,
                contentDescription = null,
                modifier = Modifier.size(IconSize.row),
                // 1.11.0 主色点缀：行首图标用主题色（85%），
                // 让列表有稳定的色彩锚点，而不是一排同样的黑图标
                tint = MiuixTheme.colorScheme.primary.copy(alpha = 0.85f),
            )
            Spacer(Modifier.width(Spacing.xs))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(
                text = title,
                fontSize = TypeScale.Body,
                fontWeight = TypeScale.RowWeight,   // 1.10.0：行标题加重，与副文案拉开层次
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MiuixTheme.colorScheme.onSurface,
            )
            summary?.let {
                Text(
                    text = it,
                    fontSize = TypeScale.Secondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        value?.let {
            Text(
                text = it,
                fontSize = TypeScale.Secondary,
                maxLines = 1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        when {
            trailing != null -> trailing()
            showChevron -> Icon(
                AllegroIcons.ChevronForward,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** 页面内容区域的统一内边距（配合内容穿透顶栏：顶部留出栏高）。 */
fun Modifier.allegroContentPadding(): Modifier = this
    .statusBarsPadding()
    .padding(top = Dimens.TopBar, start = Dimens.PagePadding, end = Dimens.PagePadding)

/**
 * 1.22.0：**小胶囊按钮**。
 *
 * 用于 AI 结果面板的「重试 / 去设置 / 复制」等次要操作。
 * 与 [PillButton]（Luna 的大胶囊）区别：这个更矮（36dp），适合放在卡片里。
 */
@Composable
fun PillButton(
    text: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** 1.31.0：禁用态（如"测试中"时不可重复点）。 */
    enabled: Boolean = true,
) {
    // 1.31.0 UI：**按压反馈**。
    // 原来这个按钮完全没有点击反馈——按下去视觉上没有任何变化，
    // 用户不确定"到底点上没有"，就会重复点。
    // 现在：按键式缩放（弹簧回弹）+ 从触点扩散的 Canvas 涟漪 + 禁用态降透明度。
    val contentAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (enabled) 1f else 0.55f,
        animationSpec = androidx.compose.animation.core.tween(
            com.ravenxud.allegro.ui.theme.Motion.Duration.Quick,
        ),
        label = "pillEnabledAlpha",
    )
    Box(
        modifier = modifier
            .heightIn(min = 36.dp)
            .graphicsLayer { alpha = contentAlpha }
            .clip(com.ravenxud.allegro.ui.theme.Shapes.Capsule)
            .background(
                if (primary) {
                    MiuixTheme.colorScheme.primary
                } else {
                    MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                },
            )
            .pressScale(enabled = enabled, ripple = true)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = Spacing.l, vertical = Spacing.s),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = TypeScale.Secondary,
            fontWeight = TypeScale.RowWeight,
            color = if (primary) {
                MiuixTheme.colorScheme.onPrimary
            } else {
                MiuixTheme.colorScheme.onSurface
            },
        )
    }
}
