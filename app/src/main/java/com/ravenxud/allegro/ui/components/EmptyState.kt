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
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.runtime.getValue
import com.ravenxud.allegro.ui.motion.emptyStateEnter
import com.ravenxud.allegro.ui.motion.CanvasHaloIcon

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
            // 1.25.0：**整体入场**（从下方弹入 + 淡入），空态不再"硬出现"
            modifier = Modifier.emptyStateEnter(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            // 1.25.0：**Canvas 虚线光环**（替代纯色圆底）。
            // 外圈 12 段虚线缓慢旋转 + 呼吸光晕，让空态"活着"。
            Box(
                modifier = Modifier.size(72.dp),
                contentAlignment = Alignment.Center,
            ) {
                CanvasHaloIcon(
                    modifier = Modifier.matchParentSize(),
                    color = primary,
                )
                // 内圈淡底（保留原来的"主题色 12% 圆底"质感）
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(IconSize.empty * 0.62f),
                        tint = primary.copy(alpha = 0.88f),
                    )
                }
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
    /** 1.24.0：外部可控的确定性进度（0..1）；null = 不确定进度（持续旋转）。 */
    progress: Float? = null,
) {
    val primary = MiuixTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "loading")

    // 旋转相位：8 秒一圈（慢，不焦躁）
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "spin",
    )
    // 核心呼吸
    val breathe by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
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
            // 1.24.0：**Canvas 加载圈**（替代原来的纯色呼吸圆盘）。
            // 构成：外弧（旋转的渐变拖尾）+ 内核（呼吸的实心圆）+ 外光晕。
            Canvas(Modifier.size(56.dp)) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val maxR = size.minDimension / 2f
                val stroke = 2.5.dp.toPx()

                // 外光晕：呼吸
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = 0.16f * breathe),
                            primary.copy(alpha = 0.05f * breathe),
                            Color.Transparent,
                        ),
                        center = Offset(cx, cy),
                        radius = maxR * breathe,
                    ),
                    radius = maxR * breathe,
                    center = Offset(cx, cy),
                )

                if (progress != null) {
                    // 确定进度：底轨 + 进度弧
                    val p = progress.coerceIn(0f, 1f)
                    val rect = androidx.compose.ui.geometry.Size(
                        size.width - stroke, size.height - stroke,
                    )
                    val tl = Offset(stroke / 2f, stroke / 2f)
                    drawArc(
                        color = primary.copy(alpha = 0.12f),
                        startAngle = 0f, sweepAngle = 360f, useCenter = false,
                        topLeft = tl, size = rect, style = Stroke(stroke),
                    )
                    drawArc(
                        color = primary,
                        startAngle = -90f, sweepAngle = 360f * p, useCenter = false,
                        topLeft = tl, size = rect,
                        style = Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
                    )
                } else {
                    // 不确定进度：两段对向旋转的弧
                    val rect = androidx.compose.ui.geometry.Size(
                        size.width - stroke * 2, size.height - stroke * 2,
                    )
                    val tl = Offset(stroke, stroke)
                    rotate(spin) {
                        drawArc(
                            color = primary,
                            startAngle = 0f, sweepAngle = 100f, useCenter = false,
                            topLeft = tl, size = rect,
                            style = Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
                        )
                    }
                    rotate(-spin * 0.7f + 180f) {
                        drawArc(
                            color = primary.copy(alpha = 0.35f),
                            startAngle = 0f, sweepAngle = 70f, useCenter = false,
                            topLeft = tl, size = rect,
                            style = Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
                        )
                    }
                }

                // 内核：呼吸的小圆
                drawCircle(
                    color = primary.copy(alpha = 0.25f + 0.25f * breathe),
                    radius = maxR * 0.16f * (0.85f + 0.15f * breathe),
                    center = Offset(cx, cy),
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