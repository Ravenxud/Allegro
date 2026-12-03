package com.ravenxud.allegro.ui.screens.settings

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference

@Composable
fun buildAppearanceSections(
    settings: SettingsRepository,
    theme: ThemeMode,
    wallpaperSource: WallpaperSource,
    wallpaper: String?,
    pickWallpaper: () -> Unit,
): List<SettingsSection> = listOf(
    SettingsSection(
        title = stringResource(R.string.settings_theme),
        icon = AllegroIcons.Theme,
        keywords = listOf("主题", "深色", "浅色", "壁纸", "外观"),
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
        },
    ),
    SettingsSection(
        title = "壁纸",
        icon = AllegroIcons.Background,
        keywords = listOf("壁纸", "背景", "自定义", "必应"),
        rows = buildList {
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
                        summary = if (wallpaper == null) stringResource(R.string.settings_wallpaper_summary)
                        else stringResource(R.string.settings_wallpaper_on),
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
)

@Composable
fun buildDisplaySections(
    settings: SettingsRepository,
    textZoom: Int,
    reduceMotion: Boolean,
    onShowZoomDialog: () -> Unit,
): List<SettingsSection> = listOf(
    SettingsSection(
        title = "显示与动效",
        icon = AllegroIcons.Background,
        keywords = listOf("缩放", "字体", "字号", "动画", "动效", "减少动画"),
        rows = listOf(
            {
                AllegroRow(
                    title = "页面缩放",
                    summary = "$textZoom%",
                    onClick = onShowZoomDialog,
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
)

@Composable
fun buildSearchSections(
    settings: SettingsRepository,
    engineId: String,
): List<SettingsSection> = listOf(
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
)

@Composable
fun buildBrowsingSections(
    settings: SettingsRepository,
    alwaysDesktop: Boolean,
    desktopUa: DesktopUa,
    showHomeBookmarks: Boolean,
): List<SettingsSection> = listOf(
    SettingsSection(
        title = stringResource(R.string.settings_browsing),
        icon = AllegroIcons.Home,
        keywords = listOf("浏览", "桌面", "UA", "书签", "首页"),
        rows = buildList {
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
            add {
                SwitchPreference(
                    checked = showHomeBookmarks,
                    onCheckedChange = { settings.setHomeBookmarksEnabled(it) },
                    title = stringResource(R.string.settings_home_bookmarks),
                )
            }
        },
    ),
)

@Composable
fun buildPrivacySections(
    settings: SettingsRepository,
    adBlock: AdBlockRepository,
    resources: Resources,
    scope: CoroutineScope,
    blockEnabled: Boolean,
    blockedCount: Int,
    updating: Boolean,
    updateMessage: String?,
    onUpdateMessage: (String?) -> Unit,
    javaScriptEnabled: Boolean,
    acceptThirdPartyCookies: Boolean,
    saveFormData: Boolean,
    savePassword: Boolean,
    doNotTrack: Boolean,
): List<SettingsSection> = listOf(
    SettingsSection(
        title = stringResource(R.string.adblock_section),
        icon = AllegroIcons.Blocklist,
        keywords = listOf("广告", "拦截", "隐私", "规则源", "过滤", "统计"),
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
    SettingsSection(
        title = "网页行为",
        icon = AllegroIcons.Settings,
        keywords = listOf("JavaScript", "Cookie", "密码", "表单", "DNT", "跟踪"),
        rows = listOf(
            {
                SwitchPreference(
                    checked = javaScriptEnabled,
                    onCheckedChange = { settings.setJavaScriptEnabled(it) },
                    title = "启用 JavaScript",
                    summary = "关闭后部分网页可能无法正常显示",
                )
            },
            {
                SwitchPreference(
                    checked = acceptThirdPartyCookies,
                    onCheckedChange = { settings.setAcceptThirdPartyCookies(it) },
                    title = "接受第三方 Cookie",
                    summary = "允许跨站 Cookie，可能影响隐私",
                )
            },
            {
                SwitchPreference(
                    checked = saveFormData,
                    onCheckedChange = { settings.setSaveFormData(it) },
                    title = "保存表单数据",
                    summary = "记住网页表单输入内容",
                )
            },
            {
                SwitchPreference(
                    checked = savePassword,
                    onCheckedChange = { settings.setSavePassword(it) },
                    title = "保存密码",
                    summary = "记住网页登录密码",
                )
            },
            {
                SwitchPreference(
                    checked = doNotTrack,
                    onCheckedChange = { settings.setDoNotTrack(it) },
                    title = "发送「请勿跟踪」请求",
                    summary = "请求网站不要跟踪你的浏览行为（DNT）",
                )
            },
        ),
    ),
)

@Composable
fun buildSiteSections(
    onOpenSiteRules: () -> Unit,
): List<SettingsSection> = listOf(
    SettingsSection(
        title = "站点规则",
        icon = AllegroIcons.Settings,
        keywords = listOf("站点", "规则", "例外", "权限"),
        rows = listOf(
            {
                AllegroRow(
                    title = stringResource(R.string.rules_title),
                    summary = stringResource(R.string.rules_settings_summary),
                    onClick = onOpenSiteRules,
                )
            },
        ),
    ),
)

@Composable
fun buildDataSections(
    onOpenSync: () -> Unit,
    onClearData: () -> Unit,
): List<SettingsSection> = listOf(
    SettingsSection(
        title = "同步与备份",
        icon = AllegroIcons.Folder,
        keywords = listOf("同步", "WebDAV", "备份", "冲突"),
        rows = listOf(
            {
                AllegroRow(
                    title = stringResource(R.string.sync_title),
                    summary = stringResource(R.string.sync_entry_summary),
                    onClick = onOpenSync,
                )
            },
        ),
    ),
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
)

@Composable
fun buildAdvancedSections(
    onOpenAbout: () -> Unit,
    onOpenUserScripts: () -> Unit,
    onOpenOffline: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onOpenTabGroups: () -> Unit,
    onOpenReadingList: () -> Unit,
): List<SettingsSection> = listOf(
    SettingsSection(
        title = "工具与扩展",
        icon = AllegroIcons.Settings,
        keywords = listOf("用户脚本", "AI", "离线", "标签组", "阅读清单", "工具"),
        rows = listOf(
            {
                AllegroRow(
                    title = stringResource(R.string.userscript_title),
                    summary = "管理用户脚本",
                    onClick = onOpenUserScripts,
                )
            },
            {
                AllegroRow(
                    title = stringResource(R.string.ai_settings),
                    summary = "AI 摘要与翻译配置",
                    onClick = onOpenAiSettings,
                )
            },
            {
                AllegroRow(
                    title = stringResource(R.string.menu_offline_pages),
                    summary = "查看离线保存的页面",
                    onClick = onOpenOffline,
                )
            },
            {
                AllegroRow(
                    title = stringResource(R.string.menu_tab_groups),
                    summary = "管理标签分组",
                    onClick = onOpenTabGroups,
                )
            },
            {
                AllegroRow(
                    title = stringResource(R.string.reading_list_title),
                    summary = "稍后阅读列表",
                    onClick = onOpenReadingList,
                )
            },
        ),
    ),
    SettingsSection(
        title = "关于",
        icon = AllegroIcons.Ok,
        keywords = listOf("关于", "版本", "更新", "许可", "开源", "致谢", "内核", "诊断", "日志"),
        rows = listOf(
            {
                AllegroRow(
                    title = "关于 Allegro",
                    summary = "版本、更新、开源许可、开发者选项",
                    onClick = onOpenAbout,
                )
            },
        ),
    ),
)

private fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.LIGHT -> R.string.settings_theme_light
    ThemeMode.DARK -> R.string.settings_theme_dark
    ThemeMode.SYSTEM -> R.string.settings_theme_system
    ThemeMode.AUTO -> R.string.settings_theme_auto
}

private fun WallpaperSource.labelRes(): Int = when (this) {
    WallpaperSource.DEFAULT -> R.string.settings_wallpaper_default
    WallpaperSource.BING -> R.string.settings_wallpaper_bing
    WallpaperSource.CUSTOM -> R.string.settings_wallpaper_custom
}
