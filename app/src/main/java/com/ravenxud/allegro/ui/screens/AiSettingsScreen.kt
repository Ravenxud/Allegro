package com.ravenxud.allegro.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ravenxud.allegro.R
import com.ravenxud.allegro.ai.AiEndpoint
import com.ravenxud.allegro.ai.AiProtocol
import com.ravenxud.allegro.data.SettingsRepository
import com.ravenxud.allegro.ui.components.AiThinkingOrb
import com.ravenxud.allegro.ui.design.PillButton
import com.ravenxud.allegro.ui.motion.CanvasSegmentedControl
import com.ravenxud.allegro.ui.motion.rememberSelectScale
import com.ravenxud.allegro.ui.screens.settings.SettingGroup
import com.ravenxud.allegro.ui.theme.AllegroIcons
import com.ravenxud.allegro.ui.theme.Dimens
import com.ravenxud.allegro.ui.theme.Motion
import com.ravenxud.allegro.ui.theme.Shapes
import com.ravenxud.allegro.ui.theme.Spacing
import com.ravenxud.allegro.ui.theme.TypeScale
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 1.31.1：**AI 配置页**（三协议 + 自动获取模型 + 紧凑排版）。
 *
 * ## 这一版改了什么
 *
 * 1. **协议收敛为三种**（你指出的）：Chat / Anthropic / Responses
 * 2. **排版压缩**：
 *    - 协议选择从「3 个整行」改成**一行分段控件**（省 ~110dp）
 *    - 启用开关并进顶部状态行（省 ~70dp）
 *    - 分组间距 16→12dp，字段内边距 12→10dp
 *    - 去掉各分组的独立小标题，用字段自带 label
 * 3. **按钮反馈**：`PillButton` 全局按压缩放 + 涟漪（上一版已加）
 * 4. **布局平滑**："正在测试"行是高度动画，按钮平滑下滑而不是瞬移
 */
