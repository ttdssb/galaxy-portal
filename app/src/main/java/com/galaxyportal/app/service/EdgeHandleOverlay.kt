package com.galaxyportal.app.service

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import com.galaxyportal.app.data.EdgeSide
import com.galaxyportal.app.data.PortalConfig
import kotlin.math.abs

/**
 * Samsung Edge-Panel-inspired translucent floating handle rendered as TYPE_ACCESSIBILITY_OVERLAY.
 * Supports:
 * - Tap or inward swipe -> triggers Galaxy Portal immediately
 * - Long-press + vertical drag -> repositions handle along screen edge on the fly
 */
class EdgeHandleOverlay(
    private val context: Context,
    private val onTrigger: () -> Unit,
    private val onPositionDragged: (Float) -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val activeHandles = mutableListOf<HandleEntry>()
    private var currentConfig: PortalConfig = PortalConfig()
    private var temporarilyHidden: Boolean = false

    private data class HandleEntry(
        val side: EdgeSide,
        val view: HandleBarView,
        val params: WindowManager.LayoutParams
    )

    fun applyConfig(config: PortalConfig) {
        currentConfig = config
        rebuildIfNeeded()
    }

    fun onConfigurationChanged() {
        rebuildIfNeeded()
    }

    fun setTemporarilyHidden(hidden: Boolean) {
        if (temporarilyHidden == hidden) return
        temporarilyHidden = hidden
        val visibility = if (hidden) View.INVISIBLE else View.VISIBLE
        activeHandles.forEach { it.view.visibility = visibility }
    }

    fun destroy() {
        removeAll()
    }

    private fun rebuildIfNeeded() {
        removeAll()
        if (!currentConfig.edgeHandleEnabled) return

        val isLandscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        if (isLandscape && currentConfig.hideHandleInLandscape) return

        val sides = when (currentConfig.edgeSide) {
            EdgeSide.RIGHT -> listOf(EdgeSide.RIGHT)
            EdgeSide.LEFT -> listOf(EdgeSide.LEFT)
            EdgeSide.BOTH -> listOf(EdgeSide.LEFT, EdgeSide.RIGHT)
        }

        sides.forEach { side ->
            addHandleForSide(side)
        }
    }

    private fun addHandleForSide(side: EdgeSide) {
        val density = context.resources.displayMetrics.density
        val screenHeight = getScreenHeightPx()
        val heightPx = (currentConfig.handleHeightDp * density).toInt().coerceAtLeast(120)
        // Touch target is slightly wider than visible bar so swipes feel effortless on curved Samsung screens
        val touchWidthPx = ((currentConfig.handleWidthDp + 8) * density).toInt().coerceIn(36, 96)
        val visualBarWidthPx = (currentConfig.handleWidthDp * 0.34f * density).coerceIn(8f, 22f)

        val yOffset = ((screenHeight - heightPx) * currentConfig.handlePositionPercent)
            .toInt()
            .coerceIn(0, (screenHeight - heightPx).coerceAtLeast(0))

        val isRight = side == EdgeSide.RIGHT
        val params = WindowManager.LayoutParams(
            touchWidthPx,
            heightPx,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = (if (isRight) Gravity.END else Gravity.START) or Gravity.TOP
            x = 0
            y = yOffset
        }

        val view = HandleBarView(
            context = context,
            isRightEdge = isRight,
            visualWidthPx = visualBarWidthPx,
            opacity = currentConfig.handleOpacity
        )

        attachTouchGesture(view, params, isRight, screenHeight, heightPx)

        view.visibility = if (temporarilyHidden) View.INVISIBLE else View.VISIBLE

        runCatching {
            windowManager.addView(view, params)
            activeHandles += HandleEntry(side, view, params)
        }
    }

    private fun attachTouchGesture(
        view: HandleBarView,
        params: WindowManager.LayoutParams,
        isRight: Boolean,
        screenHeight: Int,
        heightPx: Int
    ) {
        val density = context.resources.displayMetrics.density
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
        val swipeThresholdPx = 22f * density
        val longPressTimeoutMs = 360L

        var downRawX = 0f
        var downRawY = 0f
        var startY = 0
        var isDraggingY = false
        var triggeredBySwipe = false

        val longPressRunnable = Runnable {
            isDraggingY = true
            view.setHighlighted(true)
            performHaptic(strong = true)
        }

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startY = params.y
                    isDraggingY = false
                    triggeredBySwipe = false
                    view.setHighlighted(true)
                    v.postDelayed(longPressRunnable, longPressTimeoutMs)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY

                    if (isDraggingY) {
                        val maxY = (screenHeight - heightPx).coerceAtLeast(1)
                        params.y = (startY + dy.toInt()).coerceIn(0, maxY)
                        runCatching { windowManager.updateViewLayout(v, params) }
                    } else {
                        if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                            v.removeCallbacks(longPressRunnable)
                        }
                        val inwardDistance = if (isRight) -dx else dx
                        if (!triggeredBySwipe && inwardDistance >= swipeThresholdPx && abs(dx) > abs(dy) * 0.9f) {
                            triggeredBySwipe = true
                            view.setHighlighted(false)
                            performHaptic(strong = false)
                            onTrigger()
                        }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    v.removeCallbacks(longPressRunnable)
                    view.setHighlighted(false)
                    if (isDraggingY) {
                        val maxY = (screenHeight - heightPx).coerceAtLeast(1)
                        val percent = (params.y.toFloat() / maxY.toFloat()).coerceIn(0.12f, 0.88f)
                        onPositionDragged(percent)
                    } else if (!triggeredBySwipe) {
                        val dx = abs(event.rawX - downRawX)
                        val dy = abs(event.rawY - downRawY)
                        if (dx < touchSlop * 1.5f && dy < touchSlop * 1.5f) {
                            performHaptic(strong = false)
                            onTrigger()
                        }
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    v.removeCallbacks(longPressRunnable)
                    view.setHighlighted(false)
                    true
                }

                else -> false
            }
        }
    }

    private fun performHaptic(strong: Boolean) {
        if (!currentConfig.hapticFeedback) return
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val effect = if (strong) {
                VibrationEffect.createOneShot(22L, 140)
            } else {
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
            }
            vibrator.vibrate(effect)
        }
    }

    private fun getScreenHeightPx(): Int {
        return runCatching {
            windowManager.currentWindowMetrics.bounds.height()
        }.getOrElse {
            context.resources.displayMetrics.heightPixels
        }
    }

    private fun removeAll() {
        activeHandles.forEach { entry ->
            runCatching { windowManager.removeViewImmediate(entry.view) }
        }
        activeHandles.clear()
    }

    private class HandleBarView(
        context: Context,
        private val isRightEdge: Boolean,
        private val visualWidthPx: Float,
        private val opacity: Float
    ) : View(context) {

        private var highlighted = false

        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        private val barRect = RectF()

        fun setHighlighted(active: Boolean) {
            if (highlighted != active) {
                highlighted = active
                invalidate()
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val barW = if (highlighted) visualWidthPx * 1.45f else visualWidthPx
            val verticalPad = h * 0.08f
            val left = if (isRightEdge) w - barW else 0f
            val right = if (isRightEdge) w else barW

            barRect.set(left, verticalPad, right, h - verticalPad)

            val alpha = ((if (highlighted) (opacity + 0.35f) else opacity).coerceIn(0.08f, 0.95f) * 255).toInt()
            fillPaint.color = if (highlighted) {
                Color.argb(alpha, 3, 129, 254) // Samsung One UI Blue when touched
            } else {
                Color.argb(alpha, 238, 242, 248)
            }
            strokePaint.color = Color.argb((alpha * 0.45f).toInt().coerceIn(24, 180), 30, 40, 56)

            val radius = barW * 0.7f
            canvas.drawRoundRect(barRect, radius, radius, fillPaint)
            canvas.drawRoundRect(barRect, radius, radius, strokePaint)
        }
    }
}
