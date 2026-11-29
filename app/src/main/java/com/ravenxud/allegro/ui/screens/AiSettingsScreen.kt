package com.ravenxud.allegro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.ravenxud.allegro.R
import com.ravenxud.allegro.data.SettingsRepository
import com.ravenxud.allegro.ui.screens.settings.SettingGroup
import com.ravenxud.allegro.ui.theme.Dimens
import com.ravenxud.allegro.ui.theme.Spacing
import com.ravenxud.allegro.ui.theme.TypeScale
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import top.yukonga.miuix.kmp.basic.Icon

/**
 * 1.22.0-P2：**AI 配置页**。
 *
 * 隐私说明：API Key 目前明文存在 SharedPreferences。
 * 页面上明确提示，后续应迁到 Keystore。
 */
@Composable
fun AiSettingsScreen(
    settings: SettingsRepository,
    onBack: () -> Unit,
) {
    val enabled by settings.aiEnabled.collectAsState()
    val endpoint by settings.aiEndpoint.collectAsState()
    val model by settings.aiModel.collectAsState()
    val key by settings.aiKey.collectAsState()

    val targetLang by settings.aiTargetLang.collectAsState()

    var endpointInput by remember(endpoint) { mutableStateOf(endpoint) }
    var modelInput by remember(model) { mutableStateOf(model) }
    var keyInput by remember(key) { mutableStateOf(key) }

    // 1.22.0：测试连接
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }

    ScreenScaffold(title = stringResource(R.string.ai_settings), onBack = onBack, contentUnderBar = true) { inner ->
        Column(
            modifier = inner
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = Dimens.TopBar)
                .padding(horizontal = Spacing.page),
            verticalArrangement = Arrangement.spacedBy(Spacing.l),
        ) {
            // 1.23.0：顶部状态区（Canvas 光球 + 配置摘要）
            androidx.compose.foundation.layout.Row(
                Modifier.fillMaxWidth().padding(vertical = Spacing.m),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                // 1.28.0 性能（M4）：**已就绪时不再跑无限光球动画**。
                // 原来只要"已配置"就一直转（光球内部 3 个 InfiniteTransition +
                // 每帧 9 次 draw），停在设置页就持续耗电。
                // 现在只有"正在测试连接"时才转，平时是静态圆点。
                if (testing) {
                    com.ravenxud.allegro.ui.components.AiThinkingOrb(
                        diameter = 32.dp,
                        color = MiuixTheme.colorScheme.primary,
                    )
                } else if (enabled && keyInput.isNotBlank()) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.size(32.dp).clip(androidx.compose.foundation.shape.CircleShape)
                            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.85f)),
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) {
                        Icon(
                            com.ravenxud.allegro.ui.theme.AllegroIcons.Ok,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MiuixTheme.colorScheme.onPrimary,
                        )
                    }
                } else {
                    androidx.compose.foundation.layout.Box(
                        Modifier.size(32.dp).clip(androidx.compose.foundation.shape.CircleShape)
                            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                    )
                }
                Spacer(Modifier.width(Spacing.m))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (enabled && keyInput.isNotBlank()) "AI 已就绪" else "AI 未就绪",
                        fontSize = TypeScale.Body,
                        fontWeight = TypeScale.RowWeight,
                    )
                    Text(
                        text = if (enabled && keyInput.isNotBlank()) modelInput else "填好 Key 后即可使用",
                        fontSize = TypeScale.Caption,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }

            SettingGroup(
                rows = listOf(
                    {
                        androidx.compose.foundation.layout.Row(
                            Modifier.fillMaxWidth().padding(Spacing.m),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.ai_enabled), fontSize = TypeScale.Body)
                                Text(
                                    stringResource(R.string.ai_enabled_summary),
                                    fontSize = TypeScale.Caption,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            Switch(checked = enabled, onCheckedChange = { settings.setAiEnabled(it) })
                        }
                    },
                ),
            )

            SettingGroup(
                rows = listOf(
                    {
                        Column(Modifier.padding(Spacing.m)) {
                            Text(stringResource(R.string.ai_endpoint), fontSize = TypeScale.Caption)
                            TextField(
                                value = endpointInput,
                                onValueChange = { endpointInput = it; settings.setAiEndpoint(it) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    },
                    {
                        Column(Modifier.padding(Spacing.m)) {
                            Text(stringResource(R.string.ai_model), fontSize = TypeScale.Caption)
                            TextField(
                                value = modelInput,
                                onValueChange = { modelInput = it; settings.setAiModel(it) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    },
                    {
                        Column(Modifier.padding(Spacing.m)) {
                            Text(stringResource(R.string.ai_key), fontSize = TypeScale.Caption)
                            TextField(
                                value = keyInput,
                                onValueChange = { keyInput = it; settings.setAiKey(it) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                stringResource(R.string.ai_key_summary),
                                fontSize = TypeScale.Caption,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    },
                ),
            )

            // 1.22.0：目标语言（translate 必需）
            SettingGroup(
                rows = listOf(
                    {
                        Column(Modifier.padding(Spacing.m)) {
                            Text(
                                stringResource(R.string.ai_target_lang),
                                fontSize = TypeScale.Caption,
                            )
                            // 1.26.0：**Canvas 分段控件**（弹性滑块 + 文字交叉淡入）
                            val langCodes = listOf("zh", "en", "ja", "ko")
                            com.ravenxud.allegro.ui.motion.CanvasSegmentedControl(
                                selected = langCodes.indexOf(targetLang).coerceAtLeast(0),
                                labels = listOf("中文", "English", "日本語", "한국어"),
                                onSelect = { idx -> settings.setAiTargetLang(langCodes[idx]) },
                                modifier = Modifier.padding(top = Spacing.xs),
                            )
                        }
                    },
                ),
            )

            // 1.22.0：测试连接
            SettingGroup(
                rows = listOf(
                    {
                        Column(Modifier.padding(Spacing.m)) {
                            if (testing) {
                                // 1.23.0：测试中显示思考光球（比"正在测试…"文字更有反馈感）
                                androidx.compose.foundation.layout.Row(
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                ) {
                                    com.ravenxud.allegro.ui.components.AiThinkingOrb(
                                        diameter = 24.dp,
                                    )
                                    Spacer(Modifier.width(Spacing.s))
                                    Text(
                                        stringResource(R.string.ai_testing),
                                        fontSize = TypeScale.Caption,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                            }
                            com.ravenxud.allegro.ui.design.PillButton(
                                text = if (testing) "测试中" else stringResource(R.string.ai_test_conn),
                                primary = true,
                                onClick = {
                                    if (testing) return@PillButton
                                    testing = true
                                    testResult = null
                                    scope.launch {
                                        val cfg = settings.aiConfig()
                                        testResult = when {
                                            !cfg.enabled -> "总开关是关的"
                                            cfg.apiKey.isBlank() -> "还没填 API Key"
                                            else -> com.ravenxud.allegro.di.ServiceLocator.aiService
                                                .summarize("ping")
                                                .fold(
                                                    onSuccess = { "连接正常 ✓" },
                                                    onFailure = { it.message?.take(120) ?: "失败" },
                                                )
                                        }
                                        testing = false
                                    }
                                },
                            )
                            testResult?.let {
                                val resEnter by androidx.compose.animation.core.animateFloatAsState(
                                    targetValue = 1f,
                                    animationSpec = androidx.compose.animation.core.tween(
                                        com.ravenxud.allegro.ui.theme.Motion.Duration.Standard,
                                    ),
                                    label = "testResult",
                                )
                                val ok = it.startsWith("连接正常")
                                Text(
                                    text = it,
                                    fontSize = TypeScale.Caption,
                                    color = if (ok) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.error
                                    },
                                    modifier = Modifier
                                        .padding(top = Spacing.xs)
                                        .graphicsLayer(alpha = resEnter),
                                )
                            }
                        }
                    },
                ),
            )
        }
    }
}
