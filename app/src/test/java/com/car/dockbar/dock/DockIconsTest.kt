package com.car.dockbar.dock

import com.car.dockbar.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DockIconsTest {
    @Test
    fun bumpLevelWrapsAtTheEnds() {
        assertEquals(3, bumpLevel(0, "down"))
        assertEquals(0, bumpLevel(1, "down"))
        assertEquals(0, bumpLevel(3, "up"))
        assertEquals(3, bumpLevel(2, "up"))
        assertEquals(2, bumpLevel(3, "down"))
    }

    @Test
    fun airDirectionUsesTheBitmask() {
        assertEquals(R.drawable.ic_default_solid_blowing_off, airDirectionIcon(0))
        assertEquals(R.drawable.ic_default_solid_blowing_off, airDirectionIcon(8))
        assertEquals(R.drawable.ic_default_solid_blowing_face, airDirectionIcon(1))
        assertEquals(R.drawable.ic_default_solid_blowing_foot, airDirectionIcon(2))
        assertEquals(R.drawable.ic_default_solid_blowing_facefoot, airDirectionIcon(3))
        assertEquals(R.drawable.ic_default_solid_blowing_window, airDirectionIcon(4))
        assertEquals(R.drawable.ic_default_solid_blowing_face_and_window, airDirectionIcon(5))
        assertEquals(R.drawable.ic_default_solid_blowing_foot_and_window, airDirectionIcon(6))
        assertEquals(R.drawable.ic_default_solid_blowing_all, airDirectionIcon(7))
        assertEquals(R.drawable.ic_default_solid_blowing_off_dark, airDirectionIcon(0, darkIcons = true))
        assertEquals(R.drawable.ic_default_solid_blowing_foot_dark, airDirectionIcon(2, darkIcons = true))
        assertEquals(R.drawable.ic_default_solid_blowing_stopped, airDirectionDisplayIcon(2, stopped = true, darkIcons = false))
        assertEquals(R.drawable.ic_default_solid_blowing_stopped_dark, airDirectionDisplayIcon(2, stopped = true, darkIcons = true))
        assertEquals(R.drawable.ic_default_solid_blowing_foot_dark, airDirectionDisplayIcon(2, stopped = false, darkIcons = true))
    }

    @Test
    fun switchIconsFollowStateAndTheme() {
        assertEquals(R.drawable.ic_default_solid_defrost, defrostFrontIcon(on = true, darkIcons = false))
        assertEquals(R.drawable.ic_default_solid_defrost_dark, defrostFrontIcon(on = true, darkIcons = true))
        assertEquals(R.drawable.ic_default_solid_defrost_off, defrostFrontIcon(on = false, darkIcons = false))
        assertEquals(R.drawable.ic_default_solid_defrost_off_dark, defrostFrontIcon(on = false, darkIcons = true))
        assertEquals(R.drawable.ic_default_solid_rear_defrost, defrostRearIcon(on = true, darkIcons = false))
        assertEquals(R.drawable.ic_default_solid_rear_defrost_dark, defrostRearIcon(on = true, darkIcons = true))
        assertEquals(R.drawable.ic_default_solid_rear_defrost_off, defrostRearIcon(on = false, darkIcons = false))
        assertEquals(R.drawable.ic_default_solid_rear_defrost_off_dark, defrostRearIcon(on = false, darkIcons = true))
        assertEquals(R.drawable.ic_default_solid_dock_lyrics, lyricIcon(on = true, darkIcons = false))
        assertEquals(R.drawable.ic_default_solid_dock_lyrics_dark, lyricIcon(on = true, darkIcons = true))
        assertEquals(R.drawable.ic_default_solid_dock_lyrics_off, lyricIcon(on = false, darkIcons = false))
        assertEquals(R.drawable.ic_default_solid_dock_lyrics_off_dark, lyricIcon(on = false, darkIcons = true))

        val solidIcons = listOf(
            R.drawable.ic_default_solid_blowing_off,
            R.drawable.ic_default_solid_blowing_off_dark,
            R.drawable.ic_default_solid_blowing_stopped,
            R.drawable.ic_default_solid_blowing_stopped_dark,
            R.drawable.ic_default_solid_blowing_face,
            R.drawable.ic_default_solid_blowing_face_dark,
            R.drawable.ic_default_solid_blowing_foot,
            R.drawable.ic_default_solid_blowing_foot_dark,
            R.drawable.ic_default_solid_blowing_window,
            R.drawable.ic_default_solid_blowing_window_dark,
            R.drawable.ic_default_solid_blowing_facefoot,
            R.drawable.ic_default_solid_blowing_facefoot_dark,
            R.drawable.ic_default_solid_blowing_face_and_window,
            R.drawable.ic_default_solid_blowing_face_and_window_dark,
            R.drawable.ic_default_solid_blowing_foot_and_window,
            R.drawable.ic_default_solid_blowing_foot_and_window_dark,
            R.drawable.ic_default_solid_blowing_all,
            R.drawable.ic_default_solid_blowing_all_dark,
            R.drawable.ic_default_solid_defrost,
            R.drawable.ic_default_solid_defrost_dark,
            R.drawable.ic_default_solid_defrost_off,
            R.drawable.ic_default_solid_defrost_off_dark,
            R.drawable.ic_default_solid_rear_defrost,
            R.drawable.ic_default_solid_rear_defrost_dark,
            R.drawable.ic_default_solid_rear_defrost_off,
            R.drawable.ic_default_solid_rear_defrost_off_dark,
            R.drawable.ic_default_solid_dock_lyrics,
            R.drawable.ic_default_solid_dock_lyrics_dark,
            R.drawable.ic_default_solid_dock_lyrics_off,
            R.drawable.ic_default_solid_dock_lyrics_off_dark,
        )
        solidIcons.forEach { solid ->
            val outline = DockIconTheme.DEFAULT_OUTLINE.drawable(solid)
            val sharp = DockIconTheme.MD_SHARP.drawable(solid)
            assertNotEquals(solid, outline)
            assertNotEquals(solid, sharp)
            val rounded = DockIconTheme.MD_ROUNDED.drawable(solid)
            assertNotEquals(solid, rounded)
            assertNotEquals(outline, rounded)
            assertNotEquals(sharp, rounded)
            assertNotEquals(outline, sharp)
        }
        assertEquals(DockIconTheme.DEFAULT_SOLID, DockIconTheme.fromId("default_solid"))
        assertEquals(DockIconTheme.DEFAULT_OUTLINE, DockIconTheme.fromId("default_outline"))
        assertEquals(DockIconTheme.MD_ROUNDED, DockIconTheme.fromId("md_rounded"))
        assertEquals(DockIconTheme.MD_SHARP, DockIconTheme.fromId("default_simple"))
        assertEquals(DockIconTheme.DEFAULT_SOLID, DockIconTheme.fromId("solid"))
        assertEquals(DockIconTheme.DEFAULT_OUTLINE, DockIconTheme.fromId("apple_outline"))
        assertEquals(DockIconTheme.MD_SHARP, DockIconTheme.fromId("win10_sharp"))
    }

    @Test
    fun levelIconsFollowChannelAndTheme() {
        val lightOff = levelIcon("vent", 0, false)
        val darkOff = levelIcon("vent", 0, true)
        assertEquals(lightOff, levelIcon("seatHeat", 0, false))
        assertEquals(darkOff, levelIcon("seatHeat", 0, true))
        assertNotEquals(lightOff, darkOff)
        assertNotEquals(lightOff, levelIcon("steeringHeat", 0, false))
        assertEquals(R.drawable.ic_default_solid_seat_feng_01, levelIcon("vent", 1, false))
        assertEquals(R.drawable.ic_default_solid_seat_feng_01_dark, levelIcon("vent", 1, true))
        assertEquals(R.drawable.ic_default_solid_seat_feng_03, levelIcon("vent", 3, false))
        assertEquals(R.drawable.ic_default_solid_seat_feng_03_dark, levelIcon("vent", 3, true))
        assertEquals(R.drawable.ic_default_solid_seat_hot_02, levelIcon("seatHeat", 2, false))
        assertEquals(R.drawable.ic_default_solid_sw_heat_off_dark, levelIcon("steeringHeat", 0, true))
    }
}
