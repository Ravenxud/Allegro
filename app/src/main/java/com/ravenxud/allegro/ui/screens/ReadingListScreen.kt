package com.ravenxud.allegro.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.ravenxud.allegro.R
import com.ravenxud.allegro.data.entity.ReadingListEntity
import com.ravenxud.allegro.data.repo.ReadingListRepository
import com.ravenxud.allegro.ui.components.EmptyState
import com.ravenxud.allegro.ui.components.LoadingState
import com.ravenxud.allegro.ui.design.AllegroCard
import com.ravenxud.allegro.ui.theme.AllegroIcons
import com.ravenxud.allegro.ui.theme.Dimens
import com.ravenxud.allegro.ui.theme.Spacing
import com.ravenxud.allegro.ui.theme.TypeScale
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.foundation.layout.size
import top.yukonga.miuix.kmp.icon.MiuixIcons
import androidx.compose.runtime.setValue
import com.ravenxud.allegro.ui.motion.staggerEnter
import androidx.compose.foundation.lazy.itemsIndexed

/**
 * 1.22.0-P1：**阅读列表**。
 *
 * 与离线页的区别：只存链接和元数据，不占磁盘，需要网络才能读。
 */
@Composable
fun ReadingListScreen(
    repository: ReadingListRepository,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
) {
    val result by remember(repository) { repository.observeAll() }.collectAsState(initial = null)
    val items = result
    val scope = rememberCoroutineScope()

    ScreenScaffold(
        title = stringResource(R.string.reading_list_title),
        onBack = onBack,
        contentUnderBar = true,
    ) { modifier ->
        if (items == null) {
            Box(modifier.padding(top = Dimens.TopBar)) { LoadingState() }
        } else if (items.isEmpty()) {
            Box(modifier.padding(top = Dimens.TopBar)) {
                EmptyState(
                    icon = AllegroIcons.ListView,
                    title = stringResource(R.string.reading_list_empty),
                )
            }
        } else {
            LazyColumn(
                modifier = modifier.padding(horizontal = Spacing.page),
                contentPadding = PaddingValues(top = Dimens.TopBar, bottom = Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                // 1.26.0：逐项错峰入场
                itemsIndexed(
                    items,
                    key = { _, it -> it.url },
                ) { idx, entry ->
                    androidx.compose.foundation.layout.Box(
                        Modifier.staggerEnter(idx, items.size),
                    ) {
                    ReadingRow(
                        entry = entry,
                        onOpen = {
                            // 1.22.0 修 S6：打开时标记已读（原实现漏了）
                            scope.launch { repository.setRead(entry.url, true) }
                            onOpen(entry.url)
                        },
                        onToggleRead = { scope.launch { repository.setRead(entry.url, !entry.read) } },
                        onDelete = { scope.launch { repository.remove(entry.url) } },
                    )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadingRow(
    entry: ReadingListEntity,
    onOpen: () -> Unit,
    onToggleRead: () -> Unit,
    onDelete: () -> Unit,
) {
    AllegroCard {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(Spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    fontSize = TypeScale.Body,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = if (entry.read) MiuixTheme.colorScheme.onSurfaceVariantSummary
                    else MiuixTheme.colorScheme.onSurface,
                )
                if (entry.siteName.isNotBlank()) {
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = entry.siteName,
                        fontSize = TypeScale.Caption,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onToggleRead, modifier = Modifier.size(Dimens.CircleButton)) {
                Icon(
                    // 1.22.0 修 S6：Refresh 语义不符，改用 Ok
                    AllegroIcons.Ok,
                    contentDescription = stringResource(R.string.reading_list_toggle_read),
                    tint = if (entry.read) MiuixTheme.colorScheme.primary
                    else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(Dimens.CircleButton)) {
                Icon(
                    MiuixIcons.Delete,
                    contentDescription = stringResource(R.string.reading_list_remove),
                    tint = MiuixTheme.colorScheme.error,
                )
            }
        }
    }
}
