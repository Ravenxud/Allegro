package com.ravenxud.allegro.ui.screens.settings

import android.content.Context
import android.content.res.Resources
import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ravenxud.allegro.R
import com.ravenxud.allegro.adblock.AdBlockRepository
import com.ravenxud.allegro.adblock.FilterSources
import com.ravenxud.allegro.data.SettingsRepository
import com.ravenxud.allegro.data.model.DesktopUa
import com.ravenxud.allegro.data.model.SearchEngines
import com.ravenxud.allegro.data.model.ThemeMode
import com.ravenxud.allegro.data.model.WallpaperSource
import com.ravenxud.allegro.ui.design.AllegroRow
import com.ravenxud.allegro.ui.theme.AllegroIcons
import com.ravenxud.allegro.update.UpdateRepository
import com.ravenxud.allegro.update.UpdateState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference

/**
 * 设置页全部分组（1.1.0 重写）。
 *
 * 旧版把这些内容摊在 `LazyColumn` 里，每组重复两段 `if (match(...))`（标题一段、卡片一段），
 * 关键词以中文字面量写死 26 次，分隔线手写 21 次。现在集中在这里：
 * **一个分组 = 一个 [SettingsSection]**，页面只负责渲染。
 *
 * 纪律：
 * - 新增设置项时只加一行 `rows += { ... }` 与一个关键词，不要再动页面骨架；
 * - 关键词用**用户会想到的词**（主题/深色/字体…），不要写界面里不出现的同义词堆砌；
 * - 分组内的顺序即界面顺序，用户是靠位置记的。
 */
