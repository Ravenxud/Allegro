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
    /**
     * OpenAI **Chat Completions**（`/chat/completions`）。
     *
     * 这是事实上的行业标准，绝大多数服务都兼容：
     * OpenAI / DeepSeek / Moonshot / 智谱 / 硅基流动 / vLLM / LM Studio / OneAPI /
     * **Ollama 的 /v1 兼容层** / 各种自建网关。
     */
    CHAT(
        label = "Chat",
        defaultBaseUrl = "https://api.openai.com/v1",
        pathSuffix = "/chat/completions",
        needsApiKey = true,
    ),

    /** Anthropic **Messages**（`/messages`）：Claude 系列。 */
    ANTHROPIC(
        label = "Anthropic",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        pathSuffix = "/messages",
        needsApiKey = true,
    ),

    /**
     * OpenAI **Responses API**（`/responses`）—— 2025 年推出的新格式。
     *
     * 与 Chat Completions 的区别：
     *   - 输入用 `input`（字符串或消息数组），系统提示单独放 `instructions`
     *   - 输出是 `output[]` 数组，正文在 `output[].content[].text`
     *   - 支持内置工具（web_search / file_search / code_interpreter）
     */
    RESPONSES(
        label = "Responses",
        defaultBaseUrl = "https://api.openai.com/v1",
        pathSuffix = "/responses",
        needsApiKey = true,
    ),
    ;

    companion object {
        /**
         * 从存储的枚举名还原。
         *
         * 1.31.1：兼容旧版本留下的 `OPENAI` / `GEMINI` / `OLLAMA`——
         * 前两者统一归到 [CHAT]（Gemini 和 Ollama 都有自己的兼容层，
         * 归到 Chat 后用户改地址即可，不会因为找不到枚举崩掉）。
         */
        fun fromName(name: String?): AiProtocol = when (name) {
            "OPENAI", "CHAT" -> CHAT
            "ANTHROPIC" -> ANTHROPIC
            "RESPONSES" -> RESPONSES
            "GEMINI", "OLLAMA" -> CHAT
            else -> CHAT
        }
    }
}

/**
 * 1.22.0-P2：**AI 服务接口**（可插拔）。
 *
 * 设计原则：
 *   - 不绑定具体厂商，支持 Chat Completions、Anthropic Messages、Responses
 *   - 不强制账号，API Key 由用户自己提供
 *   - 网页摘要使用当前页正文，历史分析使用单独确认的站点汇总
 *   - 可关闭：设置页可整体关闭 AI 功能
 */
interface AiService {

    /** 服务是否已配置（有 Key 且启用）。 */
    val isConfigured: Boolean

    /** 生成摘要。 */
    suspend fun summarize(text: String, config: AiConfig? = null): Result<String>

    /** 使用用户已确认的连接配置分析站点汇总。 */
    suspend fun summarizeHistory(sites: String, config: AiConfig): Result<String>

    /** 翻译。 */
    suspend fun translate(text: String, targetLang: String, config: AiConfig? = null): Result<String>

    /** 基于页面内容的问答。 */
    suspend fun answer(question: String, context: String): Result<String>

    /** 解释用户选中的一段文本（术语、概念、句子）。 */
    suspend fun explain(text: String, config: AiConfig? = null): Result<String>

    /**
     * 多轮对话（AI 侧栏）。
     *
     * [turns] 按时间顺序排列，最后一条是用户最新输入。
     * 页面正文由调用方作为第一条消息的 context 提供（见 AiConversation）。
     */
    suspend fun chatTurns(turns: List<AiTurn>, config: AiConfig? = null): Result<String>

    /** 改写用户选中的一段文本（更通顺/更正式/更简洁）。 */
    suspend fun rewrite(text: String, config: AiConfig? = null): Result<String>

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
    val protocol: AiProtocol = AiProtocol.CHAT,
    /**
     * 1.31.0：**base 地址**（不含 `/chat/completions` 这类具体路径）。
     *
     * 老版本存的是完整路径，读取时会自动归一化（见 [AiEndpoint.normalizeBase]）。
     */
    val endpoint: String = AiProtocol.CHAT.defaultBaseUrl,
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
            "/responses",
            "/completions",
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
        return s.trimEnd('/')
    }

    /** 拼出"聊天"的完整 URL。 */
    fun chatUrl(cfg: AiConfig): String {
        val base = normalizeBase(cfg.endpoint)
        return when (cfg.protocol) {
            AiProtocol.CHAT -> "$base/chat/completions"
            AiProtocol.ANTHROPIC -> "$base/messages"
            AiProtocol.RESPONSES -> "$base/responses"
        }
    }

    /** 拼出"列模型"的完整 URL（三种协议都是 `{base}/models`）。 */
    fun modelsUrl(cfg: AiConfig): String = "${normalizeBase(cfg.endpoint)}/models"
}

/** 一轮对话（role = "user" / "assistant" / "system"）。 */
data class AiTurn(val role: String, val content: String)
