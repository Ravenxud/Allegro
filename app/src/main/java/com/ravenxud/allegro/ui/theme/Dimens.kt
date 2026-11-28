package com.ravenxud.allegro.ui.theme

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 尺寸与字号令牌（对齐 Luna 观感）。
 *
 * 取自 Luna 真机截图的近似值（截图 705px 宽 ≈ 400dp，1dp ≈ 1.76px）：
 * 页面边距 12、分组间距 12、行高 60、圆形按钮 44、胶囊高 40。
 */
object Dimens {
    /** 页面左右边距。 */
    val PagePadding = 12.dp

    /** 分组卡片之间的间距。 */
    val GroupGap = 12.dp

    /** 设置类行的最小高度（Luna 约 60dp）。 */
    val RowHeight = 60.dp

    /** 圆形图标按钮直径。 */
    val CircleButton = 44.dp

    /** 胶囊按钮高度。 */
    val PillHeight = 40.dp

    /** 卡片内的行首缩进。 */
    val RowStart = 18.dp

    /** 卡片内的行尾缩进（让 chevron 贴边）。 */
    val RowEnd = 14.dp

    /** 图标标准尺寸。 */
    val Icon = 24.dp

    /** 间距令牌（四档起步）：4 / 8 / 12 / 16。 */
    val SpacingXS = 4.dp
    val SpacingS = 8.dp
    val SpacingM = 12.dp
    val SpacingL = 16.dp
    val SpacingXL = 20.dp

    /** 悬浮顶栏高度。 */
    val TopBar = 56.dp

    /** 触摸目标下限。 */
    val TouchMin = 48.dp
}

/** 字号档位（Luna 为 20 / 17 / 14 / 12 四档）。 */
object TypeScale {
    /** 页面标题。 */
    val Title = 20.sp

    /** 行主文案（设计系统 v1 命名；Row 为历史别名）。 */
    val Body = 16.sp

    /** @deprecated 用 [Body]。 */
    val Row = Body

    /** 行副文案 / 说明。 */
    val Secondary = 13.sp

    /** 网格标签、极小说明。 */
    val Caption = 12.sp

    // ---- 字重（1.10.0）----
    //
    // 原来全项目几乎不用 FontWeight（只有 3 处），所以四档字号看着"层级平"。
    // 现在把字重也纳入令牌：标题/行标题各加一档，正文保持 Normal。

    /** 页面标题：比正文重一档，锚定页面。 */
    val TitleWeight = androidx.compose.ui.text.font.FontWeight.SemiBold

    /** 行标题：Medium，与副文案拉开层级但不抢视线。 */
    val RowWeight = androidx.compose.ui.text.font.FontWeight.Medium

    /** 正文/副文案。 */
    val BodyWeight = androidx.compose.ui.text.font.FontWeight.Normal
}
