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
                            androidx.compose.foundation.layout.Row(
                                Modifier.fillMaxWidth().padding(top = Spacing.xs),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                            ) {
                                listOf("zh" to "中文", "en" to "English", "ja" to "日本語", "ko" to "한국어")
                                    .forEach { (code, label) ->
                                        val active = targetLang == code
                                        com.ravenxud.allegro.ui.design.PillButton(
                                            text = label,
                                            primary = active,
                                            onClick = { settings.setAiTargetLang(code) },
                                        )
                                    }
                            }
                        }
                    },
                ),
            )

            // 1.22.0：测试连接
            SettingGroup(
                rows = listOf(
                    {
                        Column(Modifier.padding(Spacing.m)) {
                            com.ravenxud.allegro.ui.design.PillButton(
                                text = if (testing) "正在测试…" else stringResource(R.string.ai_test_conn),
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
                                Text(
                                    it,
                                    fontSize = TypeScale.Caption,
                                    color = if (it.startsWith("连接正常")) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.error
                                    },
                                    modifier = Modifier.padding(top = Spacing.xs),
                                )
                            }
                        }
                    },
                ),
            )
        }
    }
}
