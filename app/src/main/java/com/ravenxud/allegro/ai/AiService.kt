package com.ravenxud.allegro.ai

/**
 * 1.31.0：**AI 接口协议**。
 *
 * 各家 API 的请求/响应结构不同，这里显式建模，让用户自己选——
 * 而不是靠"猜 endpoint 长什么样"。
 *
 * @property label 界面上显示的名字
 * @property defaultBaseUrl 选中该协议时自动填入的默认地址（**base**，不含具体路径）
 * @property pathSuffix 真正请求的路径后缀（用于在界面上提示用户"填到哪一层"）
 * @property needsApiKey 是否必须有 Key（Ollama 本地通常不需要）
 */
enum class AiProtocol(
    val label: String,
    val defaultBaseUrl: String,
    val pathSuffix: String,
    val needsApiKey: Boolean,
) {
    /** OpenAI 及其所有兼容实现：DeepSeek / Moonshot / 智谱 / 硅基流动 / vLLM / LM Studio / OneAPI… */
    OPENAI(
        label = "OpenAI 兼容",
        defaultBaseUrl = "https://api.openai.com/v1",
        pathSuffix = "/chat/completions",
        needsApiKey = true,
    ),

    /** Anthropic Claude：`/v1/messages`。 */
    ANTHROPIC(
        label = "Anthropic",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        pathSuffix = "/messages",
        needsApiKey = true,
    ),

    /** Google Gemini：`/v1beta/models/{model}:generateContent`。 */
    GEMINI(
        label = "Gemini",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        pathSuffix = "/models/{model}:generateContent",
        needsApiKey = true,
    ),

    /** Ollama 原生协议：`/api/chat`（本地默认不需要 Key）。 */
    OLLAMA(
        label = "Ollama",
        defaultBaseUrl = "http://localhost:11434",
        pathSuffix = "/api/chat",
        needsApiKey = false,
    ),
    ;

    companion object {
        fun fromName(name: String?): AiProtocol =
            entries.firstOrNull { it.name == name } ?: OPENAI
    }
}

/**
 * 1.22.0-P2：**AI 服务接口**（可插拔）。
 *
 * 设计原则：
 *   - 不绑定具体厂商：支持 OpenAI 兼容 / Anthropic / Gemini / Ollama
 *   - 不强制账号：API Key 由用户自己提供
 *   - 不收集数据：只发送当前页正文，不发送历史/书签/Cookie
 *   - 可关闭：设置页可整体关闭 AI 功能
 */
interface AiService {

    /** 服务是否已配置（有 Key 且启用）。 */
    val isConfigured: Boolean

    /** 生成摘要。 */
    suspend fun summarize(text: String): Result<String>

    /** 翻译。 */
    suspend fun translate(text: String, targetLang: String): Result<String>

    /** 基于页面内容的问答。 */
    suspend fun answer(question: String, context: String): Result<String>

    /**
     * 1.31.0：**自动获取可用模型列表**。
     *
     * 各协议的"列模型"接口不同：
     *   - OpenAI 兼容 / Anthropic：`GET {base}/models`
     *   - Gemini：`GET {base}/models?key=…`
     *   - Ollama：`GET {base}/api/tags`
     */
    suspend fun fetchModels(): Result<List<String>>
}

/** AI 配置。 */
data class AiConfig(
    /** 是否启用 AI 功能（总开关）。 */
    val enabled: Boolean = false,
    /** 1.31.0：接口协议。 */
    val protocol: AiProtocol = AiProtocol.OPENAI,
    /**
     * 1.31.0：**base 地址**（不含 `/chat/completions` 这类具体路径）。
     *
     * 老版本存的是完整路径，读取时会自动归一化（见 [AiEndpoint.normalizeBase]）。
     */
    val endpoint: String = AiProtocol.OPENAI.defaultBaseUrl,
    /** 模型名。 */
    val model: String = "gpt-4o-mini",
    /** API Key（Ollama 等本地服务可为空）。 */
    val apiKey: String = "",
    /** 单次请求最大字符数（防止超长正文爆 token）。 */
    val maxChars: Int = 12000,
    /** 1.22.0：翻译目标语言。 */
    val targetLang: String = "zh",
) {
    val isConfigured: Boolean
        get() = enabled && endpoint.isNotBlank() &&
            (protocol.needsApiKey.not() || apiKey.isNotBlank())
}

/** 1.31.0：endpoint 归一化与路径拼接。 */
object AiEndpoint {

    /**
     * 把用户可能填入的**完整路径**剥成 base。
     *
     * 老版本（1.22–1.30）的 endpoint 存的是 `https://api.openai.com/v1/chat/completions`，
     * 而新版本按协议自己拼 `/chat/completions`。不剥就会变成
     * `…/chat/completions/chat/completions`。
     */
    fun normalizeBase(raw: String): String {
        var s = raw.trim().trimEnd('/')
        if (s.isEmpty()) return s
        // 按"已知后缀"从长到短剥离，避免 /v1 先被剥掉
        val suffixes = listOf(
            "/chat/completions",
            "/completions",
            "/models/{model}:generateContent",
            "/messages",
            "/api/chat",
            "/api/generate",
        )
        suffixes.forEach { suffix ->
            if (s.endsWith(suffix)) {
                s = s.removeSuffix(suffix).trimEnd('/')
                return@forEach
            }
        }
        // Gemini 的完整路径形如 /models/gemini-pro:generateContent —— 用正则兜底
        s = s.replace(Regex("/models/[^/]+:(generateContent|streamGenerateContent)$"), "")
        return s.trimEnd('/')
    }

    /** 拼出"聊天"的完整 URL。 */
    fun chatUrl(cfg: AiConfig): String {
        val base = normalizeBase(cfg.endpoint)
        return when (cfg.protocol) {
            AiProtocol.OPENAI -> "$base/chat/completions"
            AiProtocol.ANTHROPIC -> "$base/messages"
            AiProtocol.GEMINI ->
                "$base/models/${cfg.model}:generateContent?key=${cfg.apiKey}"
            AiProtocol.OLLAMA -> "$base/api/chat"
        }
    }

    /** 拼出"列模型"的完整 URL。 */
    fun modelsUrl(cfg: AiConfig): String {
        val base = normalizeBase(cfg.endpoint)
        return when (cfg.protocol) {
            AiProtocol.OPENAI, AiProtocol.ANTHROPIC -> "$base/models"
            AiProtocol.GEMINI -> "$base/models?key=${cfg.apiKey}"
            AiProtocol.OLLAMA -> "$base/api/tags"
        }
    }
}
