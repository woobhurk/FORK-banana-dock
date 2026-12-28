package com.car.dockbar.dock.widgets

import com.car.dockbar.dock.BindKind
import com.car.dockbar.dock.DockAction
import com.car.dockbar.dock.DockIconTheme
import com.car.dockbar.dock.DockMetrics
import com.car.dockbar.dock.DockSnapshot
import com.car.dockbar.dock.DockWidget
import com.car.dockbar.dock.GestureBinding
import com.car.dockbar.dock.HitTargets
import com.car.dockbar.dock.MountedEntry
import com.car.dockbar.dock.WidgetSpec
import com.car.dockbar.dock.DockWidgetToggle
import com.car.dockbar.dock.airDirectionDisplayIcon
import com.car.dockbar.dock.defrostFrontIcon
import com.car.dockbar.dock.defrostRearIcon
import com.car.dockbar.dock.levelIcon
import com.car.dockbar.dock.lyricIcon

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import com.car.dockbar.R
import com.car.dockbar.media.CabinVolume
import com.car.dockbar.model.Builtin
import com.car.dockbar.model.DockEntry
import com.car.dockbar.ui.DOCK_INACTIVE_ALPHA
import com.car.dockbar.ui.DockIconView
import com.car.dockbar.ui.DockMusicView
import com.car.dockbar.ui.DockValueView
import com.car.dockbar.ui.FanDockButton
import com.car.dockbar.ui.StatusBarValueButton
import com.car.dockbar.ui.VolumeDockButton
import com.car.dockbar.ui.mediaVolumeDescription
import com.car.dockbar.util.Prefs
import com.car.dockbar.vehicle.VehicleController.PowerState
import kotlin.math.roundToInt

private fun spec(
    builtin: Builtin,
    catalogIcon: Int,
    bindKind: BindKind = BindKind.NONE,
    lockSpan: Boolean = false,
    fixedWidthPx: Int = 0,
    flexMinPx: Int = 0,
    flexMaxPx: Int = 0,
    preserveColors: Boolean = false,
    arrowPx: Int = 0,
    arrowHitPx: Int = 0,
) = WidgetSpec(
    action = builtin.action,
    label = builtin.label,
    span = builtin.span,
    separatorBefore = builtin.separatorBefore,
    hint = builtin.hint,
    catalogIcon = catalogIcon,
    bindKind = bindKind,
    lockSpan = lockSpan,
    fixedWidthPx = fixedWidthPx,
    flexMinPx = flexMinPx,
    flexMaxPx = flexMaxPx,
    preserveColors = preserveColors,
    arrowPx = arrowPx,
    arrowHitPx = arrowHitPx,
)

private fun root(binding: GestureBinding) = linkedMapOf(HitTargets.ROOT to binding)

private fun tap(action: DockAction) = GestureBinding(tap = action)

private fun tapLong(tap: DockAction, longPress: DockAction) =
    GestureBinding(tap = tap, longPress = longPress)

private fun iconFor(action: String): Int = when (action) {
    "home" -> R.drawable.ic_default_solid_dock_home
    "music" -> R.drawable.ic_default_solid_music_note
    "lyric" -> R.drawable.ic_default_solid_dock_lyrics
    "volume" -> R.drawable.ic_default_solid_volume
    "settings" -> R.drawable.ic_default_solid_dock_car
    "app_drawer" -> R.drawable.ic_default_solid_dock_apps
    "air" -> R.drawable.ic_default_solid_blowing_facefoot
    "fan_combo" -> R.drawable.ic_default_solid_dock_fan
    "vent" -> R.drawable.ic_default_solid_seat_feng_03
    "seat" -> R.drawable.ic_default_solid_seat_open
    "seat_heat" -> R.drawable.ic_default_solid_seat_hot_03
    "recirc" -> R.drawable.ic_default_solid_ac_cycle_inner
    "defrost_front" -> R.drawable.ic_default_solid_defrost
    "defrost_rear" -> R.drawable.ic_default_solid_rear_defrost
    "steering_heat" -> R.drawable.ic_default_solid_sw_heat_03
    else -> R.drawable.ic_default_solid_dock_car
}

