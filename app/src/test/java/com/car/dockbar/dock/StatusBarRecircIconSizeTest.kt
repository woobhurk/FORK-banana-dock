package com.car.dockbar.dock

import org.junit.Assert.assertEquals
import org.junit.Test

class StatusBarRecircIconSizeTest {
    @Test
    fun statusBarRecircIconPreservesScaleAcrossStatusBarHeights() {
        assertEquals(43, DockMetrics.statusBarRecircIconSizePx(38))
        assertEquals(36, DockMetrics.statusBarRecircIconSizePx(32))
        assertEquals(1, DockMetrics.statusBarRecircIconSizePx(1))
    }
}
