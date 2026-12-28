package com.car.dockbar.ui

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.RectShape
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.View.MeasureSpec
import android.view.WindowManager
import android.widget.LinearLayout
import com.car.dockbar.R
import com.car.dockbar.config.BackupGroup
import com.car.dockbar.dock.DockCatalog
import com.car.dockbar.dock.DockHost
import com.car.dockbar.dock.DockIconTheme
import com.car.dockbar.dock.DockMetrics
import com.car.dockbar.dock.DockSnapshots
import com.car.dockbar.dock.MountedEntry
import com.car.dockbar.media.CabinVolume
import com.car.dockbar.media.VolumeEvents
import com.car.dockbar.model.DockEntry
import com.car.dockbar.model.StatusBarItem
import com.car.dockbar.util.Logx
import com.car.dockbar.util.Prefs
import com.car.dockbar.vehicle.VehicleController
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/** 温度窗口透传触摸；相邻的控件窗口仅接收按钮区域内的手势。 */
internal class StatusBarOverlay(private val service: AccessibilityService) {
    private val main = Handler(Looper.getMainLooper())
    private val windowManager by lazy { service.getSystemService(Context.WINDOW_SERVICE) as WindowManager }
    private var screenSize: Point? = null
    private var started = false
    private var showing = false
    private var theme = DockIconTheme.DEFAULT_SOLID
    private var shadowEnabled = Prefs.DEFAULT_STATUS_BAR_SHADOW_ENABLED
    private var enabledButtons = emptyList<StatusBarItem>()
    private var temperature: BarWindow? = null
    private var buttons: ButtonStrip? = null
    private var volumePopup: VolumePopup? = null
    private var airDirectionPopup: AirDirectionPopup? = null
    private var seatPopup: SeatClimatePopup? = null
    private var observingVolume = false
    private val measurementPaint = StatusBarNumberStyle.paint(service)
    private val numberBounds = Rect()

    private data class ButtonSpec(val items: List<StatusBarItem>, val iconPx: Int, val theme: DockIconTheme)
    private data class ButtonStrip(
        val spec: ButtonSpec,
        val window: BarWindow,
        val divider: ShapeDrawable,
        val entries: List<MountedEntry>,
        val readouts: List<StatusBarValueButton>,
        val fixedWidth: Int,
    ) {
        var shadowEnabled: Boolean? = null
    }

