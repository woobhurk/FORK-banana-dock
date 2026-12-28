package com.car.dockbar.ui

import com.car.dockbar.dock.DockCatalog
import com.car.dockbar.dock.DockSnapshots
import com.car.dockbar.dock.DockMetrics
import com.car.dockbar.dock.SilentDockHost

import android.content.ClipData
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Rect
import android.graphics.RectF
import android.view.DragEvent
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import com.car.dockbar.media.CabinVolume
import com.car.dockbar.R
import com.car.dockbar.model.DockEntry
import com.car.dockbar.util.Prefs
import kotlin.math.roundToInt

internal data class DockEditorDrag(val entry: DockEntry, val fromPreview: Boolean)

/** Bitmap of the real Dock Views, rendered offscreen. No touch is ever sent to those Views. */
internal class DockEditorPreviewView(context: Context) : View(context) {
    var onPreviewLongPress: ((Int, View.DragShadowBuilder) -> Unit)? = null
    var onHover: ((DockEditorDrag, Boolean) -> Unit)? = null
    var onDrop: ((DockEditorDrag, Int?) -> Unit)? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val target = RectF()
    private var bitmap: Bitmap? = null
    private var itemRects = emptyList<RectF>()
    private var entries = emptyList<DockEntry>()
    private var gap: Int? = null
    private val density = resources.displayMetrics.density
    private var candidateFocus: Rect? = null
    var lightBackdrop: Boolean = !Prefs.isNightMode(context)
    private val backdropColor: Int
        get() = if (lightBackdrop) 0xFFCED1D6.toInt() else 0xFF171C25.toInt()

    init {
        isClickable = true
        isFocusable = true
        contentDescription = "Dock 编辑预览：长按排序，拖出松手移除"
        DockDragLongPress.attach(this) { x, y ->
            val index = itemAt(x, y)
            if (index >= 0) {
                parent?.requestDisallowInterceptTouchEvent(true)
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onPreviewLongPress?.invoke(index, itemShadow(index))
            }
        }
    }

    fun render(items: List<DockEntry>, nativeWidth: Int? = null) = render(items, nativeWidth, candidate = false)

