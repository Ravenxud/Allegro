package com.ravenxud.allegro.ui.screens

import com.ravenxud.allegro.ui.components.LoadingState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import com.ravenxud.allegro.ui.theme.TypeScale
import com.ravenxud.allegro.ui.theme.AllegroIcons
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.ravenxud.allegro.ui.components.pressScale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ravenxud.allegro.R
import com.ravenxud.allegro.data.entity.DownloadEntity
import com.ravenxud.allegro.data.repo.DownloadRepository
import com.ravenxud.allegro.download.DownloadCenter
import com.ravenxud.allegro.download.DownloadProgress
import com.ravenxud.allegro.download.DownloadStatus
import com.ravenxud.allegro.ui.components.EmptyState
import com.ravenxud.allegro.ui.theme.Spacing
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Pause
import top.yukonga.miuix.kmp.icon.extended.Play
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.ravenxud.allegro.ui.theme.Dimens
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize

/**
 * 下载列表：按「进行中 / 已完成」分组，单行只保留一个主操作，
 * 进度信息压在第二行右对齐，降低拥挤感。
 */
@Composable
fun DownloadsScreen(
    repository: DownloadRepository,
    center: DownloadCenter,
    onBack: () -> Unit,
) {
    // 1.32.0：首次发射前显示加载态，之后即使列表为空也走空态（不再一直转）
    val result by remember(repository) { repository.observeAll() }.collectAsState(initial = null)
    val loaded = result != null
    val items = result.orEmpty()
    val progress by center.progress.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val active = items.filter { it.status in ACTIVE_STATUS }
    val finished = items.filter { it.status !in ACTIVE_STATUS }

    ScreenScaffold(contentUnderBar = true, title = stringResource(R.string.screen_downloads), onBack = onBack) { modifier ->
        // contentUnderBar = true 时由内容自己预留顶栏高度；加载态/空态同样要预留，
        // 否则会钻到栏下面（书签等页顶部错位的同源问题）。
        if (!loaded) {
            Box(modifier.padding(top = Dimens.TopBar)) { LoadingState() }
        } else if (items.isEmpty()) {
            Box(modifier.padding(top = Dimens.TopBar)) {
                EmptyState(
                    icon = AllegroIcons.Download,
                    title = stringResource(R.string.empty_downloads),
                    subtitle = stringResource(R.string.empty_downloads_hint),
                )
            }
        } else {
            // 1.24.0：滚动边缘光
            val listState = androidx.compose.foundation.lazy.rememberLazyListState()
            val edgeAtTop by androidx.compose.runtime.remember(listState) {
                androidx.compose.runtime.derivedStateOf {
                    listState.firstVisibleItemIndex == 0 &&
                        listState.firstVisibleItemScrollOffset <= 4
                }
            }
            val edgeAtBottom by androidx.compose.runtime.remember(listState) {
                androidx.compose.runtime.derivedStateOf {
                    val info = listState.layoutInfo
                    val last = info.visibleItemsInfo.lastOrNull()
                    last == null || (
                        last.index >= info.totalItemsCount - 1 &&
                            last.offset + last.size <= info.viewportEndOffset + 4
                        )
                }
            }
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = Dimens.TopBar),
                modifier = modifier.padding(horizontal = Spacing.page),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                if (active.isNotEmpty()) {
                    item(key = "header_active") {
                        GroupHeader(stringResource(R.string.download_group_active, active.size))
                    }
                    items(active, key = { it.id }) { item ->
                        DownloadCard(
                            item = item,
                            modifier = Modifier.animateItem(),
                            live = progress[item.id],
                            onPause = { center.pause(item.id) },
                            onResume = { center.resume(item.id) },
                            onRetry = { center.retry(item.id) },
                            onOpen = {
                                val intent = center.openIntent(item.id)
                                if (intent != null) {
                                    runCatching { context.startActivity(intent) }
                                } else {
                                    com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.download_open_failed)
                                }
                            },
                            onDelete = {
                                if (item.status in ACTIVE_STATUS) {
                                    center.cancel(item.id)
                                } else {
                                    scope.launch { repository.delete(item.id) }
                                }
                            },
                        )
                    }
                }

                if (finished.isNotEmpty()) {
                    item(key = "header_done") {
                        GroupHeader(stringResource(R.string.download_group_finished, finished.size))
                    }
                    items(finished, key = { it.id }) { item ->
                        DownloadCard(
                            item = item,
                            modifier = Modifier.animateItem(),
                            live = progress[item.id],
                            onPause = { center.pause(item.id) },
                            onResume = { center.resume(item.id) },
                            onRetry = { center.retry(item.id) },
                            onOpen = {
                                val intent = center.openIntent(item.id)
                                if (intent != null) {
                                    runCatching { context.startActivity(intent) }
                                } else {
                                    com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.download_open_failed)
                                }
                            },
                            onDelete = { scope.launch { repository.delete(item.id) } },
                        )
                    }
                }

                item(key = "bottom_space") { Spacer(Modifier.height(Spacing.l)) }
            }
            com.ravenxud.allegro.ui.motion.CanvasEdgeGlow(
                atTop = edgeAtTop,
                atBottom = edgeAtBottom,
                modifier = Modifier.fillMaxSize().padding(top = Dimens.TopBar),
            )
            }
        }
    }
}