private fun iconWidget(
    builtin: Builtin,
    gestures: Map<String, GestureBinding>,
    bindKind: BindKind = BindKind.NONE,
    lockSpan: Boolean = false,
    preserveColors: Boolean = false,
): DockWidget = object : DockWidget {
    override val spec = spec(
        builtin, iconFor(builtin.action), bindKind, lockSpan,
        preserveColors = preserveColors,
    )
    override fun bind(mounted: MountedEntry, snapshot: DockSnapshot) {
        (mounted.view as? DockIconView)?.let { paintIcon(it, spec.bindKind, snapshot) }
    }
    override fun defaultGestures() = gestures
    override fun create(ctx: Context, entry: DockEntry, iconPx: Int, iconTheme: DockIconTheme, compact: Boolean): MountedEntry {
        val view = DockIconView(
            ctx, spec.catalogIcon, iconPx.coerceAtLeast(1), spec.preserveColors, iconTheme,
            statusBarColors = compact && (bindKind == BindKind.VENT || bindKind == BindKind.AIR || bindKind == BindKind.RECIRC),
        )
        return mounted(this, entry, view, linkedMapOf(HitTargets.ROOT to view), null)
    }
}

private fun comboWidget(
    builtin: Builtin,
    minus: DockAction,
    plus: DockAction,
    valueTap: DockAction,
    valueLong: DockAction,
    bindKind: BindKind,
    fixedWidthPx: Int = 0,
    arrowPx: Int = 0,
    arrowHitPx: Int = 0,
): DockWidget = object : DockWidget {
    override val spec = spec(
        builtin, iconFor(builtin.action), bindKind,
        fixedWidthPx = fixedWidthPx, arrowPx = arrowPx, arrowHitPx = arrowHitPx,
    )
    override fun bind(mounted: MountedEntry, snapshot: DockSnapshot) {
        val inactive = when (val value = mounted.hits[HitTargets.VALUE]) {
            is FanDockButton -> {
                value.render(
                    snapshot.fanLevel, snapshot.fanAuto, snapshot.darkIcons,
                    powerOff = snapshot.powerState == PowerState.OFF,
                )
                value.contentAlpha == DOCK_INACTIVE_ALPHA
            }
            is StatusBarValueButton -> {
                val fan = value.icon as? FanDockButton ?: return
                val level = fan.render(snapshot.fanLevel, snapshot.fanAuto, snapshot.darkIcons)
                value.setReading(level, fan.contentDescription, fan.contentAlpha)
                return
            }
            is DockValueView -> {
                val inactive = !snapshot.acOn
                val temp = if (bindKind == BindKind.TEMP_DRIVER) snapshot.driverTempC else snapshot.passengerTempC
                value.renderTemp(temp, inactive)
                inactive
            }
            else -> return
        }
        (mounted.hits[HitTargets.MINUS] as? DockIconView)?.setInactive(inactive)
        (mounted.hits[HitTargets.PLUS] as? DockIconView)?.setInactive(inactive)
    }
    override fun defaultGestures() = linkedMapOf(
        HitTargets.MINUS to tap(minus),
        HitTargets.PLUS to tap(plus),
        HitTargets.VALUE to tapLong(valueTap, valueLong),
    )
    override fun create(ctx: Context, entry: DockEntry, iconPx: Int, iconTheme: DockIconTheme, compact: Boolean): MountedEntry {
        if (compact && bindKind == BindKind.FAN) {
            val fan = FanDockButton(ctx, iconPx, iconTheme, statusBar = true)
            val button = StatusBarValueButton(ctx, fan, iconPx, digitCount = 1, placeholder = FanDockButton.UNKNOWN_LEVEL)
            return mounted(this, entry, button, mapOf(HitTargets.VALUE to button), null)
        }
        val value = if (bindKind == BindKind.FAN) FanDockButton(ctx, iconPx, iconTheme) else {
            val text = Prefs.textScale(ctx)
            DockValueView(ctx, 25f * text, 16f * text, 12f * text)
        }
        if (value is FanDockButton && !Prefs.dockWidgetToggleEnabled(ctx, DockWidgetToggle.FAN_SHOW_ARROWS)) {
            return mounted(
                this, entry, value, mapOf(HitTargets.VALUE to value), null,
                fixedWidthPx = DockMetrics.FAN_COMBO_VALUE_PX, expandWidth = false,
            )
        }
        val arrow = if (spec.arrowPx > 0) spec.arrowPx else iconPx
        val minusView = DockIconView(ctx, R.drawable.ic_default_solid_chevron_left, arrow, iconTheme = iconTheme).apply {
            contentDescription = "${spec.label}降低一档"
        }
        val plusView = DockIconView(ctx, R.drawable.ic_default_solid_chevron_right, arrow, iconTheme = iconTheme).apply {
            contentDescription = "${spec.label}增加一档"
        }
        val box = object : LinearLayout(ctx) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                if (spec.arrowHitPx > 0) {
                    val widthPx = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) {
                        spec.fixedWidthPx
                    } else MeasureSpec.getSize(widthMeasureSpec)
                    // 窄槽按设计比例分配点击区，边列不能挤掉中间的风量按钮。
                    val scale = widthPx.coerceAtMost(spec.fixedWidthPx).toFloat() / spec.fixedWidthPx
                    val sidePx = (spec.arrowHitPx * scale).roundToInt()
                        .coerceAtMost((widthPx - 1).coerceAtLeast(0) / 2)
                    val heightPx = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) {
                        arrow
                    } else MeasureSpec.getSize(heightMeasureSpec)
                    val arrowPx = minOf((arrow * scale).roundToInt(), sidePx, heightPx)
                    minusView.layoutParams.width = sidePx
                    plusView.layoutParams.width = sidePx
                    minusView.setIconSizePx(arrowPx)
                    plusView.setIconSizePx(arrowPx)
                }
                super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            }
        }.apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        if (spec.arrowHitPx > 0) {
            val side = LinearLayout.LayoutParams(spec.arrowHitPx, LinearLayout.LayoutParams.MATCH_PARENT)
            val middle = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            box.addView(minusView, side)
            box.addView(value, middle)
            box.addView(plusView, LinearLayout.LayoutParams(side))
        } else {
            val cell = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            box.addView(minusView, LinearLayout.LayoutParams(cell))
            box.addView(value, LinearLayout.LayoutParams(cell))
            box.addView(plusView, LinearLayout.LayoutParams(cell))
        }
        return mounted(
            this, entry, box,
            linkedMapOf(
                HitTargets.MINUS to minusView,
                HitTargets.VALUE to value,
                HitTargets.PLUS to plusView,
            ),
            value as? DockValueView,
        )
    }
}

