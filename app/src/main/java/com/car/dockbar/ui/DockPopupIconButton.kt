package com.car.dockbar.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.car.dockbar.dock.DockIconTheme
import com.car.dockbar.util.Prefs

/** 弹窗图标按钮：保留关键数值，并用选中边框补充颜色反馈。 */
internal class DockPopupIconButton(
    context: Context,
    private val scale: Float,
    iconRes: Int,
    description: String,
    caption: String = "",
    private val preserveIconColors: Boolean = false,
    maxIconSizePx: Int? = null,
    private val iconTheme: DockIconTheme = Prefs.dockIconTheme(context),
    private val dimInactiveIcon: Boolean = true,
) : LinearLayout(context) {
    private val image = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private var captionView: TextView? = null
    private var currentIcon = 0
    private var appliedTint: Int? = null
    private val accent = DockPopupStyle.accent(context)
    private val selectedColor = DockPopupStyle.selectedText(accent)
    private var state: Boolean? = false

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        setPadding(dp(8), dp(4), dp(8), dp(4))
        minimumHeight = dp(40)
        background = DockPopupStyle.controlBackground(context, scale, accent)
        isClickable = true
        isFocusable = true
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription = description
        val iconSize = DockPopupStyle.iconSizePx(context, maxIconSizePx ?: (minimumHeight - paddingTop - paddingBottom))
        addView(image, LayoutParams(iconSize, iconSize))
        setIcon(iconRes)
        setCaption(caption)
        setActive(false)
    }

    fun setIcon(iconRes: Int) {
        if (currentIcon == iconRes) return
        currentIcon = iconRes
        image.setImageResource(iconTheme.drawable(iconRes))
    }

    fun setCaption(value: String) {
        if (value.isEmpty()) {
            captionView?.visibility = View.GONE
            return
        }
        val label = captionView ?: TextView(context).apply {
            textSize = 12f * scale
            typeface = AppFont.bold(context)
            gravity = Gravity.CENTER
            includeFontPadding = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setTextColor(labelColor())
            addView(this, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(5)
            })
        }.also { captionView = it }
        label.visibility = View.VISIBLE
        if (label.text != value) label.text = value
    }

    fun setActive(active: Boolean?) {
        state = active
        isSelected = active == true
        val labelColor = labelColor()
        if (!preserveIconColors) {
            val tint = if (active == null) DockPopupStyle.secondary else labelColor
            if (appliedTint != tint) {
                image.setColorFilter(tint)
                appliedTint = tint
            }
        } else if (dimInactiveIcon) {
            image.alpha = if (active == true) 1f else 0.82f
        }
        captionView?.let { if (it.currentTextColor != labelColor) it.setTextColor(labelColor) }
    }

    private fun labelColor() = when {
        state == true -> selectedColor
        state == null -> DockPopupStyle.unknown
        else -> DockPopupStyle.secondary
    }

    private fun dp(value: Int): Int = DockPopupStyle.dp(context, scale, value)
}
