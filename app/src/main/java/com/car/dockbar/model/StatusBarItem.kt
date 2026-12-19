package com.car.dockbar.model

import org.json.JSONArray

internal enum class StatusBarItem(val id: String, val title: String, val widget: Builtin? = null) {
    TEMPERATURE("temperature", "车内外温度"),
    VOLUME("volume", "音量", Builtin.VOLUME),
    FAN("fan", "风量", Builtin.FAN_COMBO),
    AIR("air", "风向", Builtin.AIR),
    VENT("vent", "座椅通风", Builtin.VENT),
    RECIRC("recirc", "内外循环", Builtin.RECIRC);

    companion object {
        fun order(items: List<StatusBarItem>): List<StatusBarItem> =
            (listOf(TEMPERATURE) + items + entries).distinct()

        fun hidden(items: Collection<StatusBarItem>): List<StatusBarItem> =
            entries.filter { it != TEMPERATURE && it in items }

        fun toJson(items: List<StatusBarItem>) = JSONArray(items.map(StatusBarItem::id))

        fun fromJson(value: Any?): List<StatusBarItem>? {
            val array = value as? JSONArray ?: return null
            val items = linkedSetOf<StatusBarItem>()
            for (index in 0 until array.length()) {
                val id = array.opt(index) as? String ?: return null
                entries.firstOrNull { it.id == id }?.let(items::add)
            }
            return items.toList()
        }

        fun read(raw: String?): List<StatusBarItem> =
            raw?.let { runCatching { fromJson(JSONArray(it)) }.getOrNull() }.orEmpty()
    }
}
