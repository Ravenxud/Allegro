package com.ravenxud.allegro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ravenxud.allegro.R
import com.ravenxud.allegro.data.ElementHidingStore
import com.ravenxud.allegro.ui.components.EmptyState
import com.ravenxud.allegro.ui.design.AllegroCard
import com.ravenxud.allegro.ui.design.AllegroRow
import com.ravenxud.allegro.ui.motion.staggerEnter
import com.ravenxud.allegro.ui.theme.AllegroIcons
import com.ravenxud.allegro.ui.theme.Dimens
import com.ravenxud.allegro.ui.theme.Spacing
import com.ravenxud.allegro.ui.theme.TypeScale
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 3.0：**元素隐藏规则**（原「隐私报告」页的替代）。
 *
 * 背景：广告过滤（网络层拦截 + EasyList 订阅 + 拦截统计）已整体移除，
 * 原本这一页展示的"拦截数/追踪域名/规则"随之失去数据源。
 *
 * 保留下来的是**用户主动创建的 CSS 隐藏规则**（来自页面上的「选择元素隐藏」），
 * 属于个性化功能而非广告过滤，因此改成规则管理页：
 * - 不做网络拦截、不订阅规则、不产生统计数字
 * - 规则按站点分组，可逐条删除或整站清除
 */
@Composable
fun ElementHidingScreen(
    store: ElementHidingStore,
    onBack: () -> Unit,
) {
    val rules by store.rules.collectAsState()
    var version by remember { mutableIntStateOf(0) }
    // version 只用于强制重算排序/计数（store 已是 StateFlow，正常会自己刷新）
    val grouped = remember(rules, version) {
        rules.entries
            .sortedByDescending { it.value.size }
            .map { (host, selectors) -> host to selectors.sorted() }
    }
    val total = remember(rules) { rules.values.sumOf { it.size } }

    ScreenScaffold(
        title = stringResource(R.string.element_hiding_title),
        contentUnderBar = true,
        onBack = onBack,
        actions = {
            if (total > 0) {
                IconButton(onClick = {
                    store.clearAll()
                    version++
                }) {
                    Icon(AllegroIcons.Delete, stringResource(R.string.element_hiding_clear_all))
                }
            }
        },
    ) { modifier ->
        if (grouped.isEmpty()) {
            EmptyState(
                icon = AllegroIcons.Hide,
                title = stringResource(R.string.element_hiding_empty),
                subtitle = stringResource(R.string.element_hiding_empty_hint),
            )
        } else {
            LazyColumn(
                modifier = modifier,
                contentPadding = PaddingValues(
                    top = Dimens.TopBar,
                    bottom = Spacing.xxl,
                    start = Spacing.page,
                    end = Spacing.page,
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                item(key = "hint") {
                    Text(
                        text = stringResource(R.string.element_hiding_hint, total),
                        fontSize = TypeScale.Caption,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = Spacing.s, bottom = Spacing.xs),
                    )
                }

                grouped.forEach { (host, selectors) ->
                    item(key = "host-$host") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = Spacing.m, bottom = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (host == ElementHidingStore.ANY_HOST) {
                                    stringResource(R.string.element_hiding_all_sites)
                                } else {
                                    host
                                },
                                fontSize = TypeScale.Secondary,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = {
                                store.clearHost(host)
                                version++
                            }) {
                                Icon(
                                    AllegroIcons.Close,
                                    stringResource(R.string.element_hiding_clear_host),
                                )
                            }
                        }
                    }
                    items(selectors, key = { "rule-$host-$it" }) { selector ->
                        AllegroCard(Modifier.staggerEnter(0, 1)) {
                            AllegroRow(
                                title = selector,
                                leadingIcon = AllegroIcons.Hide,
                                showChevron = false,
                                trailing = {
                                    IconButton(onClick = {
                                        store.remove(host, selector)
                                        version++
                                    }) {
                                        Icon(
                                            AllegroIcons.Close,
                                            stringResource(R.string.element_hiding_remove),
                                        )
                                    }
                                },
                            )
                        }
                    }
                }

                item { Spacer(Modifier.height(Spacing.l)) }
            }
        }
    }
}
