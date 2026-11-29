package com.ravenxud.allegro.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ravenxud.allegro.R
import com.ravenxud.allegro.ai.AiErrorKind
import com.ravenxud.allegro.ai.AiKind
import com.ravenxud.allegro.ai.AiUiState
import com.ravenxud.allegro.ui.design.PillButton
import com.ravenxud.allegro.ui.theme.AllegroIcons
import com.ravenxud.allegro.ui.theme.IconSize
import com.ravenxud.allegro.ui.theme.Shapes
import com.ravenxud.allegro.ui.theme.Spacing
import com.ravenxud.allegro.ui.theme.TypeScale
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 1.23.0：**AI 结果卡片**（摘要 / 翻译 / 问答共用）。
 *
 * 动画设计（本轮重做）：
 *   - **入场**：spring 缩放 0.92→1 + 淡入（卡片"弹"出来，不是硬出现）
 *   - **加载中**：Canvas 思考光球（双轨粒子 + 波纹扩散）+ Canvas 流光骨架
 *   - **内容**：流式逐字显现（不是整段蹦出）
 *   - **错误**：横向衰减抖动（吸引注意但不改变布局）
 *
 * 状态机：Idle → Loading → Content / Error，三态之间有 AnimatedVisibility 过渡。
 */
@Composable
fun AiResultCard(
    state: AiUiState,
    kind: AiKind,
    modelLabel: String,
    truncated: Boolean,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    // ---- 入场动画：spring 缩放 ----
    val enter by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "cardEnter",
    )

    Box(
        modifier = modifier.fillMaxWidth(),
    ) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = 0.92f + 0.08f * enter
                scaleY = 0.92f + 0.08f * enter
                alpha = enter
            }
            .clip(Shapes.Card)
            .background(MiuixTheme.colorScheme.surface)
            .border(
                1.dp,
                MiuixTheme.colorScheme.onSurface.copy(alpha = 0.07f),
                Shapes.Card,
            )
            .padding(horizontal = Spacing.l, vertical = Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        // ---- 头部 ----
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 加载中显示思考光球，否则显示静态图标
            if (state is AiUiState.Loading) {
                AiThinkingOrb(
                    diameter = IconSize.small + 4.dp,
                )
                Spacer(Modifier.width(Spacing.s))
            } else {
                Icon(
                    AllegroIcons.Favorites,
                    contentDescription = null,
                    modifier = Modifier.size(IconSize.small),
                    tint = MiuixTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(Spacing.s))
            }
            Text(
                text = kind.label(),
                fontSize = TypeScale.Body,
                fontWeight = TypeScale.RowWeight,
                modifier = Modifier.weight(1f),
            )
            if (state is AiUiState.Content || state is AiUiState.Error) {
                IconButton(onClick = onRetry) {
                    Icon(
                        AllegroIcons.Refresh,
                        contentDescription = stringResource(R.string.ai_retry),
                        modifier = Modifier.size(IconSize.small),
                    )
                }
            }
            onClose?.let {
                IconButton(onClick = it) {
                    Icon(
                        AllegroIcons.Close,
                        contentDescription = stringResource(R.string.cd_close),
                        modifier = Modifier.size(IconSize.small),
                    )
                }
            }
        }

        // ---- 内容区：三态切换带过渡 ----
        AnimatedVisibility(
            visible = state is AiUiState.Loading,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            AiLoadingBody()
        }
        AnimatedVisibility(
            visible = state is AiUiState.Content,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            (state as? AiUiState.Content)?.let {
                AiContentBody(it.text, truncated, modelLabel)
            }
        }
        AnimatedVisibility(
            visible = state is AiUiState.Error,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            (state as? AiUiState.Error)?.let {
                AiErrorBody(it.kind, it.detail, onRetry, onOpenSettings)
            }
        }
    }
    // 1.23.0：**完成辉光扫过**——从 Loading → Content 那一刻播一次。
    // 放在 Box 覆盖层而不是 Column 内，才能扫过整张卡片（不受内边距限制）。
    if (state is AiUiState.Content) {
        CompletionSweep(
            trigger = state.text,
            modifier = Modifier.matchParentSize(),
        )
    }
    }
}

