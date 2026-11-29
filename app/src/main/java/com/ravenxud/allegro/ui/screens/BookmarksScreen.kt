package com.ravenxud.allegro.ui.screens

import com.ravenxud.allegro.ui.theme.TypeScale
import com.ravenxud.allegro.ui.theme.AllegroIcons
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import com.ravenxud.allegro.ui.components.pressScale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ravenxud.allegro.R
import com.ravenxud.allegro.data.entity.BookmarkEntity
import com.ravenxud.allegro.data.entity.BookmarkFolderEntity
import com.ravenxud.allegro.data.repo.BookmarkRepository
import com.ravenxud.allegro.ui.components.EmptyState
import com.ravenxud.allegro.ui.components.MiuixSheet
import com.ravenxud.allegro.ui.components.SheetRow
import com.ravenxud.allegro.ui.theme.Spacing
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.ravenxud.allegro.ui.theme.Dimens
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.itemsIndexed
import com.ravenxud.allegro.ui.motion.staggerEnter
import androidx.compose.ui.graphics.graphicsLayer

/** 书签页：文件夹筛选 + 移动/删除 + 导入导出入口（由外层提供）。 */
@Composable
fun BookmarksScreen(
    repository: BookmarkRepository,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
) {
    val items by repository.observeAll().collectAsState(initial = emptyList())
    val folders by repository.observeFolders().collectAsState(initial = emptyList())
    // 1.21.7-P2-4：用独立标志表示"是否已加载"，避免 nullable 引发的类型问题
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(items, folders) {
        if (items.isNotEmpty() || folders.isNotEmpty()) loaded = true
    }
    val scope = rememberCoroutineScope()

    var selectedFolderId by remember { mutableStateOf<String?>(ALL) }
    var createFolderDialog by remember { mutableStateOf(false) }
    var menuTarget by remember { mutableStateOf<BookmarkEntity?>(null) }

    val filtered = items.filter { bookmark ->
        when (selectedFolderId) {
            ALL -> true
            UNFILED -> bookmark.folderId == null
            else -> bookmark.folderId == selectedFolderId
        }
    }

    ScreenScaffold(
        title = stringResource(R.string.screen_bookmarks),
        contentUnderBar = true,
        onBack = onBack,
        actions = {
            IconButton(onClick = onImport) {
                Icon(AllegroIcons.Add, stringResource(R.string.bookmark_import))
            }
            IconButton(onClick = onExport) {
                Icon(AllegroIcons.Folder, stringResource(R.string.bookmark_export))
            }
        },
    ) { modifier ->
        Column(modifier) {
            FolderChips(
                folders = folders,
                selected = selectedFolderId,
                onSelect = { selectedFolderId = it },
                onCreate = { createFolderDialog = true },
            )

            // 1.21.13-P2-4：三态——未加载 / 空 / 有内容
            androidx.compose.animation.Crossfade(
                targetState = when {
                    !loaded -> "loading"
                    filtered.isEmpty() -> "empty"
                    else -> "content"
                },
                animationSpec = androidx.compose.animation.core.tween(
                    com.ravenxud.allegro.ui.theme.Motion.Duration.Standard,
                ),
                label = "bookmarksEmpty",
            ) { state ->
            when (state) {
                "loading" -> com.ravenxud.allegro.ui.components.LoadingState()
                "empty" -> {
                EmptyState(
                    icon = AllegroIcons.Folder,
                    title = stringResource(R.string.empty_bookmarks),
                    subtitle = stringResource(R.string.empty_bookmarks_hint),
                )
                }
                "content" -> {
                // 1.24.0：滚动边缘光（滚到顶/底时出现一道渐隐光带）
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
                    modifier = Modifier.padding(horizontal = Spacing.page),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    // 1.25.0：逐项错峰入场（不是一起蹦出来）
                    itemsIndexed(filtered, key = { _, it -> it.url }) { index, bookmark ->
                        androidx.compose.foundation.layout.Box(
                            Modifier
                                .animateItem()
                                .staggerEnter(index, filtered.size),
                        ) {
                            BookmarkRow(
                                bookmark = bookmark,
                                folderName = folders.firstOrNull { it.id == bookmark.folderId }?.name,
                                onOpen = { onOpen(bookmark.url) },
                                onLongPress = { menuTarget = bookmark },
                            )
                        }
                    }
                    item { Spacer(Modifier.height(Spacing.l)) }
                }
                // 边缘光覆盖层（不拦截触摸）
                com.ravenxud.allegro.ui.motion.CanvasEdgeGlow(
                    atTop = edgeAtTop,
                    atBottom = edgeAtBottom,
                    modifier = Modifier.fillMaxSize()
                        .padding(top = Dimens.TopBar),
                )
                }
                }   // content 分支闭合
            }
            }
        }
    }

    if (createFolderDialog) {
        FolderNameDialog(
            onDismiss = { createFolderDialog = false },
            onConfirm = { name ->
                createFolderDialog = false
                scope.launch { repository.createFolder(name) }
            },
        )
    }

    val target = menuTarget
    MiuixSheet(
        visible = target != null,
        onDismiss = { menuTarget = null },
        title = target?.title,
    ) {
        if (target != null) {
            SheetRow(AllegroIcons.Folder, stringResource(R.string.bookmark_move_unfiled)) {
                scope.launch { repository.moveToFolder(target.url, null) }
                menuTarget = null
            }
            folders.forEach { folder ->
                SheetRow(AllegroIcons.Folder, folder.name) {
                    scope.launch { repository.moveToFolder(target.url, folder.id) }
                    menuTarget = null
                }
            }
            SheetRow(AllegroIcons.Delete, stringResource(R.string.bookmark_delete)) {
                scope.launch { repository.remove(target.url) }
                menuTarget = null
            }
        }
    }
}

