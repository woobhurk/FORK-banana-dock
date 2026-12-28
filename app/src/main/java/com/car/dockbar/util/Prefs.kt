package com.car.dockbar.util

import android.content.Context
import android.content.SharedPreferences
import com.car.dockbar.config.VehicleChannels.AC_MAX_KEY
import com.car.dockbar.dock.DockIconTheme
import com.car.dockbar.dock.DockWidgetToggle
import com.car.dockbar.model.StatusBarItem

/**
 * 全部用户配置集中在这里，键名稳定，方便车机上直接改 XML 或用调试页改。
 */
object Prefs {
    private const val NAME = "dock_prefs"
    internal const val DOCK_ICON_THEME_KEY = "dock_icon_theme"

    fun sp(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    // 与配置导入共用同一把锁，防止单项保存插入校验、提交或还原之间。
    internal val portableWriteLock = Any()
    private inline fun editPortable(ctx: Context, change: SharedPreferences.Editor.() -> Unit) {
        synchronized(portableWriteLock) {
            val editor = sp(ctx).edit()
            editor.change()
            editor.apply()
        }
    }

    // ---------------- 悬浮窗 ----------------
    fun overlayEnabled(ctx: Context) = sp(ctx).getBoolean("overlay_enabled", true)
    fun setOverlayEnabled(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("overlay_enabled", v).apply()

    /** 未选择过时保留原厂显隐与 Banana 的原有启停设置；此值不是原厂状态读回。 */
    fun useOriginalDock(ctx: Context) = sp(ctx).getBoolean("use_original_dock", true)

    /** 收到原厂回执后同时保存选择和 Banana Dock 的启停，避免重启时状态不一致。 */
    fun saveDockSelection(ctx: Context, useOriginal: Boolean) = sp(ctx).edit()
        .putBoolean("use_original_dock", useOriginal)
        .putBoolean("overlay_enabled", !useOriginal)
        .apply()

    /** 悬浮窗宽度（px）。0 = 自动铺满屏幕宽度 */
    fun dockWidthPx(ctx: Context) = sp(ctx).getInt("dock_width_px", 1920)
    fun setDockWidthPx(ctx: Context, v: Int) = sp(ctx).edit().putInt("dock_width_px", v).apply()

    /** 悬浮窗高度（px） */
    fun dockHeightPx(ctx: Context): Int = sp(ctx).getInt("dock_height_px", 128)
    fun setDockHeightPx(ctx: Context, v: Int) = sp(ctx).edit().putInt("dock_height_px", v).apply()

    /** Dock 到屏幕底边的偏移量（px） */
    fun dockMarginPx(ctx: Context) = sp(ctx).getInt("dock_margin_px", 0)
    fun setDockMarginPx(ctx: Context, v: Int) = sp(ctx).edit().putInt("dock_margin_px", v).apply()

    /**
     * 车机屏幕高度（px）。固定按车机实际分辨率 1080 走，不去问系统。
     * 只用于"贴底部"时算 y 坐标。
     */
    fun screenHeightPx(ctx: Context) = sp(ctx).getInt("screen_height_px", 1080)
    fun setScreenHeightPx(ctx: Context, v: Int) = sp(ctx).edit().putInt("screen_height_px", v).apply()

    /** 整个悬浮窗的透明度 0..1 */
    fun windowAlpha(ctx: Context) = sp(ctx).getFloat("window_alpha", 1f)
    fun setWindowAlpha(ctx: Context, v: Float) = sp(ctx).edit().putFloat("window_alpha", v).apply()

    // ---------------- 状态栏 ----------------
    internal const val STATUS_BAR_TEMPERATURE_X_KEY = "status_bar_temperature_x_px"
    internal const val STATUS_BAR_TEMPERATURE_Y_KEY = "status_bar_temperature_y_px"
    internal const val STATUS_BAR_ORDER_KEY = "status_bar_order"
    internal const val STATUS_BAR_ENABLED_KEY = "status_bar_tools_enabled"
    internal const val DEFAULT_STATUS_BAR_ENABLED = true
    internal const val STATUS_BAR_HIDDEN_KEY = "status_bar_hidden"
    internal const val STATUS_BAR_ICON_THEME_KEY = "status_bar_icon_theme"
    internal const val STATUS_BAR_SHADOW_KEY = "status_bar_shadow_enabled"
    internal const val DEFAULT_STATUS_BAR_SHADOW_ENABLED = true
    internal const val STATUS_BAR_TEMPERATURE_MAX_X_PX = 1920 - 1
    internal const val STATUS_BAR_TEMPERATURE_MAX_Y_PX = 1080 - 1

    /** 未保存横坐标时跟随原厂时钟右侧。 */
    internal fun statusBarTemperatureXPx(ctx: Context): Int? =
        sp(ctx).getInt(STATUS_BAR_TEMPERATURE_X_KEY, -1).takeIf { it >= 0 }
            ?.coerceAtMost(STATUS_BAR_TEMPERATURE_MAX_X_PX)

    internal fun statusBarTemperatureYPx(ctx: Context): Int =
        sp(ctx).getInt(STATUS_BAR_TEMPERATURE_Y_KEY, 0).coerceIn(0, STATUS_BAR_TEMPERATURE_MAX_Y_PX)

    internal fun setStatusBarTemperatureXPx(ctx: Context, px: Int) =
        sp(ctx).edit().putInt(STATUS_BAR_TEMPERATURE_X_KEY, px).apply()

    internal fun setStatusBarTemperatureYPx(ctx: Context, px: Int) =
        sp(ctx).edit().putInt(STATUS_BAR_TEMPERATURE_Y_KEY, px).apply()

    internal fun statusBarOrder(ctx: Context) =
        StatusBarItem.order(StatusBarItem.read(sp(ctx).getString(STATUS_BAR_ORDER_KEY, null)))

    internal fun setStatusBarOrder(ctx: Context, items: List<StatusBarItem>) = editPortable(ctx) {
        putString(STATUS_BAR_ORDER_KEY, StatusBarItem.toJson(StatusBarItem.order(items)).toString())
    }

    internal fun statusBarHidden(ctx: Context) =
        StatusBarItem.hidden(StatusBarItem.read(sp(ctx).getString(STATUS_BAR_HIDDEN_KEY, null)))

    internal fun setStatusBarHidden(ctx: Context, items: Collection<StatusBarItem>) = editPortable(ctx) {
        putString(STATUS_BAR_HIDDEN_KEY, StatusBarItem.toJson(StatusBarItem.hidden(items)).toString())
    }

    internal fun statusBarIconThemeOverride(ctx: Context): DockIconTheme? =
        DockIconTheme.fromId(sp(ctx).getString(STATUS_BAR_ICON_THEME_KEY, null))

    internal fun setStatusBarIconTheme(ctx: Context, theme: DockIconTheme?) =
        editPortable(ctx) { putString(STATUS_BAR_ICON_THEME_KEY, theme?.id) }

    internal fun statusBarEnabled(ctx: Context): Boolean =
        sp(ctx).getBoolean(STATUS_BAR_ENABLED_KEY, DEFAULT_STATUS_BAR_ENABLED)

    internal fun setStatusBarEnabled(ctx: Context, enabled: Boolean) =
        editPortable(ctx) { putBoolean(STATUS_BAR_ENABLED_KEY, enabled) }

    internal fun statusBarShadowEnabled(ctx: Context): Boolean =
        sp(ctx).getBoolean(STATUS_BAR_SHADOW_KEY, DEFAULT_STATUS_BAR_SHADOW_ENABLED)

    internal fun setStatusBarShadowEnabled(ctx: Context, enabled: Boolean) =
        editPortable(ctx) { putBoolean(STATUS_BAR_SHADOW_KEY, enabled) }

    internal fun resetStatusBar(ctx: Context) = editPortable(ctx) {
        remove(STATUS_BAR_TEMPERATURE_X_KEY)
        remove(STATUS_BAR_TEMPERATURE_Y_KEY)
        remove(STATUS_BAR_ORDER_KEY)
        remove(STATUS_BAR_HIDDEN_KEY)
        remove(STATUS_BAR_ICON_THEME_KEY)
        remove(STATUS_BAR_ENABLED_KEY)
        remove(STATUS_BAR_SHADOW_KEY)
    }

    // ---------------- Dock 组件 ----------------
    internal fun dockWidgetToggleEnabled(ctx: Context, toggle: DockWidgetToggle): Boolean =
        sp(ctx).getBoolean(toggle.key, toggle.defaultEnabled)

    internal fun setDockWidgetToggleEnabled(ctx: Context, toggle: DockWidgetToggle, enabled: Boolean) =
        editPortable(ctx) { putBoolean(toggle.key, enabled) }

    // ---------------- Dock 外观 ----------------
    /** 圆角半径（px），默认 0；外观页滑条保存到 corner_radius_px_square。 */
    fun cornerRadiusPx(ctx: Context) = sp(ctx).getInt("corner_radius_px_square", 0)
    fun setCornerRadiusPx(ctx: Context, v: Int) =
        sp(ctx).edit().putInt("corner_radius_px_square", v).apply()

    /** 是否画分组竖分隔线 */
    fun showSeparators(ctx: Context) = sp(ctx).getBoolean("show_separators", true)
    fun setShowSeparators(ctx: Context, v: Boolean) = editPortable(ctx) { putBoolean("show_separators", v) }

    /** 图标缩放系数（独立于文字） */
    fun iconScale(ctx: Context) = sp(ctx).getFloat("icon_scale", 1f)
    fun setIconScale(ctx: Context, v: Float) = editPortable(ctx) { putFloat("icon_scale", v) }

    internal fun dockIconTheme(ctx: Context): DockIconTheme =
        DockIconTheme.fromId(sp(ctx).getString(DOCK_ICON_THEME_KEY, null)) ?: DockIconTheme.DEFAULT_SOLID

    internal fun setDockIconTheme(ctx: Context, theme: DockIconTheme) =
        editPortable(ctx) { putString(DOCK_ICON_THEME_KEY, theme.id) }

    /** 文字缩放系数（独立于图标） */
    fun textScale(ctx: Context) = sp(ctx).getFloat("text_scale", 1f)
    fun setTextScale(ctx: Context, v: Float) = editPortable(ctx) { putFloat("text_scale", v) }

    /** 强调色（激活态，如内循环开启 / 通风开启） */
    fun accentColor(ctx: Context, fallback: Int = 0xFF4EA1FF.toInt()) = sp(ctx).getInt("accent_color", fallback)
    fun setAccentColor(ctx: Context, v: Int) = sp(ctx).edit().putInt("accent_color", v).apply()

    // ---------------- 行为 ----------------
    /** 模拟模式：不连车控，用内置假数据，方便在没有车机的环境调 UI */
    fun simulate(ctx: Context) = sp(ctx).getBoolean("simulate", false)
    fun setSimulate(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("simulate", v).apply()


    // ---------------- 跳转入口 ----------------
    // ---- 跳转入口默认值：来自车机实测日志，用户可在配置页覆盖 ----
    // 注意 getString(key, null) ?: DEF 的写法：显式存空串会返回空串，仍可清空
    private val DEF_SETTINGS_PKG get() = com.car.dockbar.util.IntentLauncher.DEF_SETTINGS_PKG
    private val DEF_SETTINGS_CLS get() = com.car.dockbar.util.IntentLauncher.DEF_SETTINGS_CLS
    private val DEF_HVAC_PKG get() = com.car.dockbar.util.IntentLauncher.DEF_HVAC_PKG
    private val DEF_HVAC_CLS get() = com.car.dockbar.util.IntentLauncher.DEF_HVAC_CLS
    private val DEF_SEAT_PKG get() = com.car.dockbar.util.IntentLauncher.DEF_SEAT_PKG
    private val DEF_SEAT_CLS get() = com.car.dockbar.util.IntentLauncher.DEF_SEAT_CLS

    /** ③ 车机设置 App：包名 / Activity */
    fun settingsPkg(ctx: Context) = sp(ctx).getString("settings_pkg", null) ?: DEF_SETTINGS_PKG
    fun settingsCls(ctx: Context) = sp(ctx).getString("settings_cls", null) ?: DEF_SETTINGS_CLS
    fun settingsAction(ctx: Context) = sp(ctx).getString("settings_action", null) ?: ""

    /** ⑬ 座椅设置入口 */
    fun seatPkg(ctx: Context) = sp(ctx).getString("seat_pkg", null) ?: DEF_SEAT_PKG
    fun seatCls(ctx: Context) = sp(ctx).getString("seat_cls", null) ?: DEF_SEAT_CLS
    fun seatAction(ctx: Context) = sp(ctx).getString("seat_action", null) ?: ""

    /**
     * 座椅深链 extra：车机日志里没有抓到独立的座椅 Activity，
     * 座椅页其实是空调 App 内部的子页。这里把 extra 透传给空调 Activity，
     * 一旦知道空调 App 用于选中座椅页的 key/value，填在这里即可直达座椅页。
     */
    fun seatExtraKey(ctx: Context) = sp(ctx).getString("seat_extra_key", null) ?: ""
    fun seatExtraVal(ctx: Context) = sp(ctx).getString("seat_extra_val", null) ?: ""

    /** ⑦ 空调风向 / ⑤⑩ 温度点击打开的面板 */
    fun airDirPkg(ctx: Context) = sp(ctx).getString("airdir_pkg", null) ?: DEF_HVAC_PKG
    fun airDirCls(ctx: Context) = sp(ctx).getString("airdir_cls", null) ?: DEF_HVAC_CLS
    fun airDirAction(ctx: Context) = sp(ctx).getString("airdir_action", null) ?: ""

    /**
     * 最近任务（后台应用列表）的入口包名。
     * 车机上实测是 `com.geely.recents`（日志里出现过「前台 com.geely.recents」）。
     * D01「返回桌面」长按时打开它。
     */
    fun recentsPkg(ctx: Context) = sp(ctx).getString("recents_pkg", null) ?: com.car.dockbar.util.IntentLauncher.DEF_RECENTS_PKG
    fun setRecentsPkg(ctx: Context, v: String) =
        sp(ctx).edit().putString("recents_pkg", v.trim()).apply()

    fun recentsCls(ctx: Context) = sp(ctx).getString("recents_cls", null) ?: ""
    fun setRecentsCls(ctx: Context, v: String) =
        sp(ctx).edit().putString("recents_cls", v.trim()).apply()

    fun putString(ctx: Context, key: String, value: String) =
        sp(ctx).edit().putString(key, value).apply()

    // ---------------- 温度换算 ----------------
    /** 温度索引 1 对应的摄氏温度 */
    fun tempBase(ctx: Context) = sp(ctx).getFloat("temp_base", 17.5f)
    fun setTempBase(ctx: Context, v: Float) = sp(ctx).edit().putFloat("temp_base", v).apply()

    /**
     * Dock 温度箭头每次调节的摄氏步长，保存在 `temp_step_v3`，默认 0.5℃。
     * 历史 `temp_step_v2` 值不参与读取。
     */
    fun tempStep(ctx: Context) = sp(ctx).getFloat("temp_step_v3", 0.5f)
    fun setTempStep(ctx: Context, v: Float) = sp(ctx).edit().putFloat("temp_step_v3", v).apply()

    /** 第一次读到车外温度时：高于 25℃ 是否打开主驾座椅通风。 */
    fun autoSeatVentHot(ctx: Context) = sp(ctx).getBoolean("auto_seat_vent_hot", true)
    fun setAutoSeatVentHot(ctx: Context, v: Boolean) =
        sp(ctx).edit().putBoolean("auto_seat_vent_hot", v).apply()

    /** 第一次读到车外温度时：低于 15℃ 是否打开主驾和副驾座椅加热。 */
    fun autoSeatHeatCold(ctx: Context) = sp(ctx).getBoolean("auto_seat_heat_cold", true)
    fun setAutoSeatHeatCold(ctx: Context, v: Boolean) =
        sp(ctx).edit().putBoolean("auto_seat_heat_cold", v).apply()

    /** 有效车外温度处理后设置完成标记，仅执行一次。 */
    fun ambientSeatDone(ctx: Context) = sp(ctx).getBoolean("ambient_seat_once", false)
    fun setAmbientSeatDone(ctx: Context, v: Boolean) =
        sp(ctx).edit().putBoolean("ambient_seat_once", v).apply()

    /**
     * AUTO 风道档位（1..5 档）。
     * 本车 AUTO 风道有 5 档，对应 0x10020201..05。
     */
    fun fanAutoLevel(ctx: Context) = sp(ctx).getInt("fan_auto_level", 3)
    fun setFanAutoLevel(ctx: Context, v: Int) = sp(ctx).edit().putInt("fan_auto_level", v).apply()

    /** 索引起点（默认 1） */
    fun tempIndexBase(ctx: Context) = sp(ctx).getInt("temp_index_base", 1)
    fun setTempIndexBase(ctx: Context, v: Int) = sp(ctx).edit().putInt("temp_index_base", v).apply()

    // ---------------- 记忆上次空调设定温度 ----------------
    /** 最近一次有效的主驾温度设定；null 表示尚无历史值 */
    fun lastDriverTempC(ctx: Context): Float? {
        val prefs = sp(ctx)
        if (!prefs.contains("last_temp_driver_c")) return null
        return prefs.getFloat("last_temp_driver_c", Float.NaN).takeIf { it.isFinite() && it in 5f..45f }
    }
    fun setLastDriverTempC(ctx: Context, v: Float) =
        sp(ctx).edit().putFloat("last_temp_driver_c", v).apply()

    /** 最近一次有效的副驾温度设定；null 表示尚无历史值 */
    fun lastPassengerTempC(ctx: Context): Float? {
        val prefs = sp(ctx)
        if (!prefs.contains("last_temp_passenger_c")) return null
        return prefs.getFloat("last_temp_passenger_c", Float.NaN).takeIf { it.isFinite() && it in 5f..45f }
    }
    fun setLastPassengerTempC(ctx: Context, v: Float) =
        sp(ctx).edit().putFloat("last_temp_passenger_c", v).apply()

    // ---------------- 温度极值显示（HI / LO） ----------------
    /**
     * 低于等于该温度显示 LO。
     * 默认 15.5℃ —— 与车机 HvacConstants.TEMP_C_MIN="15.5" / MIN_SHOW_TAMP="LO" 一致。
     */
    fun tempMinC(ctx: Context) = sp(ctx).getFloat("temp_min_c", 15.5f)
    fun setTempMinC(ctx: Context, v: Float) = sp(ctx).edit().putFloat("temp_min_c", v).apply()

    /**
     * 高于等于该温度显示 HI。
     * 默认 28.5℃ —— 与车机 HvacConstants.TEMP_C_MAX="28.5" / MAX_SHOW_TAMP="HI" 一致。
     */
    fun tempMaxC(ctx: Context) = sp(ctx).getFloat("temp_max_c", 28.5f)
    fun setTempMaxC(ctx: Context, v: Float) = sp(ctx).edit().putFloat("temp_max_c", v).apply()

    // ---------------- 车控诊断开关（排查闪退用） ----------------
    /**
     * 历史CX11部分固件出现过原生回调崩溃；当前本车的按需风量、AC、循环、风向、座椅、除霜和方向盘状态回调已短时验证。
     * 未配置时默认订阅除主副驾温度外的照片所示原厂通道；保留崩溃熔断和轮询兜底。
     */
    fun vehicleWatcherEnabled(ctx: Context) = sp(ctx).getBoolean("vehicle_watcher_enabled", false)
    fun setVehicleWatcherEnabled(ctx: Context, v: Boolean) =
        sp(ctx).edit().putBoolean("vehicle_watcher_enabled", v).apply()

    /**
     * 旧温度监听默认值保持true，兼容既有配置和依赖回调的车型，不隐式改变用户开关。
     * 主动浮点读取由日常通道配置或临时验证显式启用；历史原生风险不等于所有车机不可用。
     */
    fun vehicleTempWatcherEnabled(ctx: Context) =
        sp(ctx).getBoolean("vehicle_temp_watcher_enabled", true)

    fun setVehicleTempWatcherEnabled(ctx: Context, v: Boolean) =
        sp(ctx).edit().putBoolean("vehicle_temp_watcher_enabled", v).apply()

    private const val HVAC_EVENT_KEYS_PREF = "hvac_event_keys"

    internal val SEAT_CLIMATE_EVENT_KEYS = setOf("seat_vent", "seat_heat", "seat_heat_passenger")

    // 仅允许已开放的车控同步通道；旧监听开关与日常配置互不改写。
    private val HVAC_EVENT_KEYS = setOf(
        "fan_manual", "fan_auto", "ac", AC_MAX_KEY, "temp_driver", "temp_passenger", "recirc", "air_direction",
        "seat_vent_passenger", "defrost_front", "defrost_rear", "steering_heat"
    ) + SEAT_CLIMATE_EVENT_KEYS

    private val DEFAULT_HVAC_EVENT_KEYS = setOf(
        "fan_manual", "fan_auto", "ac", AC_MAX_KEY, "recirc", "air_direction",
        "seat_vent_passenger", "defrost_front", "defrost_rear", "steering_heat"
    ) + SEAT_CLIMATE_EVENT_KEYS

    /** 未保存时使用默认通道；已保存的选择由设置页维护。 */
    fun hvacEventKeys(ctx: Context): Set<String> =
        sp(ctx).getStringSet(HVAC_EVENT_KEYS_PREF, DEFAULT_HVAC_EVENT_KEYS).orEmpty()
            .filterTo(mutableSetOf()) { it in HVAC_EVENT_KEYS }

    fun setHvacEventKeys(ctx: Context, keys: Set<String>) =
        sp(ctx).edit().putStringSet(HVAC_EVENT_KEYS_PREF, keys.filterTo(mutableSetOf()) {
            it in HVAC_EVENT_KEYS
        }).apply()
    /** 应用用户在设置页主动选择的默认通道。 */
    fun resetHvacEventKeys(ctx: Context) = setHvacEventKeys(ctx, DEFAULT_HVAC_EVENT_KEYS)

    /** 有崩溃证据或启动早期连续异常时清空日常可选通道；稳定且无证据时保持用户选择。 */
    internal fun suspendHvacEventsAfterCrash(ctx: Context, hasEvidence: Boolean, earlyStreak: Int): Boolean {
        if ((!hasEvidence && earlyStreak < 1) || hvacEventKeys(ctx).isEmpty()) return false
        setHvacEventKeys(ctx, emptySet())
        return true
    }

    /** 是否启用系统媒体接口（MediaSession / 通知使用权）。关闭可确认是不是媒体通道导致闪退 */
    fun mediaEnabled(ctx: Context) = sp(ctx).getBoolean("media_enabled", true)
    fun setMediaEnabled(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("media_enabled", v).apply()

    // ---------------- 车控 API 隔离开关 ----------------
    /**
     * 关闭后不初始化车控通道，也不调用厂商接口；车控状态保留最近缓存值。
     * 此开关可用于判断崩溃是否与车控接口有关。
     */
    fun vehicleApiEnabled(ctx: Context) = sp(ctx).getBoolean("vehicle_api_enabled", true)
    fun setVehicleApiEnabled(ctx: Context, v: Boolean) =
        sp(ctx).edit().putBoolean("vehicle_api_enabled", v).apply()

    /** 是否允许通过 Customize 浮点通道写入温度；默认开启，崩溃保护会停止写入。 */
    fun tempCustomizeWriteEnabled(ctx: Context) = sp(ctx).getBoolean("temp_customize_write", true)
    fun setTempCustomizeWriteEnabled(ctx: Context, v: Boolean) =
        sp(ctx).edit().putBoolean("temp_customize_write", v).apply()

    /**
     * 调温实体按键的 keycode。
     *
     * 为什么需要：温度通道 `0x10060100` 在 CX11 上 `isFunctionSupported=notavailable`
     * （HAL 只开放通知、不开放写入，`CONTROL_CAR_CLIMATE` 又是 signature 级授不了），
     * 所以车控 API 写不进去。但**实体按键能调温度** —— 说明按键走的是输入子系统。
     * shell 在 input 组 + 本机 adb 免认证 → `input keyevent <keycode>` 等价于按实体键。
     *
     * 默认 -1 = 未配置。用主界面「★ 抓实体按键」抓到真实 keycode 后填进来，
     * 或用「模拟 keyevent」盲试（会连带读温度回调验证）。
     */
    fun tempKeyCode(ctx: Context, driver: Boolean) =
        sp(ctx).getInt(if (driver) "temp_keycode_driver" else "temp_keycode_passenger", -1)

    fun setTempKeyCode(ctx: Context, driver: Boolean, v: Int) =
        sp(ctx).edit().putInt(if (driver) "temp_keycode_driver" else "temp_keycode_passenger", v).apply()


    // ---------------- 日志联网上传 ----------------
    /**
     * 是否把日志上传到 [com.car.dockbar.util.LogUploader.endpoint]。
     * 默认开启：用户本次需求就是「上传给 AI 直接排查」，装完即可生效。
     * 主界面可随时关闭，关闭后不会再上传任何内容。
     */
    fun logUploadEnabled(ctx: Context) = sp(ctx).getBoolean("log_upload_enabled", true)
    fun setLogUploadEnabled(ctx: Context, v: Boolean) =
        sp(ctx).edit().putBoolean("log_upload_enabled", v).apply()

    /** 上传地址（POST JSON）。空 = 用 LogUploader.DEFAULT_URL */
    fun logUploadUrl(ctx: Context) = sp(ctx).getString("log_upload_url", "") ?: ""
    fun setLogUploadUrl(ctx: Context, v: String) =
        sp(ctx).edit().putString("log_upload_url", v.trim()).apply()

    /** 设备标识（首次使用时生成并固定，便于区分多台车） */
    fun logDeviceId(ctx: Context) = sp(ctx).getString("log_device_id", "") ?: ""
    fun setLogDeviceId(ctx: Context, v: String) =
        sp(ctx).edit().putString("log_device_id", v).apply()

    // ---------------- 自动降级（安全模式阶梯） ----------------
    /** 连续崩溃保护等级：App 在上次会话未稳定运行时递增，稳定运行后清零。 */
    fun safeLevel(ctx: Context) = sp(ctx).getInt("safe_level", 0)
    fun setSafeLevel(ctx: Context, v: Int) =
        sp(ctx).edit().putInt("safe_level", v.coerceIn(0, 4)).apply()

    /** 当前 App 版本号（versionName）。 */
    fun appVersion(ctx: Context): String = runCatching {
        val pm = ctx.packageManager
        val info = if (android.os.Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo(ctx.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(ctx.packageName, 0)
        }
        info.versionName ?: ""
    }.getOrElse { "" }

    /** 上次运行的版本号；版本变化时重置崩溃降级状态。 */
    fun lastVersion(ctx: Context) = sp(ctx).getString("last_version", "") ?: ""
    fun setLastVersion(ctx: Context, v: String) =
        sp(ctx).edit().putString("last_version", v).apply()

    /**
     * 车控「写入」总开关。默认开；一旦检测到连续崩溃就自动关（见 App.onCreate）。
     *
     * ★ 为什么单独设一个开关：setFunctionValue 是厂商私有 HAL 通道，本项目靠反射调用，
     *   传错 value 时厂商 native 库可能直接 abort —— **native 崩溃 Java 层兜不住**
     *   （`runCatching` / `UncaughtExceptionHandler` 都拦不住 SIGSEGV/SIGABRT）。
     *   所以崩过一次就必须立刻停止写入，只保留读取，保证 App 还能正常用。
     */
    fun vehicleWriteEnabled(ctx: Context) = sp(ctx).getBoolean("vehicle_write_enabled", true)
    fun setVehicleWriteEnabled(ctx: Context, v: Boolean) =
        sp(ctx).edit().putBoolean("vehicle_write_enabled", v).apply()

    // ---------------- Dock 条目（图标自定义增删） ----------------
    /** Dock 条目的 JSON 数组；空串 = 用默认布局 */
    fun entriesJson(ctx: Context) = sp(ctx).getString("dock_entries_json", "") ?: ""
    fun setEntriesJson(ctx: Context, v: String) = editPortable(ctx) { putString("dock_entries_json", v) }

    const val DOCK_LONG_PRESS_MIN_MS = 200L
    const val DOCK_LONG_PRESS_MAX_MS = 1000L

    fun dockLongPressDelayMs(ctx: Context) =
        sp(ctx).getLong("dock_long_press_delay_ms", 350L)
            .coerceIn(DOCK_LONG_PRESS_MIN_MS, DOCK_LONG_PRESS_MAX_MS)

    fun setDockLongPressDelayMs(ctx: Context, v: Long) = editPortable(ctx) {
        putLong("dock_long_press_delay_ms", v.coerceIn(DOCK_LONG_PRESS_MIN_MS, DOCK_LONG_PRESS_MAX_MS))
    }

    /** 车机设置右侧应用面板的快捷应用 JSON 数组 */
    fun appDrawerAppsJson(ctx: Context) = sp(ctx).getString("app_drawer_apps_json", "") ?: ""
    fun setAppDrawerAppsJson(ctx: Context, v: String) =
        editPortable(ctx) { putString("app_drawer_apps_json", v) }

    /**
     * 座椅记忆位置的本地记录（1/2/3，0 表示尚无记录），供车机通道无有效读数时显示。
     * 车机通道读数有效时优先使用车机值（见 [VehicleController.readSeatMemoryIndex]）。
     */
    fun seatMemoryIndex(ctx: Context) = sp(ctx).getInt("seat_memory_index", 0)
    fun setSeatMemoryIndex(ctx: Context, v: Int) =
        sp(ctx).edit().putInt("seat_memory_index", v).apply()

    // ---------------- 显示/隐藏 状态机 & 动画 ----------------
    /**
     * 淡入淡出时长（ms）。对齐吉利 oneOS Dock 的 350ms。
     */
    fun fadeDurationMs(ctx: Context) = sp(ctx).getLong("fade_duration_ms", 350L)
    fun setFadeDurationMs(ctx: Context, v: Long) = editPortable(ctx) { putLong("fade_duration_ms", v) }

    /**
     * 歌名和歌手滚到开头或结尾后，停住再反向的时间（毫秒）。
     * 0 表示立刻反向。设置页按 [MUSIC_SCROLL_HOLD_STEP_MS] 步进，最大 [MUSIC_SCROLL_HOLD_MAX_MS]。
     */
    const val MUSIC_SCROLL_HOLD_STEP_MS = 100L
    const val MUSIC_SCROLL_HOLD_MAX_MS = 5000L
    fun musicScrollHoldMs(ctx: Context) =
        sp(ctx).getLong("music_scroll_hold_ms", 2000L).coerceIn(0L, MUSIC_SCROLL_HOLD_MAX_MS)
    fun setMusicScrollHoldMs(ctx: Context, v: Long) =
        editPortable(ctx) { putLong("music_scroll_hold_ms", v.coerceIn(0L, MUSIC_SCROLL_HOLD_MAX_MS)) }

    // ---------------- 底部上滑临时显示 Dock ----------------
    /**
     * Dock 被「打开时隐藏名单」里的应用藏起来后，从屏幕底部往上滑 → 临时显示 Dock
     * 若干毫秒 → 自动再藏起来。
     *
     * 实现方式：屏幕最底部常驻一条透明「手势条」窗口（只在 Dock 隐藏时挂载）接这个上滑。
     */
    fun swipeShowDockEnabled(ctx: Context) = sp(ctx).getBoolean("swipe_show_dock", true)
    fun setSwipeShowDockEnabled(ctx: Context, v: Boolean) =
        editPortable(ctx) { putBoolean("swipe_show_dock", v) }

    /** 临时显示时长（ms），默认 5000 */
    fun swipeShowDockMs(ctx: Context) = sp(ctx).getLong("swipe_show_dock_ms", 5000L)
    fun setSwipeShowDockMs(ctx: Context, v: Long) =
        editPortable(ctx) { putLong("swipe_show_dock_ms", v) }

    /** 手势条高度（px），默认 64 —— 会挡住该区域的点击，越小越好 */
    fun swipeShowDockStripPx(ctx: Context) = sp(ctx).getInt("swipe_show_dock_strip_px", 64)
    fun setSwipeShowDockStripPx(ctx: Context, v: Int) =
        sp(ctx).edit().putInt("swipe_show_dock_strip_px", v).apply()

    // ---------------- 打开时隐藏 Dock 的应用名单 ----------------
    /** 兼容入口；默认名单和缓存的包名集合统一由 DockBlacklistDefaults 管理。 */
    val DEFAULT_DOCK_HIDE: List<Pair<String, String>>
        get() = DockBlacklistDefaults.apps

    /** v4 之后 Dock 只使用这一份黑名单：命中则隐藏，不命中则显示。 */
    fun dockHideApps(ctx: Context): Set<String> =
        DockBlacklistPreferences.read(sp(ctx))

    fun setDockHideApps(ctx: Context, pkgs: Set<String>) = synchronized(portableWriteLock) {
        DockBlacklistPreferences.write(sp(ctx), pkgs)
    }

    /** 该包名在前台时是否要**隐藏** Dock；v4 之后只看单一黑名单。 */
    fun isDockHideApp(ctx: Context, pkg: String): Boolean {
        if (pkg.isBlank()) return false
        return DockBlacklistRules.shouldHide(pkg, dockHideApps(ctx))
    }

    /** 名单里某个包名的显示名（不在默认名单里的自定义应用就用包名本身） */
    fun dockHideLabel(pkg: String): String =
        DEFAULT_DOCK_HIDE.firstOrNull { it.first == pkg }?.second ?: pkg

    /** 显示时轻微上移的位移（px），吉利 animSlideAlpha 是 alpha + translationY 组合 */
    fun slideOffsetPx(ctx: Context) = sp(ctx).getInt("slide_offset_px", 24)
    fun setSlideOffsetPx(ctx: Context, v: Int) = sp(ctx).edit().putInt("slide_offset_px", v).apply()

    // ---------------- 底色与日夜模式 ----------------
    /** true = 跟随系统深浅色自动切换底色 */
    fun bgFollowNight(ctx: Context) = sp(ctx).getBoolean("bg_follow_night", true)
    fun setBgFollowNight(ctx: Context, v: Boolean) = editPortable(ctx) { putBoolean("bg_follow_night", v) }

    /**
     * 白天底色透明度 0..100（0 = 完全不透明，100 = 完全透明）。
     * 默认 30 → 底部白色 alpha ≈ 178（0xB2）。
     */
    fun dayBgTransparency(ctx: Context) = sp(ctx).getInt("bg_transparency_day", 30)
    fun setDayBgTransparency(ctx: Context, v: Int) =
        editPortable(ctx) { putInt("bg_transparency_day", v.coerceIn(0, 100)) }

    /**
     * 夜间底色透明度 0..100（0 = 完全不透明，100 = 完全透明）。
     * 默认 15 → 底部黑色 alpha ≈ 217（0xD9）。
     */
    fun nightBgTransparency(ctx: Context) = sp(ctx).getInt("bg_transparency_night", 15)
    fun setNightBgTransparency(ctx: Context, v: Int) =
        editPortable(ctx) { putInt("bg_transparency_night", v.coerceIn(0, 100)) }

    /**
     * 当前生效的底色 RGB（纯白 / 纯黑，跟随日夜）。
     */
    fun bgSolidRgb(ctx: Context): Int {
        val night = bgFollowNight(ctx) && isNightMode(ctx)
        return if (night) 0x000000 else 0xFFFFFF
    }

    /**
     * 当前生效的底色渐变色标：[起点(全透), 中点, 终点(最浓)]。
     *
     * 起点 alpha = 0（顶部最透），终点 alpha 由「底色透明度」反算：
     *   alpha = (100 - 透明度%) * 255 / 100
     */
    fun currentGradientColors(ctx: Context): IntArray {
        val night = bgFollowNight(ctx) && isNightMode(ctx)
        val rgb = bgSolidRgb(ctx)
        val transparency = if (night) nightBgTransparency(ctx) else dayBgTransparency(ctx)
        val maxA = ((100 - transparency) * 255 / 100).coerceIn(0, 255)
        return intArrayOf(
            rgb,
            ((maxA / 2) shl 24) or rgb,
            (maxA shl 24) or rgb
        )
    }

    /** 背景形态（四选一互斥）；未保存时默认为渐变。 */
    fun bgMode(ctx: Context): com.car.dockbar.ui.BgMode {
        val saved = sp(ctx).getString("bg_mode", null)
        return if (!saved.isNullOrEmpty()) com.car.dockbar.ui.BgMode.of(saved)
        else com.car.dockbar.ui.BgMode.GRADIENT
    }

    fun setBgMode(ctx: Context, m: com.car.dockbar.ui.BgMode) = editPortable(ctx) { putString("bg_mode", m.key) }

    /** 透明叠层试验：灰度 0 = 黑，100 = 白；透明度 100 = 完全透明。 */
    fun overlayGrayLevel(ctx: Context) = sp(ctx).getInt("overlay_gray_level", 50).coerceIn(0, 100)
    fun setOverlayGrayLevel(ctx: Context, v: Int) =
        editPortable(ctx) { putInt("overlay_gray_level", v.coerceIn(0, 100)) }
    fun overlayTransparency(ctx: Context) = sp(ctx).getInt("overlay_transparency", 50).coerceIn(0, 100)
    fun setOverlayTransparency(ctx: Context, v: Int) =
        editPortable(ctx) { putInt("overlay_transparency", v.coerceIn(0, 100)) }

    /**
     * 纯色模式下的底色 ARGB（整条一个颜色）。
     */
    fun solidBgColor(ctx: Context): Int {
        val night = bgFollowNight(ctx) && isNightMode(ctx)
        val rgb = bgSolidRgb(ctx)
        val transparency = if (night) nightBgTransparency(ctx) else dayBgTransparency(ctx)
        val a = ((100 - transparency) * 255 / 100).coerceIn(0, 255)
        return (a shl 24) or rgb
    }

    /** 系统是否处于深色（夜间）模式 */
    fun isNightMode(ctx: Context): Boolean {
        val ref = ctx.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK
        return ref == android.content.res.Configuration.UI_MODE_NIGHT_YES
    }

    // =====================================================================
    // 歌词悬浮窗（融合自 LyricFloat「车机歌词悬浮窗」）
    // =====================================================================

    /** 歌词悬浮窗总开关（与 Dock 相互独立） */
    fun lyricEnabled(ctx: Context) = sp(ctx).getBoolean("lyric_enabled", false)
    fun setLyricEnabled(ctx: Context, v: Boolean) =
        sp(ctx).edit().putBoolean("lyric_enabled", v).apply()

    /** 背景不透明度 0(全透明) ~ 100(全黑) */
    fun lyricAlpha(ctx: Context) = sp(ctx).getInt("lyric_alpha", 40)
    fun setLyricAlpha(ctx: Context, v: Int) = editPortable(ctx) { putInt("lyric_alpha", v) }

    /** 歌词字号 sp */
    fun lyricTextSize(ctx: Context) = sp(ctx).getInt("lyric_text_size", 26)
    fun setLyricTextSize(ctx: Context, v: Int) = editPortable(ctx) { putInt("lyric_text_size", v) }

    /** 普通行颜色 ARGB */
    fun lyricTextColor(ctx: Context) = sp(ctx).getInt("lyric_text_color", 0xFFE6E6E6.toInt())
    fun setLyricTextColor(ctx: Context, v: Int) =
        editPortable(ctx) { putInt("lyric_text_color", v) }

    /** 当前行（高亮）颜色 ARGB */
    fun lyricHlColor(ctx: Context) = sp(ctx).getInt("lyric_hl_color", 0xFFFFD54F.toInt())
    fun setLyricHlColor(ctx: Context, v: Int) =
        editPortable(ctx) { putInt("lyric_hl_color", v) }

    /** 显示行数 1~10，默认 10 */
    fun lyricLineCount(ctx: Context): Int {
        val v = sp(ctx).getInt("lyric_line_count", 10)
        return v.coerceIn(1, 10)
    }

    fun setLyricLineCount(ctx: Context, v: Int) =
        editPortable(ctx) { putInt("lyric_line_count", v.coerceIn(1, 10)) }

    /** 歌词时间轴偏移 ms（±3000，200 步进） */
    fun lyricOffsetMs(ctx: Context) = sp(ctx).getInt("lyric_offset_ms", 0)
    fun setLyricOffsetMs(ctx: Context, v: Int) =
        editPortable(ctx) { putInt("lyric_offset_ms", v.coerceIn(-3000, 3000)) }

    /** 锁定 = 整窗点击穿透（FLAG_NOT_TOUCHABLE），点窗口等于点它下面的内容 */
    fun lyricLocked(ctx: Context) = sp(ctx).getBoolean("lyric_locked", false)
    fun setLyricLocked(ctx: Context, v: Boolean) =
        editPortable(ctx) { putBoolean("lyric_locked", v) }

    /** 窗口宽度 dp 160~1200 */
    fun lyricWinW(ctx: Context): Int =
        sp(ctx).getInt("lyric_win_w", 340).coerceIn(160, 1200)

    fun setLyricWinW(ctx: Context, v: Int) =
        sp(ctx).edit().putInt("lyric_win_w", v.coerceIn(160, 1200)).apply()

    /** 窗口高度 dp，0 = 自适应内容，80~800 */
    fun lyricWinH(ctx: Context): Int {
        val v = sp(ctx).getInt("lyric_win_h", 560)
        if (v == 0) return 0
        return v.coerceIn(80, 800)
    }

    fun setLyricWinH(ctx: Context, v: Int) =
        sp(ctx).edit().putInt("lyric_win_h", if (v == 0) 0 else v.coerceIn(80, 800)).apply()

    /** 窗口位置（px，由拖动保存） */
    fun lyricX(ctx: Context) = sp(ctx).getInt("lyric_pos_x", 40)
    fun setLyricX(ctx: Context, v: Int) = sp(ctx).edit().putInt("lyric_pos_x", v).apply()

    fun lyricY(ctx: Context) = sp(ctx).getInt("lyric_pos_y", 120)
    fun setLyricY(ctx: Context, v: Int) = sp(ctx).edit().putInt("lyric_pos_y", v).apply()

    /** 追加的广播 action（换行分隔），空 = 只用默认列表 */
    fun lyricActions(ctx: Context) = sp(ctx).getString("lyric_actions", "") ?: ""
    fun setLyricActions(ctx: Context, v: String) =
        sp(ctx).edit().putString("lyric_actions", v).apply()

    /** 元数据字段映射：0=标准(TITLE=歌名,ARTIST=歌手) 1=车机错位(ARTIST=歌名,ALBUM=歌手) */
    fun lyricMapMode(ctx: Context) = sp(ctx).getInt("lyric_map_mode", 1)
    fun setLyricMapMode(ctx: Context, v: Int) = sp(ctx).edit().putInt("lyric_map_mode", v).apply()

    /** 是否允许联网找歌词 */
    fun lyricOnline(ctx: Context) = sp(ctx).getBoolean("lyric_online", true)
    fun setLyricOnline(ctx: Context, v: Boolean) =
        sp(ctx).edit().putBoolean("lyric_online", v).apply()

    /** 歌词源：0=自动 1=网易云 2=LRCLIB 3=自定义 */
    fun lyricSource(ctx: Context) = sp(ctx).getInt("lyric_source", 0)
    fun setLyricSource(ctx: Context, v: Int) = sp(ctx).edit().putInt("lyric_source", v).apply()

    /** 自定义歌词接口模板，需含 {title}/{artist} */
    fun lyricUrl(ctx: Context) = sp(ctx).getString("lyric_url", "") ?: ""
    fun setLyricUrl(ctx: Context, v: String) = sp(ctx).edit().putString("lyric_url", v).apply()

    /** 开机自启歌词悬浮窗 */
    fun lyricBoot(ctx: Context) = sp(ctx).getBoolean("lyric_boot", false)
    fun setLyricBoot(ctx: Context, v: Boolean) =
        sp(ctx).edit().putBoolean("lyric_boot", v).apply()

    /** 歌词悬浮窗预设色板（普通行 / 高亮行各一套） */
    val LYRIC_COLOR_PRESETS = intArrayOf(
        0xFFFFFFFF.toInt(), // 白
        0xFFFFD54F.toInt(), // 金黄
        0xFF4DD0E1.toInt(), // 青
        0xFF81C784.toInt(), // 绿
        0xFFF48FB1.toInt(), // 粉
        0xFFFFA726.toInt()  // 橙
    )
}
