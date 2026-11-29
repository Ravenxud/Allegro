package com.ravenxud.allegro.data.model

/** App 主题模式：浅色 / 深色 / 跟随系统 / 按时间自动（1.22.0-P3）。 */
enum class ThemeMode {
    SYSTEM, LIGHT, DARK, AUTO;

    fun next(): ThemeMode = when (this) {
        SYSTEM -> LIGHT
        LIGHT -> DARK
        DARK -> AUTO
        AUTO -> SYSTEM
    }
}
