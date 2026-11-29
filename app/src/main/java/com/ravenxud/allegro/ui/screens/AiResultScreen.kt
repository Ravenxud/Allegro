package com.ravenxud.allegro.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.ravenxud.allegro.R
import com.ravenxud.allegro.ai.AiSession
import com.ravenxud.allegro.ai.AiUiState
import com.ravenxud.allegro.ui.components.AiResultCard
import com.ravenxud.allegro.ui.components.AllegroToast
import com.ravenxud.allegro.ui.theme.AllegroIcons
import com.ravenxud.allegro.ui.theme.Spacing
import com.ravenxud.allegro.ui.theme.TypeScale
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer

/**
 * 1.22.0-P2：**AI 结果二级页**。
 *
 * 为什么不用 Sheet：`MiuixSheet` 内容上限 0.58 屏，装不下长摘要。
 * 全屏 + 长滚动 + 顶栏复制/分享更合适。
 */
@Composable
fun AiResultScreen(
    session: AiSession,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
) {
    val context = LocalContext.current
    val state = session.state
    // 1.22.0 修 S7：stringResource 不能在 onClick lambda 里调，提前取
    val shareLabel = stringResource(R.string.capture_share)

    ScreenScaffold(
        title = when (session.kind) {
            com.ravenxud.allegro.ai.AiKind.SUMMARY -> stringResource(R.string.ai_summary_title)
            com.ravenxud.allegro.ai.AiKind.TRANSLATE -> stringResource(R.string.menu_ai_translate)
            com.ravenxud.allegro.ai.AiKind.ANSWER -> stringResource(R.string.ai_kind_answer)
        },
        onBack = onBack,
        actions = {
            if (state is AiUiState.Content) {
                IconButton(onClick = {
                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                        as android.content.ClipboardManager
                    cm.setPrimaryClip(
                        android.content.ClipData.newPlainText("AI", state.text),
                    )
                    AllegroToast.show(context, R.string.ai_copied)
                }) {
                    Icon(
                        AllegroIcons.Copy,
                        contentDescription = stringResource(R.string.ai_copy),
                    )
                }
                IconButton(onClick = {
                    val intent = android.content.Intent(android.content.Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(
                            android.content.Intent.EXTRA_TEXT,
                            "${session.title}\n\n${state.text}",
                        )
                    context.startActivity(
                        android.content.Intent.createChooser(intent, shareLabel)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }) {
                    Icon(
                        AllegroIcons.Share,
                        contentDescription = stringResource(R.string.capture_share),
                    )
                }
            }
        },
    ) { modifier ->
        Column(
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.page, vertical = Spacing.m),
        ) {
            if (session.title.isNotBlank()) {
                // 1.23.0：标题淡入 + 轻微上滑（延迟一点，让卡片先出场）
                val titleEnter by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = 1f,
                    animationSpec = androidx.compose.animation.core.tween(
                        durationMillis = 360,
                        delayMillis = 80,
                        easing = androidx.compose.animation.core.FastOutSlowInEasing,
                    ),
                    label = "titleEnter",
                )
                Text(
                    text = session.title,
                    fontSize = TypeScale.Secondary,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(bottom = Spacing.m)
                        .graphicsLayer(
                            alpha = titleEnter,
                            translationY = (1f - titleEnter) * 12f,
                        ),
                )
            }
            AiResultCard(
                state = state,
                kind = session.kind,
                modelLabel = session.modelLabel,
                truncated = session.truncated,
                onRetry = onRetry,
                onOpenSettings = onOpenSettings,
            )
            Spacer(Modifier.height(Spacing.xl))
        }
    }
}
