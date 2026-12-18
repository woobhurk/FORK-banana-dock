package com.car.dockbar.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import com.car.dockbar.R
import com.car.dockbar.util.Logx
import com.car.dockbar.vehicle.VehicleController

/**
 * 风向独立开关小弹窗 —— 点击 Dock 上的「风向」按钮弹出。
 *
 * 与 [HvacControlPopup] 同一套 WindowManager 方案，但更小、更轻：
 *  - 三个独立开关：吹脸 / 吹脚 / 吹前挡，每个单独开 / 关（位掩码组合，至少保留一项）
 *  - 按钮仅展示对应风向图标，与 Dock 主栏共用矢量资源。
 *  - 5 秒自动消失；点击面板外部立即关闭（统一规范 [DockPopupChrome]，无 × 按钮）
 *  - 位置贴着触发它的「风向」图标
 *  - 订阅 [VehicleController] 状态，开关实时反映当前风向组合
 */
class AirDirectionPopup(private val ctx: Context) {

    private var wm: WindowManager? = null
    private var content: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null

    private val main = Handler(Looper.getMainLooper())
    private val dismissRunnable = Runnable { hide() }

    private val AUTO_DISMISS_MS = 5000L

    private var btnFace: DockPopupIconButton? = null
    private var btnFoot: DockPopupIconButton? = null
    private var btnDefrost: DockPopupIconButton? = null

    var onDismissed: (() -> Unit)? = null

    val isShowing: Boolean
        get() = content != null

    private val listener: (VehicleController.State) -> Unit = { st ->
        main.post { render(st.airDirection) }
    }

    /**
     * @param anchor 触发弹窗的 Dock「风向」图标，用于把面板贴在它附近
     */
    fun show(anchor: View? = null) {
        main.post {
            // 点外关闭后抑制同一手势的收尾事件再次打开弹窗。
            if (DockPopupChrome.shouldSuppressShow()) return@post
            if (content != null) {
                resetTimer()
                return@post
            }
            runCatching { buildAndShow(anchor) }
                .onFailure {
                    Logx.e("AirDirection：添加失败", it)
                    content = null
                }
        }
    }

    private fun buildAndShow(anchor: View?) {
        // 按图标、标题和三行按钮的自然高度限制紧凑窗口。
        val placement = DockPopupChrome.placement(ctx, anchor)
        scale = placement.scale(2f, widthDp = 90, heightDp = 230)
        wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val card = DockPopupStyle.card(ctx, scale, "风向")

        // 三个独立开关
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        btnFace = makeIconBtn(R.drawable.ic_default_solid_blowing_off, "吹脸").apply {
            setOnClickListener { toggle(AirFlowDrawable.FACE) }
        }
        btnFoot = makeIconBtn(R.drawable.ic_default_solid_blowing_off, "吹脚").apply {
            setOnClickListener { toggle(AirFlowDrawable.FOOT) }
        }
        btnDefrost = makeIconBtn(R.drawable.ic_default_solid_blowing_off, "吹前挡").apply {
            setOnClickListener { toggle(AirFlowDrawable.DEFROST) }
        }
        // 顺序：① 吹前挡 ② 吹脸 ③ 吹脚
        column.addView(btnDefrost, quickParams())
        column.addView(btnFace, quickParams())
        column.addView(btnFoot, quickParams())
        card.addView(column)

        // 窗口参数：统一规范 —— 贴着触发图标（DockPopupChrome 负责位置 + flags）
        val p = placement.params(card)

        content = card
        params = p
        // 点击面板外部（FLAG_WATCH_OUTSIDE_TOUCH）立即关闭（统一规范）
        card.setOnTouchListener { _, ev -> DockPopupChrome.onOutsideTouch(ev) { hide() } }
        card.alpha = 0f
        wm?.addView(card, p)
        DockPopupChrome.fadeIn(card)

        VehicleController.addListener(listener)
        render(VehicleController.state.airDirection)
        resetTimer()
        Logx.d("AirDirection：显示（3 个独立风向开关）")
    }

    /** 单独开 / 关某个风向位（异或）；全部关掉时忽略，至少保留一项 */
    private fun toggle(bit: Int) {
        val cur = VehicleController.state.airDirection
        val next = cur xor bit
        if (next == 0) {
            // 不允许全部关闭：保持当前状态，仅把倒计时重新计满
            resetTimer()
            return
        }
        VehicleController.setAirDirection(ctx, next)
        resetTimer()
    }

    private fun render(bits: Int) {
        val face = bits and AirFlowDrawable.FACE != 0
        val foot = bits and AirFlowDrawable.FOOT != 0
        val defrost = bits and AirFlowDrawable.DEFROST != 0
        btnFace?.apply {
            setIcon(if (face) R.drawable.ic_default_solid_blowing_face else R.drawable.ic_default_solid_blowing_off)
            setActive(face)
        }
        btnFoot?.apply {
            setIcon(if (foot) R.drawable.ic_default_solid_blowing_foot else R.drawable.ic_default_solid_blowing_off)
            setActive(foot)
        }
        btnDefrost?.apply {
            setIcon(if (defrost) R.drawable.ic_default_solid_blowing_window else R.drawable.ic_default_solid_blowing_off)
            setActive(defrost)
        }
    }
    fun hide() {
        main.removeCallbacks(dismissRunnable)
        val box = content ?: return
        // ★ 立即置空：快速连点时 isShowing 能马上反映「已关」
        content = null
        params = null
        VehicleController.removeListener(listener)
        DockPopupChrome.fadeOut(box) {
            runCatching { wm?.removeViewImmediate(box) }
                .onFailure { Logx.e("AirDirection：移除失败", it) }
            onDismissed?.invoke()
        }
    }

    fun destroy() {
        main.removeCallbacksAndMessages(null)
        val box = content
        content = null
        params = null
        if (box != null) {
            VehicleController.removeListener(listener)
            runCatching { wm?.removeViewImmediate(box) }
        }
    }

    // =====================================================================
    // 小工具（与 HvacControlPopup 保持一致）
    // =====================================================================

    private fun resetTimer() {
        main.removeCallbacks(dismissRunnable)
        main.postDelayed(dismissRunnable, AUTO_DISMISS_MS)
    }

    private fun makeIconBtn(iconRes: Int, description: String) =
        DockPopupIconButton(ctx, scale, iconRes, description, preserveIconColors = true, maxIconSizePx = dp(40)).apply {
            // 保留原风向按钮的触控区，只更换状态背景。
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }


    private fun quickParams(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(4)
            bottomMargin = dp(4)
        }

    private var scale = 2f

    private fun dp(value: Int): Int = DockPopupStyle.dp(ctx, scale, value)
}
