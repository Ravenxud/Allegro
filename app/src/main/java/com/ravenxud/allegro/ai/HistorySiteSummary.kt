package com.ravenxud.allegro.ai

import com.ravenxud.allegro.data.entity.HistoryEntity
import java.net.URI
import java.util.Locale

/** 限定发送范围。历史表按网址去重，计数代表记录条数。 */
internal const val AI_HISTORY_LIMIT = 100

internal fun historySiteSummary(entries: List<HistoryEntity>): String = entries
    .asSequence()
    .filterNot { it.deleted }
    .take(AI_HISTORY_LIMIT)
    .mapNotNull { entry ->
        runCatching { URI(entry.url) }.getOrNull()
            ?.takeIf { it.scheme.equals("http", true) || it.scheme.equals("https", true) }
            ?.host?.lowercase(Locale.ROOT)?.trimEnd('.')?.takeIf { it.isNotBlank() }
    }
    .groupingBy { it }
    .eachCount()
    .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
    .joinToString("\n") { (host, count) -> "$host\t$count" }
