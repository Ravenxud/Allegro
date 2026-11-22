package com.ravenxud.allegro.util

import android.content.Context
import java.io.File
import java.util.ArrayDeque
import java.util.Locale

/**
 * 轻量诊断日志：把导航类事件写到 `filesDir/diag.log`，最多保留 [MAX_BYTES]。
 *
 * 为什么要有它：真机上"页面莫名其妙回到新标签页"这类问题，只看代码猜不准，
 * 但让用户跑 adb 也不现实。写文件 + 设置里一键分享，能把现象变成可分析的记录。
 *
 * 只记事件名、URL、错误码，不记页面内容、不记账号信息。
 *
 * 0.84.1 起写入是异步的：日志调用点大多在主线程的 UI / WebView 回调上，
 * 同步 appendText 属于主线程 IO（阶段 1 的优化目标之一）。
 * [log] 只把行放进队列，由一个守护线程统一落盘；
 * 崩溃路径必须用 [logSync] —— 进程马上要死，异步队列来不及落盘。
 */
object DiagLog {

    private const val MAX_BYTES = 256 * 1024L
    private const val FILE_NAME = "diag.log"
    // 0.85.2 修 P0：SimpleDateFormat 非线程安全，log() 在锁外 format，多线程并发会错乱甚至抛异常。
    // 换 java.time.DateTimeFormatter（不可变、线程安全，minSdk 33 可用）。
    private val formatter = java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm:ss.SSS", Locale.US)
    private var file: File? = null

    /**
     * 保护 [queue] 与文件写入；单锁保证"队列顺序 = 文件顺序"。
     * 用 java.lang.Object 而不是 Any：worker 线程要在它上面 wait/notifyAll，
     * kotlin.Any 不暴露这两个方法。
     */
    @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
    private val lock = java.lang.Object()
    private val queue = ArrayDeque<String>()
    private var worker: Thread? = null

    fun init(context: Context) {
        if (file == null) file = File(context.applicationContext.filesDir, FILE_NAME)
    }

    /** 排队写入：主线程可安全调用，不做任何 IO。 */
    fun log(event: String, detail: String = "") {
        val line = format(event, detail)
        synchronized(lock) {
            queue.addLast(line)
            ensureWorkerLocked()
            lock.notifyAll()
        }
    }

    /**
     * 同步写入：**只给崩溃兜底用**。
     * 崩溃时进程马上要死，这一行是最宝贵的线索，必须尽最大努力落盘。
     * 策略：先单独、直接 append 崩溃行（不经过队列、不做轮转），保证它一定进文件；
     * 之后再尽力补写积压行。即使补写失败，崩溃行也已保住。
     */
    fun logSync(event: String, detail: String = "") {
        val line = format(event, detail)
        // 1) 直接写崩溃行，绕过一切队列与锁，确保落盘
        runCatching {
            file?.appendText(line)
        }
        // 2) 尽力补积压（顺序可能略乱，但崩溃行已在）
        runCatching {
            synchronized(lock) { writeLocked(drainQueueLocked()) }
        }
    }

    /** 先落盘再读：导出/预览拿到的才是全量。 */
    fun read(): String = synchronized(lock) {
        writeLocked(drainQueueLocked())
        runCatching { file?.takeIf { it.exists() }?.readText().orEmpty() }.getOrDefault("")
    }

    fun currentFile(): File? {
        // 导出走的是文件本身，必须先把队列落盘，否则用户看到的是半份日志
        flush()
        return file?.takeIf { it.exists() }
    }

    /** 清空日志（导出后或排障前使用）。积压未写的行一并丢弃。 */
    fun clear() {
        synchronized(lock) {
            queue.clear()
            runCatching { file?.writeText("") }
        }
    }

    /** 把队列里的行全部落盘。 */
    fun flush() {
        synchronized(lock) { writeLocked(drainQueueLocked()) }
    }

    // ------------------------------------------------------------ 内部

    private fun format(event: String, detail: String): String =
        "${formatter.format(java.time.LocalDateTime.now())} [$event] $detail\n"

    private fun drainQueueLocked(): List<String> {
        if (queue.isEmpty()) return emptyList()
        val lines = queue.toList()
        queue.clear()
        return lines
    }

    /** 懒启动一个常驻守护线程；空闲时 wait() 阻塞，不占 CPU。 */
    private fun ensureWorkerLocked() {
        if (worker != null) return
        worker = Thread({
            while (true) {
                synchronized(lock) {
                    while (queue.isEmpty()) lock.wait()
                    writeLocked(drainQueueLocked())
                }
            }
        }, "diag-log").apply {
            isDaemon = true
            start()
        }
    }

    /** 必须在持有 [lock] 时调用；写入与轮转的逻辑与旧版一致。 */
    private fun writeLocked(lines: List<String>) {
        val target = file ?: return
        if (lines.isEmpty()) return
        runCatching {
            target.appendText(lines.joinToString(separator = ""))
            if (target.length() > MAX_BYTES) {
                // 简单轮转：保留后半段，避免无限增长
                val keep = target.readText().takeLast((MAX_BYTES / 2).toInt())
                target.writeText(keep)
            }
        }
    }
}
