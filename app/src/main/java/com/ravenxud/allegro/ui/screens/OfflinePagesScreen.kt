package com.ravenxud.allegro.ui.screens

import com.ravenxud.allegro.ui.components.pressScale
import com.ravenxud.allegro.ui.theme.TypeScale
import com.ravenxud.allegro.ui.theme.AllegroIcons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ravenxud.allegro.R
import com.ravenxud.allegro.reader.OfflinePageStore
import com.ravenxud.allegro.ui.components.EmptyState
import com.ravenxud.allegro.ui.theme.Spacing
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.ravenxud.allegro.ui.theme.Dimens
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.itemsIndexed
import com.ravenxud.allegro.ui.motion.staggerEnter
import com.ravenxud.allegro.ui.motion.removalEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.withContext

/** 离线页面列表。 */
@Composable
fun OfflinePagesScreen(
    load: () -> List<OfflinePageStore.Entry>,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit,
) {
    var version by remember { mutableStateOf(0) }
    // 1.28.1 性能（M9）：**离线索引改为异步读**。
    // `load()` 会同步读 JSON 索引文件（离线页多时几百 KB），
    // 原来在 `remember { }` 里组合期执行 → 首帧被文件 IO 阻塞。
    var itemsOrNull by remember {
        androidx.compose.runtime.mutableStateOf<List<OfflinePageStore.Entry>?>(null)
    }
    LaunchedEffect(version) {
        itemsOrNull = withContext(kotlinx.coroutines.Dispatchers.IO) { load() }
    }
    val items = itemsOrNull.orEmpty()
    val formatter = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
    // 1.26.0：**删除消失动画**——先标记"正在离场"，260ms 后再真删
    val removingIds = remember { mutableStateOf<Set<String>>(emptySet()) }
    val scope = rememberCoroutineScope()

    ScreenScaffold(contentUnderBar = true, title = stringResource(R.string.offline_title), onBack = onBack) { modifier ->
        // 1.28.1：异步读取期间先显示加载态，避免"先闪没有离线页再出现列表"
        // 同 Downloads：加载态/空态也要预留顶栏高度，避免钻到栏下面
        if (itemsOrNull == null) {
            androidx.compose.foundation.layout.Box(modifier.padding(top = Dimens.TopBar)) {
                com.ravenxud.allegro.ui.components.LoadingState()
            }
        } else if (items.isEmpty()) {
            androidx.compose.foundation.layout.Box(modifier.padding(top = Dimens.TopBar)) {
                EmptyState(
                    icon = AllegroIcons.Download,
                    title = stringResource(R.string.offline_empty),
                    subtitle = stringResource(R.string.offline_empty_hint),
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(top = Dimens.TopBar),
                modifier = modifier.padding(horizontal = Spacing.page),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                // 1.26.0：逐项错峰入场
                itemsIndexed(items, key = { _, it -> it.id }) { idx, entry ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .staggerEnter(idx, items.size)
                            .removalEffect(entry.id in removingIds.value)
                            .pressScale()
                            .clickable { onOpen(entry.fileName) },
                    ) {
                        Row(
                            modifier = Modifier.padding(start = Spacing.l, end = Spacing.s, top = Spacing.m, bottom = Spacing.m),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    entry.title.ifBlank { entry.url },
                                    fontSize = TypeScale.Body,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    "${formatter.format(Date(entry.savedAt))} · ${humanSize(entry.sizeBytes)}",
                                    fontSize = TypeScale.Caption,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            IconButton(onClick = {
                                // 1.26.0：先播消失动画，再真删
                                removingIds.value = removingIds.value + entry.id
                                scope.launch {
                                    kotlinx.coroutines.delay(260)
                                    onDelete(entry.id)
                                    removingIds.value = removingIds.value - entry.id
                                    version++
                                }
                            }) {
                                Icon(AllegroIcons.Close, null)
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(Spacing.l)) }
            }
        }
    }
}

private fun humanSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format("%.1f MB", bytes / 1024.0 / 1024.0)
    bytes >= 1024 -> String.format("%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}
