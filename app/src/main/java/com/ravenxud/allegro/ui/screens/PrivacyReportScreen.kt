package com.ravenxud.allegro.ui.screens

import com.ravenxud.allegro.ui.components.pressScale
import com.ravenxud.allegro.ui.theme.TypeScale
import com.ravenxud.allegro.ui.theme.AllegroIcons
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.unit.sp
import com.ravenxud.allegro.R
import com.ravenxud.allegro.adblock.AdBlockRepository
import com.ravenxud.allegro.ui.components.EmptyState
import com.ravenxud.allegro.ui.theme.Spacing
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Blocklist
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.ravenxud.allegro.ui.theme.Dimens
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.itemsIndexed
import com.ravenxud.allegro.ui.motion.staggerEnter

/**
 * 隐私报告：本机拦截总数 + 按域名 Top 榜 + 本地隐藏规则管理。
 *
 * 数据全部落 SharedPreferences，不联网；清空统计与删除规则都是即时生效的。
 */
@Composable
fun PrivacyReportScreen(
    adBlock: AdBlockRepository,
    onBack: () -> Unit,
) {
    // 本地规则与域名榜不是 Flow，用版本号触发重新读取
    var version by remember { mutableIntStateOf(0) }
    val totalRaw by adBlock.blocked.collectAsState()
    // 数字滚动：避免数值跳变（B9）
    val total by androidx.compose.animation.core.animateIntAsState(
        targetValue = totalRaw,
        animationSpec = androidx.compose.animation.core.tween(
            com.ravenxud.allegro.ui.theme.Motion.Duration.Standard,
        ),
        label = "blockedTotal",
    )
    val stats = remember(version) { adBlock.stats(limit = 20) }
    val hostCount = remember(version) { adBlock.trackedHostCount() }
    val rules = remember(version) { adBlock.localCosmeticRules() }

    ScreenScaffold(
        title = stringResource(R.string.privacy_report_title),
        contentUnderBar = true,
        onBack = onBack,
        actions = {
            if (total > 0 || stats.isNotEmpty()) {
                IconButton(onClick = {
                    adBlock.resetStats()
                    version++
                }) {
                    Icon(AllegroIcons.Delete, stringResource(R.string.privacy_clear_stats))
                }
            }
        },
    ) { modifier ->
        LazyColumn(
            contentPadding = PaddingValues(top = Dimens.TopBar),
            modifier = modifier.padding(horizontal = Spacing.page),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(Spacing.l)) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                stringResource(R.string.privacy_report_total, total),
                                fontSize = TypeScale.Title,
                            )
                        }
                        if (hostCount > 0) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                stringResource(R.string.privacy_report_hosts, hostCount),
                                fontSize = TypeScale.Secondary,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.privacy_report_hint),
                            fontSize = TypeScale.Caption,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }

            if (stats.isNotEmpty()) {
                item {
                    Text(
                        stringResource(R.string.privacy_report_top),
                        modifier = Modifier.padding(top = Spacing.m, start = Spacing.xs),
                        fontSize = TypeScale.Secondary,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                // 1.26.0：逐项错峰入场
                itemsIndexed(stats, key = { _, it -> it.first }) { idx, (host, count) ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .staggerEnter(idx, stats.size),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.m),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                host,
                                Modifier.weight(1f),
                                fontSize = TypeScale.Secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text("$count", fontSize = TypeScale.Secondary, color = MiuixTheme.colorScheme.primary)
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Spacing.m, start = Spacing.xs, end = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.picker_rules_title),
                        modifier = Modifier.weight(1f),
                        fontSize = TypeScale.Secondary,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    if (rules.isNotEmpty()) {
                        Text(
                            stringResource(R.string.picker_clear_rules),
                            modifier = Modifier.pressScale().clickable {
                                adBlock.clearLocalCosmeticRules()
                                version++
                            },
                            fontSize = TypeScale.Secondary,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (rules.isEmpty()) {
                item {
                    EmptyState(
                        icon = AllegroIcons.Blocklist,
                        title = stringResource(R.string.picker_rules_empty),
                        subtitle = stringResource(R.string.picker_rules_empty_hint),
                    )
                }
            } else {
                items(rules, key = { it }) { rule ->
                    Card(modifier = Modifier.fillMaxWidth().animateItem()) {
                        Row(
                            modifier = Modifier.padding(
                                start = Spacing.l,
                                end = Spacing.xs,
                                top = Spacing.xs,
                                bottom = Spacing.xs,
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                rule,
                                Modifier.weight(1f),
                                fontSize = TypeScale.Secondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(onClick = {
                                adBlock.removeLocalCosmeticRule(rule)
                                version++
                            }) {
                                Icon(AllegroIcons.Close, stringResource(R.string.picker_remove_rule))
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(Spacing.l)) }
        }
    }
}
