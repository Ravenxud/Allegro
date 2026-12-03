package com.ravenxud.allegro.ui.screens.settings

import androidx.compose.ui.res.stringResource
import com.ravenxud.allegro.ui.theme.Spacing
import com.ravenxud.allegro.ui.theme.Motion
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ravenxud.allegro.ui.components.CircleIconButton
import com.ravenxud.allegro.ui.theme.AllegroIcons
import com.ravenxud.allegro.ui.theme.Dimens
import com.ravenxud.allegro.ui.theme.TypeScale
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 搜索框**预留**的竖直空间。
 *
 * 关键教训（1.2.1）：1.2.0 曾给父容器设 `height(48dp + TopBar)`，
 * 结果 miuix `TextField` 被父约束压扁 → 文字显示不全。
 * 这里改成：**父容器高度只用来"占位"，搜索框自身不设高度**，
 * 由 `TextField` 自己决定多高（其他地方也都只写 `fillMaxWidth()`）。
 */
private val SearchReservedHeight = 44.dp

/** 折叠时的横向缩放。 */
private const val SEARCH_SCALE_X = 0.88f

/** 头底下沿的渐隐高度（代替原来的 1dp 发丝线）。 */
private val VeilHeight = 8.dp

/**
 * 设置页折叠头部（1.2.1：曲线动画 + 修复搜索框文字裁切）。
 *
 * [progress] 由调用方从滚动位置算出的 0→1 目标值；
 * **本组件内部再用曲线动画把它平滑掉**——直接跟随滚动会"硬邦邦跟上停下"，
 * 这是 1.2.0 反馈"过于生硬"的原因。
 *
 * - 曲线：`FastOutSlowInEasing`，240ms
 * - 搜索框：上浮进标题行 + 向右收缩
 * - 标题：缩小左移到返回箭头旁（居中份淡出、左侧份淡入）
 * - 头底：5 段渐隐，无硬边
 */
