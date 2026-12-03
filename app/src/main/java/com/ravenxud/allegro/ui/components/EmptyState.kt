package com.ravenxud.allegro.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ravenxud.allegro.ui.motion.CanvasProgressBar
import com.ravenxud.allegro.ui.motion.emptyStateEnter
import com.ravenxud.allegro.ui.theme.AllegroIcons
import com.ravenxud.allegro.ui.theme.IconSize
import com.ravenxud.allegro.ui.theme.Spacing
import com.ravenxud.allegro.ui.theme.TypeScale
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 统一空状态：主题色图标 + 标题 + 说明 + 可选操作。 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier.fillMaxSize().padding(Spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.emptyStateEnter(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            StateIcon(icon)
            Text(
                text = title,
                fontSize = TypeScale.Body,
                fontWeight = TypeScale.RowWeight,
                color = MiuixTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            subtitle?.let {
                Text(
                    text = it,
                    modifier = Modifier.widthIn(max = 280.dp),
                    fontSize = TypeScale.Secondary,
                    textAlign = TextAlign.Center,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            if (actionText != null && onAction != null) {
                Box(Modifier.padding(top = Spacing.s)) {
                    Button(onClick = onAction) { Text(actionText) }
                }
            }
        }
    }
}

/**
 * 1.32.0：等待首次读取时显示**静态三点**，已知进度时显示进度条。
 *
 * 之前是一个旋转的 Canvas 加载圈——用户明确要求取消"一直转动的加载动画"：
 * 二级页只是等 Room/文件 IO 的首次结果，转圈既没有信息量，又让画面永不静止。
 */
@Composable
fun LoadingState(
    hint: String? = null,
    progress: Float? = null,
) {
    val fraction = progress?.coerceIn(0f, 1f)
    Box(
        modifier = Modifier.fillMaxSize().padding(Spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = if (fraction == null) Modifier.progressSemantics() else Modifier.progressSemantics(fraction),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            if (fraction == null) {
                StaticLoadingDots()
            } else {
                CanvasProgressBar(
                    progress = fraction,
                    modifier = Modifier.width(Spacing.xxl * 3).height(Spacing.xs),
                    height = Spacing.xs.value,
                    flowing = false,
                )
            }
            hint?.let {
                Text(
                    text = it,
                    fontSize = TypeScale.Secondary,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

/** 三个静态圆点：表达"等待中"，但不做任何动画。 */
@Composable
private fun StaticLoadingDots() {
    val primary = MiuixTheme.colorScheme.primary
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        repeat(3) { index ->
            Box(
                modifier = Modifier
                    .size(Spacing.s)
                    .clip(CircleShape)
                    .background(primary.copy(alpha = 0.85f - index * 0.22f)),
            )
        }
    }
}

@Composable
private fun StateIcon(icon: ImageVector) {
    val primary = MiuixTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .size(IconSize.empty)
            .clip(CircleShape)
            .background(primary.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(IconSize.row),
            tint = primary,
        )
    }
}
