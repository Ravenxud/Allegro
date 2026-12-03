package com.ravenxud.allegro.ui.screens

import com.ravenxud.allegro.ui.theme.TypeScale
import com.ravenxud.allegro.ui.theme.AllegroIcons
import android.widget.Toast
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ravenxud.allegro.R
import com.ravenxud.allegro.data.UserScript
import com.ravenxud.allegro.data.UserScriptStore
import com.ravenxud.allegro.ui.components.EmptyState
import com.ravenxud.allegro.ui.components.MiuixSheet
import com.ravenxud.allegro.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.net.HttpURLConnection
import java.net.URL
import com.ravenxud.allegro.ui.theme.Dimens
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.itemsIndexed
import com.ravenxud.allegro.ui.motion.staggerEnter
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.draw.clip

/** 用户脚本管理：安装（URL / 粘贴）、启用开关、删除。 */
@Composable
fun UserScriptsScreen(
    store: UserScriptStore,
    onBack: () -> Unit,
) {
    // 2.0.0：与书签一致的玻璃弹窗（页面内容进图层，弹窗背后真模糊）
    val glassLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val glassBackdrop = com.kyant.backdrop.backdrops.rememberLayerBackdrop(glassLayer) {
        drawContent()
    }

    var version by remember { mutableIntStateOf(0) }
    // 1.28.0 性能（M9）：**脚本列表改为异步读**。
    // `store.all()` 会同步读 index.json + 每个脚本文件（几个到几十个 readText），
    // 原来在 `remember { }` 里直接在组合期跑 → **首帧被文件 IO 阻塞**。
    // 现在 null = 加载中（显示 LoadingState），读完再出列表。
    var scripts by remember { mutableStateOf<List<com.ravenxud.allegro.data.UserScript>?>(null) }
    LaunchedEffect(version) {
        scripts = withContext(Dispatchers.IO) { store.all() }
    }
    var showInstall by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // 配置变化时 context 里的 resources 可能是旧的，用 Compose 的 LocalResources 才符合 lint 要求
    val resources = androidx.compose.ui.platform.LocalResources.current
    val scope = rememberCoroutineScope()

    ScreenScaffold(
        title = stringResource(R.string.userscript_title),
        contentUnderBar = true,
        onBack = onBack,
        layerBackdrop = glassBackdrop,
        actions = {
            IconButton(onClick = { showInstall = true }) {
                Icon(AllegroIcons.Add, stringResource(R.string.userscript_install))
            }
        },
    ) { modifier ->
        val list = scripts
        // 同 Downloads：加载态/空态也要预留顶栏高度
        if (list == null) {
            androidx.compose.foundation.layout.Box(modifier.padding(top = Dimens.TopBar)) {
                com.ravenxud.allegro.ui.components.LoadingState()
            }
        } else if (list.isEmpty()) {
            androidx.compose.foundation.layout.Box(modifier.padding(top = Dimens.TopBar)) {
                EmptyState(
                    icon = AllegroIcons.Folder,
                    title = stringResource(R.string.userscript_empty),
                    subtitle = stringResource(R.string.userscript_empty_hint),
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(top = Dimens.TopBar),
                modifier = modifier.padding(horizontal = Spacing.page),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                // 1.26.0：逐项错峰入场
                itemsIndexed(list, key = { _, it -> it.id }) { idx, script ->
                    ScriptRow(
                        script = script,
                        modifier = Modifier
                            .animateItem()
                            .staggerEnter(idx, list.size),
                        onToggle = { enabled ->
                            // 1.28.0：写文件放 IO，避免主线程
                            scope.launch {
                                withContext(Dispatchers.IO) { store.setEnabled(script.id, enabled) }
                                version++
                            }
                        },
                        onDelete = {
                            scope.launch {
                                withContext(Dispatchers.IO) { store.delete(script.id) }
                                version++
                            }
                        },
                    )
                }
                item { Spacer(Modifier.height(Spacing.l)) }
            }
        }
    }

    if (showInstall) {
        InstallDialog(
            backdrop = glassBackdrop,
            onDismiss = { showInstall = false },
            onInstallUrl = { raw ->
                scope.launch {
                    val text = withContext(Dispatchers.IO) { download(raw) }
                    val installed = text?.let { store.install(it) }
                    showInstall = false
                    version++
                    Toast.makeText(
                        context,
                        if (installed != null) resources.getString(R.string.userscript_installed, installed.name)
                        else resources.getString(R.string.userscript_install_failed),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
            onInstallText = { code ->
                val installed = store.install(code)
                showInstall = false
                version++
                Toast.makeText(
                    context,
                    if (installed != null) resources.getString(R.string.userscript_installed, installed.name)
                    else resources.getString(R.string.userscript_install_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            },
        )
    }
}

@Composable
private fun ScriptRow(
    script: UserScript,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = Spacing.l, end = Spacing.s, top = Spacing.m, bottom = Spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    script.name,
                    fontSize = TypeScale.Body,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    script.matches.joinToString(" "),
                    fontSize = TypeScale.Caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            Switch(checked = script.enabled, onCheckedChange = onToggle)
            IconButton(onClick = onDelete) {
                Icon(AllegroIcons.Delete, null)
            }
        }
    }
}

@Composable
private fun InstallDialog(
    backdrop: com.kyant.backdrop.Backdrop?,
    onDismiss: () -> Unit,
    onInstallUrl: (String) -> Unit,
    onInstallText: (String) -> Unit,
) {
    var mode by remember { mutableStateOf(0) } // 0=URL, 1=粘贴
    var input by remember { mutableStateOf("") }

    MiuixSheet(
        visible = true,
        onDismiss = onDismiss,
        backdrop = backdrop,
        title = stringResource(R.string.userscript_install),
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
            // 来源切换：Canvas 分段控件，和设置页同一套语言
            com.ravenxud.allegro.ui.motion.CanvasSegmentedControl(
                selected = mode,
                labels = listOf("URL", stringResource(R.string.userscript_paste)),
                onSelect = { mode = it },
                height = 32f,
            )

            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(com.ravenxud.allegro.ui.theme.Shapes.Tile)
                    .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                    .padding(horizontal = Spacing.m, vertical = Spacing.xs),
            ) {
                TextField(
                    value = input,
                    onValueChange = { input = it },
                    label = if (mode == 0) {
                        "https://…/script.user.js"
                    } else {
                        stringResource(R.string.userscript_paste_hint)
                    },
                    useLabelAsPlaceholder = true,
                    singleLine = mode == 0,
                    maxLines = if (mode == 0) 1 else 10,
                    modifier = Modifier.fillMaxWidth(),
                    colors = top.yukonga.miuix.kmp.basic.TextFieldDefaults.textFieldColors(
                        backgroundColor = androidx.compose.ui.graphics.Color.Transparent,
                        borderColor = androidx.compose.ui.graphics.Color.Transparent,
                    ),
                    insideMargin = androidx.compose.ui.unit.DpSize(0.dp, 0.dp),
                )
            }

            com.ravenxud.allegro.ui.design.PillButton(
                text = stringResource(R.string.userscript_do_install),
                primary = true,
                enabled = input.isNotBlank(),
                onClick = {
                    if (input.isBlank()) return@PillButton
                    if (mode == 0) onInstallUrl(input.trim()) else onInstallText(input)
                },
                modifier = Modifier.fillMaxWidth(),
            )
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

private fun download(url: String): String? = runCatching {
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 8000
        readTimeout = 15000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "Allegro")
    }
    connection.inputStream.bufferedReader().use { it.readText() }
}.getOrNull()
