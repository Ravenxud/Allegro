package com.ravenxud.allegro.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.ravenxud.allegro.ui.theme.Shapes
import com.ravenxud.allegro.ui.theme.TypeScale
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 锚定在父布局上的浮动菜单（替代贴底 sheet）。
 *
 * 定位逻辑参考 KernelSU Style UI Kit 的 `MenuPositionProvider`（GPL-3.0）：
 * 优先贴在锚点下方，下方空间不足翻到上方，最后在窗口内钳制。
 * 这里改写为 Compose 的 [PopupPositionProvider]（上游用的是 Miuix 的类型），
 * 属于**逻辑借鉴**，不是逐行复制。
 */
@Composable
fun AnchoredMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 0.94.1：支持完整退出动画——收起时先播退出再移除（原实现直接 return 只能看到进场）
    val anim = remember { Animatable(0f) }
    val visible = remember { mutableStateOf(expanded) }
    // 1.27.0：菜单项错峰入场的计数器（每行读一次，稳定顺序下是确定的）
    val rowIndex = remember { intArrayOf(0) }
    LaunchedEffect(expanded) {
        if (expanded) {
            visible.value = true
            rowIndex[0] = 0
            anim.snapTo(0f)
            // 1.27.0：**入场更有"弹出感"**——从 0.92 缩放 + 上方 10dp 滑入，
            // 弹簧带轻微过冲（DampingRatioLowBouncy），比原来的 0.96→1 更活。
            anim.animateTo(
                targetValue = 1f,
                animationSpec = androidx.compose.animation.core.spring(
                    dampingRatio = androidx.compose.animation.core.Spring.DampingRatioLowBouncy,
                    stiffness = 620f,
                ),
            )
        } else if (visible.value) {
            // 1.27.0：退出**收缩**（不是单纯淡出）——向锚点方向缩回去
            anim.animateTo(
                targetValue = 0f,
                animationSpec = tween(140, easing = com.ravenxud.allegro.ui.theme.Motion.Easing.Accelerate),
            )
            visible.value = false
        }
    }
    if (!visible.value) return
    // 1.27.0：**方向感**——记录菜单最终落在锚点下方还是上方，
    // 决定缩放原点（从锚点那侧"长出来"）。原来硬编码 0.5,0 假设永远在下方，
    // 锚点靠近屏幕底部时菜单会翻到上方，那时从顶部缩放看起来就"断了"。
    val placedBelow = remember { mutableStateOf(true) }
    val positionProvider = remember {
        MenuPositionProvider { below -> placedBelow.value = below }
    }
    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            modifier = modifier
                .width(232.dp)
                .graphicsLayer {
                    // 1.27.0：0.92 → 1.0，配合弹簧过冲会有"弹出来"的手感
                    val v = anim.value
                    val s = 0.92f + 0.08f * v
                    scaleX = s
                    scaleY = s
                    alpha = v.coerceIn(0f, 1f)
                    // 从上往下 10dp 落位（菜单通常在锚点下方）
                    translationY = (1f - v) * -10f * density
                    // 变换原点朝向锚点那侧：在下方 → 从顶部缩放；在上方 → 从底部缩放
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(
                        0.5f,
                        if (placedBelow.value) 0f else 1f,
                    )
                },
            shape = Shapes.FloatingPanel,
            color = MiuixTheme.colorScheme.surface,
            // 0.94.1：去掉 12dp 外部阴影，改 1dp 内描边（全站"少外阴影"方向）
        ) {
            // 1.27.0：**菜单项错峰**——通过 CompositionLocal 传递"第几行"，
            // MenuActionRow 自己按 index 延迟淡入（不用改所有调用点）
            Column(Modifier.padding(vertical = 6.dp)) {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalMenuRowCounter provides rowIndex,
                ) { content() }
            }
        }
    }
}

private class MenuPositionProvider(
    /** 1.27.0：回传"是否放在锚点下方"，供入场动画决定缩放原点。 */
    private val onPlaced: (below: Boolean) -> Unit = {},
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        // Compose 1.12 起第二个参数是窗口尺寸（IntSize），不是窗口矩形
        val windowBounds = IntRect(IntOffset.Zero, windowSize)
        val margin = 8
        val below = anchorBounds.bottom + margin
        val canFitBelow = below + popupContentSize.height <= windowBounds.bottom - margin
        val canFitAbove = anchorBounds.top - margin - popupContentSize.height >= windowBounds.top + margin

        val x = anchorBounds.left.coerceIn(
            windowBounds.left + margin,
            (windowBounds.right - popupContentSize.width - margin)
                .coerceAtLeast(windowBounds.left + margin),
        )
        val placedBelow = when {
            canFitBelow -> true
            canFitAbove -> false
            else -> false
        }
        // 1.27.0：通知方向（在 calculatePosition 里回调，Popup 布局时就会调用）
        onPlaced(placedBelow)
        val y = when {
            canFitBelow -> below
            canFitAbove -> anchorBounds.top - margin - popupContentSize.height
            else -> (windowBounds.bottom - popupContentSize.height - margin)
                .coerceAtLeast(windowBounds.top + margin)
        }
        return IntOffset(x, y)
    }
}

/** 浮动菜单里的一行：图标 + 文案。 */
/**
 * 1.27.0：菜单行计数器（AnchoredMenu 提供，MenuActionRow 消费）。
 *
 * 用 intArray 而不是 IntState：这个值只在组合期读一次算延迟，
 * 不需要触发重组，用普通数组避免额外的快照开销。
 */
internal val LocalMenuRowCounter =
    androidx.compose.runtime.staticCompositionLocalOf<IntArray?> { null }

@Composable
fun MenuActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    // 1.27.0：逐行错峰淡入（每行延迟 28ms，最多 6 行）
    val counter = LocalMenuRowCounter.current
    val myIndex = counter?.get(0) ?: 0
    if (counter != null) counter[0] = myIndex + 1
    val rowAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay((myIndex.coerceAtMost(6) * 28).toLong())
        rowAnim.animateTo(1f, tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = rowAnim.value
                translationX = (1f - rowAnim.value) * -8f * density
            }
            .pressScale(ripple = true)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            fontSize = TypeScale.Body,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MiuixTheme.colorScheme.onSurface,
        )
    }
}
