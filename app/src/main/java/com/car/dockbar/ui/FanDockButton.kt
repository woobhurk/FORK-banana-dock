package com.car.dockbar.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import androidx.core.content.ContextCompat
import com.car.dockbar.R
import com.car.dockbar.dock.DockIconTheme

/** 风量组合的中间触控区；整组图形与角标一起缩放，不侵占两侧箭头。 */
internal class FanDockButton(
    context: Context,
    private val iconPx: Int,
    iconTheme: DockIconTheme,
    private val statusBar: Boolean = false,
) : View(context) {
    private val statusBarShadow = if (statusBar) StatusBarShadow.Icon(context) else null
    private val fan = requireNotNull(ContextCompat.getDrawable(
        context, iconTheme.drawable(R.drawable.ic_default_solid_dock_fan),
    )).mutate().apply {
        if (statusBar) state = intArrayOf(R.attr.state_status_bar_icon)
        setBounds(0, 0, 64, 64)
    }
    private val autoMark = requireNotNull(ContextCompat.getDrawable(
        context, iconTheme.drawable(R.drawable.ic_default_solid_dock_fan_auto_mark),
    )).mutate().apply {
        setBounds(0, 0, 64, 64)
    }
    private val number = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = AppFont.bold(context)
    }
    private var numberBaseline = 0f
    private var shownLevel = "0"
    private var auto = false

    val contentAlpha: Int get() = fan.alpha

    var pressScale = 1f
        set(value) {
            field = value
            invalidate()
        }

    init {
        setBackgroundResource(R.drawable.bg_item_press)
        isClickable = true
        isFocusable = false
    }

    fun render(level: Int, auto: Boolean, darkIcons: Boolean, powerOff: Boolean = false): String {
        val stopped = !auto && level <= 0
        shownLevel = if (auto && level !in 1..5) UNKNOWN_LEVEL else level.coerceIn(0, 9).toString()
        val alpha = if (stopped || powerOff) DOCK_INACTIVE_ALPHA else 255
        if (this.auto != auto || fan.alpha != alpha) statusBarShadow?.clear()
        fan.alpha = alpha
        if (!statusBar) {
            val foreground = DockBarPalette.foreground(darkIcons)
            fan.setTint(foreground)
            number.color = foreground
            number.alpha = alpha
            autoMark.alpha = alpha
        }
        this.auto = auto
        // 深浅底使用评审稿的两种蓝色，保持小字在两种背景上的对比度。
        autoMark.setTint(if (darkIcons) 0xFF125BA8.toInt() else 0xFF79B8FF.toInt())
        val readingDescription = when {
            stopped -> "风量关闭，0 档"
            auto && level !in 1..5 -> "自动风量，档位未知"
            auto -> "自动风量 ${shownLevel} 档"
            else -> "手动风量 ${shownLevel} 档"
        }
        contentDescription = if (powerOff) "空调电源已关，$readingDescription" else readingDescription
        invalidate()
        return shownLevel
    }

    fun setStatusBarShadowEnabled(enabled: Boolean) {
        val shadow = statusBarShadow ?: return
        if (shadow.enabled == enabled) return
        shadow.enabled = enabled
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val size = minOf(iconPx, w, h)
        if (statusBar || size <= 0) return
        val scale = size / 64f
        number.textSize = DockLevelStyle.textSize(size) / scale
        val baseline = DockLevelStyle.baseline(h, iconPx, number)
        numberBaseline = (baseline - (h - size) / 2f) / scale
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = minOf(iconPx, width, height) * pressScale
        if (size <= 0f) return
        val saved = canvas.save()
        canvas.translate((width - size) / 2f, (height - size) / 2f)
        val scale = size / 64f
        statusBarShadow?.draw(canvas, size.toInt(), size.toInt()) { mask ->
            mask.scale(scale, scale)
            drawFan(mask)
        }
        canvas.scale(scale, scale)
        drawFan(canvas)
        if (!statusBar) canvas.drawText(shownLevel, 55f, numberBaseline, number)
        canvas.restoreToCount(saved)
    }

    private fun drawFan(canvas: Canvas) {
        fan.draw(canvas)
        if (auto) autoMark.draw(canvas)
    }

    companion object {
        const val UNKNOWN_LEVEL = "–"
    }
}
