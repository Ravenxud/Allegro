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
        /**
         * 1.28.0 性能：**内存上限改成按字节算**，不再按张数。
         *
         * 原来按 48 张计数，但一张 480 宽预览在内存里约
         * `480 × 1067 × 4B ≈ 2MB`（注释里的"100KB"是**磁盘 WebP** 大小，不是内存），
         * 48 张峰值接近 **98MB** —— 频繁 GC 会直接拖慢跟手度。
         *
         * 现在按字节计量，硬上限 48MB；且预览统一转 RGB_565（单张约 1MB），
         * 实际仍能缓存 ~48 张，但**内存有硬上限**，不会随分辨率膨胀。
         */
        const val MAX_BYTES = 48 * 1024 * 1024

        /** 兼容旧口径（仅日志/统计用）。 */
        const val MAX_PREVIEW = 48
        private const val MAX_DISK = 30
        private const val DISK_QUALITY = 80
    }

    private val appContext = context.applicationContext
    private val dir by lazy { File(appContext.filesDir, "previews").apply { mkdirs() } }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 内存淘汰回调：参数是被淘汰的 tabId。在主线程调用（与 put 同线程）。 */
    var onEvicted: ((String) -> Unit)? = null

    private val cache = object : LruCache<String, Bitmap>(MAX_BYTES) {
        // 1.28.0：按真实字节数计量
        override fun sizeOf(key: String, value: Bitmap): Int =
            runCatching { value.allocationByteCount }.getOrDefault(1)

        override fun entryRemoved(evicted: Boolean, key: String, oldValue: Bitmap, newValue: Bitmap?) {
            // 仅"真正被淘汰"才通知；put 替换同 key（evicted=false）时 UI 会拿到新图，不用清
            if (evicted) onEvicted?.invoke(key)
        }
    }

    /** 写入内存；persist=true 时异步落盘（隐身标签传 false）。 */
    fun put(tabId: String, bitmap: Bitmap, persist: Boolean = true): Bitmap {
        // 1.28.0：内存里统一转 RGB_565（卡片缩略图无透明需求，内存减半）。
        // 返回实际存入的对象——调用方要把它写回 TabState，
        // 否则原 ARGB 图仍被 state 持有，减半就白做了。
        val stored = toMemoryBitmap(bitmap)
        cache.put(tabId, stored)
        if (persist) {
            ioScope.launch {
                runCatching {
                    writeDisk(tabId, bitmap)
                    trimDisk()
                }
            }
        }
        return stored
    }

    /**
     * 1.28.1：对外暴露的转换（供"多个 tab 共用一张图"的场景先转一次）。
     *
     * 不暴露的话，调用方只能在循环里对每个 tab 调 put，而 put 内部会各转一份，
     * 造成 N 份副本——比不转更费内存。
     */
    fun toMemoryBitmapPublic(src: Bitmap): Bitmap = toMemoryBitmap(src)

    /** 1.28.0：转成内存友好的 565（已是 565 或转换失败则原样返回）。 */
    private fun toMemoryBitmap(src: Bitmap): Bitmap {
        if (src.config == Bitmap.Config.RGB_565) return src
        return runCatching { src.copy(Bitmap.Config.RGB_565, false) }.getOrNull() ?: src
    }

    fun get(tabId: String): Bitmap? = cache.get(tabId)

    /** 磁盘回填；命中则同时写入内存。IO 调度，主线程可直接从协程调用。 */
    suspend fun loadFromDisk(tabId: String): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val f = File(dir, "$tabId.webp")
            if (!f.exists()) return@withContext null
            BitmapFactory.decodeFile(f.absolutePath)?.let { decoded ->
                // 1.28.1：磁盘 WebP 解出来是 ARGB_8888（2MB/张），
                // 进内存前同样转 565（1MB/张），并**返回转换后的对象**，
                // 否则调用方会把 ARGB 原图写回 TabState，减半白做。
                val bmp = toMemoryBitmap(decoded)
                cache.put(tabId, bmp)
                // 更新 mtime，让 trimDisk 的"最旧"判断接近真实使用顺序
                f.setLastModified(System.currentTimeMillis())
                bmp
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
