package com.car.dockbar.model

import org.junit.Assert.assertEquals
import org.junit.Test

class StatusBarItemTest {
    @Test
    fun defaultOrderIncludesRecirculationAfterSeatVent() {
        assertEquals(
            listOf(
                StatusBarItem.TEMPERATURE,
                StatusBarItem.VOLUME,
                StatusBarItem.FAN,
                StatusBarItem.AIR,
                StatusBarItem.VENT,
                StatusBarItem.RECIRC,
            ),
            StatusBarItem.order(emptyList()),
        )
    }

    @Test
    fun existingOrdersAppendAndPersistRecirculation() {
        assertEquals(
            listOf(
                StatusBarItem.TEMPERATURE,
                StatusBarItem.AIR,
                StatusBarItem.VENT,
                StatusBarItem.VOLUME,
                StatusBarItem.FAN,
                StatusBarItem.RECIRC,
            ),
            StatusBarItem.order(listOf(StatusBarItem.AIR, StatusBarItem.VENT)),
        )
        assertEquals(listOf(StatusBarItem.RECIRC), StatusBarItem.hidden(listOf(StatusBarItem.RECIRC)))
        val saved = StatusBarItem.toJson(listOf(StatusBarItem.RECIRC)).toString()
        assertEquals(listOf(StatusBarItem.RECIRC), StatusBarItem.read(saved))
    }
}
