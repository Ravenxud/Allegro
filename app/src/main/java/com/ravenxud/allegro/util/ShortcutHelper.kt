package com.ravenxud.allegro.util

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.net.Uri

/**
 * 1.22.0-P3：**桌面快捷方式**。
 *
 * 用 ShortcutManager 创建 pinned shortcut，点击后通过 ACTION_VIEW 深链打开。
 * 不需要额外权限（Android 8.0+ 内建）。
 */
object ShortcutHelper {

    /**
     * 添加网页到桌面。
     *
     * @return true = 请求已发出（系统可能弹确认框）
     */
    fun addToHome(
        context: Context,
        url: String,
        title: String,
        iconRes: Int,
    ): Boolean {
        val manager = context.getSystemService(Context.SHORTCUT_SERVICE) as? ShortcutManager
            ?: return false
        if (!manager.isRequestPinShortcutSupported) return false

        val shortcutId = "web_${url.hashCode()}"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            setPackage(context.packageName)
        }
        val shortcut = ShortcutInfo.Builder(context, shortcutId)
            .setShortLabel(title.take(10).ifBlank { "网页" })
            .setLongLabel(title.take(30).ifBlank { url })
            .setIcon(Icon.createWithResource(context, iconRes))
            .setIntent(intent)
            .build()

        return runCatching { manager.requestPinShortcut(shortcut, null) }.getOrDefault(false)
    }
}
