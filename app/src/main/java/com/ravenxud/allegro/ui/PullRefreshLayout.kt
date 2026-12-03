package com.ravenxud.allegro.ui

import android.animation.ValueAnimator
import android.content.Context
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.min

/**
 * 轻量下拉刷新容器。
 *
 * 关键点：
 * 1. WebView 滚动时会调用 `requestDisallowInterceptTouchEvent(true)`，
 *    父容器再也收不到 MOVE，所以这里**在页面顶部时忽略该请求**；
 * 2. 下拉过程同时位移子视图（0.35 系数）+ 移动指示器，松手用 ValueAnimator 回弹。
 */
class PullRefreshLayout(context: Context) : FrameLayout(context) {

    var onRefresh: (() -> Unit)? = null

    /** 由外部（控制器）判断当前页面是否真的在顶部；默认 true。 */
    var atTopProvider: () -> Boolean = { true }

    private val density = resources.displayMetrics.density
    // 1.25.0：**去掉系统 ProgressBar，改用 Canvas 自绘**。
    // 系统 ProgressBar 是 Material 灰色转圈，与这个 App 的调性不符；
    // 自绘能按"下拉距离"给反馈（拉得越多弧越长），松手才转。
    private val indicatorSize = (34 * density).toInt()
    private val indicatorTop = (10 * density).toInt()
    private val triggerDistance = 72 * density
    private val maxDistance = 140 * density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var startY = 0f
    private var distance = 0f
    private var pulling = false
    private var rebound: ValueAnimator? = null

    /** 1.25.0：下拉进度 0..1（拉满 = 松手即刷新）。 */
    private var pullProgress = 0f
    /** 1.25.0：指示器竖直位移（从 -size 到 +top）。 */
    private var indicatorY = 0f
    /** 1.25.0：刷新中的旋转角。 */
    private var spinAngle = 0f

