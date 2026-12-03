package com.ravenxud.allegro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ravenxud.allegro.R
import com.ravenxud.allegro.data.entity.HistoryEntity
import com.ravenxud.allegro.data.repo.HistoryRepository
import com.ravenxud.allegro.ui.components.CircleIconButton
import com.ravenxud.allegro.ui.components.EmptyState
import com.ravenxud.allegro.ui.components.LoadingState
import com.ravenxud.allegro.ui.design.AllegroCard
import com.ravenxud.allegro.ui.design.AllegroIconButton
import com.ravenxud.allegro.ui.design.AllegroRow
import com.ravenxud.allegro.ui.motion.staggerEnter
import com.ravenxud.allegro.ui.theme.AllegroIcons
import com.ravenxud.allegro.ui.theme.Dimens
import com.ravenxud.allegro.ui.theme.Spacing
import com.ravenxud.allegro.ui.theme.TypeScale
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** 历史记录：按「今天 / 昨天 / 更早」分组，每行显示标题、站点与时间。 */
@Composable
fun HistoryScreen(
    repository: HistoryRepository,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    onAiSummary: (() -> Unit)? = null,
) {
    val result by remember(repository) { repository.observeRecent(300) }.collectAsState(initial = null)
    val items = result
    val grouped = remember(items) { groupByDay(items.orEmpty()) }
    val scope = rememberCoroutineScope()

    ScreenScaffold(
        title = stringResource(R.string.screen_history),
        contentUnderBar = true,
        onBack = onBack,
        actions = {
            if (onAiSummary != null) {
                CircleIconButton(
                    // 不用 Favorites（星标在本 App 里代表书签）
                    icon = AllegroIcons.Sort,
                    onClick = onAiSummary,
                    contentDescription = stringResource(R.string.ai_history_summary),
                )
            }
            if (!items.isNullOrEmpty()) {
                CircleIconButton(
                    icon = AllegroIcons.Close,
                    onClick = { scope.launch { repository.clear() } },
                    contentDescription = stringResource(R.string.clear_history),
                )
            }
        },
    ) { modifier ->
        when {
            items == null -> Box(modifier.padding(top = Dimens.TopBar)) { LoadingState() }
            items.isEmpty() -> Box(modifier.padding(top = Dimens.TopBar)) {
                EmptyState(
                    icon = AllegroIcons.Recent,
                    title = stringResource(R.string.empty_history),
                    subtitle = stringResource(R.string.empty_history_hint),
                )
            }
            else -> LazyColumn(
                modifier = modifier,
                contentPadding = PaddingValues(top = Dimens.TopBar, bottom = Spacing.xxl, start = Spacing.page, end = Spacing.page),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                grouped.forEach { (label, entries) ->
                    item(key = "header_$label") {
                        Text(
                            text = label,
                            modifier = Modifier.fillMaxWidth()
                                .padding(top = Spacing.m, bottom = Spacing.xs, start = Spacing.xs),
                            fontSize = TypeScale.Secondary,
                            fontWeight = TypeScale.RowWeight,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    itemsIndexed(entries, key = { _, it -> it.url }) { index, entry ->
                        HistoryRow(
                            entry = entry,
                            onOpen = { onOpen(entry.url) },
                            onDelete = { scope.launch { repository.delete(entry.url) } },
                            modifier = Modifier.animateItem().staggerEnter(index, entries.size),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(
    entry: HistoryEntity,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AllegroCard(modifier) {
        AllegroRow(
            title = entry.title.ifBlank { entry.url },
            summary = hostOf(entry.url),
            value = timeOf(entry.lastVisitedAt),
            onClick = onOpen,
            trailing = {
                AllegroIconButton(
                    icon = AllegroIcons.Close,
                    onClick = onDelete,
                    contentDescription = stringResource(R.string.reading_list_remove),
                )
            },
        )
    }
}

private fun groupByDay(items: List<HistoryEntity>): List<Pair<String, List<HistoryEntity>>> {
    if (items.isEmpty()) return emptyList()
    val today = startOfDay(0)
    val yesterday = startOfDay(-1)
    val buckets = linkedMapOf<String, MutableList<HistoryEntity>>()
    items.forEach { item ->
        val label = when {
            item.lastVisitedAt >= today -> "今天"
            item.lastVisitedAt >= yesterday -> "昨天"
            else -> "更早"
        }
        buckets.getOrPut(label) { mutableListOf() } += item
    }
    return buckets.map { it.key to it.value }
}

private fun startOfDay(offsetDays: Int): Long {
    val calendar = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, offsetDays)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return calendar.timeInMillis
}

private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
private fun timeOf(timestamp: Long): String = timeFormat.format(Date(timestamp))

private fun hostOf(url: String): String {
    val schemeEnd = url.indexOf("://")
    val rest = if (schemeEnd > 0) url.substring(schemeEnd + 3) else url
    val end = rest.indexOfFirst { it == '/' || it == '?' }
    return if (end >= 0) rest.substring(0, end) else rest
}
