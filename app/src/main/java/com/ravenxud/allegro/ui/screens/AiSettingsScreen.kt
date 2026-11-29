package com.ravenxud.allegro.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.unit.dp
import com.ravenxud.allegro.R
import com.ravenxud.allegro.ai.AiEndpoint
import com.ravenxud.allegro.ai.AiProtocol
import com.ravenxud.allegro.data.SettingsRepository
import com.ravenxud.allegro.ui.components.AiThinkingOrb
import com.ravenxud.allegro.ui.design.PillButton
import com.ravenxud.allegro.ui.motion.CanvasSegmentedControl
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
 * 1.31.0：**AI 配置页**（多协议 + 自动获取模型）。
 *
 * ## 这一版改了什么
 *
 * 1. **接口协议可选**：OpenAI 兼容 / Anthropic / Gemini / Ollama。
 *    以前只有 OpenAI 一种，接 Claude 或 Gemini 必须自己拼路径，容易错。
 * 2. **自动获取模型**：点"获取"直接列出该账号可用模型，点一下选中。
 *    以前要在别处查模型名再手打，拼错就是 404。
 * 3. **按钮反馈**：`PillButton` 现在有按键缩放 + 涟漪（全 App 生效）。
 * 4. **布局平滑**：点"测试连接"时"正在测试"行是**高度动画**展开的，
 *    下面的按钮会**平滑下滑**而不是瞬间跳位。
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

    // 测试连接
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }

    // 获取模型
    var fetching by remember { mutableStateOf(false) }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var fetchError by remember { mutableStateOf<String?>(null) }

    // 切协议时：地址若还是旧协议的默认值，跟随换成新协议默认值
    LaunchedEffect(protocol) {
        val cur = AiEndpoint.normalizeBase(endpointInput)
        if (cur.isBlank() || AiProtocol.entries.any { it.defaultBaseUrl == cur }) {
            endpointInput = protocol.defaultBaseUrl
        }
        // 换协议后旧的模型列表作废
        models = emptyList()
        fetchError = null
        testResult = null
    }

    ScreenScaffold(title = stringResource(R.string.ai_settings), onBack = onBack, contentUnderBar = true) { inner ->
        Column(
            modifier = inner
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = Dimens.TopBar)
                .padding(horizontal = Spacing.page),
            verticalArrangement = Arrangement.spacedBy(Spacing.l),
        ) {
            StatusHeader(
                enabled = enabled,
                testing = testing,
                hasKey = keyInput.isNotBlank() || !protocol.needsApiKey,
                modelLabel = modelInput.ifBlank { "未选择模型" },
            )

            // ---- 总开关 ----
            SettingGroup(
                rows = listOf(
                    {
                        Row(
                            Modifier.fillMaxWidth().padding(Spacing.m),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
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

            // ---- 接口格式 ----
            SectionLabel("接口格式")
            SettingGroup(
                rows = AiProtocol.entries.map { p ->
                    {
                        ProtocolRow(
                            protocol = p,
                            selected = p == protocol,
                            onClick = { settings.setAiProtocol(p) },
                        )
                    }
                },
            )

            // ---- 连接 ----
            SectionLabel("连接")
            SettingGroup(
                rows = listOf(
                    {
                        Column(Modifier.padding(Spacing.m)) {
                            Text(stringResource(R.string.ai_endpoint), fontSize = TypeScale.Caption)
                            TextField(
                                value = endpointInput,
                                onValueChange = {
                                    endpointInput = it
                                    settings.setAiEndpoint(AiEndpoint.normalizeBase(it))
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            // 明确告诉用户"填到哪一层"——这里填 base，路径自动拼
                            Text(
                                text = "只填到 /v1 这一层，实际请求 ${protocol.pathSuffix}",
                                fontSize = TypeScale.Caption,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    },
                    {
                        Column(Modifier.padding(Spacing.m)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(stringResource(R.string.ai_model), fontSize = TypeScale.Caption)
                                // 1.31.0：**自动获取模型**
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
                                            // fetchModels 读的是"已落盘"的配置，
                                            // 所以先把用户刚打的字写进去，否则取的是旧值。
                                            settings.setAiEndpoint(AiEndpoint.normalizeBase(endpointInput))
                                            settings.setAiKey(keyInput)
                                            settings.setAiProtocol(protocol)
                                            com.ravenxud.allegro.di.ServiceLocator.aiService
                                                .fetchModels()
                                                .fold(
                                                    onSuccess = { list ->
                                                        models = list
                                                        if (list.isEmpty()) {
                                                            fetchError = "该服务没有返回任何模型"
                                                        }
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
                            )
                            // 模型列表：横向滚动 chips，点一下选中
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
                                            onClick = {
                                                modelInput = m
                                                settings.setAiModel(m)
                                            },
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
                                if (protocol.needsApiKey) {
                                    stringResource(R.string.ai_key_summary)
                                } else {
                                    "该协议通常不需要 Key（本地服务留空即可）"
                                },
                                fontSize = TypeScale.Caption,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    },
                ),
            )

            // ---- 翻译语言 ----
            SectionLabel("翻译语言")
            SettingGroup(
                rows = listOf(
                    {
                        Column(Modifier.padding(Spacing.m)) {
                            val langCodes = listOf("zh", "en", "ja", "ko")
                            CanvasSegmentedControl(
                                selected = langCodes.indexOf(targetLang).coerceAtLeast(0),
                                labels = listOf("中文", "English", "日本語", "한국어"),
                                onSelect = { idx -> settings.setAiTargetLang(langCodes[idx]) },
                            )
                        }
                    },
                ),
            )

            // ---- 连接测试 ----
            SectionLabel("连接测试")
            SettingGroup(
                rows = listOf(
                    {
                        Column(Modifier.padding(Spacing.m)) {
                            // 1.31.0：**高度动画**。
                            // 原来这里是 `if (testing) { Row(...) }`——点一下瞬间插入一行，
                            // 下面的按钮被**硬推**下去（你看到的"跳位"）。
                            // 现在用 expandVertically/shrinkVertically，按钮会平滑滑到新位置。
                            AnimatedVisibility(
                                visible = testing,
                                enter = expandVertically(
                                    animationSpec = androidx.compose.animation.core.tween(
                                        Motion.Duration.Standard,
                                    ),
                                ) + fadeIn(
                                    animationSpec = androidx.compose.animation.core.tween(
                                        Motion.Duration.Quick,
                                    ),
                                ),
                                exit = shrinkVertically(
                                    animationSpec = androidx.compose.animation.core.tween(
                                        Motion.Duration.Standard,
                                    ),
                                ) + fadeOut(
                                    animationSpec = androidx.compose.animation.core.tween(
                                        Motion.Duration.Quick,
                                    ),
                                ),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(bottom = Spacing.s),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AiThinkingOrb(diameter = 22.dp)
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
                                    // 先把当前输入落盘，避免"改了没保存就测"
                                    settings.setAiEndpoint(AiEndpoint.normalizeBase(endpointInput))
                                    settings.setAiKey(keyInput)
                                    settings.setAiModel(modelInput)
                                    settings.setAiProtocol(protocol)
                                    scope.launch {
                                        val cfg = settings.aiConfig()
                                        testResult = when {
                                            !cfg.enabled -> "总开关是关的"
                                            cfg.endpoint.isBlank() -> "还没填接口地址"
                                            cfg.protocol.needsApiKey && cfg.apiKey.isBlank() ->
                                                "还没填 API Key"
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
                                enter = expandVertically(
                                    androidx.compose.animation.core.tween(Motion.Duration.Standard),
                                ) + fadeIn(
                                    androidx.compose.animation.core.tween(Motion.Duration.Quick),
                                ),
                                exit = shrinkVertically(
                                    androidx.compose.animation.core.tween(Motion.Duration.Standard),
                                ) + fadeOut(
                                    androidx.compose.animation.core.tween(Motion.Duration.Quick),
                                ),
                            ) {
                                val ok = testResult?.startsWith("连接正常") == true
                                Text(
                                    text = testResult.orEmpty(),
                                    fontSize = TypeScale.Caption,
                                    color = if (ok) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.error
                                    },
                                    modifier = Modifier.padding(top = Spacing.s),
                                )
                            }
                        }
                    },
                ),
            )
        }
    }
}

/** 顶部状态区：光球 / 勾 / 灰圆 + 状态文案。 */
@Composable
private fun StatusHeader(
    enabled: Boolean,
    testing: Boolean,
    hasKey: Boolean,
    modelLabel: String,
) {
    val ready = enabled && hasKey
    Row(
        Modifier.fillMaxWidth().padding(vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            testing -> AiThinkingOrb(diameter = 32.dp, color = MiuixTheme.colorScheme.primary)
            ready -> Box(
                Modifier.size(32.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AllegroIcons.Ok,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MiuixTheme.colorScheme.onPrimary,
                )
            }
            else -> Box(
                Modifier.size(32.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            )
        }
        Spacer(Modifier.width(Spacing.m))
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
                text = if (ready) modelLabel else "填好地址与 Key 后即可使用",
                fontSize = TypeScale.Caption,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
    }
}

/** 小标题（与设置页分组标题同款观感，但更轻）。 */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        fontSize = TypeScale.Secondary,
        fontWeight = TypeScale.RowWeight,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(start = Spacing.xs),
    )
}

/** 协议单选项。 */
@Composable
private fun ProtocolRow(
    protocol: AiProtocol,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scale = com.ravenxud.allegro.ui.motion.rememberSelectScale(selected, 1.01f)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.m, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                protocol.label,
                fontSize = TypeScale.Body,
                fontWeight = if (selected) TypeScale.RowWeight else null,
                color = if (selected) MiuixTheme.colorScheme.primary
                else MiuixTheme.colorScheme.onSurface,
            )
            Text(
                protocolHint(protocol),
                fontSize = TypeScale.Caption,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            Icon(
                AllegroIcons.Ok,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MiuixTheme.colorScheme.primary,
            )
        }
    }
}

private fun protocolHint(p: AiProtocol): String = when (p) {
    AiProtocol.OPENAI -> "DeepSeek / 智谱 / 硅基流动 / vLLM / LM Studio…"
    AiProtocol.ANTHROPIC -> "Claude"
    AiProtocol.GEMINI -> "Google Gemini"
    AiProtocol.OLLAMA -> "本地 Ollama（通常不需要 Key）"
}

/** 模型小胶囊。 */
@Composable
private fun ModelChip(name: String, selected: Boolean, onClick: () -> Unit) {
    val scale = com.ravenxud.allegro.ui.motion.rememberSelectScale(selected, 1.04f)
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
