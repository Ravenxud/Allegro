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
    onOpenSync: () -> Unit,
    onOpenSiteRules: () -> Unit,
    onOpenAbout: () -> Unit,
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

    // ---------------------------------------------------------------- 关于（单一入口）
    // 内核 / 更新 / 诊断 / 许可都移进了「关于」页——它们都是低频入口，
    // 和主题/广告/同步混在一起会让设置页变长、变杂。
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
