package com.car.dockbar.dock

import com.car.dockbar.R

fun bumpLevel(current: Int, direction: String): Int = when (direction) {
    "up" -> if (current >= 3) 0 else current + 1
    else -> if (current <= 0) 3 else current - 1
}

fun airDirectionIcon(bits: Int): Int = airDirectionIcon(bits, darkIcons = false)

fun airDirectionIcon(bits: Int, darkIcons: Boolean): Int {
    val face = bits and 0x1 != 0
    val foot = bits and 0x2 != 0
    val win = bits and 0x4 != 0
    return when {
        face && foot && win -> if (darkIcons) R.drawable.ic_default_solid_blowing_all_dark else R.drawable.ic_default_solid_blowing_all
        face && foot -> if (darkIcons) R.drawable.ic_default_solid_blowing_facefoot_dark else R.drawable.ic_default_solid_blowing_facefoot
        face && win -> if (darkIcons) R.drawable.ic_default_solid_blowing_face_and_window_dark else R.drawable.ic_default_solid_blowing_face_and_window
        foot && win -> if (darkIcons) R.drawable.ic_default_solid_blowing_foot_and_window_dark else R.drawable.ic_default_solid_blowing_foot_and_window
        face -> if (darkIcons) R.drawable.ic_default_solid_blowing_face_dark else R.drawable.ic_default_solid_blowing_face
        foot -> if (darkIcons) R.drawable.ic_default_solid_blowing_foot_dark else R.drawable.ic_default_solid_blowing_foot
        win -> if (darkIcons) R.drawable.ic_default_solid_blowing_window_dark else R.drawable.ic_default_solid_blowing_window
        else -> if (darkIcons) R.drawable.ic_default_solid_blowing_off_dark else R.drawable.ic_default_solid_blowing_off
    }
}

/** 空调电源明确关闭时使用三个方向均未选的停止图标。 */
fun airDirectionDisplayIcon(bits: Int, stopped: Boolean, darkIcons: Boolean): Int = when {
    stopped -> if (darkIcons) R.drawable.ic_default_solid_blowing_stopped_dark else R.drawable.ic_default_solid_blowing_stopped
    else -> airDirectionIcon(bits, darkIcons)
}

fun defrostFrontIcon(on: Boolean, darkIcons: Boolean): Int = when {
    on -> if (darkIcons) R.drawable.ic_default_solid_defrost_dark else R.drawable.ic_default_solid_defrost
    else -> if (darkIcons) R.drawable.ic_default_solid_defrost_off_dark else R.drawable.ic_default_solid_defrost_off
}

fun defrostRearIcon(on: Boolean, darkIcons: Boolean): Int = when {
    on -> if (darkIcons) R.drawable.ic_default_solid_rear_defrost_dark else R.drawable.ic_default_solid_rear_defrost
    else -> if (darkIcons) R.drawable.ic_default_solid_rear_defrost_off_dark else R.drawable.ic_default_solid_rear_defrost_off
}

fun lyricIcon(on: Boolean, darkIcons: Boolean): Int = when {
    on -> if (darkIcons) R.drawable.ic_default_solid_dock_lyrics_dark else R.drawable.ic_default_solid_dock_lyrics
    else -> if (darkIcons) R.drawable.ic_default_solid_dock_lyrics_off_dark else R.drawable.ic_default_solid_dock_lyrics_off
}

fun levelIcon(channel: String, level: Int, darkIcons: Boolean): Int {
    val step = level.coerceIn(0, 3)
    return when (channel) {
        "seatHeat" -> seatHeatIcon(step, darkIcons)
        "steeringHeat" -> steeringHeatIcon(step, darkIcons)
        else -> ventIcon(step, darkIcons)
    }
}

private fun ventIcon(level: Int, dark: Boolean): Int = when (level) {
    1 -> if (dark) R.drawable.ic_default_solid_seat_feng_01_dark else R.drawable.ic_default_solid_seat_feng_01
    2 -> if (dark) R.drawable.ic_default_solid_seat_feng_02_dark else R.drawable.ic_default_solid_seat_feng_02
    3 -> if (dark) R.drawable.ic_default_solid_seat_feng_03_dark else R.drawable.ic_default_solid_seat_feng_03
    else -> if (dark) R.drawable.ic_default_solid_seat_off_dark else R.drawable.ic_default_solid_seat_off
}

private fun seatHeatIcon(level: Int, dark: Boolean): Int = when (level) {
    1 -> if (dark) R.drawable.ic_default_solid_seat_hot_01_dark else R.drawable.ic_default_solid_seat_hot_01
    2 -> if (dark) R.drawable.ic_default_solid_seat_hot_02_dark else R.drawable.ic_default_solid_seat_hot_02
    3 -> if (dark) R.drawable.ic_default_solid_seat_hot_03_dark else R.drawable.ic_default_solid_seat_hot_03
    else -> if (dark) R.drawable.ic_default_solid_seat_off_dark else R.drawable.ic_default_solid_seat_off
}

private fun steeringHeatIcon(level: Int, dark: Boolean): Int = when (level) {
    1 -> if (dark) R.drawable.ic_default_solid_sw_heat_01_dark else R.drawable.ic_default_solid_sw_heat_01
    2 -> if (dark) R.drawable.ic_default_solid_sw_heat_02_dark else R.drawable.ic_default_solid_sw_heat_02
    3 -> if (dark) R.drawable.ic_default_solid_sw_heat_03_dark else R.drawable.ic_default_solid_sw_heat_03
    else -> if (dark) R.drawable.ic_default_solid_sw_heat_off_dark else R.drawable.ic_default_solid_sw_heat_off
}
