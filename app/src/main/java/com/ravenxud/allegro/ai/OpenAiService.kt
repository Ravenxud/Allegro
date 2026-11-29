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
 * 1.22.0-P2：OpenAI 兼容实现。
 *
 * 兼容任何遵循 `/v1/chat/completions` 的服务（OpenAI、DeepSeek、本地 Ollama 等），
 * 用户只需改 endpoint 和 model。
 */
class OpenAiService(
    private val configProvider: () -> AiConfig,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build(),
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

    private suspend fun chat(system: String, user: String): Result<String> = withContext(Dispatchers.IO) {
        val cfg = config
        if (!cfg.isConfigured) {
            return@withContext Result.failure(IllegalStateException("AI 未配置"))
        }
        runCatching {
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
            }.toString()

            val request = Request.Builder()
                .url(cfg.endpoint)
                .addHeader("Authorization", "Bearer ${cfg.apiKey}")
                .addHeader("Content-Type", "application/json")
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("HTTP ${response.code}: ${raw.take(300)}")
                }
                val json = JSONObject(raw)
                json.getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
                    .trim()
            }
        }
    }

    private fun langName(code: String): String = when (code) {
        "zh" -> "简体中文"
        "en" -> "英语"
        "ja" -> "日语"
        "ko" -> "韩语"
        else -> code
    }
}
