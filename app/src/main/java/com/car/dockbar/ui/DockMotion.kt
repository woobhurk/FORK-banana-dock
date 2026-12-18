package com.car.dockbar.ui

import android.animation.ValueAnimator
import android.view.View
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce

internal object DockMotion {
    // 只缩放图标和读数的绘制内容，触控热区、涟漪和弹窗锚点保持原位。
    fun pressFor(view: View): Press? {
        val drawScale: (Float) -> Unit = when (view) {
            is DockIconView -> { scale ->
                view.image.scaleX = scale
                view.image.scaleY = scale
            }
            is VolumeDockButton -> { scale -> view.pressScale = scale }
            is DockValueView -> { scale -> view.pressScale = scale }
            is FanDockButton -> { scale -> view.pressScale = scale }
            else -> return null
        }
        return Press(drawScale)
    }

    class Press(private val drawScale: (Float) -> Unit) {
        private var animation: SpringAnimation? = null

        fun setPressed(pressed: Boolean) {
            if (!ValueAnimator.areAnimatorsEnabled()) {
                reset()
                return
            }
            val motion = animation ?: SpringAnimation(FloatValueHolder(1f)).apply {
                spring = SpringForce(1f).setStiffness(1500f).setDampingRatio(0.9f)
                setMinimumVisibleChange(0.002f)
                addUpdateListener { _, value, _ -> drawScale(value) }
            }.also { animation = it }
            motion.animateToFinalPosition(if (pressed) 0.94f else 1f)
        }

        fun reset() {
            animation?.cancel()
            animation = null
            drawScale(1f)
        }
    }

    class Popup(private val view: View, private val anchorCenterX: Int?, private val opensBelow: Boolean) {
        private val offsetPx = (if (opensBelow) -8f else 8f) * view.resources.displayMetrics.density
        private val progress = FloatValueHolder(0f)
        private var onEnd: Runnable? = null
        private var pivotInitialized = false
        // 透明度、位移和缩放共用一个进度，退场可以沿用入场的速度折返。
        private val animation = SpringAnimation(progress).apply {
            spring = SpringForce(1f).setStiffness(625f).setDampingRatio(0.8f)
            setMinimumVisibleChange(0.02f)
            addUpdateListener { _, value, _ -> draw(value) }
            addEndListener { _, canceled, _, _ ->
                val complete = onEnd
                onEnd = null
                if (!canceled) complete?.run()
            }
        }

        fun animateTo(shown: Boolean, onEnd: Runnable? = null) {
            val target = if (shown) 1f else 0f
            if (!ValueAnimator.areAnimatorsEnabled()) {
                cancel()
                progress.value = target
                draw(target)
                onEnd?.run()
                return
            }
            this.onEnd = onEnd
            animation.animateToFinalPosition(target)
        }

        fun cancel() {
            onEnd = null
            animation.cancel()
        }

        private fun draw(value: Float) {
            view.alpha = value.coerceIn(0f, 1f)
            if (view.width <= 0 || view.height <= 0) return
            if (!pivotInitialized) {
                // 窗口靠边时已被收敛，以缩放前的实际屏幕位置换算图标中心。
                if (anchorCenterX != null) {
                    val location = IntArray(2)
                    view.getLocationOnScreen(location)
                    view.pivotX = (anchorCenterX - location[0]).coerceIn(0, view.width).toFloat()
                }
                pivotInitialized = true
            }
            val scale = 0.97f + 0.03f * value
            view.pivotY = if (opensBelow) 0f else view.height.toFloat()
            view.scaleX = scale
            view.scaleY = scale
            view.translationY = offsetPx * (1f - value)
        }
    }
}
