package com.car.dockbar.ui.state

import android.os.Handler

/**
 * 管理 Dock 显隐、手势拖动和临时显示。调用方执行动画，并在动画完成后通知状态机推进。
 * 手指离开或弹窗关闭后启动临时显示计时，到期时根据前台应用的黑名单命中状态决定是否收起。
 */
class DockStateMachine(
    private val main: Handler,
    private val cb: Listener
) {

    interface Listener {
        /** 开始淡入（含从哪个状态进来） */
        fun onShowStart(from: DockState)
        /** 淡入结束，Dock 已完全可见 */
        fun onShown()
        /** 开始淡出，reason 说明为什么隐藏 */
        fun onHideStart(reason: HideReason)
        /** 淡出结束，Dock 已完全隐藏（窗口可能已 removeView） */
        fun onHidden()
    }

    enum class HideReason { MANUAL, AUTO, STOP }

    /**
     * 初始状态：HIDDEN。
     * 服务建好 Dock 后会调 [requestShowImmediate] 走一遍淡入，
     * 与吉利"开机后 Dock 淡入出现"一致。
     */
    var state: DockState = DockState.HIDDEN
        private set

    /** 当前前台应用是否命中 Dock 隐藏黑名单。 */
    var hiddenByApp: Boolean = false

    /** 只对 TEMP_SHOW 计时，到期后按当前前台规则收起或转为 SHOWN。 */
    private val hideRunnable = Runnable { onTempShowTimeout() }
    private var hideAtMs: Long = 0L
    /** 这次临时显示要用的时长。倒计时不在唤起时启动，等 [onUserIdle]。 */
    private var tempDurationMs: Long = 0L
    /** 手指先松开、淡入还没结束：等进入 TEMP_SHOW 再开始计时。 */
    private var armTimerOnShown: Boolean = false

    // ------------------------------------------------------------------
    // 对外事件
    // ------------------------------------------------------------------

    /** 立即显示（如开机、权限刚授予、主界面开关打开） */
    fun requestShowImmediate() {
        if (state == DockState.SHOWN) return
        tempDurationMs = 0L
        pauseAutoHide()
        when (state) {
            DockState.HIDDEN, DockState.HIDING -> beginShow()
            DockState.SHOWING -> Unit
            else -> state = DockState.SHOWN
        }
    }

    /**
     * 临时显示并倒计时自动消失（空调/音量等状态提示，对齐吉利的 autoDisMissTime）。
     */
    fun requestTempShow(delayMs: Long) {
        tempDurationMs = delayMs.coerceAtLeast(0L)
        pauseAutoHide()
        when (state) {
            DockState.HIDDEN, DockState.HIDING -> beginShow()
            DockState.SHOWING -> Unit
            else -> {
                state = DockState.TEMP_SHOW
                if (tempDurationMs == 0L) scheduleTempHide(0L)
            }
        }
    }

    private fun beginShow() {
        val from = state
        state = DockState.SHOWING
        cb.onShowStart(from)
    }

    /** 拖拽/长按这类交互期间保持显示，不自动消失 */
    fun requestDragShow() {
        requestShowImmediate()
        if (state == DockState.SHOWN) state = DockState.DRAG_SHOW
    }

    /** 隐藏（手动关闭 / 自动 / 服务销毁） */
    fun requestHide(reason: HideReason = HideReason.MANUAL) {
        tempDurationMs = 0L
        pauseAutoHide()
        if (state == DockState.HIDDEN) {
            cb.onHidden()
            return
        }
        if (state == DockState.HIDING) return
        state = DockState.HIDING
        cb.onHideStart(reason)
    }

    /** 手指按在 Dock 上或弹窗还开着：停掉倒计时。 */
    fun pauseAutoHide() {
        armTimerOnShown = false
        main.removeCallbacks(hideRunnable)
        hideAtMs = 0L
    }

    /**
     * 没有在操作 Dock 了，从这一刻起按本次临时显示的时长计时。
     * 唤起本身不算开始，松手、弹窗收起才算。
     */
    fun onUserIdle() {
        if (tempDurationMs <= 0L) return
        when (state) {
            DockState.TEMP_SHOW -> scheduleTempHide(tempDurationMs)
            DockState.SHOWING -> armTimerOnShown = true
            else -> {}
        }
    }

    /** 一次操作结束（点击抬手）。正在按住时由 [pauseAutoHide] 停表，这里重新开始。 */
    fun onUserInteraction() {
        onUserIdle()
    }

    // ------------------------------------------------------------------
    // 动画结束回调（由调用方驱动动画后回填）
    // ------------------------------------------------------------------

    fun onShowAnimEnd() {
        if (state != DockState.SHOWING) return
        val temp = tempDurationMs > 0L
        state = if (temp) DockState.TEMP_SHOW else DockState.SHOWN
        cb.onShown()
        if (state == DockState.TEMP_SHOW && armTimerOnShown) {
            armTimerOnShown = false
            scheduleTempHide(tempDurationMs)
        }
    }

    fun onHideAnimEnd() {
        if (state == DockState.HIDING) finishHidden()
    }

    fun onShowFailed() {
        if (state == DockState.SHOWING) finishHidden()
    }

    private fun finishHidden() {
        tempDurationMs = 0L
        pauseAutoHide()
        state = DockState.HIDDEN
        cb.onHidden()
    }

    /**
     * 按前台应用是否命中 Dock 黑名单切换显隐。
     *
     * @param on true = 前台应用在黑名单里 → **立刻隐藏 Dock**；
     *              false = 前台应用不在黑名单里 → **恢复显示 Dock**。
     */
    fun applyHiddenByApp(on: Boolean) {
        val changed = hiddenByApp != on
        hiddenByApp = on
        if (on) {
            // 重复的黑名单事件不打断临时显示。
            if (changed || state == DockState.SHOWN) requestHide(HideReason.AUTO)
        } else if (state == DockState.HIDDEN || state == DockState.HIDING) {
            requestShowImmediate()
        }
    }

    fun dispose() {
        main.removeCallbacks(hideRunnable)
    }

    // ------------------------------------------------------------------
    // 临时显示倒计时
    // ------------------------------------------------------------------

    private fun scheduleTempHide(delayMs: Long) {
        val d = delayMs.coerceAtLeast(0L)
        hideAtMs = System.currentTimeMillis() + d
        main.removeCallbacks(hideRunnable)
        if (d == 0L) {
            hideRunnable.run()
        } else {
            main.postDelayed(hideRunnable, d)
        }
    }

    private fun onTempShowTimeout() {
        hideAtMs = 0L
        if (state != DockState.TEMP_SHOW) return
        tempDurationMs = 0L
        armTimerOnShown = false
        if (hiddenByApp) {
            state = DockState.HIDING
            cb.onHideStart(HideReason.AUTO)
        } else {
            state = DockState.SHOWN
        }
    }

    /** 临时显示态还剩多少毫秒（<=0 表示没有倒计时） */
    fun remainingMs(): Long =
        if (hideAtMs > 0L) (hideAtMs - System.currentTimeMillis()).coerceAtLeast(0L) else 0L
}

/** Dock 的六个显示态 */
enum class DockState { HIDDEN, SHOWING, SHOWN, TEMP_SHOW, DRAG_SHOW, HIDING }
