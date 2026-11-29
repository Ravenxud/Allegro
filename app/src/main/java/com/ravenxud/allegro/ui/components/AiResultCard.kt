package com.ravenxud.allegro.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
 * 1.22.0-P2：**AI 结果卡片**（摘要 / 翻译 / 问答共用）。
 *
 * 三态：加载骨架 / 内容 / 错误（6 类，各有不同出路）。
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
    Column(
        modifier = modifier
            .fillMaxWidth()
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
        // 头部
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                AllegroIcons.Favorites,
                contentDescription = null,
                modifier = Modifier.size(IconSize.small),
                tint = MiuixTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(Spacing.s))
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

        when (state) {
            AiUiState.Idle -> Unit
            AiUiState.Loading -> AiLoadingSkeleton()
            is AiUiState.Content -> AiContentBody(state.text, truncated, modelLabel)
            is AiUiState.Error -> AiErrorBody(state.kind, state.detail, onRetry, onOpenSettings)
        }
    }
}

@Composable
private fun AiKind.label(): String = when (this) {
    AiKind.SUMMARY -> stringResource(R.string.ai_summary_title)
    AiKind.TRANSLATE -> stringResource(R.string.menu_ai_translate)
    AiKind.ANSWER -> stringResource(R.string.ai_kind_answer)
}

@Composable
private fun AiLoadingSkeleton() {
    val alpha by rememberInfiniteTransition(label = "aiSkeleton").animateFloat(
        initialValue = 0.35f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "aiAlpha",
    )
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        listOf(1f, 0.92f, 0.78f, 0.55f).forEach { w ->
            Box(
                Modifier
                    .fillMaxWidth(w)
                    .height(12.dp)
                    .clip(Shapes.Tiny)
                    .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                    .graphicsLayer { this.alpha = alpha },
            )
        }
        Text(
            stringResource(R.string.ai_generating),
            fontSize = TypeScale.Caption,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun AiContentBody(text: String, truncated: Boolean, modelLabel: String) {
    Text(
        text = text,
        fontSize = TypeScale.Body,
        lineHeight = TypeScale.Body * 1.5f,
        // 1.22.0 修 S7：**去掉内层 verticalScroll**。
        // 外层 AiResultScreen 已经是整页滚动，嵌套滚动会抢手势。
        modifier = Modifier.fillMaxWidth(),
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

@Composable
private fun AiErrorBody(
    kind: AiErrorKind,
    detail: String?,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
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
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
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
