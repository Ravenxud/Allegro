package com.ravenxud.allegro.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ravenxud.allegro.R
import com.ravenxud.allegro.ui.screens.settings.SettingGroup
import com.ravenxud.allegro.ui.screens.settings.SettingsEmptyHint
import com.ravenxud.allegro.ui.screens.settings.SettingsHeader
import com.ravenxud.allegro.ui.screens.settings.SettingsHeaderReservedHeight
import com.ravenxud.allegro.ui.theme.AllegroIcons
import com.ravenxud.allegro.ui.theme.Dimens
import com.ravenxud.allegro.ui.theme.Spacing
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.round

/**
 * 设置一级页面：只展示分类入口，不直接暴露可修改的设置项。
 * 点击分类进入二级页面，二级页面内再进入三级具体设置。
 */
data class SettingsCategory(
    val key: String,
    val title: String,
    val summary: String,
    val icon: ImageVector,
    val keywords: List<String>,
)

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenCategory: (String) -> Unit,
) {
    val categories = remember {
        listOf(
            SettingsCategory(
                key = "appearance",
                title = "外观与主题",
                summary = "深色模式、主题色、壁纸",
                icon = AllegroIcons.Theme,
                keywords = listOf("主题", "深色", "浅色", "壁纸", "外观", "背景"),
            ),
            SettingsCategory(
                key = "display",
                title = "显示与动效",
                summary = "页面缩放、动画、减少动效",
                icon = AllegroIcons.Background,
                keywords = listOf("缩放", "字体", "字号", "动画", "动效", "减少动画", "显示"),
            ),
            SettingsCategory(
                key = "search",
                title = "搜索引擎",
                summary = "默认搜索引擎与地址栏搜索",
                icon = AllegroIcons.Search,
                keywords = listOf("搜索", "引擎", "默认", "地址栏", "百度", "必应", "谷歌"),
            ),
            SettingsCategory(
                key = "browsing",
                title = "浏览体验",
                summary = "桌面模式、UA、首页书签",
                icon = AllegroIcons.Home,
                keywords = listOf("浏览", "桌面", "UA", "书签", "首页"),
            ),
            SettingsCategory(
                key = "privacy",
                title = "隐私与网页行为",
                summary = "JavaScript、Cookie、表单、DNT",
                icon = AllegroIcons.Blocklist,
                keywords = listOf("隐私", "JavaScript", "Cookie", "表单", "密码", "DNT", "跟踪"),
            ),
            SettingsCategory(
                key = "site",
                title = "站点与权限",
                summary = "站点规则、例外与权限管理",
                icon = AllegroIcons.Settings,
                keywords = listOf("站点", "规则", "例外", "权限"),
            ),
            SettingsCategory(
                key = "data",
                title = "数据与同步",
                summary = "WebDAV 同步、清除浏览数据",
                icon = AllegroIcons.Folder,
                keywords = listOf("同步", "备份", "WebDAV", "数据", "清除", "缓存", "历史"),
            ),
            SettingsCategory(
                key = "advanced",
                title = "工具与关于",
                summary = "脚本、AI、离线页、关于",
                icon = AllegroIcons.Edit,
                keywords = listOf("高级", "关于", "版本", "用户脚本", "AI", "离线", "标签组", "阅读清单", "许可", "诊断", "工具"),
            ),
        )
    }

    var query by remember { mutableStateOf("") }
    val filtered = remember(categories, query) {
        val q = query.trim()
        if (q.isEmpty()) categories
        else categories.filter { c ->
            c.title.contains(q, ignoreCase = true) ||
                c.summary.contains(q, ignoreCase = true) ||
                c.keywords.any { it.contains(q, ignoreCase = true) }
        }
    }

    val listState = rememberLazyListState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val collapsePx = with(density) { 88.dp.toPx() }
    val collapseProgress = remember(listState, collapsePx) {
        derivedStateOf {
            val raw = if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / collapsePx).coerceIn(0f, 1f)
            round(raw * 20f) / 20f
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MiuixTheme.colorScheme.background),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
                contentPadding = PaddingValues(
                    top = SettingsHeaderReservedHeight,
                    bottom = 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(Dimens.GroupGap),
            ) {
                if (filtered.isEmpty()) {
                    item(key = "empty") {
                        Box(Modifier.animateItem()) { SettingsEmptyHint(query) }
                    }
                } else {
                    item(key = "hint") {
                        Text(
                            text = "选择分类进入设置，避免误触直接修改",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(horizontal = Spacing.page, vertical = 4.dp),
                        )
                    }
                    item(key = "categories") {
                        Box(Modifier.padding(horizontal = Spacing.page)) {
                            SettingGroup(
                                rows = filtered.map { cat ->
                                    {
                                        CategoryRow(
                                            icon = cat.icon,
                                            title = cat.title,
                                            summary = cat.summary,
                                            onClick = { onOpenCategory(cat.key) },
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        SettingsHeader(
            progress = collapseProgress,
            title = stringResource(R.string.screen_settings),
            query = query,
            onQueryChange = { query = it },
            onBack = onBack,
        )
    }
}

@Composable
private fun CategoryRow(
    icon: ImageVector,
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MiuixTheme.colorScheme.primary,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(text = title, fontSize = 16.sp, color = MiuixTheme.colorScheme.onSurface)
            Spacer(Modifier.height(2.dp))
            Text(
                text = summary,
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        Icon(
            imageVector = AllegroIcons.ChevronForward,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}
