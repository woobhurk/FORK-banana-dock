package com.car.dockbar.ui

/** 仅规划占用宽度，不改变图标或文字尺寸。 */
internal data class DockWidthPlan(val fixedScale: Float, val cappedScale: Float, val flexWidth: Int, val startX: Float) {
    companion object {
        fun create(width: Int, fixedTotal: Int, cappedTotal: Int, hasFlex: Boolean, flexMin: Int, flexMax: Int): DockWidthPlan {
            val w = width.coerceAtLeast(0)
            val flex = if (hasFlex) (w - fixedTotal).coerceAtLeast(0)
                .coerceIn(flexMin, flexMax).coerceAtMost(w) else 0
            val remaining = w - flex
            val cappedScale = if (fixedTotal > remaining) remaining.toFloat() / fixedTotal else 1f
            val expanding = fixedTotal - cappedTotal
            val fixedScale = if (expanding > 0 && remaining > fixedTotal) {
                (remaining - cappedTotal).toFloat() / expanding
            } else cappedScale
            // 所有条目都到达宽度上限时，将剩余留白均分到两侧。
            val start = if (expanding == 0 && remaining > fixedTotal) (remaining - fixedTotal) / 2f else 0f
            return DockWidthPlan(fixedScale, cappedScale, flex, start)
        }
    }
}