@Composable
fun AiSettingsScreen(
    settings: SettingsRepository,
    onBack: () -> Unit,
) {
    val enabled by settings.aiEnabled.collectAsState()
    val protocol by settings.aiProtocol.collectAsState()
    val endpoint by settings.aiEndpoint.collectAsState()
    val model by settings.aiModel.collectAsState()
    val key by settings.aiKey.collectAsState()
    val targetLang by settings.aiTargetLang.collectAsState()

    var endpointInput by remember(endpoint) { mutableStateOf(endpoint) }
    var modelInput by remember(model) { mutableStateOf(model) }
    var keyInput by remember(key) { mutableStateOf(key) }

    val scope = rememberCoroutineScope()

    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }

    var fetching by remember { mutableStateOf(false) }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var fetchError by remember { mutableStateOf<String?>(null) }

    // 切协议：地址若还是某家的默认值就跟随替换；旧模型列表作废
    LaunchedEffect(protocol) {
        val cur = AiEndpoint.normalizeBase(endpointInput)
        if (cur.isBlank() || AiProtocol.entries.any { it.defaultBaseUrl == cur }) {
            endpointInput = protocol.defaultBaseUrl
        }
        models = emptyList()
        fetchError = null
        testResult = null
    }

    val ready = enabled && endpointInput.isNotBlank() && keyInput.isNotBlank()

    ScreenScaffold(title = stringResource(R.string.ai_settings), onBack = onBack, contentUnderBar = true) { inner ->
        Column(
            modifier = inner
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = Dimens.TopBar)
                .padding(horizontal = Spacing.page),
            // 1.31.1：分组间距 16 → 12，整页短约 1/6
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            // ---- 顶部状态行（含总开关）----
            Row(
                Modifier.fillMaxWidth().padding(top = Spacing.s, bottom = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    testing -> AiThinkingOrb(diameter = 28.dp)
                    ready -> Box(
                        Modifier.size(28.dp).clip(androidx.compose.foundation.shape.CircleShape)
                            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.85f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            AllegroIcons.Ok,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MiuixTheme.colorScheme.onPrimary,
                        )
                    }
                    else -> Box(
                        Modifier.size(28.dp).clip(androidx.compose.foundation.shape.CircleShape)
                            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                    )
                }
                Spacer(Modifier.width(Spacing.s))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = when {
                            testing -> "正在连接…"
                            ready -> "AI 已就绪"
                            else -> "AI 未就绪"
                        },
                        fontSize = TypeScale.Body,
                        fontWeight = TypeScale.RowWeight,
                    )
                    Text(
                        text = if (ready) modelInput.ifBlank { "未选模型" }
                        else "填好地址与 Key 后可用",
                        fontSize = TypeScale.Caption,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(checked = enabled, onCheckedChange = { settings.setAiEnabled(it) })
            }

            // ---- 协议（一行分段控件）----
            SettingGroup(
                rows = listOf(
                    {
                        Column(Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s)) {
                            FieldLabel("接口格式")
                            CanvasSegmentedControl(
                                selected = AiProtocol.entries.indexOf(protocol).coerceAtLeast(0),
                                labels = AiProtocol.entries.map { it.label },
                                onSelect = { idx ->
                                    AiProtocol.entries.getOrNull(idx)?.let { settings.setAiProtocol(it) }
                                },
                                height = 32f,
                            )
                        }
                    },
                ),
            )

            // ---- 地址 / 模型 / Key（一个分组，紧凑行）----
            SettingGroup(
                rows = listOf(
                    {
                        Column(Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s)) {
                            FieldLabel(stringResource(R.string.ai_endpoint))
                            TextField(
                                value = endpointInput,
                                onValueChange = {
                                    endpointInput = it
                                    settings.setAiEndpoint(AiEndpoint.normalizeBase(it))
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                label = protocol.defaultBaseUrl,
                                useLabelAsPlaceholder = true,
                            )
                        }
                    },
                    {
                        Column(Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FieldLabel(stringResource(R.string.ai_model), Modifier.weight(1f))
                                PillButton(
                                    text = if (fetching) "获取中…" else "获取模型",
                                    primary = false,
                                    enabled = !fetching && endpointInput.isNotBlank(),
                                    onClick = {
                                        if (fetching) return@PillButton
                                        fetching = true
                                        fetchError = null
                                        models = emptyList()
                                        scope.launch {
                                            // fetchModels 读已落盘的配置，先同步当前输入
                                            settings.setAiEndpoint(AiEndpoint.normalizeBase(endpointInput))
                                            settings.setAiKey(keyInput)
                                            settings.setAiProtocol(protocol)
                                            com.ravenxud.allegro.di.ServiceLocator.aiService
                                                .fetchModels()
                                                .fold(
                                                    onSuccess = { list ->
                                                        models = list
                                                        if (list.isEmpty()) fetchError = "服务没有返回任何模型"
                                                    },
                                                    onFailure = {
                                                        fetchError = it.message?.take(200) ?: "获取失败"
                                                    },
                                                )
                                            fetching = false
                                        }
                                    },
                                )
                            }
                            TextField(
                                value = modelInput,
                                onValueChange = { modelInput = it; settings.setAiModel(it) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                label = "gpt-4o-mini",
                                useLabelAsPlaceholder = true,
                            )
                            if (models.isNotEmpty()) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(top = Spacing.xs)
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                ) {
                                    models.forEach { m ->
                                        ModelChip(
                                            name = m,
                                            selected = m == modelInput,
                                            onClick = { modelInput = m; settings.setAiModel(m) },
                                        )
                                    }
                                }
                            }
                            fetchError?.let {
                                Text(
                                    it,
                                    fontSize = TypeScale.Caption,
                                    color = MiuixTheme.colorScheme.error,
                                    modifier = Modifier.padding(top = Spacing.xs),
                                )
                            }
                        }
                    },
                    {
                        Column(Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s)) {
                            FieldLabel(stringResource(R.string.ai_key))
                            TextField(
                                value = keyInput,
                                onValueChange = { keyInput = it; settings.setAiKey(it) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                                label = "sk-…",
                                useLabelAsPlaceholder = true,
                            )
                        }
                    },
                ),
            )

            // ---- 翻译语言（一行）----
            SettingGroup(
                rows = listOf(
                    {
                        Column(Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s)) {
                            FieldLabel(stringResource(R.string.ai_target_lang))
                            val codes = listOf("zh", "en", "ja", "ko")
                            CanvasSegmentedControl(
                                selected = codes.indexOf(targetLang).coerceAtLeast(0),
                                labels = listOf("中文", "English", "日本語", "한국어"),
                                onSelect = { idx -> settings.setAiTargetLang(codes[idx]) },
                                height = 32f,
                            )
                        }
                    },
                ),
            )

            // ---- 测试 ----
            SettingGroup(
                rows = listOf(
                    {
                        Column(Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s)) {
                            // 高度动画：点按钮时"正在测试"行平滑展开，按钮跟着下滑（不再瞬移）
                            AnimatedVisibility(
                                visible = testing,
                                enter = expandVertically(androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntSize>(Motion.Duration.Standard)) +
                                    fadeIn(androidx.compose.animation.core.tween<Float>(Motion.Duration.Quick)),
                                exit = shrinkVertically(androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntSize>(Motion.Duration.Standard)) +
                                    fadeOut(androidx.compose.animation.core.tween<Float>(Motion.Duration.Quick)),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(bottom = Spacing.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AiThinkingOrb(diameter = 20.dp)
                                    Spacer(Modifier.width(Spacing.s))
                                    Text(
                                        stringResource(R.string.ai_testing),
                                        fontSize = TypeScale.Caption,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                            }
                            PillButton(
                                text = if (testing) "测试中…" else stringResource(R.string.ai_test_conn),
                                primary = true,
                                enabled = !testing,
                                onClick = {
                                    if (testing) return@PillButton
                                    testing = true
                                    testResult = null
                                    settings.setAiEndpoint(AiEndpoint.normalizeBase(endpointInput))
                                    settings.setAiKey(keyInput)
                                    settings.setAiModel(modelInput)
                                    settings.setAiProtocol(protocol)
                                    scope.launch {
                                        val cfg = settings.aiConfig()
                                        testResult = when {
                                            !cfg.enabled -> "总开关是关的"
                                            cfg.endpoint.isBlank() -> "还没填接口地址"
                                            cfg.apiKey.isBlank() -> "还没填 API Key"
                                            cfg.model.isBlank() -> "还没选模型"
                                            else -> com.ravenxud.allegro.di.ServiceLocator.aiService
                                                .summarize("ping")
                                                .fold(
                                                    onSuccess = { "连接正常 ✓（${cfg.protocol.label}）" },
                                                    onFailure = { it.message?.take(160) ?: "失败" },
                                                )
                                        }
                                        testing = false
                                    }
                                },
                            )
                            AnimatedVisibility(
                                visible = testResult != null,
                                enter = expandVertically(androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntSize>(Motion.Duration.Standard)) +
                                    fadeIn(androidx.compose.animation.core.tween<Float>(Motion.Duration.Quick)),
                                exit = shrinkVertically(androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntSize>(Motion.Duration.Standard)) +
                                    fadeOut(androidx.compose.animation.core.tween<Float>(Motion.Duration.Quick)),
                            ) {
                                val ok = testResult?.startsWith("连接正常") == true
                                Text(
                                    text = testResult.orEmpty(),
                                    fontSize = TypeScale.Caption,
                                    color = if (ok) MiuixTheme.colorScheme.primary
                                    else MiuixTheme.colorScheme.error,
                                    modifier = Modifier.padding(top = Spacing.xs),
                                )
                            }
                        }
                    },
                ),
            )

            Spacer(Modifier.size(Spacing.s))
        }
    }
}

/** 小字段标签（比 TypeScale.Caption 略紧，减少行间空白）。 */
@Composable
private fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        fontSize = TypeScale.Caption,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    )
}

/** 模型小胶囊。 */
@Composable
private fun ModelChip(name: String, selected: Boolean, onClick: () -> Unit) {
    val scale = rememberSelectScale(selected, 1.04f)
    Box(
        Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(Shapes.Capsule)
            .background(
                if (selected) MiuixTheme.colorScheme.primary
                else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.m, vertical = Spacing.xs),
    ) {
        Text(
            text = name,
            fontSize = TypeScale.Caption,
            color = if (selected) MiuixTheme.colorScheme.onPrimary
            else MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}
