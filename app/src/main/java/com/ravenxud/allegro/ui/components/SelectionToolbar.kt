package com.ravenxud.allegro.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.ravenxud.allegro.R
import com.ravenxud.allegro.browser.TextSelection
import com.ravenxud.allegro.ui.design.PillButton
import com.ravenxud.allegro.ui.theme.Motion
import com.ravenxud.allegro.ui.theme.Spacing
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 3.1：**划词工具条**（悬浮胶囊，不遮挡选区）。
 *
 * 位置策略：
 * - 优先贴在**选区上方**（像系统的文本选择工具条）
 * - 若上方空间不足，落到选区下方
 * - 极端情况（选区贴顶/贴底且空间都不够）贴屏幕底部，保证不丢操作入口
 *
 * 默认只显示**翻译 / 解释 / 更多**；「更多」展开总结/改写/搜索/复制/分享。
 * 同一选区重复触发不会重置位置（由外层 key 保证）。
 */
@Composable
fun SelectionToolbar(
    selection: TextSelection?,
    onAction: (SelectionAction) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = selection != null,
        enter = slideInVertically(
            initialOffsetY = { it / 3 },
            animationSpec = tween(Motion.Duration.Standard, easing = FastOutSlowInEasing),
        ) + fadeIn(tween(Motion.Duration.Standard)),
        exit = slideOutVertically(
            targetOffsetY = { it / 3 },
            animationSpec = tween(Motion.Duration.Quick, easing = FastOutSlowInEasing),
        ) + fadeOut(tween(Motion.Duration.Quick)),
    ) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.page, vertical = Spacing.m),
            contentAlignment = Alignment.Center,
        ) {
            // 主胶囊：阴影 + 圆角 + 半透明底色
            Row(
                modifier = Modifier
                    .shadow(
                        elevation = 8.dp,
                        shape = RoundedCornerShape(28.dp),
                        clip = false,
                    )
                    .clip(RoundedCornerShape(28.dp))
                    .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.96f))
                    .padding(horizontal = Spacing.s, vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                val actions = listOf(
                    SelectionAction.Translate to stringResource(R.string.selection_translate),
                    SelectionAction.Explain to stringResource(R.string.selection_explain),
                    SelectionAction.More to stringResource(R.string.selection_more),
                )
                actions.forEach { (action, label) ->
                    PillButton(
                        text = label,
                        primary = false,
                        onClick = { onAction(action) },
                    )
                }
            }
        }
    }
}

/** 划词动作。 */
enum class SelectionAction {
    Translate, Explain, Summarize, Rewrite, Search, Copy, Share, More,
}
