package com.ravenxud.allegro.ai

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 3.1：**AI 侧栏对话**（带页面上下文的多轮对话）。
 *
 * 与 `AiSession`（一次性摘要）的区别：
 * - `AiSession` 只保存"一次任务的结果"，新任务覆盖旧任务
 * - `AiConversation` 保存**完整消息历史**，用户可追问
 *
 * 隐私：只在用户**首次发送消息**时抓取当前页正文；
 * 页面切换后正文标记为"已过期"，新对话重新抓取，避免串页。
 */
class AiConversation {

    /** 对话标题（当前页标题）。 */
    var title by mutableStateOf("")
        private set

    /** 对话正文来源（当前页 URL），用于检测页面切换。 */
    var sourceUrl by mutableStateOf("")
        private set

    /** 消息列表（按时间顺序，最后一条是用户最新输入）。 */
    var messages by mutableStateOf<List<ChatMessage>>(emptyList())
        private set

    /** 是否正在生成（输入框禁用、显示加载）。 */
    var generating by mutableStateOf(false)
        private set

    /** 最后一次错误（分类 + 可读提示）。 */
    var error by mutableStateOf<AiErrorKind?>(null)
        private set

    private var job: Job? = null
    private var pageTextCache: String? = null

    /** 开始/切换对话（新页面时清空历史）。 */
    fun start(url: String, title: String) {
        if (url != sourceUrl) {
            // 页面切换 → 历史作废，避免串页
            messages = emptyList()
            pageTextCache = null
        }
        sourceUrl = url
        this.title = title
        error = null
    }

    /** 发送用户消息。 */
    fun send(scope: CoroutineScope, userText: String, ai: AiService, cfg: AiConfig) {
        val text = userText.trim()
        if (text.isEmpty() || generating) return
        error = null

        // 记录用户消息
        messages = messages + ChatMessage(role = "user", content = text)
        generating = true

        val requestJob = scope.launch {
            // 首次消息时抓页面正文作为上下文（后续轮次复用）
            val context = pageTextCache.orEmpty()
            val turns = buildList {
                if (context.isNotBlank()) {
                    add(AiTurn("system", "以下是用户正在阅读的网页正文，请据此回答问题：\n$context"))
                }
                messages.forEach { m -> add(AiTurn(m.role, m.content)) }
            }
            val result = ai.chatTurns(turns, cfg)
            if (job === coroutineContext[Job]) {
                result.fold(
                    onSuccess = { reply ->
                        if (reply.isBlank()) {
                            error = AiErrorKind.NO_CONTENT
                        } else {
                            messages = messages + ChatMessage(role = "assistant", content = reply)
                        }
                    },
                    onFailure = { cause -> error = classifyAiError(cause) },
                )
                generating = false
            }
        }
        job = requestJob
    }

    /** 设置页面正文缓存（由外部在首次发送前调用）。 */
    fun setPageContext(text: String) {
        if (pageTextCache == null) pageTextCache = text
    }

    /** 清空对话（新页面/手动清空）。 */
    fun clear() {
        messages = emptyList()
        pageTextCache = null
        error = null
        generating = false
    }

    fun cancel() {
        job?.cancel()
        job = null
        generating = false
    }
}

/** 一条消息。 */
data class ChatMessage(val role: String, val content: String)
