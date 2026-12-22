package com.car.dockbar.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import com.car.dockbar.R
import kotlin.math.ceil
import kotlin.math.roundToInt

internal object StatusBarNumberStyle {
    private const val DIGITS = "0123456789"
    private val clockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 32f
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    val clockHalfWidthPx = clockPaint.measureText("23:59").toInt() / 2
    // 以原厂时钟基线为锚点，保留实车截图校准的垂直位置。
    private val baselineOffsetPx = clockPaint.fontMetrics.let { -(it.ascent + it.descent) / 2f - 3f }

    fun baseline(height: Int) = height / 2f + baselineOffsetPx

    fun digitsWidth(paint: Paint, count: Int): Float =
        DIGITS.indices.maxOf { paint.measureText(DIGITS, it, it + 1) } * count

    fun drawReading(canvas: Canvas, text: String, x: Float, baseline: Float, width: Float, paint: Paint) {
        if (width <= 0f) return
        val textWidth = paint.measureText(text)
        if (textWidth <= width) {
            canvas.drawText(text, x, baseline, paint)
        } else {
            // 超出预留的读数只在原槽位内横向收紧，不移动旁边的控件。
            val saved = canvas.save()
            canvas.scale(width / textWidth, 1f, x, baseline)
            canvas.drawText(text, x, baseline, paint)
            canvas.restoreToCount(saved)
        }
    }

    fun preferredSizePx(context: Context) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 28f, context.resources.displayMetrics)

    fun paint(context: Context) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        color = Color.WHITE
        textSize = preferredSizePx(context)
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        StatusBarShadow.applyTo(context, this, enabled = true)
    }
}

/** 图标和大数字共享一个触控区；槽宽由支持的档位位数决定。 */
internal class StatusBarValueButton(
    context: Context,
    val icon: View,
    private val iconPx: Int,
    private val digitCount: Int,
    private val placeholder: String = "",
) : ViewGroup(context) {
    private val textPaint = StatusBarNumberStyle.paint(context)
    private val sidePadding = (iconPx / 4f).roundToInt()
    private val gap = resources.displayMetrics.density.roundToInt().coerceAtLeast(1)
    private var reading = "0"
    private var shadowEnabled = true
    private val iconX get() = paddingLeft + sidePadding
    private val readingX get() = iconX + iconPx + gap
    val fixedWidth get() = readingX + sidePadding + paddingRight

    var numberSizePx: Float
        get() = textPaint.textSize
        set(size) {
            if (textPaint.textSize == size) return
            textPaint.textSize = size
            requestLayout()
            invalidate()
        }

    init {
        setWillNotDraw(false)
        setBackgroundResource(R.drawable.bg_item_press)
        isClickable = true
        clipChildren = false
        icon.isClickable = false
        icon.background = null
        icon.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        addView(icon, LayoutParams(iconPx, LayoutParams.MATCH_PARENT))
    }

    fun setShadowEnabled(enabled: Boolean) {
        if (shadowEnabled == enabled) return
        shadowEnabled = enabled
        StatusBarShadow.applyTo(context, textPaint, enabled)
        when (icon) {
            is DockIconView -> icon.setStatusBarShadowEnabled(enabled)
            is FanDockButton -> icon.setStatusBarShadowEnabled(enabled)
        }
        invalidate()
    }

    fun setReading(text: String, description: CharSequence?, alpha: Int = 255) {
        if (reading != text || textPaint.alpha != alpha) {
            reading = text
            textPaint.alpha = alpha
            invalidate()
        }
        if (contentDescription != description) contentDescription = description
    }

    fun reservedReadingWidth(paint: Paint): Float =
        maxOf(StatusBarNumberStyle.digitsWidth(paint, digitCount), paint.measureText(placeholder))

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val height = resolveSize(iconPx, heightMeasureSpec)
        icon.measure(
            MeasureSpec.makeMeasureSpec(iconPx, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY),
        )
        setMeasuredDimension(
            resolveSize(fixedWidth + ceil(reservedReadingWidth(textPaint)).toInt(), widthMeasureSpec), height,
        )
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        icon.layout(iconX, 0, iconX + iconPx, height)
    }

    override fun onDraw(canvas: Canvas) {
        StatusBarNumberStyle.drawReading(
            canvas, reading, readingX.toFloat(), StatusBarNumberStyle.baseline(height), (width - fixedWidth).toFloat(), textPaint,
        )
    }
}
