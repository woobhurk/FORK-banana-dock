package com.car.dockbar.dock

import com.car.dockbar.model.Builtin

/** 组件开关按内置控件归属，同一声明用于设置页和备份字段白名单。 */
internal enum class DockWidgetToggle(
    val widget: Builtin,
    val key: String,
    val backupName: String,
    val label: String,
    val defaultEnabled: Boolean,
) {
    FAN_SHOW_ARROWS(Builtin.FAN_COMBO, "dock_fan_show_arrows", "fanShowArrows", "显示增减箭头", false),
}