private fun mounted(
    widget: DockWidget,
    entry: DockEntry,
    view: android.view.View,
    hits: Map<String, android.view.View>,
    valueView: DockValueView?,
    fixedWidthPx: Int = widget.spec.fixedWidthPx,
    expandWidth: Boolean = true,
) = MountedEntry(
    widget = widget,
    entry = entry,
    view = view,
    hits = hits,
    span = widget.spec.span,
    separator = widget.spec.separatorBefore,
    valueView = valueView,
    fixedWidthPx = fixedWidthPx,
    flexMinPx = widget.spec.flexMinPx,
    flexMaxPx = widget.spec.flexMaxPx,
    bindKind = widget.spec.bindKind,
    expandWidth = expandWidth,
)

private object VolumeWidget : DockWidget {
    override val spec = spec(Builtin.VOLUME, R.drawable.ic_default_solid_volume, BindKind.VOLUME)
    override fun defaultGestures() = root(tap(DockAction.ShowPopup("volume")))
    override fun bind(mounted: MountedEntry, snapshot: DockSnapshot) {
        val level = snapshot.volumeLevel
        when (val view = mounted.view) {
            is VolumeDockButton -> view.setLevel(level)
            is StatusBarValueButton -> view.setReading(level.toString(), mediaVolumeDescription(level))
        }
    }
    override fun create(ctx: Context, entry: DockEntry, iconPx: Int, iconTheme: DockIconTheme, compact: Boolean): MountedEntry {
        val view = if (compact) {
            val icon = DockIconView(ctx, spec.catalogIcon, iconPx, iconTheme = iconTheme, statusBarColors = true)
            // 槽宽按挂载时的媒体上限确定；音量查询无可用上限时按常用两位数预留。
            val max = CabinVolume.cachedMediaLevel(ctx).max
            val digits = max.takeIf { it > 1 }?.toString()?.length ?: 2
            StatusBarValueButton(ctx, icon, iconPx, digitCount = digits)
        } else VolumeDockButton(ctx, iconPx, iconTheme)
        return mounted(this, entry, view, linkedMapOf(HitTargets.ROOT to view), null)
    }
}

