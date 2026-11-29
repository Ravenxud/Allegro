package com.ravenxud.allegro.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

/**
 * 1.22.0-P1：截图保存 / 分享 / 复制。
 *
 * minSdk 33 → 往 MediaStore 插入自己的图**不需要任何权限**。
 */
object ScreenshotSaver {

    /** 保存到相册（Pictures/Allegro）。 */
    fun saveToGallery(context: Context, bitmap: Bitmap): Boolean = runCatching {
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
            ?: return false
        resolver.openOutputStream(uri)?.use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        } ?: return false
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        true
    }.getOrDefault(false)

    /** 分享（走 FileProvider）。 */
    fun share(context: Context, bitmap: Bitmap): Boolean = runCatching {
        val uri = cacheUri(context, bitmap) ?: return false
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
    }.getOrDefault(false)

    /** 复制到剪贴板。 */
    fun copy(context: Context, bitmap: Bitmap): Boolean = runCatching {
        val uri = cacheUri(context, bitmap) ?: return false
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newUri(context.contentResolver, "screenshot", uri))
        true
    }.getOrDefault(false)

    private fun cacheUri(context: Context, bitmap: Bitmap): Uri? = runCatching {
        val dir = File(context.cacheDir, "screenshots").apply { mkdirs() }
        val file = File(dir, "shot_${System.currentTimeMillis()}.png")
        file.outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull()

    /**
     * 判断截图是否"空白"（全白/全同色 → 说明页面还没画出来）。
     *
     * 稀疏采样（每 7 像素取一点），不遍历 260 万像素。
     */
    fun isBlank(bitmap: Bitmap): Boolean = runCatching {
        val first = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
        var same = 0
        var total = 0
        val step = 7
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                if (bitmap.getPixel(x, y) == first) same++
                total++
                x += step
            }
            y += step
        }
        total > 0 && same > total * 0.98
    }.getOrDefault(false)
}
