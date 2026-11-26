package com.ravenxud.allegro.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ravenxud.allegro.ui.theme.Dimens
import com.ravenxud.allegro.ui.theme.Shapes
import com.ravenxud.allegro.ui.theme.TypeScale
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 设置页的一个分组。
 *
 * 重写要点：把「标题 + 图标 + 搜索关键词 + 行内容」收成一个对象，
 * 页面只声明数据，不再手写 `if (match(...))` 与 `ComponentDivider()`。
 *
 * @param title    分组标题（界面文案）
 * @param icon     分组图标（提升可扫描性；原版是纯文字标题）
 * @param keywords 搜索关键词。**注意**：这里必须是界面上看得见或用户会想到的词，
 *                 不要把翻译后的文案写死——英文界面下会搜不到（旧版的问题）。
 * @param rows     组内的行，按顺序列出；分隔线由 [SettingGroup] 自动插入。
 */
data class SettingsSection(
    val title: String,
    val icon: ImageVector,
    val keywords: List<String>,
    val rows: List<@Composable () -> Unit>,
) {
    /** 搜索匹配：命中标题或任一关键词即算匹配；空查询恒为真。 */
    fun matches(query: String): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        if (title.contains(q, ignoreCase = true)) return true
        return keywords.any { it.contains(q, ignoreCase = true) }
    }
}

/**
 * 分组卡片：圆角面 + **自动分隔线**。
 *
 * 旧版要求每两行之间手写 `ComponentDivider()`，共 21 处——漏一处就是一条断掉的视觉线。
 * 现在只在行与行之间自动插入，行为不可能漏。
 */
@Composable
fun SettingGroup(
    modifier: Modifier = Modifier,
    rows: List<@Composable () -> Unit>,
) {
    if (rows.isEmpty()) return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(Shapes.Card)
            .background(MiuixTheme.colorScheme.surface)
            .padding(vertical = 2.dp),
    ) {
        rows.forEachIndexed { index, row ->
            if (index > 0) SettingDivider()
            row()
        }
    }
}

/** 组内分隔线：左侧留出与文案对齐的缩进。 */
@Composable
fun SettingDivider() {
    HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
}

/**
 * 分组标题：**小图标 + 文字**。
 *
 * 旧版只有一行灰字，10 个分组全是同款文字，扫描时没有落点。
 * 图标用主题色低透明度圆底承托，既提供视觉锚点又不喧宾夺主。
 */
@Composable
fun SettingsSectionHeader(section: SettingsSection) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                section.icon,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = MiuixTheme.colorScheme.primary,
            )
        }
        Text(
            text = section.title,
            fontSize = TypeScale.Secondary,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

/**
 * 搜索框容器：**吸顶**在顶栏下方。
 *
 * 旧版把搜索框当成 LazyColumn 的第一个 item——往下滚就看不见了，
 * 而设置页恰恰是"滚很深才想起来要搜"的场景。
 * 吸顶后始终可及；滚动时加一层底色，避免与内容糊在一起。
 */
@Composable
fun SettingsSearchHeader(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MiuixTheme.colorScheme.background)
            .padding(horizontal = Dimens.PagePadding, vertical = 8.dp),
    ) {
        top.yukonga.miuix.kmp.basic.TextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = "搜索设置",
            useLabelAsPlaceholder = true,
        )
    }
}

/** 搜索无结果时的提示，避免用户以为页面空了。 */
@Composable
fun SettingsEmptyHint(query: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.PagePadding, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "没有匹配「$query」的设置",
            fontSize = TypeScale.Row,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Text(
            text = "试试「主题」「广告」「同步」这类词",
            fontSize = TypeScale.Secondary,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

/** 行内右侧的值文本（如 "100%"），供行组件复用。 */
@Composable
fun RowValueText(value: String) {
    Text(
        text = value,
        fontSize = TypeScale.Secondary,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    )
    Spacer(Modifier.width(4.dp))
}