private object MusicWidget : DockWidget {
    override val spec = spec(
        Builtin.MUSIC, iconFor("music"), BindKind.MUSIC,
        flexMinPx = DockMetrics.MUSIC_MIN_WIDTH_PX,
        flexMaxPx = DockMetrics.MUSIC_MAX_WIDTH_PX,
    )
    override fun defaultGestures() = linkedMapOf(
        HitTargets.ROOT to tapLong(DockAction.OpenPlayer, DockAction.ToggleLyric),
        HitTargets.PLAY to tap(DockAction.PlayPause),
        HitTargets.NEXT to tap(DockAction.MediaNext),
    )
    override fun bind(mounted: MountedEntry, snapshot: DockSnapshot) {
        val music = mounted.view as? DockMusicView ?: return
        if (snapshot.mediaHasSession) {
            music.render(snapshot.mediaTitle, snapshot.mediaArtist, snapshot.mediaArt, snapshot.mediaPlaying)
        } else {
            music.renderEmpty()
        }
    }
    override fun create(ctx: Context, entry: DockEntry, iconPx: Int, iconTheme: DockIconTheme, compact: Boolean): MountedEntry {
        val view = DockMusicView(
            ctx, Prefs.dockHeightPx(ctx), Prefs.textScale(ctx), Prefs.iconScale(ctx),
        )
        return mounted(
            this, entry, view,
            linkedMapOf(
                HitTargets.ROOT to view,
                HitTargets.PLAY to view.btnPlay,
                HitTargets.NEXT to view.btnNext,
            ),
            null,
        )
    }
}

internal object AppWidget : DockWidget {
    override val spec = WidgetSpec(
        action = "app", label = "", span = 1, separatorBefore = false, hint = "",
        catalogIcon = R.drawable.ic_apps,
    )
    override fun defaultGestures() = root(tap(DockAction.LaunchThisEntry))
    override fun create(ctx: Context, entry: DockEntry, iconPx: Int, iconTheme: DockIconTheme, compact: Boolean): MountedEntry {
        val view = DockIconView(ctx, 0, DockMetrics.appIconSizePx(iconPx), iconTheme = iconTheme)
        runCatching { view.setDynamic(ctx.packageManager.getApplicationIcon(entry.action)) }
            .onFailure { runCatching { view.setIcon(R.drawable.ic_default_solid_dock_car) } }
        return mounted(this, entry, view, linkedMapOf(HitTargets.ROOT to view), null)
            .copy(span = entry.span.coerceIn(1, 6), separator = false)
    }
}

internal class MissingWidget(action: String) : DockWidget {
    override val spec = WidgetSpec(
        action = action, label = "", span = 1, separatorBefore = false, hint = "",
        catalogIcon = R.drawable.ic_default_solid_dock_car,
    )
    override fun defaultGestures() = emptyMap<String, GestureBinding>()
    override fun create(ctx: Context, entry: DockEntry, iconPx: Int, iconTheme: DockIconTheme, compact: Boolean): MountedEntry {
        val view = DockIconView(ctx, R.drawable.ic_default_solid_dock_car, iconPx, iconTheme = iconTheme)
        return mounted(this, entry, view, emptyMap(), null)
    }
}

internal object BuiltinWidgets {
    val all: List<DockWidget> = listOf(
        iconWidget(Builtin.HOME, root(GestureBinding(tap = DockAction.GoHome, longPress = DockAction.OpenRecents))),
        MusicWidget,
        iconWidget(Builtin.LYRIC, root(tapLong(DockAction.ToggleLyric, DockAction.OpenThisApp)), BindKind.LYRIC, lockSpan = true, preserveColors = true),
        VolumeWidget,
        iconWidget(Builtin.SETTINGS, root(tapLong(DockAction.OpenCarSettings, DockAction.OpenDockSettings))),
        iconWidget(Builtin.APP_DRAWER, root(tapLong(DockAction.ShowPopup("appDrawer"), DockAction.OpenAppDrawerSettings))),
        comboWidget(
            Builtin.TEMP_DRIVER_COMBO,
            DockAction.TempStep(true, -1), DockAction.TempStep(true, 1),
            DockAction.ToggleAcFromDock, DockAction.ShowPopup("temperatureDriver"),
            BindKind.TEMP_DRIVER,
        ),
        comboWidget(
            Builtin.TEMP_PASSENGER_COMBO,
            DockAction.TempStep(false, -1), DockAction.TempStep(false, 1),
            DockAction.ToggleAcFromDock, DockAction.ShowPopup("temperaturePassenger"),
            BindKind.TEMP_PASSENGER,
        ),
        comboWidget(
            Builtin.FAN_COMBO,
            DockAction.FanStep(-1), DockAction.FanStep(1),
            DockAction.ToggleFanAuto, DockAction.OpenAirPanel,
            BindKind.FAN,
            fixedWidthPx = DockMetrics.FAN_COMBO_FIXED_WIDTH_PX,
            arrowPx = DockMetrics.FAN_COMBO_ARROW_PX,
            arrowHitPx = DockMetrics.FAN_COMBO_ARROW_HIT_PX,
        ),
        iconWidget(Builtin.AIR, root(tapLong(DockAction.ToggleAirflow, DockAction.ShowPopup("airDirection"))), BindKind.AIR, preserveColors = true),
        iconWidget(Builtin.VENT, root(tapLong(DockAction.ToggleSeatVent, DockAction.ShowPopup("seatClimate"))), BindKind.VENT, preserveColors = true),
        iconWidget(Builtin.SEAT_HEAT, root(tapLong(DockAction.LevelBump("seatHeat", "down"), DockAction.LevelBump("seatHeat", "up"))), BindKind.SEAT_HEAT, preserveColors = true),
        iconWidget(Builtin.RECIRC, root(tap(DockAction.ToggleRecirc)), BindKind.RECIRC),
        iconWidget(Builtin.SEAT, root(tap(DockAction.ShowPopup("seat")))),
        iconWidget(Builtin.DEFROST_FRONT, root(tap(DockAction.ToggleDefrostFront)), BindKind.DEFROST_FRONT, preserveColors = true),
        iconWidget(Builtin.DEFROST_REAR, root(tap(DockAction.ToggleDefrostRear)), BindKind.DEFROST_REAR, preserveColors = true),
        iconWidget(Builtin.STEERING_HEAT, root(tapLong(DockAction.LevelBump("steeringHeat", "down"), DockAction.LevelBump("steeringHeat", "up"))), BindKind.STEERING_HEAT, preserveColors = true),
    )
}

