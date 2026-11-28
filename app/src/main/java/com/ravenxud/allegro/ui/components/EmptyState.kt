package com.ravenxud.allegro.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ravenxud.allegro.ui.theme.IconSize
import com.ravenxud.allegro.ui.theme.Spacing
import com.ravenxud.allegro.ui.theme.TypeScale
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 统一空状态：图标 + 标题 + 说明 + 可选操作。
 *
 * 1.11.0 视觉改动：
 * - 图标装进 **主题色淡底圆盘**（与设置页分组标题同一套语言），不再是一个孤立灰图标
 * - 标题用 **Medium 字重**，与说明文字拉开层级
 * - 说明限制最大宽度，避免长句在平板上拉成一整行
 * - 整体留白加大，空态在视觉上"安静"而不是"空荡"
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val primary = MiuixTheme.colorScheme.primary
    Box(
        modifier = Modifier.fillMaxSize().padding(Spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            // 图标圆盘：与分组标题的"主题色 14% 圆底"统一
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(IconSize.empty * 0.72f),
                    tint = primary.copy(alpha = 0.85f),
                )
            }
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
 * 加载态（1.11.0 新增）：空态的同构版本，用于"正在取数据"。
 *
 * 为什么单独做：原来各页面在加载时要么什么都不显示（看起来像卡住），
 * 要么直接显示空态文案（"还没有书签"在数据没到时是错的）。
 * 用法与 [EmptyState] 一致，只是图标换成一个轻量的呼吸圆盘。
 */
@Composable
fun LoadingState(
    hint: String? = null,
) {
    val primary = MiuixTheme.colorScheme.primary
    // 呼吸：主题色圆盘做很轻的透明度起伏，不引入进度条（数据通常几百毫秒就到）
    val breathe = rememberInfiniteTransition(label = "loading")
        .animateFloat(
            initialValue = 0.35f,
            targetValue = 0.85f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "breathe",
        )
    Box(
        modifier = Modifier.fillMaxSize().padding(Spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(primary.copy(alpha = 0.10f * breathe.value + 0.04f)),
            )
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