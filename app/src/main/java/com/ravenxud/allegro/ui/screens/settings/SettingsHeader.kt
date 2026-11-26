package com.ravenxud.allegro.ui.screens.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ravenxud.allegro.ui.components.CircleIconButton
import com.ravenxud.allegro.ui.theme.AllegroIcons
import com.ravenxud.allegro.ui.theme.Dimens
import com.ravenxud.allegro.ui.theme.TypeScale
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 展开时搜索框的高度。 */
private val SearchFieldHeight = 48.dp

/** 折叠时搜索框视觉高度（缩放后约 34dp）。 */
private const val SEARCH_SCALE_Y = 0.72f

/** 折叠时搜索框占宽度比例。 */
private const val SEARCH_SCALE_X = 0.52f

/** 头部下方渐隐的高度：用多段渐变模拟模糊，替代原来的 1dp 发丝线。 */
private val VeilHeight = 26.dp

/**
 * 设置页折叠头部（1.2.0）。
 *
 * 滚动时（[progress] 0→1）：
 * - **搜索框**上浮到标题行、向右收缩，成为顶栏右侧的窄搜索条；
 * - **标题**缩小并左移到返回箭头旁边；
 * - 头部高度从「顶栏 + 搜索框」收缩为「顶栏」；
 * - 头底用**多段渐隐**过渡，不再画 1dp 分界线。
 *
 * 为什么用渐隐而不是真模糊：真模糊必须把滚动内容录进离屏层
 * （`layerBackdrop`），而那正是 0.99.x 反复卡顿的根源，已在二级页全部移除。
 * 多段渐隐在观感上接近"内容淡出成雾"，且**零离屏开销**。
 *
 * 命中区说明：搜索框用 `graphicsLayer` 缩放（视觉收缩、布局不变），
 * 因此它的可点区域仍是整条顶栏宽度；把返回按钮画在其之后，
 * 保证返回按钮的点击优先。这是为了**避免每帧重新测量 TextField**（会掉帧）。
 */
@Composable
fun SettingsHeader(
    progress: Float,
    title: String,
    query: String,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
) {
    val density = LocalDensity.current
    val p = progress.coerceIn(0f, 1f)
    val background = MiuixTheme.colorScheme.background
    val veilPx = with(density) { VeilHeight.toPx() }

    // 展开高度 = 顶栏 + 搜索框；折叠高度 = 顶栏。直接跟随滚动，不做动画（1:1 跟手）。
    val expandedHeight = Dimens.TopBar + SearchFieldHeight
    val collapsedHeight = Dimens.TopBar
    val containerHeight = expandedHeight + (collapsedHeight - expandedHeight) * p

    // 搜索框纵向位置：展开时在标题行下方，折叠时上浮进标题行并垂直居中
    val searchTopExpanded = Dimens.TopBar
    val searchTopCollapsed = (Dimens.TopBar - SearchFieldHeight * SEARCH_SCALE_Y) / 2
    val searchTop = searchTopExpanded + (searchTopCollapsed - searchTopExpanded) * p

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(containerHeight)
            .drawVeil(background, veilPx),
    ) {
        // ---- 搜索框（画在标题行之下，保证返回按钮的点击优先）----
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = searchTop)
                .padding(horizontal = Dimens.PagePadding)
                .graphicsLayer {
                    // 向右上收缩：transformOrigin 在右上角，缩放时朝那一侧靠拢
                    transformOrigin = TransformOrigin(1f, 0f)
                    scaleX = 1f + (SEARCH_SCALE_X - 1f) * p
                    scaleY = 1f + (SEARCH_SCALE_Y - 1f) * p
                    alpha = 1f - 0.15f * p
                },
        ) {
            TextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = "搜索设置",
                useLabelAsPlaceholder = true,
            )
        }

        // ---- 顶栏行：返回 + 标题（后画，点击优先）----
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimens.TopBar),
        ) {
            // 展开态标题：居中，随滚动左移缩小并淡出
            Text(
                text = title,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.CircleButton + Dimens.PagePadding)
                    .graphicsLayer {
                        alpha = 1f - p * 1.4f
                        translationX = -20.dp.toPx() * p
                        val s = 1f - 0.12f * p
                        scaleX = s
                        scaleY = s
                    },
                fontSize = TypeScale.Title,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
            )

            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = Dimens.PagePadding)
                    .height(Dimens.TopBar),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleIconButton(
                    icon = AllegroIcons.Back,
                    onClick = onBack,
                    contentDescription = null,
                )
                // 折叠态标题：紧贴返回箭头右侧，随滚动淡入
                Text(
                    text = title,
                    modifier = Modifier
                        .padding(start = 12.dp)
                        .graphicsLayer {
                            alpha = ((p - 0.35f) / 0.65f).coerceIn(0f, 1f)
                            val s = 0.94f + 0.06f * p
                            scaleX = s
                            scaleY = s
                        },
                    fontSize = TypeLabel,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** 折叠态标题字号：18sp，比展开态（20sp）略小，避免与搜索条争视觉。 */
private val TypeLabel = 18.sp

/**
 * 头底渐隐：实体背景 + 多段渐变下沿。
 *
 * 多段（而非两段）是为了让落点更"雾"，观感接近模糊；
 * 相比 1dp 发丝线，滚动时不会出现一条硬边。
 */
private fun Modifier.drawVeil(background: Color, veilPx: Float): Modifier =
    this.drawBehind {
            // 实体区：整个头部高度
            drawRect(color = background, size = size)
            // 下沿渐隐：5 段，模拟雾化边缘
            drawRect(
                brush = Brush.verticalGradient(
                    0.00f to background,
                    0.35f to background.copy(alpha = 0.82f),
                    0.62f to background.copy(alpha = 0.46f),
                    0.84f to background.copy(alpha = 0.16f),
                    1.00f to Color.Transparent,
                    startY = size.height,
                    endY = size.height + veilPx,
                ),
                topLeft = androidx.compose.ui.geometry.Offset(0f, size.height),
                size = androidx.compose.ui.geometry.Size(size.width, veilPx),
            )
    }

