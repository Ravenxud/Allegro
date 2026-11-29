package com.ravenxud.allegro.ai

/**
 * 1.22.0-P2：**AI 服务接口**（可插拔）。
 *
 * 设计原则：
 *   - 不绑定具体厂商：可接 OpenAI / 兼容接口 / 本地模型
 *   - 不强制账号：API Key 由用户自己提供，存 Keystore 保护的加密存储
 *   - 不收集数据：只发送当前页正文，不发送历史/书签/Cookie
 *   - 可关闭：设置页可整体关闭 AI 功能
 */
interface AiService {

    /** 服务是否已配置（有 Key 且启用）。 */
    val isConfigured: Boolean

    /**
     * 生成摘要。
     *
     * @param text 正文（来自 ReaderExtractor，已去除导航/广告）
     * @return 摘要文本；失败返回 [Result.failure]
     */
    suspend fun summarize(text: String): Result<String>

    /**
     * 翻译。
     *
     * @param text 原文
     * @param targetLang 目标语言（如 "zh" / "en"）
     */
    suspend fun translate(text: String, targetLang: String): Result<String>

    /**
     * 基于页面内容的问答。
     *
     * @param question 用户问题
     * @param context 页面正文（作为上下文）
     */
    suspend fun answer(question: String, context: String): Result<String>
}

/** AI 配置（存 SharedPreferences，Key 单独加密）。 */
data class AiConfig(
    /** 是否启用 AI 功能（总开关）。 */
    val enabled: Boolean = false,
    /** API 端点（默认 OpenAI）。 */
    val endpoint: String = "https://api.openai.com/v1/chat/completions",
    /** 模型名。 */
    val model: String = "gpt-4o-mini",
    /** API Key（空 = 未配置）。 */
    val apiKey: String = "",
    /** 单次请求最大字符数（防止超长正文爆 token）。 */
    val maxChars: Int = 12000,
    /** 1.22.0：翻译目标语言（translate 必需，原来缺失）。 */
    val targetLang: String = "zh",
) {
    val isConfigured: Boolean get() = enabled && apiKey.isNotBlank()
}
