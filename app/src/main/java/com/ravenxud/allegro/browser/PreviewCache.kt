package com.ravenxud.allegro.browser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 标签缩略图的两级缓存（0.85.3：内存 LRU + 磁盘持久化）。
 *
 * - 内存：[MAX_PREVIEW] 张，超出淘汰最久未用的；淘汰经 [onEvicted] 通知 UI 清引用
 *   （修 P1-1：否则 TabState 一直强引用位图，上限形同虚设）
 * - 磁盘：`filesDir/previews/<tabId>.webp`（有损 WebP，360 宽单张约 20–50KB），
 *   最多 [MAX_DISK] 个文件，超出删最旧。重启后 `loadFromDisk` 回填，不再全空
 * - **隐身标签不持久化**（persist=false），只留内存
 *
 * 位图是用户浏览内容，只写应用私有目录，不上传、不进相册。
 */
class PreviewCache(context: Context) {

    companion object {
        /**
         * 1.20.0：**上限 8 → 48**。
         *
         * 原来 8 张：标签超过 8 个，或来回切页面时，最早的预览会被 LRU 淘汰，
         * `onEvicted` 还会清掉 TabState 里的引用 → **卡片变成空白**（用户反馈的现象）。
         * 48 张足够覆盖正常使用（480 宽 WebP 约 100KB，48 张约 5MB）。
         */
        const val MAX_PREVIEW = 48
        private const val MAX_DISK = 30
        private const val DISK_QUALITY = 80
    }

    private val appContext = context.applicationContext
    private val dir by lazy { File(appContext.filesDir, "previews").apply { mkdirs() } }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 内存淘汰回调：参数是被淘汰的 tabId。在主线程调用（与 put 同线程）。 */
    var onEvicted: ((String) -> Unit)? = null

    private val cache = object : LruCache<String, Bitmap>(MAX_PREVIEW) {
        override fun sizeOf(key: String, value: Bitmap): Int = 1

        override fun entryRemoved(evicted: Boolean, key: String, oldValue: Bitmap, newValue: Bitmap?) {
            // 仅"真正被淘汰"才通知；put 替换同 key（evicted=false）时 UI 会拿到新图，不用清
            if (evicted) onEvicted?.invoke(key)
        }
    }

    /** 写入内存；persist=true 时异步落盘（隐身标签传 false）。 */
    fun put(tabId: String, bitmap: Bitmap, persist: Boolean = true) {
        cache.put(tabId, bitmap)
        if (persist) {
            ioScope.launch {
                runCatching {
                    writeDisk(tabId, bitmap)
                    trimDisk()
                }
            }
        }
    }

    fun get(tabId: String): Bitmap? = cache.get(tabId)

    /** 磁盘回填；命中则同时写入内存。IO 调度，主线程可直接从协程调用。 */
    suspend fun loadFromDisk(tabId: String): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val f = File(dir, "$tabId.webp")
            if (!f.exists()) return@withContext null
            BitmapFactory.decodeFile(f.absolutePath)?.also { bmp ->
                cache.put(tabId, bmp)
                // 更新 mtime，让 trimDisk 的"最旧"判断接近真实使用顺序
                f.setLastModified(System.currentTimeMillis())
            }
        }.getOrNull()
    }

    fun remove(tabId: String) {
        cache.remove(tabId)
        ioScope.launch { runCatching { File(dir, "$tabId.webp").delete() } }
    }

    fun clear() {
        cache.evictAll()
        ioScope.launch { runCatching { dir.listFiles()?.forEach { it.delete() } } }
    }

    fun size(): Int = cache.size()

    private fun writeDisk(tabId: String, bitmap: Bitmap) {
        File(dir, "$tabId.webp").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, DISK_QUALITY, it)
        }
    }

    /** 磁盘只留最新 [MAX_DISK] 个，超出删最旧。 */
    private fun trimDisk() {
        val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        files.drop(MAX_DISK).forEach { runCatching { it.delete() } }
    }
}
