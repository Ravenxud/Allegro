package com.ravenxud.allegro.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.ravenxud.allegro.R
import com.ravenxud.allegro.ai.AI_HISTORY_LIMIT
import com.ravenxud.allegro.ui.design.PillButton
import com.ravenxud.allegro.ui.theme.Spacing
import com.ravenxud.allegro.ui.theme.TypeScale
import kotlinx.coroutines.CancellationException
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal class AiSummaryRequest(
    val source: String,
    val historyEndpoint: String? = null,
    val generate: suspend () -> Result<String>,
)

@Composable
internal fun AiSummarySheet(
    request: AiSummaryRequest?,
    onDismiss: () -> Unit,
    onCopy: (String) -> Unit,
) {
    val defaultTitle = stringResource(R.string.ai_summary_title)
    val historyTitle = stringResource(R.string.ai_history_summary)
    val empty = stringResource(R.string.ai_err_no_content)
    val emptyHistory = stringResource(R.string.ai_history_empty)
    val failure = stringResource(R.string.ai_summary_request_failed)
    var displayedRequest by remember { mutableStateOf<AiSummaryRequest?>(null) }
    var attempt by remember(request) { mutableIntStateOf(if (request?.historyEndpoint == null) 1 else 0) }
    var result by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(request, attempt) {
        if (request == null) return@LaunchedEffect
        displayedRequest = request
        result = null
        error = null
        if (attempt == 0) return@LaunchedEffect
        try {
            request.generate().fold(
                onSuccess = { text ->
                    if (text.isBlank()) error = if (request.historyEndpoint == null) empty else emptyHistory
                    else result = text
                },
                onFailure = { cause ->
                    if (cause is CancellationException) throw cause
                    error = failure
                },
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = failure
        }
    }

    BackHandler(enabled = request != null, onBack = onDismiss)
    val shown = request ?: displayedRequest
    val sameRequest = shown === displayedRequest
    MiuixSheet(
        visible = request != null,
        onDismiss = onDismiss,
        title = if (shown?.historyEndpoint != null) historyTitle else defaultTitle,
        showClose = true,
        solid = true,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.page, vertical = Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            shown?.source?.takeIf { it.isNotBlank() }?.let {
                Text(it, fontSize = TypeScale.Secondary, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            }
            val completed = result.takeIf { sameRequest }
            val problem = error.takeIf { sameRequest }
            when {
                attempt == 0 && shown?.historyEndpoint != null -> {
                    Text(
                        stringResource(R.string.ai_history_disclosure, AI_HISTORY_LIMIT, shown.historyEndpoint),
                        fontSize = TypeScale.Body,
                    )
                    PillButton(stringResource(R.string.ai_history_generate), primary = true, onClick = { attempt++ })
                }
                completed != null -> {
                    SelectionContainer {
                        Text(completed, fontSize = TypeScale.Body, lineHeight = TypeScale.Body * 1.5f)
                    }
                    PillButton(stringResource(R.string.ai_copy), primary = false, onClick = { onCopy(completed) })
                }
                problem != null -> {
                    Text(problem, fontSize = TypeScale.Body, color = MiuixTheme.colorScheme.error)
                    PillButton(stringResource(R.string.ai_retry), primary = false, onClick = { attempt++ })
                }
                else -> Text(
                    stringResource(R.string.ai_generating),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    fontSize = TypeScale.Body,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}
