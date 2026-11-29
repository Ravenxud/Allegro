package com.ravenxud.allegro.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * 1.31.0：**多协议 AI 服务**（替代原来的单协议 `OpenAiService`）。
 *
 * 支持四类接口：
 * | 协议 | 聊天路径 | 列模型路径 |
 * |---|---|---|
 * | OpenAI 兼容 | `{base}/chat/completions` | `{base}/models` |
 * | Anthropic | `{base}/messages` | `{base}/models` |
 * | Gemini | `{base}/models/{model}:generateContent` | `{base}/models` |
 * | Ollama | `{base}/api/chat` | `{base}/api/tags` |
 *
 * 覆盖的服务：OpenAI / DeepSeek / Moonshot / 智谱 / 硅基流动 / vLLM / LM Studio /
 * OneAPI / Claude / Gemini / 本地 Ollama …
 */
class MultiProtocolAiService(
    private val configProvider: () -> AiConfig,
    private val client: OkHttpClient = defaultClient(),
) : AiService {

    private val config get() = configProvider()

    override val isConfigured: Boolean get() = config.isConfigured

    override suspend fun summarize(text: String): Result<String> =
        chat(
            system = "你是一个网页内容摘要助手。用中文输出 3-5 条要点，每条一行，不要客套话。",
            user = text.take(config.maxChars),
        )

    override suspend fun translate(text: String, targetLang: String): Result<String> =
        chat(
            system = "你是翻译助手。把用户提供的文本翻译成${langName(targetLang)}，" +
                "保留原有的段落结构，只输出译文。",
            user = text.take(config.maxChars),
        )

    override suspend fun answer(question: String, context: String): Result<String> =
        chat(
            system = "你是网页问答助手。只根据用户提供的页面内容回答问题；" +
                "页面没有相关信息时明确说「页面没有提到」。",
            user = "【页面内容】\n${context.take(config.maxChars)}\n\n【问题】\n$question",
        )

    // ---------------------------------------------------------------- 聊天

    private suspend fun chat(system: String, user: String): Result<String> =
        withContext(Dispatchers.IO) {
            val cfg = config
            if (!cfg.isConfigured) {
                return@withContext Result.failure(IllegalStateException("AI 未配置"))
            }
            runCatching {
                when (cfg.protocol) {
                    AiProtocol.OPENAI -> openAiChat(cfg, system, user)
                    AiProtocol.ANTHROPIC -> anthropicChat(cfg, system, user)
                    AiProtocol.GEMINI -> geminiChat(cfg, system, user)
                    AiProtocol.OLLAMA -> ollamaChat(cfg, system, user)
                }
            }
        }

    /** OpenAI 兼容：`choices[0].message.content`。 */
    private fun openAiChat(cfg: AiConfig, system: String, user: String): String {
        val body = JSONObject().apply {
            put("model", cfg.model)
            put(
                "messages",
                JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", system))
                    put(JSONObject().put("role", "user").put("content", user))
                },
            )
            put("temperature", 0.3)
        }
        val req = Request.Builder()
            .url(AiEndpoint.chatUrl(cfg))
            .addHeader("Content-Type", "application/json")
            .apply { if (cfg.apiKey.isNotBlank()) addHeader("Authorization", "Bearer ${cfg.apiKey}") }
            .post(body.toString().toRequestBody(JSON))
            .build()
        return execute(req) { json ->
            json.getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
        }
    }

    /** Anthropic：system 是顶层字段，正文在 `content[0].text`。 */
    private fun anthropicChat(cfg: AiConfig, system: String, user: String): String {
        val body = JSONObject().apply {
            put("model", cfg.model)
            put("max_tokens", 4096)
            put("system", system)
            put(
                "messages",
                JSONArray().apply {
                    put(JSONObject().put("role", "user").put("content", user))
                },
            )
        }
        val req = Request.Builder()
            .url(AiEndpoint.chatUrl(cfg))
            .addHeader("Content-Type", "application/json")
            .addHeader("x-api-key", cfg.apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .post(body.toString().toRequestBody(JSON))
            .build()
        return execute(req) { json ->
            json.getJSONArray("content").getJSONObject(0).getString("text")
        }
    }

    /** Gemini：system 走 `system_instruction`，正文在 `candidates[0].content.parts[*].text`。 */
    private fun geminiChat(cfg: AiConfig, system: String, user: String): String {
        val body = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put(
                    "parts",
                    JSONArray().apply { put(JSONObject().put("text", system)) },
                ),
            )
            put(
                "contents",
                JSONArray().apply {
                    put(
                        JSONObject()
                            .put("role", "user")
                            .put(
                                "parts",
                                JSONArray().apply { put(JSONObject().put("text", user)) },
                            ),
                    )
                },
            )
            put(
                "generationConfig",
                JSONObject().put("temperature", 0.3),
            )
        }
        val req = Request.Builder()
            .url(AiEndpoint.chatUrl(cfg))
            .addHeader("Content-Type", "application/json")
            .post(body.toString().toRequestBody(JSON))
            .build()
        return execute(req) { json ->
            val parts = json.getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
            buildString {
                for (i in 0 until parts.length()) {
                    append(parts.getJSONObject(i).optString("text"))
                }
            }.trim()
        }
    }

    /** Ollama 原生：`message.content`，需要 `stream:false`。 */
    private fun ollamaChat(cfg: AiConfig, system: String, user: String): String {
        val body = JSONObject().apply {
            put("model", cfg.model)
            put("stream", false)
            put(
                "messages",
                JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", system))
                    put(JSONObject().put("role", "user").put("content", user))
                },
            )
        }
        val req = Request.Builder()
            .url(AiEndpoint.chatUrl(cfg))
            .addHeader("Content-Type", "application/json")
            .post(body.toString().toRequestBody(JSON))
            .build()
        return execute(req) { json ->
            json.getJSONObject("message").getString("content")
        }
    }

    // -------------------------------------------------------------- 列模型

    override suspend fun fetchModels(): Result<List<String>> = withContext(Dispatchers.IO) {
        val cfg = config
        runCatching {
            val url = AiEndpoint.modelsUrl(cfg)
            val req = Request.Builder()
                .url(url)
                .apply {
                    when (cfg.protocol) {
                        AiProtocol.OPENAI -> if (cfg.apiKey.isNotBlank()) {
                            addHeader("Authorization", "Bearer ${cfg.apiKey}")
                        }
                        AiProtocol.ANTHROPIC -> {
                            addHeader("x-api-key", cfg.apiKey)
                            addHeader("anthropic-version", "2023-06-01")
                        }
                        // Gemini 的 key 在 URL 查询串里；Ollama 本地通常不需要
                        else -> Unit
                    }
                }
                .get()
                .build()
            execute(req) { json ->
                when (cfg.protocol) {
                    AiProtocol.OPENAI, AiProtocol.ANTHROPIC ->
                        json.getJSONArray("data").mapObjects { it.optString("id") }
                    AiProtocol.GEMINI ->
                        json.getJSONArray("models").mapObjects { o ->
                            // Gemini 返回 "models/gemini-1.5-pro" → 去掉前缀
                            o.optString("name").removePrefix("models/")
                        }
                    AiProtocol.OLLAMA ->
                        json.getJSONArray("models").mapObjects { it.optString("name") }
                }.filter { it.isNotBlank() }.distinct().sorted()
            }
        }
    }

    // ---------------------------------------------------------------- 工具

    private fun <T> execute(req: Request, parse: (JSONObject) -> T): T {
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("HTTP ${resp.code}: ${extractError(raw)}")
            }
            return runCatching { parse(JSONObject(raw)) }.getOrElse { e ->
                error("响应解析失败：${e.message}（原文：${raw.take(200)}）")
            }
        }
    }

    /** 把各家不同的错误 JSON 抽成一句话。 */
    private fun extractError(raw: String): String {
        val trimmed = raw.take(300)
        return runCatching {
            val j = JSONObject(raw)
            // OpenAI: {"error":{"message":...}}
            j.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                // Anthropic / Gemini 也有 error 字段但可能是对象
                ?: j.optJSONArray("error")?.optJSONObject(0)?.optString("message")
                ?: j.optString("message").takeIf { it.isNotBlank() }
                ?: trimmed
        }.getOrDefault(trimmed)
    }

    private fun <T> JSONArray.mapObjects(f: (JSONObject) -> T): List<T> =
        (0 until length()).mapNotNull { i -> optJSONObject(i)?.let(f) }

    private fun langName(code: String): String = when (code) {
        "zh" -> "简体中文"
        "en" -> "英语"
        "ja" -> "日语"
        "ko" -> "韩语"
        else -> code
    }

    companion object {
        private val JSON = "application/json".toMediaType()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .build()
    }
}
