package com.ravenxud.allegro.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.ravenxud.allegro.R
import com.ravenxud.allegro.data.entity.BookmarkEntity
import com.ravenxud.allegro.data.entity.BookmarkFolderEntity
import com.ravenxud.allegro.data.repo.BookmarkRepository
import com.ravenxud.allegro.ui.components.CircleIconButton
import com.ravenxud.allegro.ui.components.EmptyState
import com.ravenxud.allegro.ui.components.LoadingState
import com.ravenxud.allegro.ui.components.MiuixSheet
import com.ravenxud.allegro.ui.components.SheetRow
import com.ravenxud.allegro.ui.design.AllegroCard
import com.ravenxud.allegro.ui.design.AllegroRow
import com.ravenxud.allegro.ui.design.PillButton
import com.ravenxud.allegro.ui.motion.rememberSelectScale
import com.ravenxud.allegro.ui.motion.staggerEnter
import com.ravenxud.allegro.ui.theme.AllegroIcons
import com.ravenxud.allegro.ui.theme.Spacing
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import com.ravenxud.allegro.ui.theme.TypeScale
import androidx.compose.foundation.background

/** 书签页：文件夹筛选 + 移动/删除 + 导入导出入口（由外层提供）。 */
@Composable
fun BookmarksScreen(
    repository: BookmarkRepository,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
) {
    // null 表示尚未收到 Room 的首次结果，空列表也是有效结果。
    val bookmarkResult by remember(repository) { repository.observeAll() }.collectAsState(initial = null)
    val folderResult by remember(repository) { repository.observeFolders() }.collectAsState(initial = null)
    val folders = folderResult.orEmpty()
    val scope = rememberCoroutineScope()

    // 2.0.0：页面内容记录进这个图层，书签的弹窗就能在自己背后做真正模糊
    val glassLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val glassBackdrop = com.kyant.backdrop.backdrops.rememberLayerBackdrop(glassLayer) {
        drawContent()
    }

    var selectedFolderId by remember { mutableStateOf<String?>(ALL) }
    var createFolderDialog by remember { mutableStateOf(false) }
    var menuTarget by remember { mutableStateOf<BookmarkEntity?>(null) }

    val filtered = bookmarkResult?.filter { bookmark ->
        when (selectedFolderId) {
            ALL -> true
            UNFILED -> bookmark.folderId == null
            else -> bookmark.folderId == selectedFolderId
        }
    }

    ScreenScaffold(
        title = stringResource(R.string.screen_bookmarks),
        onBack = onBack,
        layerBackdrop = glassBackdrop,
        actions = {
            CircleIconButton(AllegroIcons.Add, onImport, stringResource(R.string.bookmark_import))
            CircleIconButton(AllegroIcons.Folder, onExport, stringResource(R.string.bookmark_export))
        },
    ) { modifier ->
        // 文件夹筛选固定在顶栏下方，列表不再重复预留顶栏高度。
        Column(modifier.padding(top = Spacing.l)) {
            FolderChips(
                folders = folders,
                selected = selectedFolderId,
                onSelect = { selectedFolderId = it },
                onCreate = { createFolderDialog = true },
            )

            when {
                filtered == null || folderResult == null -> LoadingState()
                filtered.isEmpty() -> EmptyState(
                    icon = AllegroIcons.Folder,
                    title = stringResource(R.string.empty_bookmarks),
                    subtitle = stringResource(R.string.empty_bookmarks_hint),
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = Spacing.page, end = Spacing.page, bottom = Spacing.xxl),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    itemsIndexed(filtered, key = { _, it -> it.url }) { index, bookmark ->
                        BookmarkRow(
                            bookmark = bookmark,
                            folderName = folders.firstOrNull { it.id == bookmark.folderId }?.name,
                            onOpen = { onOpen(bookmark.url) },
                            onLongPress = { menuTarget = bookmark },
                            modifier = Modifier.animateItem().staggerEnter(index, filtered.size),
                        )
                    }
                }
            }
        }
    }

    if (createFolderDialog) {
        FolderNameDialog(
            backdrop = glassBackdrop,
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
        backdrop = glassBackdrop,
        showClose = true,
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
    val scale = rememberSelectScale(active)
    PillButton(
        text = text,
        primary = active,
        onClick = onClick,
        modifier = Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .semantics { selected = active },
    )
}

@Composable
private fun BookmarkRow(
    bookmark: BookmarkEntity,
    folderName: String?,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AllegroCard(modifier) {
        AllegroRow(
            title = bookmark.title.ifBlank { bookmark.url },
            summary = buildString {
                append(hostOf(bookmark.url))
                if (!folderName.isNullOrBlank()) append(" · ").append(folderName)
            },
            leadingIcon = AllegroIcons.Folder,
            showChevron = false,
            onClick = onOpen,
            onLongClick = onLongPress,
        )
    }
}

@Composable
private fun FolderNameDialog(
    backdrop: com.kyant.backdrop.Backdrop?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    val focusRequester = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    // 面板滑入完成后再要焦点，避免键盘与入场动画抢同一段帧
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(220)
        runCatching { focusRequester.requestFocus() }
    }

    MiuixSheet(
        visible = true,
        onDismiss = onDismiss,
        backdrop = backdrop,
        title = stringResource(R.string.bookmark_new_folder),
        showClose = true,
        scrollable = false,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.page)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Text(
                text = "给这组书签起个名字，之后可以用顶部的文件夹标签快速切换。",
                fontSize = TypeScale.Caption,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )

            // 输入区：独立柔和底板，聚焦时描边高亮
            val borderColor = if (focused) {
                MiuixTheme.colorScheme.primary.copy(alpha = 0.75f)
            } else {
                MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(com.ravenxud.allegro.ui.theme.Shapes.Tile)
                    .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                    .border(1.dp, borderColor, com.ravenxud.allegro.ui.theme.Shapes.Tile)
                    .padding(horizontal = Spacing.m, vertical = Spacing.xs),
            ) {
                top.yukonga.miuix.kmp.basic.TextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = stringResource(R.string.bookmark_folder_name),
                    useLabelAsPlaceholder = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { focused = it.isFocused },
                    colors = top.yukonga.miuix.kmp.basic.TextFieldDefaults.textFieldColors(
                        backgroundColor = androidx.compose.ui.graphics.Color.Transparent,
                        borderColor = androidx.compose.ui.graphics.Color.Transparent,
                    ),
                    insideMargin = androidx.compose.ui.unit.DpSize(0.dp, 0.dp),
                )
            }

            com.ravenxud.allegro.ui.design.PillButton(
                text = stringResource(R.string.bookmark_create),
                primary = true,
                enabled = name.isNotBlank(),
                onClick = { onConfirm(name.trim()) },
                modifier = Modifier.fillMaxWidth(),
            )
            // 次要操作弱化，不和新建设抢注意力
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(com.ravenxud.allegro.ui.theme.Shapes.Capsule)
                    .clickable(onClick = onDismiss)
                    .padding(vertical = Spacing.s),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "取消",
                    fontSize = TypeScale.Secondary,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            Spacer(Modifier.height(Spacing.xs))
        }
    }
}

private fun hostOf(url: String): String {
    val schemeEnd = url.indexOf("://")
    val rest = if (schemeEnd > 0) url.substring(schemeEnd + 3) else url
    val end = rest.indexOfFirst { it == '/' || it == '?' }
    return if (end >= 0) rest.substring(0, end) else rest
}