private const val ALL = "__all__"
private const val UNFILED = "__unfiled__"

@Composable
private fun FolderChips(
    folders: List<BookmarkFolderEntity>,
    selected: String?,
    onSelect: (String?) -> Unit,
    onCreate: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Spacing.page, vertical = Spacing.s),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Chip(stringResource(R.string.bookmark_all), selected == ALL) { onSelect(ALL) }
        Chip(stringResource(R.string.bookmark_unfiled), selected == UNFILED) { onSelect(UNFILED) }
        folders.forEach { folder ->
            Chip(folder.name, selected == folder.id) { onSelect(folder.id) }
        }
        IconButton(onClick = onCreate) {
            Icon(AllegroIcons.Add, stringResource(R.string.bookmark_new_folder))
        }
    }
}

@Composable
private fun Chip(text: String, active: Boolean, onClick: () -> Unit) {
    // 1.26.0：**选中弹簧**——切换时轻微放大，不是颜色硬切
    val scale = com.ravenxud.allegro.ui.motion.rememberSelectScale(active)
    Button(
        onClick = onClick,
        modifier = Modifier
            .height(36.dp)
            .graphicsLayer(
                scaleX = scale,
                scaleY = scale,
            ),
        cornerRadius = 18.dp,
    ) {
        Text(
            text = text,
            fontSize = TypeScale.Secondary,
            color = if (active) MiuixTheme.colorScheme.onPrimary
            else MiuixTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun BookmarkRow(
    bookmark: BookmarkEntity,
    folderName: String?,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
) {
    Card(
        onClick = onOpen,
        onLongPress = onLongPress,
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(ripple = true),
    ) {
        Row(
            modifier = Modifier.padding(start = Spacing.l, end = Spacing.m, top = Spacing.m, bottom = Spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = bookmark.title.ifBlank { bookmark.url },
                    fontSize = TypeScale.Body,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = buildString {
                        append(hostOf(bookmark.url))
                        if (!folderName.isNullOrBlank()) append(" · ").append(folderName)
                    },
                    fontSize = TypeScale.Caption,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(AllegroIcons.Folder, contentDescription = null, tint = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
    }
}

@Composable
private fun FolderNameDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    MiuixSheet(visible = true, onDismiss = onDismiss, title = stringResource(R.string.bookmark_new_folder)) {
        Column(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s)) {
            top.yukonga.miuix.kmp.basic.TextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = stringResource(R.string.bookmark_folder_name),
                useLabelAsPlaceholder = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(Spacing.m))
            Button(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.bookmark_create))
            }
        }
    }
}

private fun hostOf(url: String): String {
    val schemeEnd = url.indexOf("://")
    val rest = if (schemeEnd > 0) url.substring(schemeEnd + 3) else url
    val end = rest.indexOfFirst { it == '/' || it == '?' }
    return if (end >= 0) rest.substring(0, end) else rest
}