    private fun render(items: List<DockEntry>, nativeWidth: Int?, candidate: Boolean) {
        val ctx = context.applicationContext
        val size = DockWindowSize.read(ctx)
        val heightPx = size.heightPx.coerceAtLeast(1)
        val layout = DockLayout(ctx).apply { applyAppearance() }
        val palette = layout.previewPalette(backdropColor)
        // 每次显式渲染刷新一次媒体读值，整批条目复用同一快照。
        CabinVolume.read(ctx, CabinVolume.MEDIA)
        val snapshot = DockSnapshots.capture(ctx, palette.darkIcons, preview = true)
        val iconPx = DockMetrics.iconSizePx(ctx)
        items.forEach { entry ->
            val mounted = DockCatalog.mount(ctx, entry, SilentDockHost, attachGestures = false, iconPx)
            mounted.widget.bind(mounted, snapshot)
            layout.addItem(mounted.view, mounted.span, mounted.separator, mounted.fixedWidthPx,
                mounted.flexMinPx, mounted.flexMaxPx, mounted.expandWidth)
        }
        layout.applyPalette(palette)
        val sampleWidth = if (candidate) {
            val slot = layout.getChildAt(0).layoutParams as DockLayout.Lp
            if (slot.flexMaxPx > 0) 336 else slot.fixedWidthPx
        } else nativeWidth
        val widthPx = sampleWidth ?: size.layoutWidthPx(context)
        layout.measure(MeasureSpec.makeMeasureSpec(widthPx, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(heightPx, MeasureSpec.EXACTLY))
        layout.layout(0, 0, widthPx, heightPx)

        // 位图上限只限制采样分辨率；条目仍按运行窗口尺寸排版。
        val bitmapScale = minOf(1f, 4096f / widthPx, 512f / heightPx)
        val next = Bitmap.createBitmap(
            (widthPx * bitmapScale).roundToInt().coerceAtLeast(1),
            (heightPx * bitmapScale).roundToInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        val scaleX = next.width.toFloat() / widthPx
        val scaleY = next.height.toFloat() / heightPx
        val canvas = Canvas(next)
        if (sampleWidth != null) canvas.drawColor(backdropColor)
        canvas.scale(scaleX, scaleY)
        layout.draw(canvas)

        fun View.bitmapBounds() = RectF(left * scaleX, top * scaleY, right * scaleX, bottom * scaleY)
        candidateFocus = if (items.size == 1 && layout.getChildAt(0) is DockIconView) {
            val icon = (layout.getChildAt(0) as DockIconView).image
            icon.bitmapBounds().clipToBitmap(next)
        } else null
        itemRects = (0 until layout.childCount).map { layout.getChildAt(it).bitmapBounds() }
        entries = items.toList()
        gap = null
        // 旧位图由 GC 回收，避免渲染线程仍在使用时被主动释放。
        bitmap = next
        updateTarget()
        invalidate()
    }

    /** Same factory, palette and state binding as the editing strip, at a compact display size. */
    fun candidateBitmap(entry: DockEntry): Bitmap {
        val sample = DockEditorPreviewView(context).apply { lightBackdrop = this@DockEditorPreviewView.lightBackdrop }
        sample.render(listOf(entry), nativeWidth = null, candidate = true)
        val image = requireNotNull(sample.bitmap)
        val crop = sample.candidateFocus
        return if (crop != null)
            Bitmap.createBitmap(image, crop.left, crop.top, crop.width(), crop.height()) else image
    }

    private fun RectF.clipToBitmap(image: Bitmap): Rect? =
        Rect().also(::roundOut).takeIf { it.intersect(0, 0, image.width, image.height) }

    private fun updateTarget() {
        val image = bitmap ?: return
        val availableW = (width - 16 * density).coerceAtLeast(1f)
        val availableH = (height - 16 * density).coerceAtLeast(1f)
        val scale = minOf(availableW / image.width, availableH / image.height)
        val w = image.width * scale
        val h = image.height * scale
        target.set((width - w) / 2f, (height - h) / 2f, (width + w) / 2f, (height + h) / 2f)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // 首次渲染早于布局，尺寸确定或变化后需同步绘制与拖拽命中区域。
        updateTarget()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val image = bitmap ?: return
        paint.color = backdropColor
        canvas.drawRoundRect(target, 10 * density, 10 * density, paint)
        canvas.drawBitmap(image, null, target, paint)
        if (entries.isEmpty()) {
            paint.color = 0xFF9AA1AE.toInt()
            paint.textSize = 15 * density
            val text = "长按上方控件，拖入这里添加"
            canvas.drawText(text, (width - paint.measureText(text)) / 2f, height / 2f + 5 * density, paint)
        }
        gap?.let { index ->
            val imageX = if (index <= 0) 0f else itemRects.getOrNull(index - 1)?.right ?: image.width.toFloat()
            val inset = density.coerceAtMost(target.width() / 2f)
            val x = target.left + (imageX / image.width * target.width()).coerceIn(inset, target.width() - inset)
            paint.color = context.getColor(R.color.settings_accent)
            paint.strokeWidth = 3 * density
            canvas.drawLine(x, target.top - 5 * density, x, target.bottom + 5 * density, paint)
        }
    }

    private fun itemAt(x: Float, y: Float): Int {
        val image = bitmap ?: return -1
        if (!target.contains(x, y)) return -1
        val imageX = (x - target.left) / target.width() * image.width
        return itemRects.indexOfFirst { imageX >= it.left && imageX < it.right }
    }

    private fun insertionAt(x: Float): Int {
        val image = bitmap ?: return 0
        val imageX = (x - target.left) / target.width() * image.width
        val index = itemRects.indexOfFirst { imageX < it.centerX() }
        return if (index < 0) entries.size else index
    }

    private fun itemShadow(index: Int): DragShadowBuilder = object : DragShadowBuilder(this) {
        private val bounds = itemRects[index]
        private val image = bitmap
        private val src = image?.let { bounds.clipToBitmap(it) }
        private val factor = (target.height() / (image?.height ?: 1)).coerceAtMost(1f)
        override fun onProvideShadowMetrics(size: Point, touch: Point) {
            size.set((bounds.width() * factor).roundToInt().coerceAtLeast(1),
                (bounds.height() * factor).roundToInt().coerceAtLeast(1))
            touch.set(size.x / 2, size.y / 2)
        }
        override fun onDrawShadow(canvas: Canvas) {
            if (image != null && src != null) {
                canvas.drawBitmap(image, src, Rect(0, 0, canvas.width, canvas.height), paint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean { super.performClick(); return true }

    override fun onDragEvent(event: DragEvent): Boolean {
        val item = event.localState as? DockEditorDrag ?: return false
        return when (event.action) {
            DragEvent.ACTION_DRAG_STARTED -> true
            DragEvent.ACTION_DRAG_ENTERED, DragEvent.ACTION_DRAG_LOCATION -> {
                val inside = target.contains(event.x, event.y)
                gap = if (inside) insertionAt(event.x) else null
                onHover?.invoke(item, inside)
                invalidate()
                true
            }
            DragEvent.ACTION_DRAG_EXITED -> { gap = null; onHover?.invoke(item, false); invalidate(); true }
            DragEvent.ACTION_DROP -> {
                onDrop?.invoke(item, if (target.contains(event.x, event.y)) insertionAt(event.x) else null)
                true
            }
            DragEvent.ACTION_DRAG_ENDED -> { gap = null; invalidate(); true }
            else -> true
        }
    }
}
