package com.ravenxud.allegro.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.ravenxud.allegro.R
import com.ravenxud.allegro.ui.theme.Spacing
import com.ravenxud.allegro.ui.theme.TypeScale
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip

/**
 * 1.22.0-P2：**AI 结果面板**（摘要 / 翻译 / 问答共用）。
 *
 * 状态：
 *   - loading = true → 显示"正在生成…"
 *   - text 非空 → 显示结果
 *   - error 非空 → 显示错误 + 提示
 */
@Composable
fun AiResultPanel(
    title: String,
    loading: Boolean,
    text: String,
    error: String?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Text(
            text = title,
            fontSize = TypeScale.Title,
            color = MiuixTheme.colorScheme.onSurface,
        )
        when {
            loading -> {
                Text(
                    text = stringResource(R.string.ai_generating),
                    fontSize = TypeScale.Body,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            error != null -> {
                Text(
                    text = error,
                    fontSize = TypeScale.Body,
                    color = MiuixTheme.colorScheme.error,
                )
                Text(
                    text = stringResource(R.string.ai_error_hint),
                    fontSize = TypeScale.Caption,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            text.isNotBlank() -> {
                Text(
                    text = text,
                    fontSize = TypeScale.Body,
                    lineHeight = TypeScale.Body * 1.5f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp())
                        .verticalScroll(rememberScrollState()),
                )
            }
            else -> {
                Text(
                    text = stringResource(R.string.ai_not_configured),
                    fontSize = TypeScale.Body,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

/** 400.dp 的简写（避免额外 import）。 */
private fun Int.dp() = androidx.compose.ui.unit.Dp(this.toFloat())

/**
 * 1.22.0-P2：AI 结果对话框。
 */
@Composable
fun AiResultDialog(
    visible: Boolean,
    title: String,
    loading: Boolean,
    text: String,
    error: String?,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        androidx.compose.foundation.layout.Box(
            modifier = androidx.compose.ui.Modifier
                .clip(com.ravenxud.allegro.ui.theme.Shapes.Card)
                .background(MiuixTheme.colorScheme.surface),
        ) {
            AiResultPanel(
                title = title,
                loading = loading,
                text = text,
                error = error,
            )
        }
    }
}