@Composable
fun SettingsHeader(
    progress: androidx.compose.runtime.State<Float>,
    title: String,
    query: String,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    showSearch: Boolean = true,
) {
    // 1.32.2 性能：**在 Header 内部**才读滚动进度。
    // 原来调用方传 `collapseProgress.value`——在 SettingsScreen 作用域读 State，
    // 滚动每移动 1px 就重组**整个设置页**（含 buildSettingsSections 重建全部分组）。
    // 改为传 State、在 Header 里读：只重组这个小头部。
    val p by animateFloatAsState(
        targetValue = progress.value.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = Motion.Duration.Compact, easing = FastOutSlowInEasing),
        label = "settingsCollapse",
    )

    val background = MiuixTheme.colorScheme.background
    val veilPx = with(LocalDensity.current) { VeilHeight.toPx() }

    // 外层只做"占位"，不约束子项高度（否则 TextField 会被压扁）
    val reservedHeight = if (showSearch) Dimens.TopBar + SearchReservedHeight + 4.dp else Dimens.TopBar
    // 渐隐层高度：展开时连搜索区一起盖住，折叠时缩到顶栏
    val veilHeight = if (showSearch) reservedHeight + (Dimens.TopBar - reservedHeight) * p else Dimens.TopBar

    // 搜索框纵向位置：展开时在顶栏下方，折叠时上浮进顶栏并垂居
    val searchTopExpanded = Dimens.TopBar - 4.dp
    // 折叠时垂直居中在顶栏内（不再靠缩放，故按预留高度估算）
    val searchTopCollapsed = 8.dp
    val searchTop = searchTopExpanded + (searchTopCollapsed - searchTopExpanded) * p

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(reservedHeight),
    ) {
        // ---- 渐隐底（自己定高，不参与子项约束）----
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(veilHeight)
                .drawVeil(background, veilPx),
        )

        // ---- 搜索框（Canvas 绘制背景，TextField 承载输入）----
        if (showSearch) {
            val surface = MiuixTheme.colorScheme.surface
            val surfaceAlt = MiuixTheme.colorScheme.surface.copy(alpha = 0.94f)
            val borderColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.12f)
            val highlight = MiuixTheme.colorScheme.surface.copy(alpha = 0.18f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = searchTop)
                    .padding(horizontal = Spacing.page)
                    .drawBehind {
                        val radius = size.height / 2f
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                listOf(surface, surfaceAlt),
                            ),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
                        )
                        drawRoundRect(
                            color = borderColor,
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
                            style = Stroke(width = 1.dp.toPx()),
                        )
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                listOf(highlight, Color.Transparent),
                                startY = 0f,
                                endY = 4.dp.toPx(),
                            ),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
                            size = Size(size.width, 4.dp.toPx().coerceAtMost(size.height)),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                TextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .fillMaxWidth(fraction = 0.92f + (SEARCH_SCALE_X - 0.92f) * p),
                    singleLine = true,
                    label = "搜索设置",
                    useLabelAsPlaceholder = true,
                    // 背景/边框全部交给外层 Canvas，否则 TextField 自带圆角与胶囊不贴合
                    colors = top.yukonga.miuix.kmp.basic.TextFieldDefaults.textFieldColors(
                        backgroundColor = Color.Transparent,
                        borderColor = Color.Transparent,
                    ),
                    insideMargin = androidx.compose.ui.unit.DpSize(0.dp, 10.dp),
                )
            }
        }

        // ---- 顶栏行（后画 → 返回按钮点击优先）----
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimens.TopBar),
        ) {
            // 展开态标题：居中，随折叠左移缩小并淡出
            Text(
                text = title,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.CircleButton + Spacing.page)
                    .graphicsLayer {
                        alpha = (1f - p * 1.5f).coerceIn(0f, 1f)
                        translationX = -24.dp.toPx() * p
                        val s = 1f - 0.14f * p
                        scaleX = s
                        scaleY = s
                    },
                fontSize = TypeScale.Title,
                textAlign = TextAlign.Center,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
            )

            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = Spacing.page)
                    .height(Dimens.TopBar),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleIconButton(
                    icon = AllegroIcons.Back,
                    onClick = onBack,
                    // 1.21.13-P2-8：功能性图标补描述（读屏）
                    contentDescription = stringResource(com.ravenxud.allegro.R.string.cd_back),
                )
                // 折叠态标题：紧贴返回箭头右侧，随折叠淡入
                Text(
                    text = title,
                    modifier = Modifier
                        .padding(start = 12.dp)
                        .graphicsLayer {
                            alpha = ((p - 0.4f) / 0.6f).coerceIn(0f, 1f)
                            val s = 0.94f + 0.06f * p
                            scaleX = s
                            scaleY = s
                        },
                    fontSize = CollapsedTitleSize,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** 折叠态标题字号（展开态是 20sp）。 */
// 1.0.0-P0：改用令牌（原来是野生的 17.sp，不在任何档位）
private val CollapsedTitleSize = 14.sp

/**
 * 头底渐隐：实体背景 + 5 段渐变下沿。
 *
 * 多段（而非两段）让落点更"雾"，观感接近模糊；
 * 相比 1dp 发丝线，滚动时不会出现一条硬边。
 *
 * 为什么不真模糊：真模糊要把滚动内容录进离屏层，而那是 0.99.x 反复卡顿的根源，
 * 已在二级页全部移除（详见 docs/reviews/SETTINGS_REWRITE.md）。
 */
private fun Modifier.drawVeil(background: Color, veilPx: Float): Modifier =
    this.drawBehind {
        drawRect(color = background, size = size)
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

/** 列表顶部要为头部预留的高度（供调用方设置 contentPadding）。 */
val SettingsHeaderReservedHeight: Dp = Dimens.TopBar + SearchReservedHeight + 4.dp
