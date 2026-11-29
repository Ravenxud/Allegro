package com.ravenxud.allegro.ui.theme

import androidx.compose.ui.unit.dp

/** 全应用间距令牌，禁止再写裸 dp。 */
object Spacing {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp

    /** 1.0.0-P0：所有页面的左右边距（HomeScreen 现用 16，作为统一基准）。 */
    val page = 16.dp

    /** 对话框内边距。 */
    val dialog = 24.dp
}

/** 图标尺寸令牌。 */
object IconSize {
    val row = 24.dp
    /** 1.21.4：顶栏/按钮内的小图标（原 TabSwitcher 的 20.dp）。 */
    val small = 20.dp
    val empty = 48.dp
    val handle = 36.dp
}
