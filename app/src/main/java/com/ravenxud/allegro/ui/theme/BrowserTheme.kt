package com.ravenxud.allegro.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.ravenxud.allegro.data.model.ThemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/**
 * 1.21.8-P1-7：**应用实际深浅色**（CompositionLocal）。
 *
 * `isSystemInDarkTheme()` 只看系统；而 BrowserTheme 支持应用内强制 LIGHT/DARK/SYSTEM。
 * 玻璃预设（AllegroGlass.chrome/card/sheet/dock）必须读**这个**，
 * 否则"系统亮 + 应用强制暗"会错误用白 tint（用户截图里的深色模式异常）。
 */
val LocalAppDark = androidx.compose.runtime.staticCompositionLocalOf { false }

/** 把 [ThemeMode] 解析成实际深浅色。 */
@Composable
fun ThemeMode.resolveDark(): Boolean = when (this) {
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    // 1.22.0-P3：按时间自动（19:00–07:00 视为夜间）
    ThemeMode.AUTO -> {
        val hour = java.time.LocalTime.now().hour
        hour >= 19 || hour < 7
    }
}

/**
 * 全局主题：MIUIX 配色 + 状态栏图标 + 窗口底色。
 * 窗口底色跟随主题，避免切换瞬间闪白。
 */
@Composable
fun BrowserTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = mode.resolveDark()
    androidx.compose.runtime.CompositionLocalProvider(
        LocalAppDark provides dark,
    ) {
        MiuixTheme(
            colors = if (dark) darkColorScheme() else lightColorScheme(),
        ) {
        val view = LocalView.current
        val background = MiuixTheme.colorScheme.background
        SideEffect {
            view.setBackgroundColor(background.toArgb())
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
            content()
        }
    }
}
