package com.ravenxud.allegro.browser

import android.graphics.RectF

/** 3.1：页面文本选区（供划词工具条定位）。 */
data class TextSelection(
    val text: String,
    val rect: RectF,
)
