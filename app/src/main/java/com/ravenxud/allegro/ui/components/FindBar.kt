package com.ravenxud.allegro.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.ravenxud.allegro.R
import com.ravenxud.allegro.ui.theme.AllegroIcons
import com.ravenxud.allegro.ui.theme.Dimens
import com.ravenxud.allegro.ui.theme.IconSize
import com.ravenxud.allegro.ui.theme.Shapes
import com.ravenxud.allegro.ui.theme.Spacing
import com.ravenxud.allegro.ui.theme.TypeScale
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 1.22.0-P1：**页内查找栏**。
 *
 * 位置：底部地址栏（Dock）**上方**，与地址栏同属 chrome。
 * 原因：顶栏在 0.75 就删了，加顶部栏等于恢复双栏 chrome，与架构冲突。
 *
 * 布局：`[🔍] [输入框] [3/17] [↑] [↓] [✕]`，胶囊 40dp。
 */
@Composable
fun FindBar(
    query: String,
    onQueryChange: (String) -> Unit,
    active: Int,
    total: Int,
    pending: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    // 打开时自动获焦 + 弹键盘
    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(Dimens.PillHeight)
            .clip(Shapes.Capsule)
            .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.96f))
            .padding(start = Spacing.m, end = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Icon(
            AllegroIcons.Search,
            contentDescription = null,
            modifier = Modifier.size(IconSize.small),
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        TextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f).focusRequester(focus),
            singleLine = true,
            label = stringResource(R.string.find_hint),
            useLabelAsPlaceholder = true,
            textStyle = TextStyle(fontSize = TypeScale.Field),
            insideMargin = DpSize(0.dp, 0.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { if (total > 0) onNext() }),
        )
        // 匹配数 / 无匹配
        Text(
            text = when {
                pending -> "…"
                total == 0 && query.isNotBlank() -> stringResource(R.string.find_no_result)
                total == 0 -> ""
                else -> stringResource(
                    R.string.find_result,
                    // 修 S12：activeIndex 可能是 -1，不能直接 +1
                    if (active < 0) 0 else active + 1,
                    total,
                )
            },
            fontSize = TypeScale.Caption,
            color = if (total == 0 && query.isNotBlank()) {
                MiuixTheme.colorScheme.error
            } else {
                MiuixTheme.colorScheme.onSurfaceVariantSummary
            },
        )
        IconButton(onClick = onPrev, enabled = total > 1) {
            Icon(
                AllegroIcons.Back,
                contentDescription = stringResource(R.string.find_prev),
                modifier = Modifier.rotate(90f),
            )
        }
        IconButton(onClick = onNext, enabled = total > 1) {
            Icon(
                AllegroIcons.Forward,
                contentDescription = stringResource(R.string.find_next),
                modifier = Modifier.rotate(-90f),
            )
        }
        IconButton(onClick = onClose) {
            Icon(
                AllegroIcons.Close,
                contentDescription = stringResource(R.string.cd_close),
            )
        }
    }
}