    private val ringPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 2.4f * density
        strokeCap = android.graphics.Paint.Cap.ROUND
    }
    private val trackPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 2.4f * density
    }
    private val dotPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.FILL
    }
    /** Canvas 绘制矩形（复用，避免每帧 new）。 */
    private val ringRect = android.graphics.RectF()
    private val spinner = object : Runnable {
        override fun run() {
            if (!isRefreshing) return
            spinAngle = (spinAngle + 6f) % 360f
            invalidate()
            postOnAnimation(this)
        }
    }

    var isRefreshing: Boolean = false
        set(value) {
            field = value
            if (value) {
                animateIndicator(indicatorTop.toFloat())
                content().translationY = 0f
                removeCallbacks(spinner)
                postOnAnimation(spinner)
            } else {
                removeCallbacks(spinner)
                animateIndicator(-indicatorSize.toFloat())
            }
            invalidate()
        }

    init {
        // 1.25.0：不再 addView(ProgressBar)，指示器完全由 dispatchDraw 自绘
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            indicatorTopInset = top
            invalidate()
            insets
        }
    }

    /** 1.25.0：状态栏高度（指示器 y 要避开它）。 */
    private var indicatorTopInset = 0

    /** 内容视图（1.25.0：指示器改为自绘后，内容变成第 1 个子 View）。 */
    private fun content(): View = getChildAt(0) ?: this

    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
        // 只有"确实在顶部"时才允许父容器抢占；否则尊重 WebView 的滚动请求
        if (disallowIntercept && !atTopProvider()) {
            super.requestDisallowInterceptTouchEvent(true)
            return
        }
        super.requestDisallowInterceptTouchEvent(disallowIntercept)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (isRefreshing) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startY = ev.y
                pulling = false
                rebound?.cancel()
            }
            MotionEvent.ACTION_MOVE -> {
                val dy = ev.y - startY
                // 必须"在顶部"且"手指向下拉"，否则交给页面滚动
                if (dy > touchSlop && atTopProvider() && !canChildScrollUp()) {
                    pulling = true
                    return true
                }
            }
        }
        return false
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                if (!pulling) return false
                distance = (ev.y - startY).coerceAtLeast(0f)
                val eased = min(distance * 0.55f, maxDistance)
                // 1.25.0：进度 = 已拉 / 触发距离（拉满即松手刷新）
                pullProgress = (distance / triggerDistance).coerceIn(0f, 1f)
                indicatorY = -indicatorSize + eased + indicatorTop
                invalidate()
                // 不再位移内容：GeckoView 是 SurfaceView，父容器位移会导致画面异常
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!pulling) return false
                pulling = false
                if (distance >= triggerDistance) {
                    isRefreshing = true
                    onRefresh?.invoke()
                } else {
                    animateIndicator(-indicatorSize.toFloat())
                }
                distance = 0f
                pullProgress = 0f
                invalidate()
                return true
            }
        }
        return true
    }

    private fun animateIndicator(target: Float) {
        rebound?.cancel()
        rebound = ValueAnimator.ofFloat(indicatorY, target).apply {
            duration = 220
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                indicatorY = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    // 1.25.0：**自绘指示器**（Canvas）。
    // 为什么在 dispatchDraw：要画在 WebView 之上，且不参与布局测量。
    override fun dispatchDraw(canvas: android.graphics.Canvas) {
        super.dispatchDraw(canvas)
        drawIndicator(canvas)
    }

    private fun drawIndicator(canvas: android.graphics.Canvas) {
        val visible = isRefreshing || pullProgress > 0.01f || indicatorY > -indicatorSize + 0.5f
        if (!visible) return

        val cx = width / 2f
        val cy = indicatorTopInset + indicatorTop + indicatorY + indicatorSize / 2f
        val radius = indicatorSize / 2f * 0.62f
        val primary = primaryColor()

        ringRect.set(cx - radius, cy - radius, cx + radius, cy + radius)

        // 底轨
        trackPaint.color = primary
        trackPaint.alpha = 40
        canvas.drawCircle(cx, cy, radius, trackPaint)

        if (isRefreshing) {
            // 刷新中：两段对向旋转弧
            ringPaint.color = primary
            ringPaint.alpha = 255
            canvas.drawArc(ringRect, spinAngle, 110f, false, ringPaint)
            ringPaint.alpha = 90
            canvas.drawArc(ringRect, -spinAngle * 0.7f + 180f, 70f, false, ringPaint)
        } else {
            // 下拉中：弧长跟手
            ringPaint.color = primary
            ringPaint.alpha = 255
            canvas.drawArc(ringRect, -90f, 360f * pullProgress, false, ringPaint)
            // 拉满时出现中心圆点，提示"松手即刷新"
            if (pullProgress > 0.92f) {
                dotPaint.color = primary
                dotPaint.alpha = ((pullProgress - 0.92f) / 0.08f * 255).toInt().coerceIn(0, 255)
                canvas.drawCircle(cx, cy, ringPaint.strokeWidth * 1.5f, dotPaint)
            }
        }
    }

    /** 主题色（从 AppCompat 主题取 colorPrimary，取不到就退回系统 accent）。 */
    private fun primaryColor(): Int {
        val attrs = intArrayOf(android.R.attr.colorAccent)
        val ta = context.obtainStyledAttributes(attrs)
        val c = try {
            ta.getColor(0, 0xFF3D7EFF.toInt())
        } finally {
            ta.recycle()
        }
        return c
    }

    /** 子视图（WebView）是否已经可以向上滚动。 */
    private fun canChildScrollUp(): Boolean {
        val view = content()
        if (view.canScrollVertically(-1) || view.scrollY > 0) return true
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) {
                val child = view.getChildAt(i)
                if (child.canScrollVertically(-1) || child.scrollY > 0) return true
            }
        }
        // 兜底：交给外部（页面真实滚动位置）
        return !atTopProvider()
    }
}
