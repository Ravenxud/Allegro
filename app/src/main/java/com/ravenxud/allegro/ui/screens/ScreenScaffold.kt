package com.ravenxud.allegro.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.ravenxud.allegro.R
import com.ravenxud.allegro.ui.components.CircleIconButton
import com.ravenxud.allegro.ui.motion.headerEnter
import com.ravenxud.allegro.ui.theme.AllegroIcons
import com.ravenxud.allegro.ui.theme.Dimens
import com.ravenxud.allegro.ui.theme.Motion
import com.ravenxud.allegro.ui.theme.Spacing
import com.ravenxud.allegro.ui.theme.TypeScale
import com.ravenxud.allegro.util.DiagLog
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 二级页面统一外壳。传给内容的 Modifier 已避开系统栏。
 * [contentUnderBar] 为 true 时，滚动容器用内容内边距预留 [Dimens.TopBar]，
 * 让列表初始位置在栏下方、滚动时可以从栏下穿过。固定内容使用默认值。
 */
@Composable
fun ScreenScaffold(
    title: String,
    onBack: () -> Unit,
    contentUnderBar: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    /**
     * 2.0.0：**可被弹窗采样的图层**。
     *
     * 页面里若会弹出玻璃 Sheet，传入 `rememberLayerBackdrop(...)` 的实例，
     * 页面内容就会被记录进该图层，Sheet 便能在自己背后做真正的实时模糊。
     * 传 null 时完全不加修饰符（零成本）。
     */
    layerBackdrop: com.kyant.backdrop.backdrops.LayerBackdrop? = null,
    content: @Composable (Modifier) -> Unit,
) {
    val reduceMotion = Motion.reduceMotion(LocalContext.current)
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        DiagLog.log("nav-frame", "$title at=${android.os.SystemClock.uptimeMillis()}")
        withFrameNanos { }
        entered = true
    }
    val enter by animateFloatAsState(
        targetValue = if (entered || reduceMotion) 1f else 0f,
        animationSpec = tween(durationMillis = Motion.Duration.Screen, easing = FastOutSlowInEasing),
        label = "pageEnter",
    )
    Box(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.background)) {
        // 只对内容做入场动画，底色立即铺满，避免转场时透出上一页。
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = enter
                    translationY = (1f - enter) * Spacing.m.toPx()
                }
                .then(
                    if (layerBackdrop != null) {
                        Modifier.layerBackdrop(layerBackdrop)
                    } else {
                        Modifier
                    },
                ),
        ) {
            content(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .then(if (contentUnderBar) Modifier else Modifier.padding(top = Dimens.TopBar)),
            )
        }
        SecondaryTopBar(title, onBack, actions)
    }
}

@Composable
private fun SecondaryTopBar(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val background = MiuixTheme.colorScheme.background
    val chrome = Modifier.drawWithCache {
        // 与设置折叠头部一致的 5 段渐隐，不录制整页滚动内容。
        val fadeHeight = 26.dp.toPx()
        val fade = Brush.verticalGradient(
            0.00f to background,
            0.35f to background.copy(alpha = 0.82f),
            0.62f to background.copy(alpha = 0.46f),
            0.84f to background.copy(alpha = 0.16f),
            1.00f to Color.Transparent,
            startY = size.height,
            endY = size.height + fadeHeight,
        )
        onDrawBehind {
            drawRect(background)
            drawRect(fade, topLeft = Offset(0f, size.height), size = Size(size.width, fadeHeight))
        }
    }
    Layout(
        modifier = Modifier
            .fillMaxWidth()
            .then(chrome)
            .statusBarsPadding()
            .height(Dimens.TopBar)
            .padding(horizontal = Spacing.page),
        content = {
            CircleIconButton(
                icon = AllegroIcons.Back,
                onClick = onBack,
                contentDescription = stringResource(R.string.cd_back),
            )
            Row(verticalAlignment = Alignment.CenterVertically, content = actions)
            Text(
                text = title,
                modifier = Modifier.headerEnter(),
                fontSize = TypeScale.Title,
                fontWeight = TypeScale.TitleWeight,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MiuixTheme.colorScheme.onSurface,
            )
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val back = measurables[0].measure(loose)
        val actionRow = measurables[1].measure(loose.copy(maxWidth = width - back.width))
        // 两侧留同样的宽度，确保标题居中且不会压到操作按钮。
        val side = maxOf(back.width, actionRow.width) + Spacing.s.roundToPx()
        val label = measurables[2].measure(loose.copy(maxWidth = (width - 2 * side).coerceAtLeast(0)))
        layout(width, height) {
            label.placeRelative((width - label.width) / 2, (height - label.height) / 2)
            back.placeRelative(0, (height - back.height) / 2)
            actionRow.placeRelative(width - actionRow.width, (height - actionRow.height) / 2)
        }
    }
}

@Composable
fun EmptyHint(text: String) {
    Box(
        modifier = Modifier.fillMaxSize().padding(Spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}
