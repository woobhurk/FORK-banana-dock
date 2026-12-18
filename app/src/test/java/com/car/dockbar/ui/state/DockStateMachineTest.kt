package com.car.dockbar.ui.state

import android.app.Application
import android.os.Handler
import android.os.Looper
import com.car.dockbar.ui.state.DockStateMachine.HideReason
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE, application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class DockStateMachineTest {
    private lateinit var listener: RecordingListener
    private lateinit var stateMachine: DockStateMachine

    @Before
    fun setUp() {
        listener = RecordingListener()
        stateMachine = DockStateMachine(Handler(Looper.getMainLooper()), listener)
        stateMachine.applyHiddenByApp(true)
    }

    @After
    fun tearDown() {
        stateMachine.dispose()
    }

    @Test
    fun temporaryShowWaitsForReleaseAfterTheShowAnimationEnds() {
        showTemporarily()

        idleFor(2000)
        assertEquals(DockState.TEMP_SHOW, stateMachine.state)
        assertTrue(listener.hideReasons.isEmpty())

        stateMachine.onUserIdle()
        idleFor(999)
        assertEquals(DockState.TEMP_SHOW, stateMachine.state)
        idleFor(1)
        assertEquals(DockState.HIDING, stateMachine.state)
        assertEquals(listOf(HideReason.AUTO), listener.hideReasons)
    }

    @Test
    fun releaseBeforeTheShowAnimationWaitsForAnimationCompletion() {
        stateMachine.requestTempShow(1000)
        stateMachine.onUserIdle()

        idleFor(2000)
        assertEquals(DockState.SHOWING, stateMachine.state)
        assertTrue(listener.hideReasons.isEmpty())

        stateMachine.onShowAnimEnd()
        idleFor(999)
        assertEquals(DockState.TEMP_SHOW, stateMachine.state)
        idleFor(1)
        assertEquals(DockState.HIDING, stateMachine.state)
        assertEquals(listOf(HideReason.AUTO), listener.hideReasons)
    }

    @Test
    fun pressingDuringTheShowAnimationCancelsThePendingIdleTimer() {
        stateMachine.requestTempShow(1000)
        stateMachine.onUserIdle()
        stateMachine.pauseAutoHide()
        stateMachine.onShowAnimEnd()

        idleFor(2000)
        assertEquals(DockState.TEMP_SHOW, stateMachine.state)
        assertTrue(listener.hideReasons.isEmpty())

        stateMachine.onUserIdle()
        idleFor(1000)
        assertEquals(DockState.HIDING, stateMachine.state)
        assertEquals(listOf(HideReason.AUTO), listener.hideReasons)
    }

    @Test
    fun interactionCancelsTheTimerAndIdleStartsAFullDuration() {
        showTemporarily()
        stateMachine.onUserIdle()
        idleFor(600)
        stateMachine.pauseAutoHide()

        idleFor(2000)
        assertEquals(DockState.TEMP_SHOW, stateMachine.state)
        assertTrue(listener.hideReasons.isEmpty())

        stateMachine.onUserIdle()
        idleFor(999)
        assertEquals(DockState.TEMP_SHOW, stateMachine.state)
        idleFor(1)
        assertEquals(DockState.HIDING, stateMachine.state)
        assertEquals(listOf(HideReason.AUTO), listener.hideReasons)
    }

    @Test
    fun aNewBlacklistMatchHidesAnArmedTemporaryShow() {
        stateMachine.applyHiddenByApp(false)
        showTemporarily()
        stateMachine.onUserIdle()
        idleFor(400)

        stateMachine.applyHiddenByApp(true)
        assertEquals(DockState.HIDING, stateMachine.state)
        assertEquals(listOf(HideReason.AUTO), listener.hideReasons)

        stateMachine.onHideAnimEnd()
        idleFor(2000)
        assertEquals(DockState.HIDDEN, stateMachine.state)
        assertEquals(listOf(HideReason.AUTO), listener.hideReasons)
    }

    @Test
    fun aRepeatedBlacklistMatchPreservesTheTemporaryDeadline() {
        showTemporarily()
        stateMachine.onUserIdle()
        idleFor(400)

        stateMachine.applyHiddenByApp(true)
        idleFor(599)
        assertEquals(DockState.TEMP_SHOW, stateMachine.state)
        assertTrue(listener.hideReasons.isEmpty())
        idleFor(1)
        assertEquals(DockState.HIDING, stateMachine.state)
        assertEquals(listOf(HideReason.AUTO), listener.hideReasons)
    }

    @Test
    fun leavingTheBlacklistKeepsTheDockShownAfterTheTemporaryDeadline() {
        showTemporarily()
        stateMachine.onUserIdle()
        idleFor(400)

        stateMachine.applyHiddenByApp(false)
        idleFor(600)

        assertEquals(DockState.SHOWN, stateMachine.state)
        assertTrue(listener.hideReasons.isEmpty())
    }

    @Test
    fun aLateShowCompletionCannotUndoHiding() {
        stateMachine.requestTempShow(1000)
        stateMachine.requestHide()

        stateMachine.onShowAnimEnd()
        assertEquals(DockState.HIDING, stateMachine.state)
        assertEquals(0, listener.shownCount)

        stateMachine.onHideAnimEnd()
        assertEquals(DockState.HIDDEN, stateMachine.state)
        assertEquals(listOf(HideReason.MANUAL), listener.hideReasons)
    }

    @Test
    fun aLateHideCompletionCannotUndoANewShow() {
        stateMachine.requestTempShow(1000)
        stateMachine.requestHide()
        stateMachine.requestShowImmediate()

        stateMachine.onHideAnimEnd()
        assertEquals(DockState.SHOWING, stateMachine.state)

        stateMachine.onShowAnimEnd()
        assertEquals(DockState.SHOWN, stateMachine.state)
        assertEquals(1, listener.shownCount)
    }

    private fun showTemporarily() {
        stateMachine.requestTempShow(1000)
        stateMachine.onShowAnimEnd()
    }

    private fun idleFor(millis: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))
    }

    private class RecordingListener : DockStateMachine.Listener {
        val hideReasons = mutableListOf<HideReason>()
        var shownCount = 0

        override fun onShowStart(from: DockState) = Unit

        override fun onShown() {
            shownCount++
        }

        override fun onHideStart(reason: HideReason) {
            hideReasons += reason
        }

        override fun onHidden() = Unit
    }
}
