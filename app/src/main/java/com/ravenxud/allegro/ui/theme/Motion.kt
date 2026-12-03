package com.ravenxud.allegro.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing as ComposeEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * 全站唯一动效来源（U1）。
 *
 * 规矩：`app/src/main` 里除本文件外，**不允许再出现 `tween(`**。
 * 需要动效就调这里的工厂方法，不要在调用点拼参数。
 *
 * 时长档位说明：现有界面里的历史取值是 120/140/150/160/180/200/220/250/260/320 十种，
 * 这里收敛成 7 档（Instant120/Quick160/Standard200/Compact240/Emphasized260/Screen280/Long320）；个别位置最多有 ±20ms 的微调（肉眼不可辨），换取"参数只有一处"。
 * 若以后觉得某处手感变了，**给那一处加具名令牌**，不要退回去写裸数字。
 */
object Motion {

    /** 时长（毫秒）。 */
    object Duration {
        /** 按下反馈、图标高亮。 */
        const val Instant = 120

        /** 小面积进出：淡出、指示器。 */
        const val Quick = 160

        /** 标准进出：面板、菜单、颜色过渡。 */
        const val Standard = 200

        /** 较大位移：整页滑入、sheet 进出。 */
        const val Emphasized = 260

        /** 1.0.0-P0：页面内容入场（ScreenScaffold 内容渐显）。 */
        const val Screen = 280

        /** 全屏级转场：导航级切换（首页卡片入场）。 */
        const val Long = 320

        // 注：Compact(240) 在 Standard(200) 与 Emphasized(260) 之间，数值上不是递增顺序——
        // 为保持历史观感不变而保留近值（审计建议：不要在本次为"好看"合并数值）。
        /** 1.0.0-P0：折叠/展开、紧凑过渡（SettingsHeader 折叠头部等）。 */
        const val Compact = 240
    }

    /** 缓动曲线。 */
    object Easing {
        /** 与 Compose 的 FastOutSlowInEasing 完全一致（0.4,0,0.2,1），保证历史观感不变。 */
        val Standard: ComposeEasing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

        /** 进场：先快后慢。 */
        val Decelerate: ComposeEasing = CubicBezierEasing(0f, 0f, 0.58f, 1f)

        /** 出场：先慢后快。 */
        val Accelerate: ComposeEasing = CubicBezierEasing(0.42f, 0f, 1f, 1f)

        /** 带轻微过冲，用于落位/收起。 */
        val Overshoot: ComposeEasing = CubicBezierEasing(0.64f, 1.56f, 0.34f, 1f)
    }

    /**
     * Luna 标签页弹簧（取自其 tab switcher 常量：spring(0.9, 320) / spring(1.0, 520)）。
     * Cards 用于卡片进场与落位，Snap 用于关闭/吸附这类"要更利落"的动作。
     */
    object Tabs {
        val Cards: FiniteAnimationSpec<Float> =
            spring(dampingRatio = 0.9f, stiffness = 320f)
        val Snap: FiniteAnimationSpec<Float> =
            spring(dampingRatio = 1f, stiffness = 520f)
    }

    /** 列表增删移位的弹簧（Luna 的 Cards 曲线）。 */
    object Lists {
        val Placement: FiniteAnimationSpec<Float> =
            spring(dampingRatio = 0.9f, stiffness = 320f)

        /** 增删淡入淡出时长。 */
        const val FADE_MS = 180
    }

    /** 按压反馈强度（0.96 缩小 + 0.9 透明）。 */
    object Press {
        const val SCALE = 0.96f
        const val ALPHA = 0.9f
        const val DURATION = Duration.Instant
    }

    /**
     * 系统是否关闭了动画（开发者选项 / 无障碍「移除动画」）。
     * 为 true 时所有位移类动效压到 Instant，只保留透明度变化。
     */
    fun reduceMotion(context: android.content.Context): Boolean =
        appReduceMotion(context) || systemReduceMotion(context) || isLowRam(context)

    /** 低端机：位移类动效同样压到 Instant（原计划里的「低端机降级」）。 */
    private fun isLowRam(context: android.content.Context): Boolean = runCatching {
        (context.getSystemService(android.content.Context.ACTIVITY_SERVICE)
            as android.app.ActivityManager).isLowRamDevice
    }.getOrDefault(false)

    /** 应用内开关（设置页「减少动画」）。 */
    private fun appReduceMotion(context: android.content.Context): Boolean = runCatching {
        context.getSharedPreferences("simple_browser_settings", android.content.Context.MODE_PRIVATE)
            .getBoolean("reduce_motion", false)
    }.getOrDefault(false)

    private fun systemReduceMotion(context: android.content.Context): Boolean = runCatching {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }.getOrDefault(false)

    /** 跟手类场景用弹簧（可打断）。 */
    object Springs {
        val Snappy: FiniteAnimationSpec<Float> = spring(dampingRatio = 0.85f, stiffness = 380f)
        val Gentle: FiniteAnimationSpec<Float> = spring(dampingRatio = 1f, stiffness = 260f)
        val Bouncy: FiniteAnimationSpec<Float> = spring(dampingRatio = 0.7f, stiffness = 420f)
    }

    /** 预测性返回的插值参数（替代散落的 0.06f / 0.25f / 28dp）。 */
    object PredictiveBack {
        const val SCALE_DROP = 0.06f
        const val ALPHA_DROP = 0.25f
        const val CORNER_RADIUS_DP = 28
    }

