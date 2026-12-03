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
    // 1.0.0-P0：间距令牌已统一到 Tokens.kt 的 Spacing（4/8/12/16/24/32）。
    // Dimens 对象只保留布局令牌（PagePadding / TopBar 等）；TypeScale 也在本文件。

    /**
     * 页面左右边距（12dp）。
     *
     * 1.21.2 自查：与 Tokens.kt 新增的 `Spacing.page = 16.dp` 语义重复。
     * 本值（12dp）是**实际使用中的值**（Settings/About/NavPilot 等 10+ 处引用），
     * 而 Spacing.page = 16 是计划中的统一目标（HomeScreen 现用 16）。
     * 两者并存是为了后续 P1 阶段把页面边距统一到 16 时做映射，不要现在删。
     */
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

    // 1.0.0-P0：图标尺寸统一到 Tokens.kt 的 IconSize（row=24）。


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

    /** 1.0.0-P0：卡片外侧悬浮标签名（极小）。 */
    val Micro = 11.sp

    /** 1.0.0-P0：折叠后顶栏标题（介于 Title 20 与 Body 16 之间）。 */
    val Collapsed = 17.sp

    /** 1.0.0-P0：地址栏输入文字。 */
    val Field = 14.sp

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
