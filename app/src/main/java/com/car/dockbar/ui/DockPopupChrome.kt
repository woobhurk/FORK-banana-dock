package com.car.dockbar.ui

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Point
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.car.dockbar.util.Prefs
import java.lang.ref.WeakReference

/**
 * Dock 弹窗统一规范 —— 所有从 Dock 按钮弹出的窗口（现在的和将来的）都必须遵守：
 *
 *  1. **贴近触发图标**：Dock 弹窗位于图标上方，状态栏弹窗使用图标上下空间较大的一侧；
 *     水平居中对准图标并收敛在屏幕范围内。
 *  2. **点外面关闭**：点击弹窗以外的任何区域立即关闭
 *     （FLAG_WATCH_OUTSIDE_TOUCH + ACTION_OUTSIDE）。
 *  3. **不放 ×**：弹窗不提供右上角关闭按钮；关闭途径只有
 *     「点弹窗外面 / 再点一次触发图标 / 超时自动收起」。
 */
object DockPopupChrome {

    private const val FADE_DURATION_MS = 180L

    /** 关闭时立即解除交互，重开或销毁时移除正在退场的窗口。 */
    internal class AnimatedWindow(
        private val manager: WindowManager,
        private val onInteractionChanged: ((View, Boolean) -> Unit)?,
        private val onRemoveFailure: (Throwable) -> Unit
    ) {
        private data class OutsideDismissal(val anchor: WeakReference<View>, val downTime: Long)

        private var interactiveView: View? = null
        private var closingView: View? = null
        private var springMotion: DockMotion.Popup? = null
        private var outsideDismissal: OutsideDismissal? = null

        /** 只忽略关掉本窗口的同一次手势在原触发图标上的收尾动作。 */
        fun wasDismissedBy(anchor: View?, gestureDownTime: Long?): Boolean {
            val dismissal = outsideDismissal ?: return false
            return anchor != null && anchor === dismissal.anchor.get() && gestureDownTime == dismissal.downTime
        }

        fun show(
            view: View,
            placement: Placement,
            widthPx: Int = WindowManager.LayoutParams.WRAP_CONTENT,
            close: () -> Unit,
        ) {
            finish()
            val params = placement.params(view, widthPx)
            view.setOnTouchListener { _, event ->
                if (event.actionMasked != MotionEvent.ACTION_OUTSIDE || interactiveView !== view) {
                    return@setOnTouchListener false
                }
                outsideDismissal = placement.anchor?.let { OutsideDismissal(WeakReference(it), event.downTime) }
                close()
                true
            }
            view.alpha = 0f
            manager.addView(view, params)
            interactiveView = view
            outsideDismissal = null
            if (params.type == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY) {
                springMotion = DockMotion.Popup(view, placement.anchorCenterX).also { it.animateTo(shown = true) }
            } else {
                view.animate().alpha(1f).setDuration(FADE_DURATION_MS).start()
            }
            onInteractionChanged?.invoke(view, true)
        }

        fun dismiss(view: View, animated: Boolean) {
            if (interactiveView !== view) return
            interactiveView = null
            finish()
            if (!animated || !releaseInput(view)) {
                cancelMotion(view)
                remove(view)
                onInteractionChanged?.invoke(view, false)
                return
            }

            closingView = view
            onInteractionChanged?.invoke(view, false)
            val complete = Runnable {
                if (closingView === view) {
                    closingView = null
                    springMotion = null
                    remove(view)
                }
            }
            val motion = springMotion
            if (motion != null) {
                motion.animateTo(shown = false, onEnd = complete)
            } else {
                view.animate().alpha(0f).setDuration(FADE_DURATION_MS).withEndAction(complete).start()
            }
        }

        fun finish() {
            val view = closingView ?: return
            closingView = null
            cancelMotion(view)
            remove(view)
        }

        private fun cancelMotion(view: View) {
            val motion = springMotion
            springMotion = null
            if (motion != null) motion.cancel() else view.animate().cancel()
        }

        private fun releaseInput(view: View): Boolean {
            val params = view.layoutParams as? WindowManager.LayoutParams ?: return false
            params.flags = (params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) and
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH.inv()
            view.setOnTouchListener(null)
            view.cancelPendingInputEvents()
            return runCatching { manager.updateViewLayout(view, params) }.isSuccess
        }

        private fun remove(view: View) {
            runCatching { manager.removeViewImmediate(view) }.onFailure(onRemoveFailure)
        }
    }