    private val refreshTask = Runnable { refresh() }
    private val expiryCheck = Runnable { refresh() }
    private val vehicleListener: (VehicleController.State) -> Unit = { scheduleRefresh() }
    private val volumeListener: (Int) -> Unit = { scheduleRefresh() }
    private val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            Prefs.STATUS_BAR_TEMPERATURE_X_KEY, Prefs.STATUS_BAR_TEMPERATURE_Y_KEY -> {
                closePopups()
                scheduleRefresh()
            }
            "vehicle_api_enabled", "simulate" -> {
                VehicleController.connectPollingIfNeeded()
                scheduleRefresh()
            }
        }
    }
    private val backupListener: (Set<BackupGroup>) -> Unit = { groups ->
        if (BackupGroup.STATUS_BAR in groups || BackupGroup.APPEARANCE in groups) reloadSettings()
    }

    private val host = object : DockHost {
        override fun onGesture() = Unit
        override fun toggleAcFromDock() = Unit
        override fun toggleDualSyncFromDock() = Unit

        override fun showPopup(popup: String, anchor: View, gestureDownTime: Long?) {
            when (popup) {
                "volume" -> {
                    val panel = volumePopup ?: VolumePopup(service, theme, WINDOW_TYPE).also { volumePopup = it }
                    panel.toggle(anchor, gestureDownTime)
                }
                "airDirection" -> {
                    val panel = airDirectionPopup ?: AirDirectionPopup(service, theme, WINDOW_TYPE)
                        .also { airDirectionPopup = it }
                    panel.toggle(anchor, gestureDownTime)
                }
                "seatClimate" -> {
                    val panel = seatPopup ?: SeatClimatePopup(service, theme, WINDOW_TYPE).also { seatPopup = it }
                    panel.toggle(anchor, gestureDownTime)
                }
            }
        }
    }

    fun start() {
        if (started) return
        started = true
        Prefs.sp(service).registerOnSharedPreferenceChangeListener(preferenceListener)
        ConfigBackupUpdates.add(backupListener)
        reloadSettings()
    }

    fun reloadSettings() {
        if (!started) return
        if (!Prefs.statusBarEnabled(service)) {
            stopShowing()
            return
        }
        if (!showing) {
            showing = true
            VehicleController.addListener(vehicleListener)
            VehicleController.startPolling(service, this, statusBar = true)
        }
        val hidden = Prefs.statusBarHidden(service)
        enabledButtons = Prefs.statusBarOrder(service).filter { it.widget != null && it !in hidden }
        theme = Prefs.statusBarIconThemeOverride(service) ?: Prefs.dockIconTheme(service)
        shadowEnabled = Prefs.statusBarShadowEnabled(service)
        scheduleRefresh()
    }

    fun onConfigurationChanged() {
        screenSize = null
        removeWindows()
        scheduleRefresh()
    }

    fun stop() {
        if (!started) return
        started = false
        stopShowing()
        ConfigBackupUpdates.remove(backupListener)
        Prefs.sp(service).unregisterOnSharedPreferenceChangeListener(preferenceListener)
        screenSize = null
    }

    private fun stopShowing() {
        if (!showing) return
        showing = false
        VehicleController.stopPolling(this)
        VehicleController.removeListener(vehicleListener)
        main.removeCallbacks(refreshTask)
        removeWindows()
    }

    private fun scheduleRefresh() {
        if (!showing) return
        main.removeCallbacks(refreshTask)
        main.post(refreshTask)
    }

    private fun refresh() {
        if (!showing) return
        runCatching { render() }.onFailure {
            Logx.e("刷新状态栏失败", it)
            removeWindows()
        }
    }

    private fun render() {
        val screen = screenSize ?: DockPopupChrome.screenSize(windowManager).also { screenSize = it }
        if (screen.x <= 0 || screen.y <= 0) return
        val height = statusBarHeightPx().coerceIn(1, screen.y)
        val heightSpec = MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
        val savedX = Prefs.statusBarTemperatureXPx(service)
        val preferredX = savedX?.let {
            scaleCoordinate(it, Prefs.STATUS_BAR_TEMPERATURE_MAX_X_PX, screen.x - 1)
        } ?: defaultLeftPx(service, screen.x)
        val rightLimit = if (savedX == null) {
            scaleCoordinate(DEFAULT_RIGHT_LIMIT_REFERENCE_PX, Prefs.STATUS_BAR_TEMPERATURE_MAX_X_PX + 1, screen.x)
        } else screen.x
        val widthBudget = (rightLimit - (if (savedX == null) preferredX else 0)).coerceAtLeast(1)
        val items = enabledButtons.filter { it != StatusBarItem.VENT || VehicleController.state.seatVentVisible(driver = true) }
        val iconPx = minOf(dp(46), height * 4 / 5, widthBudget / (5 + 2 * items.size)).coerceAtLeast(1)
        val strip = buttonStrip(ButtonSpec(items, iconPx, theme))
        val showVolume = StatusBarItem.VOLUME in items
        if (strip != null) {
            updateButtonShadows(strip)
            val snapshot = DockSnapshots.capture(service, darkIcons = false, includeVolume = showVolume)
            for (entry in strip.entries) entry.widget.bind(entry, snapshot)
        }

        val now = SystemClock.elapsedRealtime()
        val readings = if (Prefs.vehicleApiEnabled(service) && !Prefs.simulate(service)) {
            VehicleController.sensorTemperatureSnapshot(now)
        } else null
        val label = temperature ?: BarWindow(TemperatureStatusView(service, iconPx, theme), touchable = false)
            .also { temperature = it }
        val temperatureView = label.view as TemperatureStatusView
        temperatureView.setIcons(theme, iconPx)
        temperatureView.setShadowEnabled(shadowEnabled)
        temperatureView.setTemperatures(readings?.ambientC.toLabel(), readings?.cabinC.toLabel())
        val numberSize = fitNumberSize(widthBudget, height, temperatureView, strip)
        temperatureView.numberSizePx = numberSize
        strip?.readouts?.forEach { it.numberSizePx = numberSize }

        strip?.window?.view?.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), heightSpec)
        val buttonsWidth = strip?.window?.view?.measuredWidth ?: 0
        val widthLimit = (widthBudget - buttonsWidth).coerceAtLeast(1)
        temperatureView.measure(MeasureSpec.makeMeasureSpec(widthLimit, MeasureSpec.AT_MOST), heightSpec)

        val width = temperatureView.measuredWidth + buttonsWidth
        val preferredY = scaleCoordinate(
            Prefs.statusBarTemperatureYPx(service), Prefs.STATUS_BAR_TEMPERATURE_MAX_Y_PX, screen.y - 1,
        )
        val x = preferredX.coerceIn(0, (rightLimit - width).coerceAtLeast(0))
        val y = preferredY.coerceIn(0, screen.y - height)
        label.place(x, y)
        strip?.window?.place(x + temperatureView.measuredWidth, y)
        observeVolume(showVolume)

        main.removeCallbacks(expiryCheck)
        readings?.nextExpiryAtMs?.let { main.postDelayed(expiryCheck, (it - now + 1L).coerceAtLeast(1L)) }
    }

    private fun fitNumberSize(width: Int, height: Int, label: TemperatureStatusView, strip: ButtonStrip?): Float {
        val preferred = StatusBarNumberStyle.preferredSizePx(service)
        measurementPaint.textSize = preferred
        val sample = "09–℃"
        measurementPaint.getTextBounds(sample, 0, sample.length, numberBounds)
        val baseline = StatusBarNumberStyle.baseline(height)
        val verticalScale = minOf(
            1f,
            baseline / (-numberBounds.top).coerceAtLeast(1),
            (height - baseline) / numberBounds.bottom.coerceAtLeast(1),
        ).coerceAtLeast(0.01f)
        measurementPaint.textSize = preferred * verticalScale

        // 按固定数值槽的宽度适配整栏字号，不随实际读数变化。
        val readouts = strip?.readouts.orEmpty()
        val numbersWidth = label.reservedReadingWidth(measurementPaint) +
            readouts.sumOf { it.reservedReadingWidth(measurementPaint).toDouble() }.toFloat()
        val available = width - label.fixedWidth - (strip?.fixedWidth ?: 0) - (readouts.size + 1)
        val horizontalScale = (available / numbersWidth.coerceAtLeast(1f)).coerceIn(0.01f, 1f)
        return measurementPaint.textSize * horizontalScale
    }

    private fun updateButtonShadows(strip: ButtonStrip) {
        if (strip.shadowEnabled == shadowEnabled) return
        strip.shadowEnabled = shadowEnabled
        StatusBarShadow.applyTo(service, strip.divider.paint, shadowEnabled)
        strip.window.view.invalidate()
        for (entry in strip.entries) {
            when (val view = entry.view) {
                is DockIconView -> view.setStatusBarShadowEnabled(shadowEnabled)
                is StatusBarValueButton -> view.setShadowEnabled(shadowEnabled)
            }
        }
    }

    private fun buttonStrip(spec: ButtonSpec): ButtonStrip? {
        if (buttons?.spec == spec) return buttons
        if (buttons != null) removeButtons()
        if (spec.items.isEmpty()) return null

        val dividerWidth = dp(1).coerceAtLeast(1)
        val startPadding = StatusBarShadow.radiusPx(service)
        val divider = ShapeDrawable(object : RectShape() {
            override fun draw(canvas: Canvas, paint: Paint) {
                val bounds = rect()
                // 只画原有分割线居中的三分之一，保持线宽与阴影设置。
                val inset = bounds.height() / 3f
                canvas.drawRect(bounds.left, bounds.top + inset, bounds.right, bounds.bottom - inset, paint)
            }
        }).apply {
            intrinsicWidth = dividerWidth
            intrinsicHeight = 1
            paint.color = 0x66FFFFFF
        }
        val bar = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            isBaselineAligned = false
            setPadding(startPadding, 0, 0, 0)
            dividerDrawable = divider
            dividerPadding = dp(6)
            showDividers = LinearLayout.SHOW_DIVIDER_BEGINNING or LinearLayout.SHOW_DIVIDER_MIDDLE
        }
        val iconSlotWidth = DockMetrics.compactSizePx(DockMetrics.SLOT_FIXED_PX, spec.iconPx)
        val entries = spec.items.map { item ->
            val widget = requireNotNull(item.widget)
            val entry = DockEntry("status_${item.id}", "builtin", widget.action, item.title, span = widget.span)
            DockCatalog.mount(
                service, entry, host, attachGestures = true, iconPx = spec.iconPx, iconTheme = spec.theme, compact = true,
            ).also {
                val width = if (it.view is StatusBarValueButton) LinearLayout.LayoutParams.WRAP_CONTENT else iconSlotWidth
                bar.addView(it.view, LinearLayout.LayoutParams(width, LinearLayout.LayoutParams.MATCH_PARENT))
            }
        }
        val readouts = entries.mapNotNull { it.view as? StatusBarValueButton }
        val fixedWidth = startPadding + entries.size * dividerWidth + (entries.size - readouts.size) * iconSlotWidth +
            readouts.sumOf(StatusBarValueButton::fixedWidth)
        return ButtonStrip(spec, BarWindow(bar, touchable = true), divider, entries, readouts, fixedWidth).also { buttons = it }
    }

    private fun observeVolume(observe: Boolean) {
        if (observingVolume == observe) return
        observingVolume = observe
        if (observe) {
            CabinVolume.addMediaShownListener(volumeListener)
            VolumeEvents.start(service, this)
        } else {
            CabinVolume.removeMediaShownListener(volumeListener)
            VolumeEvents.stop(this)
        }
    }

    private fun closePopups() {
        volumePopup?.destroy()
        volumePopup = null
        airDirectionPopup?.destroy()
        airDirectionPopup = null
        seatPopup?.destroy()
        seatPopup = null
    }

    private fun removeButtons() {
        closePopups()
        buttons?.window?.remove()
        buttons = null
    }

    private fun removeWindows() {
        main.removeCallbacks(expiryCheck)
        removeButtons()
        observeVolume(false)
        temperature?.remove()
        temperature = null
    }

    private fun statusBarHeightPx(): Int {
        val resources = service.resources
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id != 0) resources.getDimensionPixelSize(id) else dp(48)
    }

    private fun dp(value: Int): Int = (value * service.resources.displayMetrics.density).roundToInt()

    private fun Float?.toLabel(): String = this?.let { String.format(Locale.US, "%.1f℃", it) } ?: MISSING_TEMPERATURE

    private inner class BarWindow(val view: View, touchable: Boolean) {
        private val params = WindowManager.LayoutParams(
            0, 0, WINDOW_TYPE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            if (!touchable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) setFitInsetsTypes(0)
            else flags = flags or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            packageName = service.packageName
        }
        private var attached = false

        fun place(x: Int, y: Int) {
            val width = view.measuredWidth
            val height = view.measuredHeight
            if (attached && params.x == x && params.y == y && params.width == width && params.height == height) return
            params.x = x
            params.y = y
            params.width = width
            params.height = height
            if (attached) windowManager.updateViewLayout(view, params)
            else {
                windowManager.addView(view, params)
                attached = true
            }
        }

        fun remove() {
            if (!attached) return
            attached = false
            runCatching { windowManager.removeViewImmediate(view) }.onFailure { Logx.e("移除状态栏窗口失败", it) }
        }
    }

    private inner class TemperatureStatusView(
        context: Context,
        private var iconSize: Int,
        private var iconTheme: DockIconTheme,
    ) : View(context) {
        private val textPaint = StatusBarNumberStyle.paint(context)
        private val outdoorIconPaint = Paint(textPaint).apply { color = 0xFFFFD166.toInt() }
        private val cabinIconPaint = Paint(textPaint).apply { color = 0xFF9DDCFF.toInt() }
        private val iconGap = dp(7).toFloat()
        private val groupGap = dp(12).toFloat()
        private val sidePadding = dp(3).toFloat()
        private var outdoorIcon = loadIcon(R.drawable.ic_default_solid_status_temperature_outdoor)
        private var cabinIcon = loadIcon(R.drawable.ic_default_solid_status_temperature_cabin)
        private var ambientText = ""
        private var cabinText = ""
        private var shadowEnabled = true

        val fixedWidth get() = (iconSize + iconGap) * 2 + groupGap + sidePadding * 2
        var numberSizePx: Float
            get() = textPaint.textSize
            set(size) {
                if (textPaint.textSize == size) return
                textPaint.textSize = size
                requestLayout()
                invalidate()
            }

        fun setIcons(theme: DockIconTheme, size: Int) {
            if (iconTheme == theme && iconSize == size) return
            if (iconSize != size) {
                iconSize = size
                requestLayout()
            }
            iconTheme = theme
            outdoorIcon = loadIcon(R.drawable.ic_default_solid_status_temperature_outdoor)
            cabinIcon = loadIcon(R.drawable.ic_default_solid_status_temperature_cabin)
            invalidate()
        }

        fun setShadowEnabled(enabled: Boolean) {
            if (shadowEnabled == enabled) return
            shadowEnabled = enabled
            StatusBarShadow.applyTo(context, textPaint, enabled)
            StatusBarShadow.applyTo(context, outdoorIconPaint, enabled)
            StatusBarShadow.applyTo(context, cabinIconPaint, enabled)
            invalidate()
        }

        fun setTemperatures(ambient: String, cabin: String) {
            if (ambientText == ambient && cabinText == cabin) return
            ambientText = ambient
            cabinText = cabin
            contentDescription = "车外温度 $ambient，车内温度 $cabin"
            invalidate()
        }

        // 传感器范围为 -40～90℃；温度槽容纳负号、两位整数和一位小数。
        private fun readingSlotWidth(paint: Paint): Float = maxOf(
            StatusBarNumberStyle.digitsWidth(paint, 3) +
                paint.measureText("-") + paint.measureText(".") + paint.measureText("℃"),
            paint.measureText(MISSING_TEMPERATURE),
        )

        fun reservedReadingWidth(paint: Paint): Float = 2f * readingSlotWidth(paint)

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val totalWidth = fixedWidth + reservedReadingWidth(textPaint)
            setMeasuredDimension(
                resolveSize(ceil(totalWidth).toInt(), widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec),
            )
        }

        override fun onDraw(canvas: Canvas) {
            val saved = canvas.save()
            val slotWidth = readingSlotWidth(textPaint)
            val scale = (width / (fixedWidth + 2f * slotWidth)).coerceAtMost(1f)
            canvas.scale(scale, scale, 0f, height / 2f)
            val baseline = StatusBarNumberStyle.baseline(height)
            val iconCenterY = height / 2f
            var x = sidePadding
            drawIcon(canvas, outdoorIcon, x + iconSize / 2f, iconCenterY, outdoorIconPaint)
            x += iconSize + iconGap
            StatusBarNumberStyle.drawReading(canvas, ambientText, x, baseline, slotWidth, textPaint)
            x += slotWidth + groupGap
            drawIcon(canvas, cabinIcon, x + iconSize / 2f, iconCenterY, cabinIconPaint)
            x += iconSize + iconGap
            StatusBarNumberStyle.drawReading(canvas, cabinText, x, baseline, slotWidth, textPaint)
            canvas.restoreToCount(saved)
        }

        private fun loadIcon(resourceId: Int): Bitmap {
            val drawable = requireNotNull(context.getDrawable(iconTheme.drawable(resourceId)))
            // 透明度遮罩保留 Android 9 上的自定义颜色和黑色阴影。
            return Bitmap.createBitmap(iconSize, iconSize, Bitmap.Config.ALPHA_8).apply {
                density = Bitmap.DENSITY_NONE
                drawable.setBounds(0, 0, width, height)
                drawable.draw(Canvas(this))
            }
        }

        private fun drawIcon(canvas: Canvas, icon: Bitmap, centerX: Float, centerY: Float, paint: Paint) {
            canvas.drawBitmap(icon, centerX - icon.width / 2f, centerY - icon.height / 2f, paint)
        }
    }

    companion object {
        private const val WINDOW_TYPE = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        private const val MISSING_TEMPERATURE = "--℃"
        // 1920px 参考画面上原厂 AQS 从约 1772px 起，默认栏右侧留出约 20px。
        private const val DEFAULT_RIGHT_LIMIT_REFERENCE_PX = 1752

        fun defaultReferenceXPx(context: Context): Int {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val width = DockPopupChrome.screenSize(wm).x
            val maxX = Prefs.STATUS_BAR_TEMPERATURE_MAX_X_PX
            val left = defaultLeftPx(context.applicationContext, width)
            return scaleCoordinate(left, (width - 1).coerceAtLeast(1), maxX).coerceIn(0, maxX)
        }

        private fun defaultLeftPx(context: Context, width: Int): Int =
            width / 2 + StatusBarNumberStyle.clockHalfWidthPx + (20 * context.resources.displayMetrics.density).toInt()

        private fun scaleCoordinate(value: Int, fromMax: Int, toMax: Int): Int =
            (value * (toMax.toFloat() / fromMax)).roundToInt()
    }
}
