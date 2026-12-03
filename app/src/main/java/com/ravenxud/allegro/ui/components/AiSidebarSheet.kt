package com.ravenxud.allegro.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ravenxud.allegro.R
import com.ravenxud.allegro.ai.AiConversation
import com.ravenxud.allegro.ai.AiErrorKind
import com.ravenxud.allegro.ui.theme.Motion
import com.ravenxud.allegro.ui.theme.Spacing
import com.ravenxud.allegro.ui.design.PillButton as DesignPillButton
import com.ravenxud.allegro.ui.theme.TypeScale
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 3.1：**AI 侧栏对话**（底部 Sheet，可展开为半屏）。
 *
 * 与一次性摘要的区别：
 * - 摘要 = 一次任务 → 出结果 → 结束
 * - 侧栏 = **消息历史** + 输入框，可追问
 *
 * 隐私：
 * - 首次发送时才抓当前页正文作为上下文
 * - 页面切换后历史作废（由 AiConversation 管理）
 * - 无痕页不上报正文（由调用方保证）
 */
@Composable
fun AiSidebarSheet(
    visible: Boolean,
    conversation: AiConversation,
    onDismiss: () -> Unit,
    onSend: (String) -> Unit,
    onOpenAiSettings: () -> Unit,
) {
    var input by remember { mutableStateOf("") }

    MiuixSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = conversation.title.ifBlank { "AI 对话" },
        showClose = true,
        solid = true,
        scrollable = false,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.page, vertical = Spacing.m),
        ) {
            // 消息列表（高度随内容增长，最大半屏）
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                if (conversation.messages.isEmpty()) {
                    item {
                        Text(
                            text = "问点什么吧，我会结合当前页面内容回答。",
                            fontSize = TypeScale.Secondary,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                } else {
                    items(conversation.messages) { msg ->
                        MessageBubble(msg.role, msg.content)
                    }
                }
                if (conversation.generating) {
                    item {
                        Text(
                            text = "正在思考…",
                            fontSize = TypeScale.Secondary,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
                conversation.error?.let { err ->
                    item {
                        Text(
                            text = stringResource(conversationError(err)),
                            fontSize = TypeScale.Caption,
                            color = MiuixTheme.colorScheme.error,
                        )
                        DesignPillButton(
                            stringResource(R.string.ai_go_settings),
                            primary = false,
                            onClick = onOpenAiSettings,
                        )
                    }
                }
            }

            Spacer(Modifier.height(Spacing.m))

            // 输入框 + 发送
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                TextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    label = "问点什么…",
                    useLabelAsPlaceholder = true,
                )
                DesignPillButton(
                    text = "发送",
                    primary = true,
                    enabled = input.isNotBlank() && !conversation.generating,
                    onClick = {
                        onSend(input)
                        input = ""
                    },
                )
            }
        }
    }
}

@Composable
private fun MessageBubble(role: String, content: String) {
    val isUser = role == "user"
    val bg = if (isUser) {
        MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
    } else {
        MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    }
    Box(
        Modifier.fillMaxWidth(),
        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(16.dp))
                .background(bg)
                .padding(Spacing.m),
        ) {
            Text(
                text = if (isUser) "你" else "AI",
                fontSize = TypeScale.Caption,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(4.dp))
            SelectionContainer {
                Text(content, fontSize = TypeScale.Body, color = MiuixTheme.colorScheme.onSurface)
            }
        }
    }
}

private fun conversationError(kind: AiErrorKind): Int = when (kind) {
    AiErrorKind.NOT_CONFIGURED -> R.string.ai_err_not_configured
    AiErrorKind.NO_CONTENT -> R.string.ai_err_no_content
    AiErrorKind.AUTH -> R.string.ai_err_auth
    AiErrorKind.NETWORK -> R.string.ai_err_network
    AiErrorKind.SERVER -> R.string.ai_err_server
    AiErrorKind.UNKNOWN -> R.string.ai_err_unknown
}
