package com.ravenxud.allegro.ui.motion

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 弹簧规格（对应 Luna 的 `gpe` / TabSpringSpec）。
 *
 * @param dampingRatio 阻尼比。<1 欠阻尼（会过冲），=1 临界阻尼，>1 过阻尼
 * @param stiffness    刚度。越大越快
 */
data class SpringSpec(
    val dampingRatio: Float,
    val stiffness: Float,
) {
    init {
        require(stiffness > 0f) { "stiffness must be positive, was $stiffness" }
    }
}

/**
 * 自研弹簧引擎（1.13.0，照抄 Luna 的 `xm8.java`）。
 *
 * 为什么不用 Compose 的 `spring()`：Compose 的 spring 是**黑盒**——
 * 你给它 dampingRatio/stiffness，它自己决定"什么时候算收束"，
 * 而且**收束时进度不是精确的 1.0**（接近但没到，需要靠"视觉阈值"截断）。
 *
 * Luna 的做法是把弹簧写成**纯数学函数**，然后**构造时预计算收束时间**：
 *
 * 1. 从 t=0 开始以 1ms 步长扫描，找到**第一次进入容差带**的时刻 → `durationMs`
 * 2. 记录该时刻的实际位置 `endValue`
 * 3. 动画时把进度**归一化到精确的 1.0**（除以 endValue），且**钳制不超界**
 *
 * 这样动画结束时**恰好是目标值**，不会出现"差一点没到位"的残余。
 * 这也是 Luna 转场"干净利落"的原因之一。
 *
 * 用法：
 * ```kotlin
 * val spring = PhysicalSpring(SpringSpec(1.0f, 320f))
 * for (t in 0 until spring.durationMs.toInt() step 16) {
 *     val v = spring.valueAt(t.toFloat())   // 0..1，最后一帧精确为 1
 * }
 * ```
 */
class PhysicalSpring(
    val spec: SpringSpec,
    /** 收束容差：位置进入 (1±tolerance) 即视为到位。Luna 用 0.0008 / 0.004 / 0.0005。 */
    private val tolerance: Float = 0.0008f,
) {

    /** 欠阻尼会过冲（阻尼比 < 1）。 */
    private val underDamped = spec.dampingRatio < 1.0f

    /** 欠阻尼过冲的**最高点**时刻（用于计算回摆到位时间）。 */
    private var peakTime = Double.NaN

    /** 收束耗时（毫秒）。 */
    val durationMs: Float

    /** 收束时刻的实际位置（可能略大于 1，用于归一化）。 */
    private val endValue: Double

    init {
        // ---- 第一步：扫描出"进入容差带"的时刻 ----
        var t = 0.0
        var settled = false
        while (t < 2.0) {
            t += 0.001
            if (underDamped) {
                // 欠阻尼：先找到过冲顶点，再等它回落到容差带内、且速度已很小
                if (!settled && position(t) >= 1.0) {
                    peakTime = t
                    settled = true
                }
                if (settled &&
                    abs(position(t) - 1.0) <= tolerance &&
                    velocity(t) <= 5.0E-4
                ) {
                    break
                }
            } else if (abs(position(t) - 1.0) <= tolerance) {
                // 临界/过阻尼：直接进入容差带即收束
                break
            }
        }
        durationMs = (t * 1000.0).toFloat()

        // ---- 第二步：收束时刻的实际位置（用于归一化） ----
        endValue = position(durationMs.toDouble() / 1000.0)
    }

    /**
     * 弹簧在时刻 [t]（秒）的**速度**（位置的时间导数）。
     *
     * 用于欠阻尼场景下判断"过冲后是否已停"。对应 Luna 的 `a(double)`。
     */
    fun velocity(t: Double): Double {
        val d = spec.dampingRatio.toDouble()
        val k = spec.stiffness.toDouble()
        val w = sqrt(k)

        return when {
            // 临界阻尼
            abs(d - 1.0) < 1.0E-6 -> exp(-w * t) * w * w * t

            // 过阻尼
            d > 1.0 -> {
                val nW = -w
                val q = d * d - 1.0
                val r1 = (d - sqrt(q)) * nW
                val r2 = (sqrt(q) + d) * nW
                val ratio = r1 / (r2 - r1)
                (exp(r2 * t) * ratio * r2) + (exp(r1 * t) * (-1.0 - ratio) * r1)
            }

            // 欠阻尼
            else -> {
                val a = -d * w
                val wd = sqrt(1.0 - d * d) * w
                val c = a / wd
                val e = exp(a * t)
                val x = wd * t
                (sin(x) * (c * a + wd) + cos(x) * (c * wd - a)) * e
            }
        }
    }

    /**
     * 弹簧在时刻 [t]（秒）的**位置**。对应 Luna 的 `c(double)`。
     *
     * 数学上是阻尼谐振子的解析解（从 0 开始、目标 1）：
     * - 临界阻尼：`1 - e^(-wt)(wt + 1)`
     * - 欠阻尼：`1 + e^(at)(sin(wd·t)·c - cos(wd·t))`
     * - 过阻尼：两个指数衰减的线性组合
     */
    fun position(t: Double): Double {
        val d = spec.dampingRatio.toDouble()
        val k = spec.stiffness.toDouble()
        val w = sqrt(k)

        return when {
            // 临界阻尼
            abs(d - 1.0) < 1.0E-6 -> 1.0 - exp(-w * t) * (w * t + 1.0)

            // 欠阻尼
            d <= 1.0 -> {
                val a = -d * w
                val wd = sqrt(1.0 - d * d) * w
                val c = a / wd
                val x = wd * t
                (sin(x) * c - cos(x)) * exp(a * t) + 1.0
            }

            // 过阻尼
            else -> {
                val nW = -w
                val q = d * d - 1.0
                val r1 = (d - sqrt(q)) * nW
                val r2 = (sqrt(q) + d) * nW
                val ratio = r1 / (r2 - r1)
                exp(r2 * t) * ratio + exp(r1 * t) * (-1.0 - ratio) + 1.0
            }
        }
    }

    /**
     * 按毫秒采样进度（0..1），**收束时精确为 1.0**。对应 Luna 的 `b(float)`。
     *
     * @param elapsedMs 动画已进行的毫秒数
     */
    fun valueAt(elapsedMs: Float): Float {
        if (elapsedMs >= durationMs) return 1.0f
        if (elapsedMs <= 0f) return 0f

        val raw = position((elapsedMs / 1000.0).toDouble())
        // 归一化：收束时刻的实际位置可能略大于/小于 1，除掉它保证最后一帧是 1
        val normalized = if (endValue > 0.0) raw / endValue else raw
        return normalized.toFloat().coerceIn(0f, 1f)
    }

    /** 是否已收束。 */
    fun isSettled(elapsedMs: Float): Boolean = elapsedMs >= durationMs

    companion object {
        /** 常用规格（对齐 Motion.Springs 的既有档位）。 */
        val Snappy = PhysicalSpring(SpringSpec(0.85f, 380f))
        val Gentle = PhysicalSpring(SpringSpec(1.0f, 260f))
        val Bouncy = PhysicalSpring(SpringSpec(0.7f, 420f))
    }
}