@Composable
fun buildSettingsSections(
    settings: SettingsRepository,
    adBlock: AdBlockRepository,
    update: UpdateRepository,
    context: Context,
    resources: Resources,
    scope: CoroutineScope,
    theme: ThemeMode,
    engineId: String,
    wallpaperSource: WallpaperSource,
    wallpaper: String?,
    pickWallpaper: () -> Unit,
    blockEnabled: Boolean,
    blockedCount: Int,
    updating: Boolean,
    updateMessage: String?,
    onUpdateMessage: (String?) -> Unit,
    showHomeBookmarks: Boolean,
    textZoom: Int,
    reduceMotion: Boolean,
    onShowZoomDialog: () -> Unit,
    alwaysDesktop: Boolean,
    desktopUa: DesktopUa,
    repoInput: MutableState<String>,
    updateState: UpdateState,
    kernel: Pair<String, String>,
    version: String,
    onOpenSync: () -> Unit,
    onOpenSiteRules: () -> Unit,
    onOpenShaderSmoke: () -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenNavPilot: () -> Unit,
    onClearData: () -> Unit,
): List<SettingsSection> = listOf(

    // ---------------------------------------------------------------- 主题与外观
    SettingsSection(
        title = stringResource(R.string.settings_theme),
        icon = AllegroIcons.Theme,
        keywords = listOf("主题", "深色", "浅色", "跟随系统", "壁纸", "外观"),
        rows = buildList {
            ThemeMode.entries.forEach { mode ->
                add {
                    RadioButtonPreference(
                        title = stringResource(mode.labelRes()),
                        selected = theme == mode,
                        onClick = { settings.setThemeMode(mode) },
                    )
                }
            }
            WallpaperSource.entries.forEach { source ->
                add {
                    RadioButtonPreference(
                        title = stringResource(source.labelRes()),
                        selected = wallpaperSource == source,
                        onClick = { settings.setWallpaperSource(source) },
                    )
                }
            }
            if (wallpaperSource == WallpaperSource.CUSTOM) {
                add {
                    BasicComponent(
                        title = stringResource(R.string.settings_wallpaper_pick),
                        summary = if (wallpaper == null) {
                            stringResource(R.string.settings_wallpaper_summary)
                        } else {
                            stringResource(R.string.settings_wallpaper_on)
                        },
                        onClick = pickWallpaper,
                    )
                }
                if (wallpaper != null) {
                    add {
                        BasicComponent(
                            title = stringResource(R.string.settings_wallpaper_reset),
                            onClick = { settings.setWallpaperUri(null) },
                        )
                    }
                }
            }
        },
    ),

    // ---------------------------------------------------------------- 搜索引擎
    SettingsSection(
        title = stringResource(R.string.settings_search_engine),
        icon = AllegroIcons.Search,
        keywords = listOf("搜索", "引擎", "默认", "地址栏", "百度", "必应", "谷歌"),
        rows = SearchEngines.builtIn.map { engine ->
            {
                RadioButtonPreference(
                    title = engine.name,
                    selected = engineId == engine.id,
                    onClick = { settings.setSearchEngine(engine.id) },
                )
            }
        },
    ),

    // ---------------------------------------------------------------- 浏览
    SettingsSection(
        title = stringResource(R.string.settings_browsing),
        icon = AllegroIcons.Home,
        keywords = listOf("浏览", "桌面版", "UA", "缩放", "字体", "字号"),
        rows = buildList {
            add {
                AllegroRow(
                    title = "页面缩放",
                    summary = "$textZoom%",
                    onClick = onShowZoomDialog,
                )
            }
            add {
                SwitchPreference(
                    checked = alwaysDesktop,
                    onCheckedChange = { settings.setAlwaysDesktop(it) },
                    title = stringResource(R.string.settings_always_desktop),
                    summary = stringResource(R.string.settings_always_desktop_summary),
                )
            }
            DesktopUa.entries.forEach { option ->
                add {
                    RadioButtonPreference(
                        title = stringResource(R.string.settings_desktop_ua) + " · " + option.label,
                        selected = desktopUa == option,
                        onClick = { settings.setDesktopUa(option) },
                    )
                }
            }
        },
    ),

    // ---------------------------------------------------------------- 首页与动效
    SettingsSection(
        title = "首页与动效",
        icon = AllegroIcons.Background,
        keywords = listOf("书签", "首页", "快捷", "动画", "动效", "减少动画"),
        rows = listOf(
            {
                SwitchPreference(
                    checked = showHomeBookmarks,
                    onCheckedChange = { settings.setHomeBookmarksEnabled(it) },
                    title = stringResource(R.string.settings_home_bookmarks),
                )
            },
            {
                SwitchPreference(
                    checked = reduceMotion,
                    onCheckedChange = { settings.setReduceMotion(it) },
                    title = "减少动画",
                    summary = "关闭位移类动效，只保留淡入淡出",
                )
            },
        ),
    ),

    // ---------------------------------------------------------------- 同步与站点规则
    SettingsSection(
        title = "同步与站点",
        icon = AllegroIcons.Folder,
        keywords = listOf("同步", "WebDAV", "备份", "冲突", "站点", "规则"),
        rows = listOf(
            {
                AllegroRow(
                    title = stringResource(R.string.sync_title),
                    summary = stringResource(R.string.sync_entry_summary),
                    onClick = onOpenSync,
                )
            },
            {
                AllegroRow(
                    title = stringResource(R.string.rules_title),
                    summary = stringResource(R.string.rules_settings_summary),
                    onClick = onOpenSiteRules,
                )
            },
        ),
    ),

    // ---------------------------------------------------------------- 广告拦截
    SettingsSection(
        title = stringResource(R.string.adblock_section),
        icon = AllegroIcons.Blocklist,
        keywords = listOf("广告", "拦截", "过滤", "隐私", "统计"),
        rows = listOf(
            {
                SwitchPreference(
                    checked = blockEnabled,
                    onCheckedChange = { adBlock.setEnabled(it) },
                    title = stringResource(R.string.adblock_title),
                    summary = stringResource(R.string.adblock_summary, blockedCount),
                )
            },
            {
                AllegroRow(
                    title = stringResource(R.string.adblock_update),
                    summary = when {
                        updating -> stringResource(R.string.adblock_updating)
                        updateMessage != null -> updateMessage
                        else -> stringResource(R.string.adblock_never_updated)
                    },
                    onClick = {
                        if (!updating) {
                            scope.launch {
                                val count = adBlock.updateAll()
                                onUpdateMessage(
                                    resources.getString(
                                        if (count > 0) R.string.adblock_update_done
                                        else R.string.adblock_update_failed,
                                        count,
                                    ),
                                )
                            }
                        }
                    },
                )
            },
            {
                AllegroRow(
                    title = stringResource(R.string.adblock_reset_stats),
                    onClick = { adBlock.resetStats() },
                )
            },
        ),
    ),

    // ---------------------------------------------------------------- 规则源
    SettingsSection(
        title = stringResource(R.string.adblock_sources),
        icon = AllegroIcons.ListView,
        keywords = listOf("规则源", "EasyList", "订阅", "规则"),
        rows = FilterSources.all.map { source ->
            {
                SwitchPreference(
                    checked = adBlock.sourceEnabled(source.id),
                    onCheckedChange = { adBlock.setSourceEnabled(source.id, it) },
                    title = source.title,
                )
            }
        },
    ),

    // ---------------------------------------------------------------- 数据
    SettingsSection(
        title = stringResource(R.string.settings_data),
        icon = AllegroIcons.Delete,
        keywords = listOf("数据", "清除", "历史", "下载", "缓存"),
        rows = listOf(
            {
                AllegroRow(
                    title = stringResource(R.string.settings_clear),
                    summary = stringResource(R.string.settings_clear_summary),
                    onClick = onClearData,
                )
            },
        ),
    ),

    // ---------------------------------------------------------------- 内核
    SettingsSection(
        title = stringResource(R.string.settings_kernel),
        icon = AllegroIcons.Play,
        keywords = listOf("内核", "WebView", "实验", "GPU"),
        rows = listOf(
            {
                BasicComponent(
                    title = stringResource(R.string.settings_kernel_version, kernel.first),
                    summary = stringResource(R.string.settings_kernel_provider, kernel.second),
                )
            },
        ),
    ),

    // ---------------------------------------------------------------- 更新
    SettingsSection(
        title = stringResource(R.string.settings_update_section),
        icon = AllegroIcons.Download,
        keywords = listOf("更新", "版本", "检查", "升级"),
        rows = listOf(
            {
                BasicComponent(
                    title = stringResource(R.string.settings_update_repo),
                    summary = stringResource(R.string.settings_update_repo_hint),
                    bottomAction = {
                        TextField(
                            value = repoInput.value,
                            onValueChange = {
                                repoInput.value = it
                                settings.setUpdateRepo(it)
                                com.ravenxud.allegro.di.ServiceLocator.rebindUpdateRepo(it)
                            },
                            singleLine = true,
                            label = "owner/repo",
                            useLabelAsPlaceholder = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                )
            },
            {
                AllegroRow(
                    title = stringResource(R.string.settings_update_check),
                    summary = updateState.summaryText(),
                    onClick = {
                        scope.launch {
                            when (val state = update.check()) {
                                is UpdateState.Available -> {
                                    val file = update.download(state.info)
                                    if (file != null) update.install(file)
                                }
                                else -> Unit
                            }
                        }
                    },
                )
            },
        ),
    ),

    // ---------------------------------------------------------------- 诊断
    SettingsSection(
        title = stringResource(R.string.settings_diag_section),
        icon = AllegroIcons.Edit,
        keywords = listOf("诊断", "日志", "调试", "材质"),
        rows = listOf(
            {
                AllegroRow(
                    title = stringResource(R.string.shader_smoke_title),
                    summary = stringResource(R.string.shader_smoke_entry),
                    onClick = onOpenShaderSmoke,
                )
            },
            {
                AllegroRow(
                    title = "分享日志文件",
                    summary = "发送到其他应用（系统分享面板）",
                    onClick = {
                        com.ravenxud.allegro.util.LogExporter.shareViaSystem(
                            context,
                            resources,
                            "Allegro 诊断日志",
                        )
                    },
                )
            },
            {
                AllegroRow(
                    title = "复制日志到剪贴板",
                    summary = "分享面板没有可用目标时用这条",
                    onClick = {
                        if (com.ravenxud.allegro.util.LogExporter.copyToClipboard(context)) {
                            Toast.makeText(context, "已复制日志", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(
                                context,
                                R.string.settings_diag_empty,
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                )
            },
            {
                AllegroRow(
                    title = "保存到「下载」目录",
                    summary = "生成 allegro-diag-*.log 文件",
                    onClick = {
                        val name = com.ravenxud.allegro.util.LogExporter.saveToDownloads(context)
                        Toast.makeText(
                            context,
                            if (name != null) "已保存到下载：$name"
                            else resources.getString(R.string.settings_diag_empty),
                            Toast.LENGTH_LONG,
                        ).show()
                    },
                )
            },
            {
                AllegroRow(
                    title = "转场实验（miuix-nav）",
                    summary = "验证 NavDisplay 的转场与返回",
                    onClick = onOpenNavPilot,
                )
            },
            {
                AllegroRow(
                    title = "清空日志",
                    onClick = {
                        com.ravenxud.allegro.util.LogExporter.clear()
                        Toast.makeText(context, "已清空诊断日志", Toast.LENGTH_SHORT).show()
                    },
                )
            },
        ),
    ),

    // ---------------------------------------------------------------- 关于
    SettingsSection(
        title = stringResource(R.string.settings_about),
        icon = AllegroIcons.Ok,
        keywords = listOf("关于", "许可", "开源", "致谢", "版本"),
        rows = listOf(
            {
                AllegroRow(
                    title = "开源许可",
                    summary = "第三方组件与致谢",
                    onClick = onOpenLicenses,
                )
            },
            {
                BasicComponent(
                    title = stringResource(R.string.settings_version, version),
                )
            },
        ),
    ),
)

private fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.LIGHT -> R.string.settings_theme_light
    ThemeMode.DARK -> R.string.settings_theme_dark
    ThemeMode.SYSTEM -> R.string.settings_theme_system
}

private fun WallpaperSource.labelRes(): Int = when (this) {
    WallpaperSource.DEFAULT -> R.string.settings_wallpaper_default
    WallpaperSource.BING -> R.string.settings_wallpaper_bing
    WallpaperSource.CUSTOM -> R.string.settings_wallpaper_custom
}

/** 更新状态 → 一句话摘要。抽出来避免在行里写 7 分支 when。 */
@Composable
private fun UpdateState.summaryText(): String? = when (this) {
    is UpdateState.Checking -> stringResource(R.string.update_checking)
    is UpdateState.UpToDate -> stringResource(R.string.update_up_to_date)
    is UpdateState.Available -> stringResource(R.string.update_available, info.versionName)
    is UpdateState.Downloading -> stringResource(R.string.update_downloading, percent)
    is UpdateState.Ready -> stringResource(R.string.update_ready)
    is UpdateState.Failed -> stringResource(R.string.update_failed, message)
    else -> null
}
