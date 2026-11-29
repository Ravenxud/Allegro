package com.ravenxud.allegro.ui.screens

import com.ravenxud.allegro.ui.theme.Spacing
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ravenxud.allegro.R
import com.ravenxud.allegro.ui.design.AllegroRow
import com.ravenxud.allegro.ui.screens.settings.SettingGroup
import com.ravenxud.allegro.ui.theme.AllegroIcons
import com.ravenxud.allegro.ui.theme.Dimens
import com.ravenxud.allegro.ui.theme.TypeScale
import com.ravenxud.allegro.update.UpdateRepository
import com.ravenxud.allegro.update.UpdateState
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 关于页（1.4.0 新增）。
 *
 * 为什么单独成页：
 * 设置页原来塞了「内核 / 更新 / 诊断 / 关于」四组**低频入口**，
 * 与「主题 / 广告 / 同步」这些高频设置混在一起，每次打开都要滚很久。
 * 现在把低频的全收进这里，设置页只留日常会动的开关。
 *
 * 分区：
 * 1. 顶部 hero：图标 + 名称 + 版本（点一下复制版本信息，方便反馈问题）
 * 2. 应用：检查更新、开源许可、内核信息
 * 3. 开发者选项（**默认收起**）：材质对照屏、转场实验、日志导出
 */
@Composable
fun AboutScreen(
    update: UpdateRepository,
    onBack: () -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenShaderSmoke: () -> Unit,
    onOpenNavPilot: () -> Unit,
) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val scope = rememberCoroutineScope()
    val updateState by update.state.collectAsState()

    // 版本号与内核信息都是 Binder 调用，移出首帧
    var version by remember { mutableStateOf("") }
    var kernel by remember { mutableStateOf("…" to "…") }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        version = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
        kernel = runCatching {
            val info = android.webkit.WebView.getCurrentWebViewPackage()
            (info?.versionName ?: "未知") to (info?.packageName ?: "未知")
        }.getOrDefault("未知" to "未知")
    }

    // 开发者选项默认收起：普通用户不需要看到材质测试与日志导出
    var devExpanded by remember { mutableStateOf(false) }

    ScreenScaffold(
        title = stringResource(R.string.settings_about),
        onBack = onBack,
    ) { modifier ->
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = Spacing.page,
                end = Spacing.page,
                bottom = 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(Dimens.GroupGap),
        ) {
            // ---------------- Hero ----------------
            item(key = "hero") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_launcher_foreground),
                            contentDescription = null,
                            modifier = Modifier.size(52.dp),
                            tint = androidx.compose.ui.graphics.Color.Unspecified,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Allegro",
                        fontSize = TypeScale.Title,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    // 点版本号复制——提 issue 时最常用的信息
                    Text(
                        text = if (version.isEmpty()) "版本读取中…" else "版本 $version",
                        fontSize = TypeScale.Secondary,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
            }

            // ---------------- 应用 ----------------
            item(key = "app") {
                SettingGroup(
                    rows = listOf(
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
                        {
                            AllegroRow(
                                title = "复制版本信息",
                                summary = "版本号与内核版本，反馈问题时用",
                                showChevron = false,
                                onClick = {
                                    val text = "Allegro $version · WebView ${kernel.first} (${kernel.second})"
                                    copyText(context, text)
                                },
                            )
                        },
                        {
                            AllegroRow(
                                title = "开源许可",
                                summary = "第三方组件与致谢",
                                onClick = onOpenLicenses,
                            )
                        },
                        {
                            AllegroRow(
                                title = stringResource(R.string.settings_kernel_version, kernel.first),
                                summary = stringResource(R.string.settings_kernel_provider, kernel.second),
                                showChevron = false,
                            )
                        },
                    ),
                )
            }

            // ---------------- 开发者选项（默认收起） ----------------
            item(key = "dev-header") {
                AllegroRow(
                    title = "开发者选项",
                    summary = if (devExpanded) "材质测试、转场实验、日志导出" else "已收起，点开查看",
                    leadingIcon = AllegroIcons.Settings,
                    showChevron = false,
                    onClick = { devExpanded = !devExpanded },
                )
            }
            if (devExpanded) {
                item(key = "dev") {
                    SettingGroup(
                        rows = listOf(
                            {
                                // 1.29.0-canary：**Canvas 飞行转场 A/B 开关**
                                val settings = com.ravenxud.allegro.di.ServiceLocator.settingsRepository
                                val enabled by settings.canvasFlight.collectAsState()
                                AllegroRow(
                                    title = "Canvas 标签转场（实验）",
                                    summary = if (enabled) {
                                        "已开启 · 零 measure/layout，只重绘"
                                    } else {
                                        "已关闭 · 回退到双层 layout 实现"
                                    },
                                    onClick = { settings.setCanvasFlight(!enabled) },
                                )
                            },
                            {
                                AllegroRow(
                                    title = stringResource(R.string.shader_smoke_title),
                                    summary = stringResource(R.string.shader_smoke_entry),
                                    onClick = onOpenShaderSmoke,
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
                                            com.ravenxud.allegro.ui.components.AllegroToast.show("已复制日志")
                                        } else {
                                            com.ravenxud.allegro.ui.components.AllegroToast.show(context, R.string.settings_diag_empty)
                                        }
                                    },
                                )
                            },
                            {
                                AllegroRow(
                                    title = "保存日志到「下载」目录",
                                    onClick = {
                                        val name = com.ravenxud.allegro.util.LogExporter.saveToDownloads(context)
                                        com.ravenxud.allegro.ui.components.AllegroToast.show(if (name != null) "已保存到下载：$name"
                                            else resources.getString(R.string.settings_diag_empty))
                                    },
                                )
                            },
                            {
                                AllegroRow(
                                    title = "清空日志",
                                    onClick = {
                                        com.ravenxud.allegro.util.LogExporter.clear()
                                        com.ravenxud.allegro.ui.components.AllegroToast.show("已清空诊断日志")
                                    },
                                )
                            },
                        ),
                    )
                }
            }

            item(key = "footer") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "浏览 · 阅读 · 净化 · 自动化 · 同步\n一个 App 装下",
                        fontSize = TypeScale.Caption,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** 复制文本到剪贴板并提示。 */
private fun copyText(context: android.content.Context, text: String) {
    runCatching {
        val manager = context.getSystemService(android.content.ClipboardManager::class.java)
        manager?.setPrimaryClip(android.content.ClipData.newPlainText("Allegro", text))
        com.ravenxud.allegro.ui.components.AllegroToast.show("已复制")
    }
}

/** 更新状态 → 一句话摘要。 */
@Composable
private fun UpdateState.summaryText(): String? = when (this) {
    // 1.21.6-P2-4：加载态文案（Checking/Downloading 都是加载中）
    is UpdateState.Checking -> stringResource(R.string.update_checking)
    is UpdateState.UpToDate -> stringResource(R.string.update_up_to_date)
    is UpdateState.Available -> stringResource(R.string.update_available, info.versionName)
    is UpdateState.Downloading -> stringResource(R.string.update_downloading, percent)
    is UpdateState.Ready -> stringResource(R.string.update_ready)
    is UpdateState.Failed -> stringResource(R.string.update_failed, message)
    else -> null
}
