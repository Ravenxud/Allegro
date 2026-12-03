package com.ravenxud.allegro.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 1.22.0-P1：截图保存 / 分享 / 复制。
 *
 * 1.22.0 修 S1：全部挪到 IO 线程——PNG 压缩（全屏 ARGB_8888 quality=100）
 * 在弱机可达数百 ms～1s，不能放在 Compose 点击回调里同步跑。
 *
 * minSdk 33 → 往 MediaStore 插入自己的图**不需要任何权限**。
 */
object ScreenshotSaver {

    /** 保存到相册（Pictures/Allegro）。 */
    suspend fun saveToGallery(context: Context, bitmap: Bitmap): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val name = "Allegro_${System.currentTimeMillis()}.png"
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/Allegro",
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                if (uri == null) {
                    false
                } else {
                    val stream = resolver.openOutputStream(uri)
                    if (stream == null) {
                        // 修 S1 附带：insert 成功但流打不开 → 删掉孤儿行，别留 IS_PENDING=1
                        runCatching { resolver.delete(uri, null, null) }
                        false
                    } else {
                        stream.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        values.clear()
                        values.put(MediaStore.Images.Media.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                        true
                    }
                }
            } catch (t: Throwable) {
                false
            }
        }

    /** 分享（走 FileProvider）。 */
    suspend fun share(context: Context, bitmap: Bitmap): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val uri = cacheUri(context, bitmap) ?: return@withContext false
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = ClipData.newRawUri("screenshot", uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(intent, "分享截图")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                true
            } catch (t: Throwable) {
                false
            }
        }

    /** 复制到剪贴板。 */
    suspend fun copy(context: Context, bitmap: Bitmap): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val uri = cacheUri(context, bitmap) ?: return@withContext false
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newUri(context.contentResolver, "screenshot", uri))
                true
            } catch (t: Throwable) {
                false
            }
        }

    private fun cacheUri(context: Context, bitmap: Bitmap): Uri? = try {
        val dir = File(context.cacheDir, "screenshots").apply { mkdirs() }
        val file = File(dir, "shot_${System.currentTimeMillis()}.png")
        file.outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    } catch (t: Throwable) {
        null
    }

    /**
     * 1.22.0 修 S2：判断截图是否"空白"（全白/全透明 → 页面还没画出来）。
     *
     * 改进：
     *   - 用 `getPixels` 一次取回整行再判断，不是逐点 JNI（原实现约 5 万次调用）
     *   - 阈值 98% → **99.5%**，避免纯色正文页被误判
     *   - 只判"全白/全透明"，不再把"单色图片页"当失败
     */
    fun isBlank(bitmap: Bitmap): Boolean = try {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) {
            true
        } else {
            val rowStep = (h / 40).coerceAtLeast(1)
            val xStep = (w / 80).coerceAtLeast(1)
            val row = IntArray(w)
            var white = 0
            var total = 0
            var y = 0
            while (y < h) {
                bitmap.getPixels(row, 0, w, 0, y, w, 1)
                var x = 0
                while (x < w) {
                    val c = row[x]
                    val a = (c ushr 24) and 0xFF
                    val r = (c ushr 16) and 0xFF
                    val g = (c ushr 8) and 0xFF
                    val b = c and 0xFF
                    if (a < 16 || (r > 250 && g > 250 && b > 250)) white++
                    total++
                    x += xStep
                }
                y += rowStep
            }
            total > 0 && white > total * 0.995
        }
    } catch (t: Throwable) {
        false
    }
}
