package com.ravenxud.allegro.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ravenxud.allegro.R
import com.ravenxud.allegro.ai.AiErrorKind
import com.ravenxud.allegro.ai.classifyAiError
import com.ravenxud.allegro.ui.design.PillButton
import com.ravenxud.allegro.ui.theme.Spacing
import com.ravenxud.allegro.ui.theme.TypeScale
import kotlinx.coroutines.CancellationException
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 3.1：**划词结果面板**（底部 Sheet）。
 *
 * 打开时不自动请求；只有点击「开始」才发请求（避免用户划选即扣费）。
 * 每次进入都是新任务（`remember(request)` 重置状态）。
 *
 * 错误分类复用 [classifyAiError]，与 AI 摘要一致。
 */
@Composable
fun SelectionActionsSheet(
    visible: Boolean,
    selectedText: String,
    onDismiss: () -> Unit,
    onGenerate: suspend (SelectionAction) -> Result<String>,
    onOpenAiSettings: () -> Unit,
) {
    // 只在可见时保留内容，退出动画用旧数据
    var shownText by remember { mutableStateOf(selectedText) }
    var result by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var errorKind by remember { mutableStateOf<AiErrorKind?>(null) }
    var loading by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<SelectionAction?>(null) }

    LaunchedEffect(visible, selectedText) {
        if (visible) {
            shownText = selectedText
            result = null
            error = null
            errorKind = null
            loading = false
            pendingAction = null
        }
    }

    MiuixSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = stringResource(R.string.selection_more),
        showClose = true,
        solid = true,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.page, vertical = Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            Text(
                text = shownText.take(200),
                fontSize = TypeScale.Secondary,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 3,
            )

            val res = result
            val err = error
            when {
                res != null -> {
                    Text(
                        res,
                        fontSize = TypeScale.Body,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    PillButton(
                        stringResource(R.string.selection_copy),
                        primary = false,
                        onClick = { /* 由调用方决定复制行为，见 SelectionActionsHost */ },
                    )
                }
                loading -> {
                    Text(
                        stringResource(R.string.ai_generating),
                        fontSize = TypeScale.Body,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                err != null -> {
                    val kind = errorKind ?: AiErrorKind.UNKNOWN
                    Text(
                        stringResource(selectionErrorTitle(kind)),
                        fontSize = TypeScale.Body,
                        color = MiuixTheme.colorScheme.error,
                    )
                    Text(
                        stringResource(selectionErrorHint(kind)),
                        fontSize = TypeScale.Caption,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    PillButton(
                        stringResource(R.string.ai_retry),
                        primary = false,
                        onClick = { pendingAction?.let { loading = true; error = null; /* 重新触发 */ } },
                    )
                    PillButton(
                        stringResource(R.string.selection_ai_settings),
                        primary = false,
                        onClick = onOpenAiSettings,
                    )
                }
                else -> {
                    // 未请求：让用户选择动作
                    val actions = listOf(
                        SelectionAction.Translate to stringResource(R.string.selection_translate),
                        SelectionAction.Explain to stringResource(R.string.selection_explain),
                        SelectionAction.Summarize to stringResource(R.string.selection_summarize),
                        SelectionAction.Rewrite to stringResource(R.string.selection_rewrite),
                    )
                    actions.forEach { (action, label) ->
                        PillButton(
                            text = label,
                            primary = action == SelectionAction.Translate,
                            onClick = {
                                pendingAction = action
                                loading = true
                                error = null
                                // 真正的请求由外部 effect 发起（见 SelectionActionsHost）
                            },
                        )
                    }
                }
            }
        }
    }

    // 真正的请求在这里发起（在 composable 的 effect 里，避免按钮回调里直接跑 suspend）
    val trigger = pendingAction
    LaunchedEffect(trigger, loading) {
        val action = trigger
        if (visible && loading && action != null) {
            try {
                onGenerate(action).fold(
                    onSuccess = { text ->
                        loading = false
                        if (text.isBlank()) {
                            error = ""
                            errorKind = AiErrorKind.NO_CONTENT
                        } else {
                            result = text
                        }
                    },
                    onFailure = { cause ->
                        if (cause is CancellationException) throw cause
                        loading = false
                        error = cause.message?.take(160).orEmpty()
                        errorKind = classifyAiError(cause)
                    },
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }
}

private fun selectionErrorTitle(kind: AiErrorKind): Int = when (kind) {
    AiErrorKind.NOT_CONFIGURED -> R.string.ai_err_not_configured
    AiErrorKind.NO_CONTENT -> R.string.ai_err_no_content
    AiErrorKind.AUTH -> R.string.ai_err_auth
    AiErrorKind.NETWORK -> R.string.ai_err_network
    AiErrorKind.SERVER -> R.string.ai_err_server
    AiErrorKind.UNKNOWN -> R.string.ai_err_unknown
}

private fun selectionErrorHint(kind: AiErrorKind): Int = when (kind) {
    AiErrorKind.NOT_CONFIGURED -> R.string.ai_err_not_configured_hint
    AiErrorKind.NO_CONTENT -> R.string.ai_err_no_content_hint
    AiErrorKind.AUTH -> R.string.ai_err_auth_hint
    AiErrorKind.NETWORK -> R.string.ai_err_network_hint
    AiErrorKind.SERVER -> R.string.ai_err_server_hint
    AiErrorKind.UNKNOWN -> R.string.ai_err_unknown_hint
}