    // ---------------------------------------------------------------- 工厂

    /** 通用补间。 */
    fun <T> spec(
        durationMs: Int = Duration.Standard,
        easing: ComposeEasing = Easing.Standard,
    ): FiniteAnimationSpec<T> = tween(durationMillis = durationMs, easing = easing)

    /** 进场（淡入）。 */
    fun <T> enter(durationMs: Int = Duration.Standard): FiniteAnimationSpec<T> =
        tween(durationMillis = durationMs, easing = Easing.Standard)

    /** 出场（淡出），默认比进场快一档。 */
    fun <T> exit(durationMs: Int = Duration.Instant): FiniteAnimationSpec<T> =
        tween(durationMillis = durationMs, easing = Easing.Standard)

    /** 位移/滑动。 */
    fun <T> slide(durationMs: Int = Duration.Standard): FiniteAnimationSpec<T> =
        tween(durationMillis = durationMs, easing = Easing.Standard)

    /** 颜色过渡。 */
    fun <T> color(durationMs: Int = Duration.Instant): FiniteAnimationSpec<T> =
        tween(durationMillis = durationMs, easing = Easing.Standard)

    /**
     * 全局交互动画反馈令牌（A2）。
     * 所有交互必须复用这些令牌，禁止在业务组件中散落裸数字或新增裸 `tween(`。
     * ReduceMotion/LowRam 降级由调用端根据 Need 指定，此处仅定义 Normal 版本。
     */
    object Feedback {
        val Press: FiniteAnimationSpec<Float> = spec(Duration.Instant)
        val Focus: FiniteAnimationSpec<Float> = spec(Duration.Standard)
        val Toggle: FiniteAnimationSpec<Float> = spec(Duration.Standard)
        val Select: FiniteAnimationSpec<Float> = spec(Duration.Standard)
        val LongPress: FiniteAnimationSpec<Float> = spec(Duration.Quick)
        val DragLift: FiniteAnimationSpec<Float> = spec(Duration.Standard)
        val DragDrop: FiniteAnimationSpec<Float> = spec(Duration.Standard)
        val Reveal: FiniteAnimationSpec<Float> = spec(Duration.Standard)
        val Dismiss: FiniteAnimationSpec<Float> = spec(Duration.Instant)
        val PageEnter: FiniteAnimationSpec<Float> = spec(Duration.Screen)
        val PageExit: FiniteAnimationSpec<Float> = spec(Duration.Standard)
        val SheetEnter: FiniteAnimationSpec<Float> = spec(Duration.Standard)
        val SheetExit: FiniteAnimationSpec<Float> = spec(Duration.Standard)
        val ValueChange: FiniteAnimationSpec<Float> = spec(Duration.Instant)
        val Success: FiniteAnimationSpec<Float> = spec(Duration.Standard)
        val Error: FiniteAnimationSpec<Float> = spec(Duration.Standard)
        val Disabled: FiniteAnimationSpec<Float> = spec(Duration.Instant)
        val Loading: FiniteAnimationSpec<Float> = spec(Duration.Instant)
        val PulseHint: FiniteAnimationSpec<Float> = spec(Duration.Standard)
    }

}

// ============================================================ 0.93.0：Luna 动画借鉴

/**
 * 阻尼振荡解析解 easing（参考 Luna qr9）。
 *
 * 把**阻尼弹簧的解析解**写成 easing：普通 tween 也有弹簧的物理收尾感，
 * 无需 Compose spring 的复杂度。f=0→0、f→1 收敛，中途自然过冲回落。
 */
object DampedSpringEasing : ComposeEasing {
    // 衰减系数 a、频率 b（与 Luna 一致的欠阻尼参数）
    private const val A = -7.4612823f
    private val B = (kotlin.math.sqrt(24.05716559930144) / 2.0).toFloat()
    private val C = A / B

    override fun transform(fraction: Float): Float {
        val t = fraction.toDouble()
        val exp = kotlin.math.exp(A * t)
        return ((kotlin.math.sin(B * t) * C - kotlin.math.cos(B * t)) * exp + 1.0).toFloat()
    }
}

/**
 * sealed 弹簧规格 + 构造期断言（参考 Luna tr9）。
 *
 * **禁止意外过冲**：dampingRatio < 1（欠阻尼）却没显式 clampOvershoot=false 承认，
 * 构造期抛异常。新增不符合规则的弹簧在开发期就被发现。
 */
sealed class SpringSpec {
    abstract val dampingRatio: Float
    abstract val stiffness: Float
    abstract val clampOvershoot: Boolean

    protected fun validate() {
        require(dampingRatio >= 1f || !clampOvershoot) {
            "欠阻尼弹簧(dampingRatio=$dampingRatio)必然过冲；要允许过冲请显式 clampOvershoot=false"
        }
    }

    fun toSpec(): FiniteAnimationSpec<Float> = spring(dampingRatio = dampingRatio, stiffness = stiffness)

    /** 过阻尼/临界阻尼：无过冲（大面、需要稳的场景）。 */
    data class Stable(
        override val dampingRatio: Float = 1f,
        override val stiffness: Float = 146f,
    ) : SpringSpec() {
        override val clampOvershoot = true
        init { validate() }
    }

    /** 显式允许过冲（小面积、低频成功反馈）。 */
    data class Bouncy(
        override val dampingRatio: Float = 0.7f,
        override val stiffness: Float = 420f,
    ) : SpringSpec() {
        override val clampOvershoot = false
        init { validate() }
    }
}