    /** 同一次打开共享锚点与可用区域，避免窗口靠边规则和内容缩放各算一套。 */
    internal fun placement(
        context: Context,
        anchor: View?,
        windowType: Int = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
    ): Placement {
        val metrics = context.resources.displayMetrics
        val accessibility = windowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        val screen = if (accessibility) screenSize(context.getSystemService(WindowManager::class.java))
            else Point(metrics.widthPixels, metrics.heightPixels)
        val edge = dp(context, 8)
        if (anchor == null || anchor.width == 0 || anchor.height == 0) {
            val offset = Prefs.dockHeightPx(context) + Prefs.dockMarginPx(context) + dp(context, 24)
            return Placement(context, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, offset, anchor, null, edge, screen, windowType)
        }
        val loc = IntArray(2)
        anchor.getLocationOnScreen(loc)
        val gap = dp(context, 10)
        val below = accessibility && screen.y - loc[1] - anchor.height >= loc[1]
        val offset = if (below) loc[1] + anchor.height + gap else screen.y - loc[1] + gap
        val vertical = if (below) Gravity.TOP else Gravity.BOTTOM
        val horizontal = if (accessibility) Gravity.LEFT else Gravity.START
        return Placement(
            context, vertical or horizontal, offset.coerceAtLeast(0), anchor, loc[0] + anchor.width / 2, edge, screen, windowType,
        )
    }

    internal class Placement(
        context: Context,
        private val gravity: Int,
        private val offset: Int,
        val anchor: View?,
        val anchorCenterX: Int?,
        private val edge: Int,
        screen: Point,
        private val windowType: Int,
    ) {
        private val metrics = context.resources.displayMetrics
        private val screenWidth = screen.x
        val availableWidth = (screenWidth - 2 * edge).coerceAtLeast(1)
        private val availableHeight = (screen.y - offset - edge).coerceAtLeast(1)

        fun scale(maximum: Float, widthDp: Int, heightDp: Int): Float = minOf(
            maximum,
            availableWidth / (widthDp * metrics.density),
            availableHeight / (heightDp * metrics.density)
        )

        fun params(content: View, widthPx: Int): WindowManager.LayoutParams {
            val w = if (widthPx == WindowManager.LayoutParams.WRAP_CONTENT) naturalWidth(content) else widthPx
            val width = if (w > availableWidth) availableWidth else widthPx
            val p = WindowManager.LayoutParams(
                width,
                WindowManager.LayoutParams.WRAP_CONTENT,
                windowType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                PixelFormat.TRANSLUCENT
            )
            p.gravity = gravity
            p.y = offset
            if (windowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) {
                p.flags = p.flags or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) p.setFitInsetsTypes(0)
            }
            if (anchorCenterX != null) {
                val fitWidth = w.coerceIn(0, availableWidth)
                p.x = (anchorCenterX - fitWidth / 2)
                    .coerceIn(edge, (screenWidth - fitWidth - edge).coerceAtLeast(edge))
            }
            return p
        }
    }

    /** 预估 wrap_content 弹窗的自然宽度（拿不到返回 0，调用方退回贴图标左侧） */
    private fun naturalWidth(content: View?): Int {
        if (content == null) return 0
        return runCatching {
            content.measure(
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            content.measuredWidth
        }.getOrDefault(0)
    }

    @Suppress("DEPRECATION")
    internal fun screenSize(manager: WindowManager): Point =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = manager.maximumWindowMetrics.bounds
            Point(bounds.width(), bounds.height())
        } else {
            Point().also { manager.defaultDisplay.getRealSize(it) }
        }

    private fun dp(context: Context, v: Int): Int =
        (v * context.resources.displayMetrics.density).toInt()
}
