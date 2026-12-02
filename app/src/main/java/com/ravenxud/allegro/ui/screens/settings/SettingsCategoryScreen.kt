package com.ravenxud.allegro.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.ravenxud.allegro.ui.theme.Dimens
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.ravenxud.allegro.ui.theme.Spacing
import kotlin.math.round

/**
 * 设置二级页面：展示某个分类下的全部分组与设置项。
 * 从一级分类入口进入，可直接修改其中的设置。
 * 二级页面不显示搜索栏，保持界面简洁。
 */
@Composable
fun SettingsCategoryScreen(
    title: String,
    sections: List<SettingsSection>,
    onBack: () -> Unit,
) {
    val listState = rememberLazyListState()
    val density = LocalDensity.current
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
                    top = Dimens.TopBar,
                    bottom = 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(Dimens.GroupGap),
            ) {
                sections.forEach { section ->
                    item(key = "h-${section.title}") {
                        Box(
                            Modifier
                                .animateItem()
                                .padding(horizontal = Spacing.page),
                        ) { SettingsSectionHeader(section) }
                    }
                    item(key = "g-${section.title}") {
                        Box(
                            Modifier
                                .animateItem()
                                .padding(horizontal = Spacing.page),
                        ) {
                            SettingGroup(
                                animateHeight = section.title.contains("主题") || section.title.contains("外观"),
                                rows = section.rows,
                            )
                        }
                    }
                }
            }
        }

        SettingsHeader(
            progress = collapseProgress,
            title = title,
            query = "",
            onQueryChange = {},
            onBack = onBack,
            showSearch = false,
        )
    }
}