private val ACTIVE_STATUS = setOf(DownloadStatus.RUNNING, DownloadStatus.PENDING, DownloadStatus.PAUSED)

@Composable
private fun GroupHeader(text: String) {
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.s, start = Spacing.xs),
        fontSize = TypeScale.Secondary,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    )
}

@Composable
private fun DownloadCard(
    item: DownloadEntity,
    modifier: Modifier = Modifier,
    live: DownloadProgress?,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val running = item.status == DownloadStatus.RUNNING || item.status == DownloadStatus.PENDING
    val percent = live?.percent ?: storedPercent(item)
    val showBar = item.status in ACTIVE_STATUS && item.status != DownloadStatus.PAUSED || item.status == DownloadStatus.PAUSED

    Card(
        onClick = { if (item.status == DownloadStatus.DONE) onOpen() },
        modifier = modifier
            .fillMaxWidth()
            .pressScale(ripple = true),
    ) {
        Column(Modifier.padding(horizontal = Spacing.page, vertical = Spacing.m)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.fileName,
                        fontSize = TypeScale.Body,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = statusLine(item, percent),
                        fontSize = TypeScale.Caption,
                        color = statusColor(item.status),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(0.dp))
                when {
                    running -> {
                        IconButton(onClick = onPause) {
                            Icon(AllegroIcons.Pause, stringResource(R.string.download_pause))
                        }
                        IconButton(onClick = onDelete) {
                            Icon(AllegroIcons.Close, stringResource(R.string.download_cancel))
                        }
                    }
                    item.status == DownloadStatus.PAUSED -> {
                        IconButton(onClick = onResume) {
                            Icon(AllegroIcons.Play, stringResource(R.string.download_resume))
                        }
                        IconButton(onClick = onDelete) {
                            Icon(AllegroIcons.Close, stringResource(R.string.download_cancel))
                        }
                    }
                    item.status == DownloadStatus.FAILED -> {
                        IconButton(onClick = onRetry) {
                            Icon(AllegroIcons.Refresh, stringResource(R.string.download_retry))
                        }
                        IconButton(onClick = onDelete) {
                            Icon(AllegroIcons.Close, null)
                        }
                    }
                    else -> IconButton(onClick = onDelete) {
                        Icon(AllegroIcons.Close, null)
                    }
                }
            }

            if (showBar) {
                Spacer(Modifier.height(Spacing.s))
                val animatedPercent by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = percent / 100f,
                    animationSpec = androidx.compose.animation.core.tween(
                        com.ravenxud.allegro.ui.theme.Motion.Duration.Instant,
                    ),
                    label = "dlProgress",
                )
                // 1.25.0：Canvas 进度条（渐变填充 + 流动光带 + 头部光点）
                com.ravenxud.allegro.ui.motion.CanvasProgressBar(
                    progress = animatedPercent,
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                    // 1.28.0 性能（M4）：**只有真正在下载时才跑流光**。
                    // 暂停/排队时进度条静止即可——原来暂停后流光仍在每帧跑，
                    // 停在这个页面就持续耗电。
                    flowing = item.status == DownloadStatus.RUNNING,
                )
                Spacer(Modifier.height(Spacing.xs))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    // 1.5.0：百分比做滚动过渡——下载进度每跳一次都硬变很"干"
                    val shownPercent = com.ravenxud.allegro.ui.motion.animatedCount(percent)
                    Text(
                        text = "$shownPercent%",
                        fontSize = TypeScale.Caption,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.weight(1f))
                    val extra = buildString {
                        if (live != null && live.speedBytesPerSec > 0) append(humanSpeed(live.speedBytesPerSec))
                        if (live != null && live.etaSeconds > 0) {
                            if (isNotEmpty()) append(" · ")
                            append("剩余 ").append(humanEta(live.etaSeconds))
                        }
                    }
                    if (extra.isNotEmpty()) {
                        Text(
                            text = extra,
                            fontSize = TypeScale.Caption,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun statusLine(item: DownloadEntity, percent: Int): String = when (item.status) {
    DownloadStatus.DONE -> stringResource(R.string.download_status_done)
    DownloadStatus.FAILED -> stringResource(R.string.download_status_failed)
    DownloadStatus.CANCELED -> stringResource(R.string.download_status_canceled)
    DownloadStatus.PAUSED -> stringResource(R.string.download_status_paused, percent)
    else -> stringResource(R.string.download_status_running, percent)
}

@Composable
private fun statusColor(status: Int) = when (status) {
    DownloadStatus.FAILED -> MiuixTheme.colorScheme.error
    DownloadStatus.DONE -> MiuixTheme.colorScheme.primary
    else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
}

private fun storedPercent(item: DownloadEntity): Int =
    if (item.totalBytes > 0) ((item.bytesSoFar * 100) / item.totalBytes).toInt().coerceIn(0, 100) else 0

private fun humanSpeed(bytesPerSec: Long): String {
    val kb = bytesPerSec / 1024.0
    return if (kb >= 1024) String.format("%.1f MB/s", kb / 1024) else String.format("%.0f KB/s", kb)
}

private fun humanEta(seconds: Long): String =
    if (seconds >= 60) "${seconds / 60} 分 ${seconds % 60} 秒" else "${seconds} 秒"
