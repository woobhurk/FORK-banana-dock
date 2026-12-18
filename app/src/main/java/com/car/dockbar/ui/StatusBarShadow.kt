package com.car.dockbar.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlin.math.roundToInt

internal object StatusBarShadow {
    fun radiusPx(context: Context) =
        (2f * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(1)

    private fun offsetYPx(context: Context) = context.resources.displayMetrics.density.roundToInt().toFloat()

    fun applyTo(context: Context, paint: Paint, enabled: Boolean) {
        if (enabled) {
            paint.setShadowLayer(radiusPx(context).toFloat(), 0f, offsetYPx(context), Color.BLACK)
        } else {
            paint.clearShadowLayer()
        }
    }

    /** 复用图标的模糊透明度遮罩，不改变矢量图本身的颜色和状态。 */
    class Icon(context: Context) {
        var enabled = true
        private val offsetY = offsetYPx(context)
        private val blurPaint = Paint().apply {
            maskFilter = BlurMaskFilter(radiusPx(context).toFloat(), BlurMaskFilter.Blur.NORMAL)
        }
        private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            color = Color.BLACK
        }
        private var cached: Image? = null

        private data class Image(val width: Int, val height: Int, val bitmap: Bitmap, val offset: IntArray)

        fun clear() {
            cached = null
        }

        fun draw(canvas: Canvas, width: Int, height: Int, drawIcon: (Canvas) -> Unit) {
            if (!enabled || width <= 0 || height <= 0) return
            val shadow = cached?.takeIf { it.width == width && it.height == height } ?: run {
                val mask = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8).apply {
                    density = Bitmap.DENSITY_NONE
                }
                drawIcon(Canvas(mask))
                val offset = IntArray(2)
                val bitmap = mask.extractAlpha(blurPaint, offset).apply { density = Bitmap.DENSITY_NONE }
                Image(width, height, bitmap, offset).also { cached = it }
            }
            canvas.drawBitmap(shadow.bitmap, shadow.offset[0].toFloat(), shadow.offset[1] + offsetY, shadowPaint)
        }
    }
}
