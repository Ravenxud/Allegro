package com.ravenxud.allegro.ui.nav

/**
 * 转场效果数据化（Luna 借鉴，0.93.0）。
 *
 * 集中导航转场的呈现参数，页面不再各自写一份。第一轮只集中现有数值，不改行为。
 */
data class NavDisplayEffects(
    /** 推入/程序化转场时长（ANIMATION_RULES 全屏最长 320ms）。 */
    val commitMs: Int = 320,
    /** 取消/返回时长。 */
    val cancelMs: Int = 320,
    /** 背景后缩幅度（1 → 1-scaleDrop）。 */
    val backgroundScaleDrop: Float = 0.06f,
    /**
     * 背景压暗量。Luna 默认 0.5（50%）；Allegro 玻璃 UI 偏轻，取 0.25——
     * 推入二级页时背景明显后退、层次清楚，又不至于死黑。
     */
    val dimAmount: Float = 0.25f,
    /** 转场期间是否吞输入（默认否，保持可打断）。 */
    val blockInputDuringTransition: Boolean = false,
) {
    companion object {
        val Default = NavDisplayEffects()
    }
}
