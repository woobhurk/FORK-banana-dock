package com.car.dockbar.ui

import android.app.Application
import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import com.car.dockbar.ui.state.DockState
import com.car.dockbar.ui.state.DockStateMachine
import com.car.dockbar.ui.state.DockStateMachine.HideReason
import com.car.dockbar.util.Prefs
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowWindowManagerImpl
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE, application = Application::class, qualifiers = "mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class DockOverlayVisibilityTest {
    private lateinit var service: DockOverlayService
    private lateinit var windowManager: WindowManager
    private lateinit var dock: DockLayout
    private lateinit var stateMachine: DockStateMachine
    private lateinit var params: WindowManager.LayoutParams

    @Before
    fun setUp() {
        ShadowChoreographer.setPaused(true)
        service = Robolectric.buildService(DockOverlayService::class.java).get()
        Prefs.sp(service).edit().clear().commit()
        Prefs.setFadeDurationMs(service, 1000)
        windowManager = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        params = WindowManager.LayoutParams(
            1920,
            128,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        dock = DockLayout(service).apply { alpha = 0.5f }
        windowManager.addView(dock, params)
        stateMachine = newStateMachine()
        ReflectionHelpers.setField(service, "wm", windowManager)
        ReflectionHelpers.setField(service, "params", params)
        ReflectionHelpers.setField(service, "root", dock)
        ReflectionHelpers.setField(service, "viewAttached", true)
        ReflectionHelpers.setField(service, "stateMachine", stateMachine)
    }

    @After
    fun tearDown() {
        dock.animate().cancel()
        stateMachine.dispose()
        windowManager.removeViewImmediate(dock)
        Prefs.sp(service).edit().clear().commit()
        ShadowChoreographer.setPaused(false)
    }

    @Test
    fun supersededAnimationsCannotFinishTheNewShowOrDetachItsWindow() {
        stateMachine.requestShowImmediate()
        val oldShow = animate(true)
        stateMachine.requestHide()
        val oldHide = animate(false)
        stateMachine.requestShowImmediate()
        val currentShow = animate(true)

        oldShow.run()
        assertEquals(DockState.SHOWING, stateMachine.state)
        oldHide.run()
        assertEquals(DockState.SHOWING, stateMachine.state)
        assertTrue(Shadow.extract<ShadowWindowManagerImpl>(windowManager).views.contains(dock))

        currentShow.run()
        assertEquals(DockState.SHOWN, stateMachine.state)
    }

    @Test
    fun completionFromAReplacedStateMachineCannotFinishEitherShow() {
        stateMachine.requestShowImmediate()
        val oldShow = animate(true)
        val previousStateMachine = stateMachine
        stateMachine = newStateMachine()
        stateMachine.requestShowImmediate()
        ReflectionHelpers.setField(service, "stateMachine", stateMachine)

        oldShow.run()
        assertEquals(DockState.SHOWING, previousStateMachine.state)
        assertEquals(DockState.SHOWING, stateMachine.state)

        animate(true).run()
        assertEquals(DockState.SHOWN, stateMachine.state)
    }

    @Test
    fun completionFromAReplacedRootCannotFinishTheCurrentShow() {
        stateMachine.requestShowImmediate()
        val oldShow = animate(true)
        dock.animate().cancel()
        windowManager.removeViewImmediate(dock)
        dock = DockLayout(service).apply { alpha = 0.5f }
        windowManager.addView(dock, params)
        ReflectionHelpers.setField(service, "root", dock)

        oldShow.run()
        assertEquals(DockState.SHOWING, stateMachine.state)
        assertTrue(Shadow.extract<ShadowWindowManagerImpl>(windowManager).views.contains(dock))

        animate(true).run()
        assertEquals(DockState.SHOWN, stateMachine.state)
    }

    @Test
    fun temporaryHideWaitsForTheLastPopupToCloseAndRestartsItsFullDuration() {
        stateMachine.applyHiddenByApp(true)
        stateMachine.requestTempShow(1000)
        stateMachine.onShowAnimEnd()
        stateMachine.onUserIdle()
        idleFor(600)
        val popupInteraction = ReflectionHelpers.callInstanceMethod<(View, Boolean) -> Unit>(
            service,
            "popupInteraction",
            ClassParameter.from(Long::class.javaObjectType, null)
        )
        val firstPopup = View(service)
        val secondPopup = View(service)

        popupInteraction(firstPopup, true)
        popupInteraction(secondPopup, true)
        idleFor(2000)
        assertEquals(DockState.TEMP_SHOW, stateMachine.state)
        popupInteraction(firstPopup, false)
        idleFor(2000)
        assertEquals(DockState.TEMP_SHOW, stateMachine.state)

        popupInteraction(secondPopup, false)
        idleFor(999)
        assertEquals(DockState.TEMP_SHOW, stateMachine.state)
        idleFor(1)
        assertEquals(DockState.HIDING, stateMachine.state)
    }

    private fun animate(visible: Boolean): Runnable {
        ReflectionHelpers.callInstanceMethod<Unit>(
            service,
            "animateDockVisibility",
            ClassParameter.from(Boolean::class.javaPrimitiveType, visible),
            ClassParameter.from(Boolean::class.javaPrimitiveType, false)
        )
        // 保留真实动画的完成回调，模拟取消后仍到达的旧回调。
        return ReflectionHelpers.getField<Map<Any, Runnable>>(dock.animate(), "mAnimatorOnEndMap").values.single()
    }

    private fun idleFor(millis: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))
    }

    private fun newStateMachine() = DockStateMachine(
        Handler(Looper.getMainLooper()),
        object : DockStateMachine.Listener {
            override fun onShowStart(from: DockState) = Unit
            override fun onShown() = Unit
            override fun onHideStart(reason: HideReason) = Unit
            override fun onHidden() = Unit
        }
    )
}
