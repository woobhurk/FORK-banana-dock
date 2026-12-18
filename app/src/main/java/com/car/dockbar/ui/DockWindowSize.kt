package com.car.dockbar.ui

import android.content.Context
import android.view.WindowManager
import com.car.dockbar.util.Prefs

internal class DockWindowSize private constructor(val widthParam: Int, val heightPx: Int) {
    /** 自动宽度由窗口铺满屏幕；离屏排版使用同一显示屏的像素宽度。 */
    fun layoutWidthPx(context: Context): Int {
        if (widthParam > 0) return widthParam
        val manager = context.getSystemService(WindowManager::class.java)
        return DockPopupChrome.screenSize(manager).x.coerceAtLeast(1)
    }

    companion object {
        fun read(context: Context): DockWindowSize = DockWindowSize(
            Prefs.dockWidthPx(context).takeIf { it > 0 } ?: WindowManager.LayoutParams.MATCH_PARENT,
            Prefs.dockHeightPx(context),
        )
    }
}
