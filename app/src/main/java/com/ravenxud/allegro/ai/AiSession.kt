package com.ravenxud.allegro.ai

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** AI 场景。 */
enum class AiKind { SUMMARY, TRANSLATE, ANSWER }

/** AI 错误分类（决定 UI 给出什么出路）。 */
enum class AiErrorKind {
    NOT_CONFIGURED,   // 没配 Key
    NO_CONTENT,       // 抽不到正文
    AUTH,             // 401/403
    NETWORK,          // 超时/解析失败
    SERVER,           // 5xx/429
    UNKNOWN,
}

/** AI 结果状态。 */
sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Content(val text: String) : AiUiState
    data class Error(val kind: AiErrorKind, val detail: String?) : AiUiState
}

/**
 * 1.22.0-P2：**AI 会话状态**（跨页面共享）。
 *
 * 为什么不能放 NavHost：`ReaderScreen` 在根级 `return` 掉整个浏览器 UI，
 * 阅读页的 AI 状态必须活在路由之外。放 ServiceLocator 还能扛 Activity 重建。
 */
class AiSession {

    var kind by mutableStateOf(AiKind.SUMMARY)
        private set
    var title by mutableStateOf("")
        private set
    var modelLabel by mutableStateOf("")
        private set
    var truncated by mutableStateOf(false)
        private set
    var state by mutableStateOf<AiUiState>(AiUiState.Idle)
        private set

    private var job: Job? = null

    fun launch(
        scope: CoroutineScope,
        kind: AiKind,
        pageTitle: String,
        model: String,
        maxChars: Int,
        body: suspend () -> Result<String>,
    ) {
        job?.cancel()
        this.kind = kind
        this.title = pageTitle
        this.modelLabel = model
        this.truncated = false
        state = AiUiState.Loading
        val myJob = scope.launch {
            val result = body().fold(
                onSuccess = { text ->
                    if (text.isBlank()) {
                        AiUiState.Error(AiErrorKind.NO_CONTENT, null)
                    } else {
                        AiUiState.Content(text)
                    }
                },
                onFailure = { AiUiState.Error(classify(it), it.message?.take(200)) },
            )
            // 1.22.0：**竞态保护**——旧请求（如 OkHttp 阻塞中）可能在 cancel 后仍返回，
            // 只有当前 job 才能写 state，否则会覆盖新请求的结果。
            if (job === coroutineContext[kotlinx.coroutines.Job]) {
                state = result
            }
        }
        job = myJob
    }

    fun markTruncated(value: Boolean) {
        truncated = value
    }

    fun cancel() {
        job?.cancel()
        job = null
        state = AiUiState.Idle
    }

    private fun classify(e: Throwable): AiErrorKind = classifyAiError(e)
}

/**
 * 1.32.1：把异常折成用户能据此行动的分类。
 *
 * 原来只有二级页在用；摘要改底部弹窗后也要用同一套，
 * 否则「Key 无效」和「网络抖一下」都显示同一句"请稍后重试"。
 */
fun classifyAiError(e: Throwable): AiErrorKind {
    val msg = e.message.orEmpty()
    return when {
        msg.contains("AI 未配置") -> AiErrorKind.NOT_CONFIGURED
        msg.startsWith("HTTP 401") || msg.startsWith("HTTP 403") -> AiErrorKind.AUTH
        msg.startsWith("HTTP 429") || msg.startsWith("HTTP 5") -> AiErrorKind.SERVER
        msg.startsWith("HTTP 404") -> AiErrorKind.AUTH
        e is java.net.UnknownHostException -> AiErrorKind.NETWORK
        e is java.net.SocketTimeoutException -> AiErrorKind.NETWORK
        e is java.io.IOException -> AiErrorKind.NETWORK
        else -> AiErrorKind.UNKNOWN
    }
}