private fun paintIcon(view: DockIconView, kind: BindKind, snapshot: DockSnapshot) {
    when (kind) {
        BindKind.RECIRC -> {
            val inside = snapshot.recircInside
            view.setIcon(
                if (inside) R.drawable.ic_default_solid_ac_cycle_inner else R.drawable.ic_default_solid_ac_cycle_outer,
            )
            view.contentDescription = if (inside) "内循环，点击切换外循环" else "外循环，点击切换内循环"
        }
        BindKind.AIR -> {
            val power = snapshot.powerState
            val stopped = power == PowerState.OFF
            view.setIcon(airDirectionDisplayIcon(snapshot.airDirection, stopped, snapshot.darkIcons))
            view.setInactive(stopped)
            view.contentDescription = when (power) {
                PowerState.ON -> "空调电源已开，短按关闭，长按调风向"
                PowerState.OFF -> "空调电源已关，短按开启，长按调风向"
                PowerState.UNKNOWN -> "空调电源状态未知，短按不猜状态，长按调风向"
            }
        }
        BindKind.DEFROST_FRONT -> {
            view.setIcon(defrostFrontIcon(snapshot.defrostFront, snapshot.darkIcons))
            view.setInactive(!snapshot.defrostFront)
        }
        BindKind.DEFROST_REAR -> {
            view.setIcon(defrostRearIcon(snapshot.defrostRear, snapshot.darkIcons))
            view.setInactive(!snapshot.defrostRear)
        }
        BindKind.LYRIC -> {
            view.setIcon(lyricIcon(snapshot.lyricOn, snapshot.darkIcons))
            view.setInactive(!snapshot.lyricOn)
        }
        BindKind.VENT -> {
            view.visibility = if (snapshot.driverVentVisible) View.VISIBLE else View.GONE
            if (snapshot.seatHeat > 0) {
                view.setIcon(levelIcon("seatHeat", snapshot.seatHeat, snapshot.darkIcons))
                view.contentDescription = "主驾座椅加热 ${snapshot.seatHeat} 档"
            } else {
                view.setIcon(levelIcon("vent", snapshot.seatVent, snapshot.darkIcons))
                view.contentDescription = if (snapshot.seatVent > 0) "主驾座椅通风 ${snapshot.seatVent} 档"
                    else "主驾座椅通风和加热关闭"
            }
        }
        BindKind.SEAT_HEAT -> {
            view.setIcon(levelIcon("seatHeat", snapshot.seatHeat, snapshot.darkIcons))
        }
        BindKind.STEERING_HEAT -> {
            view.visibility = if (snapshot.steeringHeatVisible) View.VISIBLE else View.GONE
            view.setIcon(levelIcon("steeringHeat", snapshot.steeringHeat, snapshot.darkIcons))
            view.setInactive(snapshot.steeringHeat <= 0)
        }
        else -> Unit
    }
}