@Composable
private fun AiKind.label(): String = when (this) {
    AiKind.SUMMARY -> stringResource(R.string.ai_summary_title)
    AiKind.TRANSLATE -> stringResource(R.string.menu_ai_translate)
    AiKind.ANSWER -> stringResource(R.string.ai_kind_answer)
}

/**
 * 加载态：思考光球已由父级画在头部，这里画流光骨架 + 状态文案。
 */
@Composable
private fun AiLoadingBody() {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        AiShimmerBars(
            widths = listOf(1f, 0.92f, 0.78f, 0.55f),
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp * 4 + 8.dp * 3),
        )
        Text(
            stringResource(R.string.ai_generating),
            fontSize = TypeScale.Caption,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun AiContentBody(text: String, truncated: Boolean, modelLabel: String) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        // 流式逐字显现
        StreamingText(
            text = text,
            modifier = Modifier.fillMaxWidth(),
            fontSize = TypeScale.Body,
            lineHeight = TypeScale.Body * 1.5f,
        )
        if (truncated) {
            Text(
                text = stringResource(R.string.ai_truncated),
                fontSize = TypeScale.Micro,
                color = MiuixTheme.colorScheme.error,
            )
        }
        if (modelLabel.isNotBlank()) {
            Text(
                text = modelLabel,
                fontSize = TypeScale.Micro,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun AiErrorBody(
    kind: AiErrorKind,
    detail: String?,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    // 抖动：key 用错误类型，同一类型重试失败会再抖一次
    val shakeX = shakeOnAppear(key = kind)

    val (title, hint) = when (kind) {
        AiErrorKind.NOT_CONFIGURED ->
            stringResource(R.string.ai_err_not_configured) to
                stringResource(R.string.ai_err_not_configured_hint)
        AiErrorKind.NO_CONTENT ->
            stringResource(R.string.ai_err_no_content) to
                stringResource(R.string.ai_err_no_content_hint)
        AiErrorKind.AUTH ->
            stringResource(R.string.ai_err_auth) to
                stringResource(R.string.ai_err_auth_hint)
        AiErrorKind.NETWORK ->
            stringResource(R.string.ai_err_network) to
                stringResource(R.string.ai_err_network_hint)
        AiErrorKind.SERVER ->
            stringResource(R.string.ai_err_server) to
                stringResource(R.string.ai_err_server_hint)
        AiErrorKind.UNKNOWN ->
            stringResource(R.string.ai_err_unknown) to
                stringResource(R.string.ai_err_unknown_hint)
    }
    Column(
        // 抖动只作用于错误块
        modifier = Modifier.graphicsLayer { translationX = shakeX },
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                AllegroIcons.Blocklist,
                contentDescription = null,
                modifier = Modifier.size(IconSize.small),
                tint = MiuixTheme.colorScheme.error,
            )
            Spacer(Modifier.width(Spacing.s))
            Text(
                title,
                fontSize = TypeScale.Body,
                fontWeight = TypeScale.RowWeight,
            )
        }
        Text(
            hint,
            fontSize = TypeScale.Secondary,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            when (kind) {
                AiErrorKind.NOT_CONFIGURED, AiErrorKind.AUTH -> PillButton(
                    text = stringResource(R.string.ai_go_settings),
                    primary = true,
                    onClick = onOpenSettings,
                )
                AiErrorKind.NO_CONTENT -> Unit
                else -> PillButton(
                    text = stringResource(R.string.ai_retry),
                    primary = true,
                    onClick = onRetry,
                )
            }
            if (detail != null) {
                PillButton(
                    text = if (expanded) {
                        stringResource(R.string.ai_collapse_detail)
                    } else {
                        stringResource(R.string.ai_show_detail)
                    },
                    primary = false,
                    onClick = { expanded = !expanded },
                )
            }
        }
        AnimatedVisibility(expanded, enter = fadeIn(), exit = fadeOut()) {
            Text(
                detail.orEmpty(),
                fontSize = TypeScale.Micro,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Shapes.Tiny)
                    .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                    .padding(Spacing.s),
            )
        }
    }
}
