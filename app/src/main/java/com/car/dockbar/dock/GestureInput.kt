package com.car.dockbar.dock

import android.view.MotionEvent
import android.view.SoundEffectConstants
import android.view.View
import android.view.ViewConfiguration
import com.car.dockbar.ui.DockMotion
import com.car.dockbar.util.Prefs
import kotlin.math.hypot

object GestureInput {
    fun attach(
        view: View,
        binding: GestureBinding,
        onAction: (action: DockAction, gestureDownTime: Long?) -> Unit,
        onSettled: () -> Unit,
        animatePress: Boolean = false,
    ) {
        // 无障碍点击走同一套动作；触屏手势由自定义长按计时处理。
        view.setOnClickListener(binding.tap?.let { action ->
            View.OnClickListener { onAction(action, null); onSettled() }
        })
        view.setOnLongClickListener(binding.longPress?.let { action ->
            View.OnLongClickListener { onAction(action, null); onSettled(); true }
        })
        view.isLongClickable = binding.longPress != null
        val slop = ViewConfiguration.get(view.context).scaledTouchSlop.toFloat()
        val pressMotion = if (animatePress) DockMotion.pressFor(view) else null
        var tracking = false
        var longFired = false
        var pressed = false
        var downX = 0f
        var downY = 0f
        var gestureDownTime = 0L
        var armClickSound = false
        fun setPressed(down: Boolean, x: Float = 0f, y: Float = 0f) {
            if (down) {
                view.drawableHotspotChanged(x, y)
                view.isPressed = true
                pressed = true
                pressMotion?.setPressed(true)
            } else if (pressed) {
                view.isPressed = false
                pressed = false
                pressMotion?.setPressed(false)
            }
        }
        val resolver = GestureResolver(
            binding = binding,
            slopPx = slop,
            emit = { action ->
                if (action == binding.longPress && tracking) longFired = true
                if (armClickSound && action == binding.tap) {
                    view.playSoundEffect(SoundEffectConstants.CLICK)
                }
                onAction(action, gestureDownTime)
            },
            onFingerSettled = onSettled,
        )
        val longRunnable = Runnable { resolver.onLongTimeout() }
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    view.removeCallbacks(longRunnable)
                    longFired = false
                    tracking = true
                    downX = event.x
                    downY = event.y
                    gestureDownTime = event.downTime
                    setPressed(true, event.x, event.y)
                    resolver.onDown(event.x, event.y)
                    if (binding.longPress != null) {
                        view.postDelayed(longRunnable, Prefs.dockLongPressDelayMs(view.context))
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!tracking) return@setOnTouchListener false
                    if (pressed && hypot(event.x - downX, event.y - downY) > slop) {
                        setPressed(false)
                    }
                    resolver.onMove(event.x, event.y)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!tracking) return@setOnTouchListener false
                    view.removeCallbacks(longRunnable)
                    setPressed(false)
                    armClickSound = true
                    resolver.onUp(event.x, event.y)
                    armClickSound = false
                    val consumed = tracking || longFired
                    tracking = false
                    consumed
                }
                MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                    if (!tracking) return@setOnTouchListener false
                    view.removeCallbacks(longRunnable)
                    setPressed(false)
                    resolver.onCancel()
                    tracking = false
                    true
                }
                else -> false
            }
        }
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                tracking = false
                if (pressed) v.isPressed = false
                pressed = false
                pressMotion?.reset()
                v.removeCallbacks(longRunnable)
                resolver.onCancel()
            }
        })
    }
}
