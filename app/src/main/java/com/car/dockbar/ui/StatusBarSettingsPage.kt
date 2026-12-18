package com.car.dockbar.ui

import android.content.res.Configuration
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioGroup
import androidx.appcompat.widget.AppCompatCheckBox
import androidx.appcompat.widget.AppCompatRadioButton
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import com.car.dockbar.R
import com.car.dockbar.dock.DockIconTheme
import com.car.dockbar.model.StatusBarItem
import com.car.dockbar.util.Prefs

internal class StatusBarSettingsPage(activity: MainActivity, root: LinearLayout) :
    SettingsPage(activity, MainActivity.SECTION_STATUS_BAR, root) {

    private val buttonRows = column()
    private val positionRows = column()
    private val themeChoices = RadioGroup(this).apply {
        orientation = LinearLayout.VERTICAL
        isSaveEnabled = false
    }
    private val themeIds = (listOf(null) + DockIconTheme.entries).associateWith { View.generateViewId() }
    private lateinit var shadowSwitch: SwitchCompat

    override fun buildLayout() {
        object : SettingsPageLayout(activity) {
            fun build() {
                val reset = secondaryButton("恢复状态栏默认设置") {
                    Prefs.resetStatusBar(this@StatusBarSettingsPage)
                    shadowSwitch.isChecked = Prefs.statusBarShadowEnabled(activity)
                    refreshOverlay()
                    showButtonRows()
                    showPositionSliders()
                    showSelectedTheme()
                }
                heading(root, "状态栏", "设置按钮显示、顺序、外观和位置。", reset)
                val left = column()
                val right = column()
                root.addView(settingsColumns(activity, left, right), params())
                card(left, "按钮显示与顺序", "勾选要显示的按钮。车内外温度作为一组固定在首位。")
                    .addView(buttonRows, params(8))
                val appearance = card(right, "外观", "图标主题可跟随 Dock，也可单独设置。")
                appearance.addView(themeChoices, params(8))
                shadowSwitch = addSwitchRow(
                    appearance, "显示阴影", Prefs.statusBarShadowEnabled(activity), reloadDock = false,
                ) { enabled ->
                    if (Prefs.statusBarShadowEnabled(activity) != enabled) {
                        Prefs.setStatusBarShadowEnabled(activity, enabled)
                        refreshOverlay()
                    }
                }
                card(right, "显示位置", "以 1920 × 1080 屏幕左上角为原点，位置仅保存在本机。")
                    .addView(positionRows, params(8))
            }
        }.build()
        showButtonRows()
        buildThemeChoices()
        showPositionSliders()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        showPositionSliders()
    }

    private fun showButtonRows() {
        buttonRows.removeAllViews()
        val order = Prefs.statusBarOrder(this)
        val hidden = Prefs.statusBarHidden(this)
        for ((index, item) in order.withIndex()) {
            val fixed = item == StatusBarItem.TEMPERATURE
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            row.addView(AppCompatCheckBox(this).apply {
                text = if (fixed) "${item.title}（固定）" else item.title
                textSize = 16f
                minimumHeight = dp(48)
                setTextColor(ContextCompat.getColorStateList(context, R.color.settings_action_text))
                supportButtonTintList = ContextCompat.getColorStateList(context, R.color.settings_choice_tint)
                isChecked = item !in hidden
                isEnabled = !fixed
                if (!fixed) setOnCheckedChangeListener { _, checked ->
                    val current = Prefs.statusBarHidden(context)
                    Prefs.setStatusBarHidden(context, if (checked) current - item else current + item)
                    refreshOverlay()
                }
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            if (!fixed) {
                row.addView(moveButton(item, -1).apply { isEnabled = index > 1 })
                row.addView(moveButton(item, 1).apply { isEnabled = index < order.lastIndex })
            }
            buttonRows.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
    }

    private fun moveButton(item: StatusBarItem, delta: Int): Button {
        val label = if (delta < 0) "上移" else "下移"
        return secondaryButton(label) {
            val order = Prefs.statusBarOrder(this).toMutableList()
            val from = order.indexOf(item)
            val to = from + delta
            if (from <= 0 || to !in 1..order.lastIndex) return@secondaryButton
            order.add(to, order.removeAt(from))
            Prefs.setStatusBarOrder(this, order)
            refreshOverlay()
            showButtonRows()
        }.apply {
            contentDescription = "$label${item.title}"
            layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(4) }
            minWidth = dp(48)
            minimumWidth = dp(48)
            setPadding(dp(6), 0, dp(6), 0)
        }
    }

    private fun buildThemeChoices() {
        for ((theme, buttonId) in themeIds) {
            themeChoices.addView(AppCompatRadioButton(this).apply {
                id = buttonId
                isSaveEnabled = false
                text = theme?.title?.removePrefix("默认：") ?: "跟随 Dock（默认）"
                textSize = 16f
                minimumHeight = dp(48)
                setTextColor(ContextCompat.getColor(context, R.color.settings_text))
                supportButtonTintList = ContextCompat.getColorStateList(context, R.color.settings_choice_tint)
                setOnClickListener {
                    Prefs.setStatusBarIconTheme(context, theme)
                    refreshOverlay()
                }
            }, RadioGroup.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        showSelectedTheme()
    }

    private fun showSelectedTheme() {
        themeChoices.check(themeIds.getValue(Prefs.statusBarIconThemeOverride(this)))
    }

    private fun showPositionSliders() {
        // 初始值在绑定监听器前设置，自动坐标不会写成本机自定义位置。
        positionRows.removeAllViews()
        addSeekRow(
            positionRows, "左右位置（X）",
            Prefs.statusBarTemperatureXPx(this) ?: StatusBarOverlay.defaultReferenceXPx(activity),
            Prefs.STATUS_BAR_TEMPERATURE_MAX_X_PX,
            format = { "$it px" },
            reloadDock = false,
            onChange = {},
            onProgress = { Prefs.setStatusBarTemperatureXPx(this, it) },
            separateValue = true,
        )
        addSeekRow(
            positionRows, "上下位置（Y）",
            Prefs.statusBarTemperatureYPx(this),
            Prefs.STATUS_BAR_TEMPERATURE_MAX_Y_PX,
            format = { "$it px" },
            reloadDock = false,
            onChange = {},
            onProgress = { Prefs.setStatusBarTemperatureYPx(this, it) },
            separateValue = true,
        )
    }

    private fun refreshOverlay() {
        ForegroundAppService.instance?.refreshStatusBarSettings()
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun secondaryButton(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        textSize = 14f
        minimumHeight = dp(48)
        setBackgroundResource(R.drawable.bg_settings_secondary_button)
        setTextColor(ContextCompat.getColorStateList(context, R.color.settings_action_text))
        setOnClickListener { onClick() }
    }
}
